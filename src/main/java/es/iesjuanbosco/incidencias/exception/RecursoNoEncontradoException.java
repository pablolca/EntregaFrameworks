package es.iesjuanbosco.incidencias.exception;

// El recurso solicitado no existe (404 Not Found)
public class RecursoNoEncontradoException extends RuntimeException {
    public RecursoNoEncontradoException(String mensaje) {
        super(mensaje);
    }
}
