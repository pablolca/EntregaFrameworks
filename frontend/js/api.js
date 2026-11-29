// Gestión del token y de las peticiones a la API
const CLAVE_TOKEN = "incidencias_token";

const sesion = {
  token: () => localStorage.getItem(CLAVE_TOKEN),
  guardar: (token) => localStorage.setItem(CLAVE_TOKEN, token),
  cerrar: () => localStorage.removeItem(CLAVE_TOKEN),

  // Decodifica el payload del JWT (la parte central, en Base64URL) y devuelve sus claims
  datos: () => {
    const token = sesion.token();
    if (!token) return null;
    try {
      const base64 = token.split(".")[1].replace(/-/g, "+").replace(/_/g, "/");
      const json = decodeURIComponent(
        atob(base64).split("").map((c) => "%" + c.charCodeAt(0).toString(16).padStart(2, "0")).join("")
      );
      return JSON.parse(json);
    } catch {
      return null;
    }
  },
};

// Error con el código HTTP para poder mostrarlo en pantalla
class ErrorApi extends Error {
  constructor(status, mensaje) {
    super(mensaje);
    this.status = status;
  }
}

async function peticion(ruta, opciones = {}, publica = false) {
  const headers = new Headers(opciones.headers);
  if (opciones.body) headers.set("Content-Type", "application/json");
  const token = sesion.token();
  // El JWT se envía en la cabecera Authorization en todas las rutas protegidas
  if (!publica && token) headers.set("Authorization", `Bearer ${token}`);

  let respuesta;
  try {
    respuesta = await fetch(API_URL + ruta, { ...opciones, headers });
  } catch {
    throw new ErrorApi(0, "No se puede conectar con la API. ¿Está arrancado el backend?");
  }

  if (!respuesta.ok) {
    let mensaje = "";
    if (respuesta.headers.get("content-type")?.includes("application/json")) {
      const detalle = await respuesta.json();
      mensaje = Object.values(detalle).filter((v) => typeof v === "string").join(". ");
    }
    throw new ErrorApi(respuesta.status, mensaje || `Error ${respuesta.status}`);
  }
  return respuesta.status === 204 ? null : respuesta.json();
}

const enviar = (metodo, ruta, cuerpo, publica = false) =>
  peticion(ruta, { method: metodo, body: JSON.stringify(cuerpo) }, publica);

const api = {
  auth: {
    login: (datos) => enviar("POST", "/auth/login", datos, true),
    registro: (datos) => enviar("POST", "/auth/register", datos, true),
  },
  incidencias: {
    listar: () => peticion("/incidencias"),
    mias: () => peticion("/incidencias/mias"),
    obtener: (id) => peticion(`/incidencias/${id}`),
    crear: (datos) => enviar("POST", "/incidencias", datos),
    cambiarEstado: (id, estado) => enviar("PATCH", `/incidencias/${id}/estado`, { estado }),
    eliminar: (id) => peticion(`/incidencias/${id}`, { method: "DELETE" }),
  },
  usuarios: {
    listar: () => peticion("/usuarios"),
    cambiarRol: (id, rol) => enviar("PUT", `/usuarios/${id}/rol`, { rol }),
  },
};
