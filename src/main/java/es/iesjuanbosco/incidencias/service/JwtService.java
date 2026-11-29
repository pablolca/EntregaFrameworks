package es.iesjuanbosco.incidencias.service;

import es.iesjuanbosco.incidencias.entity.Usuario;
import io.jsonwebtoken.Jwts;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.util.Base64;
import java.util.Date;
import java.util.List;

@Service
public class JwtService {

    private final SecretKey secretKey;
    private final String issuer;
    private final long expirationMs;

    // Lee de las propiedades la clave de firma (Base64), el emisor y la duración del token
    public JwtService(@Value("${jwt.secret}") String secretBase64,
                      @Value("${jwt.issuer}") String issuer,
                      @Value("${jwt.expiration-ms}") long expirationMs) {
        byte[] bytes = Base64.getDecoder().decode(secretBase64);
        if (bytes.length < 32) {
            throw new IllegalStateException("jwt.secret debe tener al menos 32 bytes (256 bits) para HS256");
        }
        // SecretKeySpec (Java estándar) crea una clave HMAC-SHA256 a partir de los bytes
        this.secretKey = new SecretKeySpec(bytes, "HmacSHA256");
        this.issuer = issuer;
        this.expirationMs = expirationMs;
    }

    // Genera un token JWT para un usuario que ya ha hecho login correctamente
    public String generateToken(Usuario usuario) {
        return Jwts.builder()
                .subject(usuario.getEmail())                       // Email del usuario
                .issuer(issuer)                                    // Quién emite el token
                .issuedAt(new Date())                              // Cuándo se creó
                .expiration(new Date(System.currentTimeMillis() + expirationMs)) // Caducidad
                .claim("userId", usuario.getId())                  // Identificador del usuario
                .claim("roles", List.of(usuario.getRol().name()))  // Roles (con prefijo ROLE_)
                .claim("nombre", usuario.getNombre())              // Claim adicional no sensible
                .signWith(secretKey, Jwts.SIG.HS256)               // Firmar con HS256
                .compact();
    }

    public SecretKey getSecretKey() {
        return secretKey;
    }

    public String getIssuer() {
        return issuer;
    }
}
