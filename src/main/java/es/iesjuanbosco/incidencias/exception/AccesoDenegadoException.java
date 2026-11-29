package es.iesjuanbosco.incidencias.exception;

// El usuario autenticado no tiene acceso al recurso solicitado (403 Forbidden)
public class AccesoDenegadoException extends RuntimeException {
    public AccesoDenegadoException(String mensaje) {
        super(mensaje);
    }
}
