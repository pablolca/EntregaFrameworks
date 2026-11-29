package es.iesjuanbosco.incidencias.entity;

// Roles admitidos por la aplicación. Se guardan con el prefijo ROLE_ que espera Spring Security.
public enum Rol {
    ROLE_USER,
    ROLE_TECNICO,
    ROLE_ADMIN
}
