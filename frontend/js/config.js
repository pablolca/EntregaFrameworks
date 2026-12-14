// URL base de la API.
// En local (archivo abierto con doble clic, Live Server o localhost) apunta a http://localhost:8080.
// En cualquier otro dominio usa el mismo origen desde el que se ha cargado la página.
const ES_LOCAL = ["localhost", "127.0.0.1", ""].includes(location.hostname);
const API_URL = ES_LOCAL ? "http://localhost:8080" : location.origin;
