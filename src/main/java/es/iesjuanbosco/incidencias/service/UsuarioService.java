package es.iesjuanbosco.incidencias.service;

import es.iesjuanbosco.incidencias.dto.RolRequest;
import es.iesjuanbosco.incidencias.dto.UsuarioResponse;
import es.iesjuanbosco.incidencias.entity.Rol;
import es.iesjuanbosco.incidencias.entity.Usuario;
import es.iesjuanbosco.incidencias.exception.PeticionInvalidaException;
import es.iesjuanbosco.incidencias.exception.RecursoNoEncontradoException;
import es.iesjuanbosco.incidencias.repository.UsuarioRepository;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class UsuarioService {

    private final UsuarioRepository usuarioRepository;

    public UsuarioService(UsuarioRepository usuarioRepository) {
        this.usuarioRepository = usuarioRepository;
    }

    public List<UsuarioResponse> listar() {
        return usuarioRepository.findAll().stream().map(UsuarioResponse::desde).toList();
    }

    public UsuarioResponse obtener(Long id) {
        return UsuarioResponse.desde(buscar(id));
    }

    public UsuarioResponse cambiarRol(Long id, RolRequest request, Jwt jwt) {
        // Solo se aceptan los roles definidos en el enum Rol
        Rol nuevoRol = convertirRol(request.rol());
        Usuario usuario = buscar(id);

        // Un administrador no puede quitarse a sí mismo el rol ROLE_ADMIN
        Long idAdmin = Long.valueOf(jwt.getClaimAsString("userId"));
        if (usuario.getId().equals(idAdmin) && nuevoRol != Rol.ROLE_ADMIN) {
            throw new PeticionInvalidaException("No puedes quitarte a ti mismo el rol de administrador");
        }

        usuario.setRol(nuevoRol);
        return UsuarioResponse.desde(usuarioRepository.save(usuario));
    }

    private Usuario buscar(Long id) {
        return usuarioRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe el usuario con id " + id));
    }

    private Rol convertirRol(String rol) {
        for (Rol r : Rol.values()) {
            if (r.name().equals(rol)) {
                return r;
            }
        }
        throw new PeticionInvalidaException("Rol no válido. Valores admitidos: ROLE_USER, ROLE_TECNICO, ROLE_ADMIN");
    }
}
