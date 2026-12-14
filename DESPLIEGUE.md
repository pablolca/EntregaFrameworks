# Despliegue en Railway

Este documento explica qué se ha añadido al proyecto para poder desplegarlo en un servidor en la nube y los pasos para hacerlo en **Railway**.

## ¿Por qué Railway y no Render?

| | Railway | Render |
|---|---|---|
| Base de datos MySQL | **Sí**, se añade al proyecto con un clic | **No**: solo ofrece PostgreSQL gestionado |
| Cambios en el código | Ninguno en la base de datos | Habría que cambiar a PostgreSQL (otra dependencia y otro dialecto) o contratar un MySQL externo |
| Despliegue | Desde GitHub, detecta el `Dockerfile` | Desde GitHub, también con `Dockerfile` |
| Variables de entorno | Puede referenciar las de la base de datos (`${{MySQL.MYSQLHOST}}`) | Se copian a mano |
| Coste | Crédito de prueba inicial y después plan de pago (consulta los precios actuales) | Plan gratuito, pero el servicio se duerme por inactividad y la base de datos gratuita caduca |

Railway es la opción más sencilla porque la aplicación ya usa MySQL y **no hay que cambiar nada de la capa de datos**.

---

## Cambios añadidos al programa

| Archivo | Cambio | Motivo |
|---|---|---|
| `src/main/resources/application.properties` | `server.port=${PORT:8080}` | Railway indica en la variable `PORT` el puerto en el que debe escuchar la aplicación. En local no existe y se usa 8080. |
| `src/main/resources/application.properties` | `spring.datasource.url=${DB_URL:jdbc:mysql://localhost:3306/...}` | En Railway la base de datos está en otro servidor. La URL se pasa por la variable `DB_URL`; en local se usa la de siempre. |
| `pom.xml` | Bloque `<resources>` que copia `frontend/` a `static/` dentro del jar | Spring Boot sirve automáticamente lo que hay en `static/`. Así el frontend y la API se despliegan juntos, en una sola aplicación y con una sola URL. |
| `frontend/js/config.js` | `API_URL` se calcula: `http://localhost:8080` en local y `location.origin` en cualquier otro dominio | Al estar el frontend en el mismo servidor que la API, en Railway basta con usar el mismo origen. No hay que cambiar la URL a mano al desplegar. |
| `SecurityConfig.java` | `.requestMatchers("/", "/index.html", "/css/**", "/js/**").permitAll()` | Sin esta regla, Spring Security pediría un token para descargar la propia página de login y respondería 401. |
| `SecurityConfig.java` | `.requestMatchers("/error").permitAll()` | Cuando una ruta no existe (404) o el método no es válido (405), Spring reenvía la petición a `/error`. Si `/error` exige token, el cliente recibe un 401 engañoso en vez del error real. |
| `Dockerfile` (nuevo) | Imagen en dos etapas: compila con Maven + JDK 21 y ejecuta el jar con JRE 21 | Railway construye la aplicación a partir de este archivo. Fija la versión de Java (21) y evita depender de la detección automática. |
| `.dockerignore` (nuevo) | Excluye `target/`, `.git/`, `.idea/` y `secrets.properties` | La imagen es más pequeña y **el archivo de secretos nunca entra en ella**. |

No se ha cambiado nada de la lógica de la aplicación: entidades, servicios, controladores y JWT funcionan igual.

### Cómo sigue funcionando en local

- `./mvnw spring-boot:run` arranca en `http://localhost:8080`, con MySQL local y `secrets.properties`, igual que antes.
- El frontend sigue pudiendo abrirse desde `frontend/index.html` (doble clic o Live Server). Ahora, además, se sirve en `http://localhost:8080/`.

### Elementos nuevos (no vistos en clase)

- **`${VARIABLE:valor}` en `application.properties`**: Spring sustituye el texto por el valor de la variable de entorno `VARIABLE`. Si no existe, usa lo que hay tras los dos puntos.
- **`<resources>` en el `pom.xml`**: indica a Maven qué carpetas copiar dentro del jar. `targetPath` es la carpeta de destino dentro del jar.
- **Dockerfile**: receta para construir una imagen (un «paquete» con el sistema, Java y la aplicación) que se ejecuta igual en cualquier servidor.
  - `FROM` elige la imagen base.
  - `COPY` copia archivos.
  - `RUN` ejecuta un comando durante la construcción, aquí `mvn package`.
  - `ENTRYPOINT` es el comando que arranca el contenedor: `java -jar app.jar`.
  - Al tener dos etapas, la imagen final solo lleva el JRE y el jar, sin Maven ni el código fuente.

---

## Pasos para desplegar en Railway

### 1. Subir el proyecto a GitHub

Railway despliega desde un repositorio de GitHub. Comprueba que `secrets.properties` **no** está en el repositorio (está en `.gitignore`).

### 2. Crear el proyecto en Railway

