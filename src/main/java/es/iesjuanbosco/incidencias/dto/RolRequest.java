package es.iesjuanbosco.incidencias.dto;

import jakarta.validation.constraints.NotBlank;

// Nuevo rol de un usuario, como texto (ROLE_USER, ROLE_TECNICO o ROLE_ADMIN)
public record RolRequest(
        @NotBlank(message = "El rol es obligatorio")
        String rol
) {
}
