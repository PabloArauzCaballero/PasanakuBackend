# Emergencia de accesos

Para cuando ninguna persona puede recuperar un cargo necesario desde el backoffice. No es un atajo: si alguien puede hacerlo
desde la pantalla, se hace desde la pantalla.

## Quiénes

Dos personas distintas, las dos presentes durante todo el procedimiento:

- **Quien ejecuta**: tiene la credencial de dueño de la base.
- **Quien atestigua**: la dirección o el Oficial de cumplimiento. Aprueba antes y revisa después.

Ninguna de las dos es la persona que recibe el cargo.

## Antes

1. Registrar el pedido por escrito: qué cargo, para quién, por qué no hay otra vía, fecha y las dos personas.
2. Confirmar la identidad de quien recibe por un medio ya conocido.
3. Respaldo de la base verificado.

## Procedimiento

En una sola transacción, con la persona que recibe ya dada de alta como usuario interno activo:

```sql
BEGIN;
INSERT INTO identidad.asignacion_rol (usuario_id, rol_id, ambito, otorgada_por, otorgada_en)
SELECT :'recibe', id, 'GLOBAL', :'atestigua', now() FROM identidad.rol WHERE codigo = :'cargo';
-- Revisar que la fila es la esperada antes de confirmar.
COMMIT;
```

No se borra `identidad.decision_de_acceso` ni se devuelven tareas a los administradores.

## Después

1. Anexar al registro la salida de la sentencia y la hora.
2. La persona entra, confirma su segundo factor y cambia su clave.
3. Quien atestigua revisa la bitácora y da aviso a Seguridad.
4. `SELECT cuantos FROM identidad.fn_ops_cargos_bajo_minimo();` tiene que devolver cero.
