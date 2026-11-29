# Explicación del funcionamiento del código

Este texto explica cómo funciona la aplicación por dentro, siguiendo el recorrido de una petición. Sirve como guion para el vídeo.

---

## 1. Visión general

La aplicación es una API REST hecha con **Spring Boot** que guarda incidencias del centro en **MySQL**. No usa sesiones: cada petición lleva un **JWT** en la cabecera `Authorization: Bearer <token>`, y con él la API sabe quién es el usuario y qué rol tiene.

El código está organizado en capas:

| Paquete | Qué hace |
|---|---|
| `entity` | Las tablas de la base de datos: `Usuario` e `Incidencia`, y los enums `Rol` y `EstadoIncidencia`. |
| `repository` | Interfaces `JpaRepository` para leer y guardar en la BD sin escribir SQL. |
| `dto` | Lo que entra (`*Request`) y lo que sale (`*Response`) de la API. Así nunca se devuelve la contraseña ni se acepta un autor enviado por el cliente. |
| `service` | Toda la lógica de negocio y las comprobaciones de permisos «finas». |
| `controller` | Solo HTTP: recibe la petición, llama al servicio y devuelve el código de estado. |
| `config` | La configuración de seguridad (`SecurityConfig`) y CORS. |
| `exception` | Excepciones propias y el `GlobalExceptionHandler`, que las convierte en respuestas JSON. |

---

## 2. Las entidades

**`Usuario`** tiene `id`, `nombre`, `email` (único), `password` (cifrada con BCrypt), `rol` y `fechaRegistro`. Implementa `UserDetails`, la interfaz que Spring Security necesita para hacer el login: `getUsername()` devuelve el email y `getAuthorities()` devuelve el rol.

El rol es un enum (`ROLE_USER`, `ROLE_TECNICO`, `ROLE_ADMIN`) guardado como texto con `@Enumerated(EnumType.STRING)`, para que en la BD se lea `ROLE_ADMIN` y no un número.

**`Incidencia`** tiene `titulo`, `descripcion`, `fechaCreacion`, `estado` y `autor`. El autor es una relación `@ManyToOne` con `Usuario`. El método `@PrePersist` se ejecuta justo antes de insertar y pone la fecha actual y el estado `ABIERTA`, así que el cliente no puede elegirlos.

---

## 3. Registro

`POST /auth/register` → `AuthController.registrar` → `AuthService.registrar`.

1. `@Valid` comprueba el `RegistroRequest` (nombre, email válido, contraseña de 6 caracteres o más). Si falla, el `GlobalExceptionHandler` devuelve **400** con un mapa campo → mensaje.
2. Si el email ya existe, se lanza `EmailRepetidoException` → **409**.
3. La contraseña se cifra con `passwordEncoder.encode(...)` (BCrypt).
4. El rol se pone siempre a `Rol.ROLE_USER`.

**¿Por qué no se puede elegir el rol al registrarse?** Porque `RegistroRequest` no tiene ningún campo de rol. Aunque alguien envíe `"rol": "ROLE_ADMIN"` en el JSON, Jackson lo ignora porque no hay dónde guardarlo.

---

## 4. Login y generación del JWT

`POST /auth/login` → `AuthService.login`.

1. Se crea un `UsernamePasswordAuthenticationToken` con email y contraseña y se pasa al `AuthenticationManager`.
2. Spring llama a `CustomUserDetailsService.loadUserByUsername(email)`, que busca el usuario en la BD, y compara la contraseña con el hash BCrypt.
3. Si las credenciales son incorrectas se lanza una `AuthenticationException`, y el controlador responde **401 «Credenciales incorrectas»**.
4. Si son correctas, `JwtService.generateToken(usuario)` construye el token con jjwt:

```java
Jwts.builder()
    .subject(usuario.getEmail())
    .issuer(issuer)                                   // "App-Incidencias"
    .issuedAt(new Date())
    .expiration(new Date(System.currentTimeMillis() + expirationMs))  // caducidad
    .claim("userId", usuario.getId())                 // identificador
    .claim("roles", List.of(usuario.getRol().name())) // roles
    .claim("nombre", usuario.getNombre())             // claim adicional no sensible
    .signWith(secretKey, Jwts.SIG.HS256)
    .compact();
```

**La clave de firma** se lee de la propiedad `jwt.secret` (en `secrets.properties`, que no se sube a GitHub). Como no se genera al arrancar, **si reinicio la aplicación con la misma clave, los tokens anteriores siguen funcionando**. Si cambiara la clave, todos los tokens dejarían de valer porque su firma ya no coincidiría.

