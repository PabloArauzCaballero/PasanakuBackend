# ALR-62 · Hay cuotas con pago automático que no se pudieron pedir

Regla: `despliegue/alertas/reglas.yml` (`ALR-62`, severidad ALTA). Responsable: rol `SYSTEMS_ADMIN`.
Escala a: `TESORERIA`. Los dos reciben el aviso en la campana del backoffice. Con el pago automático apagado no suena.

## Síntomas

- La corrida del pago automático no pidió el débito de una o más cuotas, se cortó, o hoy no se hizo. Esas personas creen que su cuota se paga sola.
- La corrida del día es a las 00:30 (La Paz) y se repite cada tres horas para lo que quedó sin pedir.

## Diagnóstico

1. Ver el motivo y las últimas corridas. Cada una deja una fila al empezar y otra al cerrar, aunque `aportes` se reinicie:

   ```sql
   SELECT motivo, cuantas, ultima_corrida FROM aportes.fn_ops_pago_automatico(now());

   SELECT i.dia, i.corrida_en AS empezo, f.corrida_en AS cerro, f.terminada, f.pedidas, f.no_corresponde, f.sin_datos, f.fallidas
     FROM aportes.corrida_pago_automatico i LEFT JOIN aportes.corrida_pago_automatico f ON f.inicio_id = i.id
    WHERE i.inicio_id IS NULL ORDER BY i.corrida_en DESC LIMIT 10;
   ```
2. **`SIN_CORRIDA`:** falta la de hoy. `aportes` estaba caído a las 00:30, o su base no contestaba.
3. **`SIN_TERMINAR`:** se cortó, o empezó hace más de una hora y no cerró (`cerro` vacío: el proceso murió en el medio). En los registros de `aportes`, «la corrida fallo» dice la clase del error. No suena por una que se cortó si otra terminó después de que esa empezó.
4. **`SIN_PEDIR`, con `sin_datos` mayor que cero:** `grupos` no contestó. Mirar si estaba caído, y si la cuenta de servicio de `aportes` puede entrar (`APORTES_SERVICIO_*`).
5. **`SIN_PEDIR`, con `fallidas` mayor que cero:** el pedido falló. La línea «una cuota no se pudo pedir» dice la clase del error.

## Acciones seguras

- Arreglar la causa el mismo día. No hace falta tocar ninguna cuota ni preferencia.
- No registrar pagos a mano.

## Recuperación

- La corrida siguiente, a las tres horas, pide sola las que faltan. No cobra dos veces ni repite un intento del mismo día.
- La última del día es a las 21:30. Si para esa hora no se va a resolver, hay que avisarles que paguen desde la app a las personas cuya gracia termina hoy:

  ```sql
  SELECT o.id AS obligacion_id, p.encendido_por AS usuario_id
    FROM aportes.obligacion_aporte o
    JOIN aportes.preferencia_pago_automatico p ON p.participante_id = o.participante_id AND p.activo
   CROSS JOIN (SELECT (now() AT TIME ZONE 'America/La_Paz')::date AS dia) hoy
   WHERE o.tipo = 'APORTE_PERIODICO' AND o.estado IN ('PENDIENTE', 'PAGADO_PARCIAL')
     AND o.fecha_vencimiento <= hoy.dia AND o.fecha_fin_gracia = hoy.dia
     AND NOT EXISTS (
           SELECT 1 FROM aportes.pago q
             LEFT JOIN LATERAL (SELECT h.estado_nuevo FROM aportes.historial_estado_pago h WHERE h.pago_id = q.id
                                 ORDER BY h.fecha_hora DESC, h.id DESC LIMIT 1) ultimo ON true
            WHERE q.obligacion_id = o.id
              AND (COALESCE(ultimo.estado_nuevo, q.estado) = 'EN_PROCESO' OR q.clave_idempotencia = 'auto:' || hoy.dia));
  ```

  No salen las que ya tienen un pago esperando el débito ni las que ya se intentaron hoy: a esas la app ya les avisó.

## Validación

- `fn_ops_pago_automatico(now())` no devuelve filas, y la última corrida tiene `terminada` verdadero, `sin_datos` 0 y `fallidas` 0.

## Escalamiento

- A Tesorería, el mismo día, si hay cuotas que terminan su gracia hoy.
