package es.iesjuanbosco.incidencias.config;

import es.iesjuanbosco.incidencias.service.JwtService;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;

import java.io.IOException;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity  // Permite usar @PreAuthorize en los controladores
public class SecurityConfig {

    private final JwtService jwtService;

    public SecurityConfig(JwtService jwtService) {
        this.jwtService = jwtService;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .cors(Customizer.withDefaults())
                // CSRF no es necesario: no usamos cookies de sesión, el token va en la cabecera Authorization
                .csrf(csrf -> csrf.disable())

                // Permisos por ruta y método HTTP
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/", "/index.html", "/css/**", "/js/**").permitAll()      // archivos del frontend
                        .requestMatchers("/error").permitAll()                                     // página de error de Spring (404, 405...)
                        .requestMatchers("/auth/**").permitAll()                                   // login y registro públicos
                        .requestMatchers("/usuarios/**").hasRole("ADMIN")                          // gestión de usuarios y roles
                        .requestMatchers(HttpMethod.DELETE, "/incidencias/**").hasRole("ADMIN")    // eliminar incidencias
                        .requestMatchers(HttpMethod.PATCH, "/incidencias/*/estado").hasAnyRole("TECNICO", "ADMIN")
                        .anyRequest().authenticated()                                              // el resto, con token
                )

                // Validación automática del JWT que llega en "Authorization: Bearer <token>"
                .oauth2ResourceServer(oauth2 -> oauth2
                        .jwt(jwt -> jwt
                                .decoder(jwtDecoder())
                                .jwtAuthenticationConverter(jwtAuthenticationConverter())
                        )
                        .authenticationEntryPoint(entryPoint401())   // token ausente, inválido o caducado
                        .accessDeniedHandler(accessDenied403())
                )

                // Respuestas JSON para 401 y 403 (también cuando no se envía token)
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(entryPoint401())
                        .accessDeniedHandler(accessDenied403())
                )

                // Sin sesiones: cada petición debe llevar su token
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS));

        return http.build();
    }

    // 401 Unauthorized: NO sabemos quién es el usuario (no hay token, o es inválido o ha caducado)
    @Bean
    public AuthenticationEntryPoint entryPoint401() {
        return (request, response, authException) -> {
            String mensaje = request.getHeader("Authorization") == null
                    ? "Se requiere autenticación: falta el token"
                    : "Token inválido o caducado";
            escribirJson(response, HttpServletResponse.SC_UNAUTHORIZED, mensaje);
        };
    }

    // 403 Forbidden: sabemos quién es (token válido) pero su rol no le permite la operación
    @Bean
    public AccessDeniedHandler accessDenied403() {
        return (request, response, accessDeniedException) ->
                escribirJson(response, HttpServletResponse.SC_FORBIDDEN, "No tienes permisos para realizar esta operación");
    }

    private void escribirJson(HttpServletResponse response, int status, String mensaje) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"error\":\"" + mensaje + "\"}");
    }

    @Bean
    public JwtDecoder jwtDecoder() {
        // Valida la firma con la misma clave (leída de las propiedades) y el algoritmo HS256
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(jwtService.getSecretKey())
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
        // Valida además la caducidad (exp) y que el emisor sea nuestra API
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(jwtService.getIssuer()));
        return decoder;
    }

    @Bean
    public JwtAuthenticationConverter jwtAuthenticationConverter() {
        // Indica a Spring de qué claim sacar los roles
        JwtGrantedAuthoritiesConverter authoritiesConverter = new JwtGrantedAuthoritiesConverter();
        authoritiesConverter.setAuthoritiesClaimName("roles");  // Buscar en el claim "roles"
        authoritiesConverter.setAuthorityPrefix("");             // Sin prefijo: los roles ya traen "ROLE_"

        JwtAuthenticationConverter jwtConverter = new JwtAuthenticationConverter();
        jwtConverter.setJwtGrantedAuthoritiesConverter(authoritiesConverter);
        return jwtConverter;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration authConfig) throws Exception {
        // Necesario para validar email/contraseña en el login
        return authConfig.getAuthenticationManager();
    }
}
