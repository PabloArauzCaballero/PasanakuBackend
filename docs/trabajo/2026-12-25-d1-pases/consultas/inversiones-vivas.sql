-- Condicion 270 · inversiones, ordenes y rescates sin terminar. SOLO LECTURA. Cantidades, sin personas ni importes.
-- Uso: la funcion `sql` de la guia del pase, con -X. Si da mas de 0 se avisa antes del pase, y no se toca ninguna.
-- Si el rol no ve todas las filas, da error de division por cero, no 0.
SELECT 1 / (CASE WHEN row_security_active('inversiones.posicion_inversion') OR row_security_active('inversiones.orden_inversion')
                   OR row_security_active('inversiones.rescate_inversion') THEN 0 ELSE 1 END) AS ve_todo,
       (SELECT count(*) FROM inversiones.posicion_inversion WHERE estado = 'ABIERTA') AS posiciones,
       (SELECT count(*) FROM inversiones.orden_inversion WHERE estado NOT IN ('CONFIRMADA', 'RECHAZADA', 'CANCELADA')) AS ordenes,
       (SELECT count(*) FROM inversiones.rescate_inversion WHERE estado NOT IN ('LIQUIDADO', 'RECHAZADO')) AS rescates;
