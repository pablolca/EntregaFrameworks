package es.iesjuanbosco.incidencias.controller;

import es.iesjuanbosco.incidencias.dto.EstadoRequest;
import es.iesjuanbosco.incidencias.dto.IncidenciaRequest;
import es.iesjuanbosco.incidencias.dto.IncidenciaResponse;
import es.iesjuanbosco.incidencias.service.IncidenciaService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/incidencias")
public class IncidenciaController {

    private final IncidenciaService incidenciaService;

    public IncidenciaController(IncidenciaService incidenciaService) {
        this.incidenciaService = incidenciaService;
    }

    // @AuthenticationPrincipal Jwt: el token ya validado por Spring Security.
    // De él sacamos la identidad del usuario (claim userId) y sus roles.

    @PostMapping
    public ResponseEntity<IncidenciaResponse> crear(@Valid @RequestBody IncidenciaRequest request,
                                                    @AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.status(HttpStatus.CREATED).body(incidenciaService.crear(request, jwt));
    }

    @GetMapping
    public ResponseEntity<List<IncidenciaResponse>> listar(@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(incidenciaService.listar(jwt));
    }

    @GetMapping("/mias")
    public ResponseEntity<List<IncidenciaResponse>> listarMias(@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(incidenciaService.listarMias(jwt));
    }

    @GetMapping("/{id}")
    public ResponseEntity<IncidenciaResponse> obtener(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(incidenciaService.obtener(id, jwt));
    }

    @PreAuthorize("hasAnyRole('TECNICO', 'ADMIN')")
    @PatchMapping("/{id}/estado")
    public ResponseEntity<IncidenciaResponse> cambiarEstado(@PathVariable Long id,
                                                            @Valid @RequestBody EstadoRequest request) {
        return ResponseEntity.ok(incidenciaService.cambiarEstado(id, request));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> eliminar(@PathVariable Long id) {
        incidenciaService.eliminar(id);
        return ResponseEntity.noContent().build();
    }
}
