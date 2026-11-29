package es.iesjuanbosco.incidencias.dto;

import es.iesjuanbosco.incidencias.entity.Incidencia;

import java.time.LocalDateTime;

public record IncidenciaResponse(
        Long id,
        String titulo,
        String descripcion,
        LocalDateTime fechaCreacion,
        String estado,
        Long autorId,
        String autorNombre
) {

    public static IncidenciaResponse desde(Incidencia incidencia) {
        return new IncidenciaResponse(
                incidencia.getId(),
                incidencia.getTitulo(),
                incidencia.getDescripcion(),
                incidencia.getFechaCreacion(),
                incidencia.getEstado().name(),
                incidencia.getAutor().getId(),
                incidencia.getAutor().getNombre()
        );
    }
}
