package es.iesjuanbosco.incidencias.service;

import es.iesjuanbosco.incidencias.dto.LoginRequest;
import es.iesjuanbosco.incidencias.dto.LoginResponse;
import es.iesjuanbosco.incidencias.dto.RegistroRequest;
import es.iesjuanbosco.incidencias.dto.UsuarioResponse;
import es.iesjuanbosco.incidencias.entity.Rol;
import es.iesjuanbosco.incidencias.entity.Usuario;
import es.iesjuanbosco.incidencias.exception.EmailRepetidoException;
import es.iesjuanbosco.incidencias.repository.UsuarioRepository;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AuthService {

    private final UsuarioRepository usuarioRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;

    public AuthService(UsuarioRepository usuarioRepository, PasswordEncoder passwordEncoder,
                       AuthenticationManager authenticationManager, JwtService jwtService) {
        this.usuarioRepository = usuarioRepository;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
    }

    public UsuarioResponse registrar(RegistroRequest request) {
        if (usuarioRepository.existsByEmail(request.email())) {
            throw new EmailRepetidoException();
        }
        Usuario usuario = Usuario.builder()
                .nombre(request.nombre())
                .email(request.email())
                .password(passwordEncoder.encode(request.password()))  // BCrypt
                .rol(Rol.ROLE_USER)  // Todo usuario nuevo empieza con ROLE_USER
                .build();
        return UsuarioResponse.desde(usuarioRepository.save(usuario));
    }

    // Lanza AuthenticationException si las credenciales no son correctas
    public LoginResponse login(LoginRequest request) {
        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.email(), request.password())
        );
        // El principal autenticado es la entidad Usuario cargada desde la BD
        Usuario usuario = (Usuario) authentication.getPrincipal();
        return new LoginResponse(jwtService.generateToken(usuario));
    }
}