---

## 5. Cómo se valida el token en cada petición (`SecurityConfig`)

En `SecurityConfig` hay tres partes importantes.

**a) Reglas generales por ruta:**

```java
.requestMatchers("/auth/**").permitAll()
.requestMatchers("/usuarios/**").hasRole("ADMIN")
.requestMatchers(HttpMethod.DELETE, "/incidencias/**").hasRole("ADMIN")
.requestMatchers(HttpMethod.PATCH, "/incidencias/*/estado").hasAnyRole("TECNICO", "ADMIN")
.anyRequest().authenticated()
```

**b) Validación del JWT** con `oauth2ResourceServer`. El `JwtDecoder` (`NimbusJwtDecoder`) comprueba con la misma clave que:
- la firma es correcta (nadie ha modificado el token),
- no ha caducado (`exp`),
- el emisor es `App-Incidencias`.

Después, el `JwtAuthenticationConverter` lee el claim `roles` y lo convierte en las authorities de Spring. Por eso `hasRole("ADMIN")` funciona.

**c) Respuestas de error en JSON:**
- `entryPoint401()` → **401** cuando no hay token, o es inválido o está caducado.
- `accessDenied403()` → **403** cuando el token es válido pero el rol no permite la operación.

Además, la sesión es `STATELESS` (no se guarda nada en el servidor) y CSRF está desactivado porque no usamos cookies.

**Doble protección:** las operaciones restringidas también llevan `@PreAuthorize` en el controlador (`@EnableMethodSecurity` lo activa). Si una capa fallara, la otra seguiría protegiendo.

---

## 6. Incidencias

El controlador recibe el token ya validado con `@AuthenticationPrincipal Jwt jwt` y se lo pasa al servicio. En `IncidenciaService` hay dos métodos auxiliares:

```java
private Long idUsuario(Jwt jwt)          // lee el claim "userId"
private boolean puedeVerTodas(Jwt jwt)   // ¿tiene ROLE_TECNICO o ROLE_ADMIN?
```

### Crear: el autor sale del token

```java
Usuario autor = usuarioRepository.findById(idUsuario(jwt)).orElseThrow(...);
```

`IncidenciaRequest` solo tiene `titulo` y `descripcion`. El cliente no puede indicar quién es el autor: se toma del `userId` del token, que no se puede falsificar sin la clave de firma.

### Listar

- USER → `findByAutorIdOrderByFechaCreacionDesc(userId)`: solo las suyas.
- TECNICO o ADMIN → `findAllByOrderByFechaCreacionDesc()`: todas.

### Consultar por id: el reto principal

```java
public IncidenciaResponse obtener(Long id, Jwt jwt) {
    Incidencia incidencia = buscar(id);                        // 404 si no existe
    boolean esAutor = incidencia.getAutor().getId().equals(idUsuario(jwt));
    if (!esAutor && !puedeVerTodas(jwt)) {
        throw new AccesoDenegadoException("No puedes consultar incidencias de otros usuarios");
    }
    return IncidenciaResponse.desde(incidencia);
}
```

Si Ana pide `GET /incidencias/15` y la incidencia 15 es de Luis, el servicio compara el autor con el `userId` del token de Ana. No coinciden y Ana no es técnica ni administradora, así que se lanza `AccesoDenegadoException` y el `GlobalExceptionHandler` devuelve **403**. Cambiar el número de la URL no le sirve, porque la comprobación se hace en el backend con su identidad real.

Esta regla no se puede poner en `SecurityConfig`, porque depende de los datos de la incidencia y no solo de la ruta. Por eso está en el servicio.

### Cambiar estado y eliminar

- `PATCH /incidencias/{id}/estado`: solo TECNICO y ADMIN. El estado llega como texto y se compara con los valores del enum. Si no es `ABIERTA`, `EN_PROCESO` o `RESUELTA`, devuelve **400**.
- `DELETE /incidencias/{id}`: solo ADMIN. Devuelve **204 No Content**.

---

## 7. Gestión de usuarios (solo ADMIN)

`UsuarioController` lleva `@PreAuthorize("hasRole('ADMIN')")` en la clase y, además, `/usuarios/**` está protegido en `SecurityConfig`. Aunque alguien llame directamente a la API con Postman saltándose el frontend, recibe **403**.

