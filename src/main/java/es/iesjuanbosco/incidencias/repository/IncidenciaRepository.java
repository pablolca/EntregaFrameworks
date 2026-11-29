package es.iesjuanbosco.incidencias.repository;

import es.iesjuanbosco.incidencias.entity.Incidencia;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface IncidenciaRepository extends JpaRepository<Incidencia, Long> {

    // Incidencias de un autor concreto, de la más reciente a la más antigua
    List<Incidencia> findByAutorIdOrderByFechaCreacionDesc(Long autorId);

    List<Incidencia> findAllByOrderByFechaCreacionDesc();
}
