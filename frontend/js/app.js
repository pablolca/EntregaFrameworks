// Lógica de la interfaz
const $ = (selector) => document.querySelector(selector);
const ESTADOS = ["ABIERTA", "EN_PROCESO", "RESUELTA"];
const ROLES = ["ROLE_USER", "ROLE_TECNICO", "ROLE_ADMIN"];

// ---------- Utilidades ----------

function mostrarMensaje(texto, tipo = "ok") {
  const caja = $("#mensaje");
  caja.textContent = texto;
  caja.className = `mensaje ${tipo}`;
  clearTimeout(mostrarMensaje.temporizador);
  mostrarMensaje.temporizador = setTimeout(() => caja.classList.add("oculto"), 6000);
}

// Muestra el error de la API con su código y tipo (401, 403...)
function mostrarError(error) {
  const tipos = {
    400: "Datos no válidos",
    401: "No autenticado",
    403: "Sin permisos",
    404: "No encontrado",
    409: "Conflicto",
  };
  const prefijo = error.status ? `${error.status} ${tipos[error.status] || "Error"}: ` : "";
  mostrarMensaje(prefijo + error.message, "error");
  // Si el token es inválido o ha caducado, se cierra la sesión local
  if (error.status === 401 && sesion.token()) {
    sesion.cerrar();
    actualizarVista();
  }
}

function crearElemento(etiqueta, texto, clase) {
  const el = document.createElement(etiqueta);
  if (texto !== undefined) el.textContent = texto;  // textContent evita inyectar HTML
  if (clase) el.className = clase;
  return el;
}

function crearSelect(opciones, valor) {
  const select = document.createElement("select");
  opciones.forEach((o) => {
    const opcion = crearElemento("option", o);
    opcion.value = o;
    opcion.selected = o === valor;
    select.appendChild(opcion);
  });
  return select;
}

const formatearFecha = (iso) => new Date(iso).toLocaleString("es-ES");

// Roles leídos del token, usados para decidir qué acciones se muestran
function roles() {
  return sesion.datos()?.roles || [];
}
const esStaff = () => roles().includes("ROLE_TECNICO") || roles().includes("ROLE_ADMIN");
const esAdmin = () => roles().includes("ROLE_ADMIN");
const modoPrueba = () => $("#chk-prueba").checked;

// ---------- Vista ----------

function actualizarVista() {
  const datos = sesion.datos();
  // Si el token ha caducado según su "exp", se descarta
  if (datos && datos.exp * 1000 < Date.now()) {
    sesion.cerrar();
    mostrarMensaje("La sesión ha caducado. Inicia sesión de nuevo", "error");
  }
  const conSesion = !!sesion.datos();
  $("#vista-acceso").classList.toggle("oculto", conSesion);
  $("#vista-app").classList.toggle("oculto", !conSesion);
  $("#usuario-actual").classList.toggle("oculto", !conSesion);
  if (!conSesion) return;

  $("#nombre-usuario").textContent = sesion.datos().nombre;
  $("#rol-usuario").textContent = roles().join(", ").replaceAll("ROLE_", "");
  $("#seccion-usuarios").classList.toggle("oculto", !(esAdmin() || modoPrueba()));
  $("#detalle-incidencia").replaceChildren();
  cargarIncidencias();
  if (esAdmin() || modoPrueba()) cargarUsuarios();
}

// ---------- Incidencias ----------

let soloMias = false;

async function cargarIncidencias() {
  $("#titulo-listado").textContent = soloMias
    ? "Mis incidencias"
    : esStaff() ? "Todas las incidencias" : "Mis incidencias";
  try {
    const lista = soloMias ? await api.incidencias.mias() : await api.incidencias.listar();
    pintarIncidencias(lista);
  } catch (e) {
    mostrarError(e);
  }
}

function pintarIncidencias(lista) {
  const tbody = $("#tabla-incidencias");
  tbody.replaceChildren();
  if (lista.length === 0) {
    const fila = document.createElement("tr");
    const celda = crearElemento("td", "No hay incidencias");
    celda.colSpan = 6;
    fila.appendChild(celda);
    tbody.appendChild(fila);
    return;
  }
  lista.forEach((inc) => tbody.appendChild(filaIncidencia(inc)));
}

function filaIncidencia(inc) {
  const fila = document.createElement("tr");
  const titulo = crearElemento("td");
  const enlace = crearElemento("a", inc.titulo);
  enlace.href = "#";
  enlace.title = inc.descripcion;
  enlace.addEventListener("click", (ev) => { ev.preventDefault(); verDetalle(inc.id); });
  titulo.appendChild(enlace);

  fila.append(
    crearElemento("td", inc.id),
    titulo,
    crearElemento("td", inc.autorNombre),
    crearElemento("td", formatearFecha(inc.fechaCreacion)),
    crearElemento("td", inc.estado.replace("_", " "), `estado ${inc.estado}`),
    celdaAcciones(inc)
  );
  return fila;
}

