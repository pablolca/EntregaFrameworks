package es.iesjuanbosco.incidencias.service;

import es.iesjuanbosco.incidencias.dto.EstadoRequest;
import es.iesjuanbosco.incidencias.dto.IncidenciaRequest;
import es.iesjuanbosco.incidencias.dto.IncidenciaResponse;
import es.iesjuanbosco.incidencias.entity.EstadoIncidencia;
import es.iesjuanbosco.incidencias.entity.Incidencia;
import es.iesjuanbosco.incidencias.entity.Usuario;
import es.iesjuanbosco.incidencias.exception.AccesoDenegadoException;
import es.iesjuanbosco.incidencias.exception.PeticionInvalidaException;
import es.iesjuanbosco.incidencias.exception.RecursoNoEncontradoException;
import es.iesjuanbosco.incidencias.repository.IncidenciaRepository;
import es.iesjuanbosco.incidencias.repository.UsuarioRepository;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class IncidenciaService {

    private final IncidenciaRepository incidenciaRepository;
    private final UsuarioRepository usuarioRepository;

    public IncidenciaService(IncidenciaRepository incidenciaRepository, UsuarioRepository usuarioRepository) {
        this.incidenciaRepository = incidenciaRepository;
        this.usuarioRepository = usuarioRepository;
    }

    // Crea la incidencia con el usuario autenticado (claim userId del token) como autor
    public IncidenciaResponse crear(IncidenciaRequest request, Jwt jwt) {
        Long idUsuario = idUsuario(jwt);
        Usuario autor = usuarioRepository.findById(idUsuario)
                .orElseThrow(() -> new RecursoNoEncontradoException("El usuario del token ya no existe"));

        Incidencia incidencia = Incidencia.builder()
                .titulo(request.titulo())
                .descripcion(request.descripcion())
                .estado(EstadoIncidencia.ABIERTA)
                .autor(autor)
                .build();
        return IncidenciaResponse.desde(incidenciaRepository.save(incidencia));
    }

    // USER: solo sus incidencias. TECNICO y ADMIN: todas.
    public List<IncidenciaResponse> listar(Jwt jwt) {
        List<Incidencia> incidencias = puedeVerTodas(jwt)
                ? incidenciaRepository.findAllByOrderByFechaCreacionDesc()
                : incidenciaRepository.findByAutorIdOrderByFechaCreacionDesc(idUsuario(jwt));
        return incidencias.stream().map(IncidenciaResponse::desde).toList();
    }

    // Incidencias propias, para cualquier rol
    public List<IncidenciaResponse> listarMias(Jwt jwt) {
        return incidenciaRepository.findByAutorIdOrderByFechaCreacionDesc(idUsuario(jwt))
                .stream().map(IncidenciaResponse::desde).toList();
    }

    // Devuelve la incidencia solo si el usuario autenticado es su autor o tiene rol TECNICO/ADMIN;
    // en otro caso lanza AccesoDenegadoException
    public IncidenciaResponse obtener(Long id, Jwt jwt) {
        Incidencia incidencia = buscar(id);
        boolean esAutor = incidencia.getAutor().getId().equals(idUsuario(jwt));
        if (!esAutor && !puedeVerTodas(jwt)) {
            throw new AccesoDenegadoException("No puedes consultar incidencias de otros usuarios");
        }
        return IncidenciaResponse.desde(incidencia);
    }

    public IncidenciaResponse cambiarEstado(Long id, EstadoRequest request) {
        EstadoIncidencia nuevoEstado = convertirEstado(request.estado());
        Incidencia incidencia = buscar(id);
        incidencia.setEstado(nuevoEstado);
        return IncidenciaResponse.desde(incidenciaRepository.save(incidencia));
    }

    public void eliminar(Long id) {
        Incidencia incidencia = buscar(id);
        incidenciaRepository.delete(incidencia);
    }

    private Incidencia buscar(Long id) {
        return incidenciaRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe la incidencia con id " + id));
    }

    private EstadoIncidencia convertirEstado(String estado) {
        for (EstadoIncidencia e : EstadoIncidencia.values()) {
            if (e.name().equals(estado)) {
                return e;
            }
        }
        throw new PeticionInvalidaException("Estado no válido. Valores admitidos: ABIERTA, EN_PROCESO, RESUELTA");
    }

    // Identificador del usuario autenticado, guardado en el claim "userId" del token
    private Long idUsuario(Jwt jwt) {
        return Long.valueOf(jwt.getClaimAsString("userId"));
    }

    private boolean puedeVerTodas(Jwt jwt) {
        List<String> roles = jwt.getClaimAsStringList("roles");
        return roles != null && (roles.contains("ROLE_TECNICO") || roles.contains("ROLE_ADMIN"));
    }
}
