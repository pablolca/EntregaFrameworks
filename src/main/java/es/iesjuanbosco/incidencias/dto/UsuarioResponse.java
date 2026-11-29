package es.iesjuanbosco.incidencias.dto;

import es.iesjuanbosco.incidencias.entity.Usuario;

import java.time.LocalDateTime;

// Nunca se devuelve la contraseña
public record UsuarioResponse(Long id, String nombre, String email, String rol, LocalDateTime fechaRegistro) {

    public static UsuarioResponse desde(Usuario usuario) {
        return new UsuarioResponse(
                usuario.getId(),
                usuario.getNombre(),
                usuario.getEmail(),
                usuario.getRol().name(),
                usuario.getFechaRegistro()
        );
    }
}