function celdaAcciones(inc) {
  const celda = crearElemento("td", undefined, "acciones");
  // Cambiar estado: solo TECNICO y ADMIN
  if (esStaff() || modoPrueba()) {
    const select = crearSelect(ESTADOS, inc.estado);
    const boton = crearElemento("button", "Guardar estado", "secundario");
    boton.addEventListener("click", () => cambiarEstado(inc.id, select.value));
    celda.append(select, boton);
  }
  // Eliminar: solo ADMIN
  if (esAdmin() || modoPrueba()) {
    const borrar = crearElemento("button", "Eliminar", "peligro");
    borrar.addEventListener("click", () => eliminarIncidencia(inc.id));
    celda.appendChild(borrar);
  }
  return celda;
}

async function verDetalle(id) {
  const contenedor = $("#detalle-incidencia");
  contenedor.replaceChildren();
  try {
    const inc = await api.incidencias.obtener(id);
    const caja = crearElemento("div", undefined, "detalle");
    caja.append(
      crearElemento("h3", `#${inc.id} · ${inc.titulo}`),
      crearElemento("p", inc.descripcion),
      crearElemento("p", `Autor: ${inc.autorNombre} · ${formatearFecha(inc.fechaCreacion)} · Estado: ${inc.estado}`, "tenue")
    );
    contenedor.appendChild(caja);
  } catch (e) {
    mostrarError(e);
  }
}

async function cambiarEstado(id, estado) {
  try {
    await api.incidencias.cambiarEstado(id, estado);
    mostrarMensaje(`Incidencia ${id} actualizada a ${estado}`);
    cargarIncidencias();
  } catch (e) {
    mostrarError(e);
  }
}

async function eliminarIncidencia(id) {
  if (!confirm(`¿Eliminar la incidencia ${id}?`)) return;
  try {
    await api.incidencias.eliminar(id);
    mostrarMensaje(`Incidencia ${id} eliminada`);
    cargarIncidencias();
  } catch (e) {
    mostrarError(e);
  }
}

// ---------- Usuarios (ADMIN) ----------

async function cargarUsuarios() {
  try {
    const usuarios = await api.usuarios.listar();
    const tbody = $("#tabla-usuarios");
    tbody.replaceChildren();
    usuarios.forEach((u) => {
      const fila = document.createElement("tr");
      const select = crearSelect(ROLES, u.rol);
      const celdaRol = crearElemento("td");
      celdaRol.appendChild(select);
      const boton = crearElemento("button", "Guardar rol", "secundario");
      boton.addEventListener("click", () => cambiarRol(u.id, select.value));
      const celdaBoton = crearElemento("td");
      celdaBoton.appendChild(boton);
      fila.append(crearElemento("td", u.id), crearElemento("td", u.nombre), crearElemento("td", u.email), celdaRol, celdaBoton);
      tbody.appendChild(fila);
    });
  } catch (e) {
    mostrarError(e);
  }
}

async function cambiarRol(id, rol) {
  try {
    const u = await api.usuarios.cambiarRol(id, rol);
    mostrarMensaje(`Rol de ${u.nombre} cambiado a ${u.rol}. Se aplicará cuando vuelva a iniciar sesión.`);
    cargarUsuarios();
  } catch (e) {
    mostrarError(e);
  }
}

// ---------- Eventos ----------

$("#form-login").addEventListener("submit", async (ev) => {
  ev.preventDefault();
  const datos = Object.fromEntries(new FormData(ev.target));
  try {
    const { token } = await api.auth.login(datos);
    sesion.guardar(token);
    ev.target.reset();
    soloMias = false;
    mostrarMensaje(`Bienvenido/a, ${sesion.datos().nombre}`);
    actualizarVista();
  } catch (e) {
    mostrarError(e);
  }
});

$("#form-registro").addEventListener("submit", async (ev) => {
  ev.preventDefault();
  const datos = Object.fromEntries(new FormData(ev.target));
  try {
    await api.auth.registro(datos);
    ev.target.reset();
    mostrarMensaje("Cuenta creada. Ya puedes iniciar sesión");
  } catch (e) {
    mostrarError(e);
  }
});

$("#btn-logout").addEventListener("click", () => {
  sesion.cerrar();
  mostrarMensaje("Sesión cerrada");
  actualizarVista();
});

$("#form-incidencia").addEventListener("submit", async (ev) => {
  ev.preventDefault();
  const datos = Object.fromEntries(new FormData(ev.target));
  try {
    const inc = await api.incidencias.crear(datos);
    ev.target.reset();
    mostrarMensaje(`Incidencia #${inc.id} creada`);
    cargarIncidencias();
  } catch (e) {
    mostrarError(e);
  }
});

$("#form-buscar").addEventListener("submit", (ev) => {
  ev.preventDefault();
  verDetalle(new FormData(ev.target).get("id"));
});

$("#btn-todas").addEventListener("click", () => { soloMias = false; cargarIncidencias(); });
$("#btn-mias").addEventListener("click", () => { soloMias = true; cargarIncidencias(); });
$("#btn-usuarios").addEventListener("click", cargarUsuarios);
$("#chk-prueba").addEventListener("change", actualizarVista);

actualizarVista();
