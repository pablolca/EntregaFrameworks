-- Asignar el primer ROLE_ADMIN directamente en la base de datos de desarrollo.
-- 1) Regístrate primero desde el frontend o con POST /auth/register.
-- 2) Ejecuta esta sentencia cambiando el email por el tuyo.
-- 3) Vuelve a iniciar sesión para obtener un token con el nuevo rol.

USE incidencias;

UPDATE usuario SET rol = 'ROLE_ADMIN' WHERE email = 'admin@centro.es';

SELECT id, nombre, email, rol FROM usuario;
