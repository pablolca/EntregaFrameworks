package es.iesjuanbosco.incidencias.exception;

// Datos de la petición no admitidos, como un rol o estado inexistente (400 Bad Request)
public class PeticionInvalidaException extends RuntimeException {
    public PeticionInvalidaException(String mensaje) {
        super(mensaje);
    }
}