En `UsuarioService.cambiarRol`:
1. El rol llega como `String` y se valida contra el enum `Rol`. Si no es uno de los admitidos → **400** con la lista de valores válidos.
2. Si no existe el usuario → **404**.
3. Un administrador no puede quitarse a sí mismo el rol de ADMIN, para no dejar la aplicación sin administradores.

---

## 8. Gestión de errores

| Código | Cuándo | Dónde se genera |
|---|---|---|
| 400 | Datos no válidos, estado o rol no admitido | `GlobalExceptionHandler` |
| 401 | Sin token, token inválido o caducado | `entryPoint401()` en `SecurityConfig` |
| 401 | Login con credenciales incorrectas | `AuthController.login` |
| 403 | Rol insuficiente | `accessDenied403()` en `SecurityConfig` / `@PreAuthorize` |
| 403 | Incidencia de otro usuario | `IncidenciaService.obtener` → `GlobalExceptionHandler` |
| 404 | Incidencia o usuario inexistente | `GlobalExceptionHandler` |
| 409 | Email ya registrado | `GlobalExceptionHandler` |

---

## 9. El frontend

Está en `frontend/` y usa solo HTML, CSS y JavaScript.

- **`api.js`**: guarda el token en `localStorage` y la función `peticion()` añade `Authorization: Bearer <token>` a cada llamada. Si la respuesta es un error, lee el JSON `{"error": ...}` y lanza un `ErrorApi` con el código HTTP.
- **`app.js`**: decodifica el payload del token (`atob`) para mostrar el nombre y el rol y decidir qué botones enseñar: cambiar estado para técnicos y administradores, y eliminar y gestionar usuarios para administradores. Los errores se muestran con el código, por ejemplo «403 Sin permisos: ...». Si llega un 401, se cierra la sesión.
- **Modo prueba**: una casilla que muestra todas las acciones aunque el rol no las permita, para enseñar que el backend las rechaza. Ocultar botones no es seguridad: la seguridad real está en el backend.
- Los datos se pintan con `textContent` y no con `innerHTML`, para evitar inyección de HTML (XSS).

---

## 10. Respuestas a las preguntas del vídeo

### Diferencia entre 401 y 403

- **401**: la API no sabe quién eres. En Postman: `GET http://localhost:8080/incidencias` sin cabecera `Authorization` → `{"error":"Se requiere autenticación: falta el token"}`. También pasa con un token modificado o caducado → «Token inválido o caducado». Se produce en `entryPoint401()` de `SecurityConfig`.
- **403**: la API sabe quién eres, pero no tienes permiso. En Postman: login como Ana (USER) y `PATCH /incidencias/1/estado` con su token → `{"error":"No tienes permisos para realizar esta operación"}`. Lo bloquea la regla `hasAnyRole("TECNICO","ADMIN")` y responde `accessDenied403()`. Otro ejemplo: Ana pide una incidencia de Luis → 403 desde `IncidenciaService.obtener`.

### ¿Cómo se impide consultar una incidencia ajena? ¿Cómo se asigna el autor?

En `IncidenciaService.obtener` se compara el autor de la incidencia con el `userId` del JWT validado. Si no coinciden y el usuario no es TECNICO ni ADMIN, se devuelve 403. El listado de un USER solo consulta sus incidencias con `findByAutorId...`. Al crear, el autor se busca con el `userId` del token. El DTO no tiene campo de autor, así que el cliente no puede indicarlo.

### ¿Qué pasa si se cambia el rol de un usuario con un token válido?

Mantiene los permisos **antiguos** hasta que el token caduque (1 hora) o vuelva a iniciar sesión. Los roles van dentro del token, firmados en el login, y el `JwtAuthenticationConverter` los lee del token sin consultar la base de datos. Mientras la firma sea correcta y no haya caducado, el servidor se fía de lo que dice el token.

**Solución:** cargar el rol desde la BD en cada petición. Se sustituye el `JwtAuthenticationConverter` por uno propio que usa el `userId` del token para buscar al usuario en la BD y crea las authorities con su rol actual. El cambio se aplica en la siguiente petición sin volver a iniciar sesión.

**Inconvenientes:** una consulta a la BD en cada petición, con lo que se pierde parte de la ventaja *stateless* de JWT. Se puede mitigar con una caché de corta duración. Otras opciones son los tokens de pocos minutos con *refresh token* (no es inmediato y es más complejo) o las listas negras y versiones de token (obligan a volver a iniciar sesión).
