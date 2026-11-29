package es.iesjuanbosco.incidencias.exception;

// Ya existe un usuario con ese email (409 Conflict)
public class EmailRepetidoException extends RuntimeException {
    public EmailRepetidoException() {
        super("El email ya está registrado");
    }
}