1. Entra en [railway.com](https://railway.com) e inicia sesión con tu cuenta de GitHub.
2. **New Project → Deploy from GitHub repo** y elige el repositorio.
3. Railway detecta el `Dockerfile` y empieza a construir. El primer despliegue fallará porque todavía faltan la base de datos y las variables. Es normal.

### 3. Añadir la base de datos MySQL

En el proyecto pulsa **+ New → Database → MySQL**. Railway crea un servicio llamado `MySQL` con su usuario, contraseña y base de datos (`railway`).

### 4. Configurar las variables de la aplicación

En el servicio de la aplicación (no en el de MySQL), pestaña **Variables**, añade:

| Variable | Valor |
|---|---|
| `DB_URL` | `jdbc:mysql://${{MySQL.MYSQLHOST}}:${{MySQL.MYSQLPORT}}/${{MySQL.MYSQLDATABASE}}?allowPublicKeyRetrieval=true&useSSL=false` |
| `DB_USER` | `${{MySQL.MYSQLUSER}}` |
| `DB_PASSWORD` | `${{MySQL.MYSQLPASSWORD}}` |
| `JWT_SECRET` | Una clave nueva en Base64 de 32 bytes o más (ver abajo) |

- Lo que va entre `${{ }}` son **referencias**: Railway pone el valor real del servicio MySQL, así que no hay que copiar contraseñas.
- `allowPublicKeyRetrieval=true&useSSL=false` es necesario porque la conexión va por la red privada de Railway, sin SSL, y MySQL 8 necesita esa opción para autenticar.
- `PORT` no hace falta: Railway la define automáticamente.

Para generar la clave JWT en PowerShell:

```powershell
[Convert]::ToBase64String((1..32 | ForEach-Object { Get-Random -Maximum 256 }))
```

Usa una clave distinta de la de tu `secrets.properties` local. Mientras no cambies `JWT_SECRET` en Railway, los tokens seguirán siendo válidos aunque la aplicación se reinicie o se vuelva a desplegar.

Al guardar las variables, Railway vuelve a desplegar la aplicación. En la pestaña **Deployments → View logs** debe aparecer `Started IncidenciasApplication`.

### 5. Publicar una URL

En el servicio de la aplicación: **Settings → Networking → Generate Domain**. Si pide un puerto, indica `8080`. Railway da una URL del tipo `https://incidenciasjwt-production.up.railway.app`.

Al abrir esa URL aparece el frontend, que ya llama a la API en el mismo dominio.

### 6. Crear el primer administrador

1. Regístrate desde el frontend desplegado.
2. En el servicio **MySQL** de Railway, pestaña **Data** (o conectándote con MySQL Workbench con los datos de **Connect → Public Network**), ejecuta:
   ```sql
   UPDATE usuario SET rol = 'ROLE_ADMIN' WHERE email = 'tu_email@centro.es';
   ```
3. Cierra sesión y vuelve a entrar para obtener un token con el rol nuevo.

### 7. Probar con Postman

Las mismas peticiones que en local, cambiando `http://localhost:8080` por la URL de Railway. Por ejemplo:

- `POST https://<tu-dominio>.up.railway.app/auth/login`
- `GET https://<tu-dominio>.up.railway.app/incidencias` con `Authorization: Bearer <token>`

---

## Problemas habituales

| Síntoma | Causa probable | Solución |
|---|---|---|
| `Could not resolve placeholder 'JWT_SECRET'` en los logs | Falta la variable `JWT_SECRET` | Añádela en **Variables** |
| `Communications link failure` | `DB_URL` mal escrita o el servicio no se llama `MySQL` | Revisa que la referencia use el nombre exacto del servicio de base de datos |
| `Public Key Retrieval is not allowed` | Falta `allowPublicKeyRetrieval=true` en `DB_URL` | Añade los parámetros de la tabla del paso 4 |
| Al abrir la URL sale `{"error":"Se requiere autenticación: falta el token"}` | En GitHub (y por tanto en Railway) está una versión sin los cambios de despliegue: sin la regla `permitAll` de los archivos estáticos o sin el frontend dentro del jar | Haz commit y push de `pom.xml`, `SecurityConfig.java`, `config.js`, `Dockerfile` y `.dockerignore`. Railway vuelve a desplegar solo |
| «No se puede conectar con la API» en el frontend desplegado | `config.js` antiguo con `localhost` fijo | Usa la versión que calcula `API_URL` |
| `Application failed to respond` | La aplicación no escucha en `PORT` | Comprueba `server.port=${PORT:8080}` |

## Estado de la verificación

- El proyecto compila con los cambios y el jar incluye el frontend en `static/` (comprobado con `./mvnw -DskipTests package`).
- La imagen Docker **no se ha construido en local** (Docker Desktop no estaba en marcha) y **el despliegue en Railway no se ha probado todavía**. Hazlo siguiendo los pasos de arriba y revisa los logs del primer despliegue.
