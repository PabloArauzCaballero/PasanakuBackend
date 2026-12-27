# ALR-62 · Hay cuotas con pago automático que no se pudieron pedir

Regla: `despliegue/alertas/reglas.yml` (`ALR-62`, severidad ALTA). Responsable: rol `SYSTEMS_ADMIN`.
Escala a: `TESORERIA`. Los dos reciben el aviso en la campana del backoffice. Con el pago automático apagado no suena.

## Síntomas

- La corrida de las 00:30 (La Paz) no pidió el débito de una o más cuotas. Esas personas creen que su cuota se paga sola.

## Diagnóstico

En los registros de `aportes`, buscar «pago automatico ·»:

1. **`sinDatos` mayor que cero:** `grupos` no contestó. Mirar si estaba caído, y si la cuenta de servicio de `aportes` puede entrar (`APORTES_SERVICIO_*`).
2. **`fallidas` mayor que cero:** el pedido falló. La línea «una cuota no se pudo pedir» dice la clase del error.
3. **«la corrida fallo»:** no terminó; casi siempre es la base de `aportes`.

## Acciones seguras

- Arreglar la causa el mismo día. No hace falta tocar ninguna cuota ni preferencia.
- No registrar pagos a mano.

## Recuperación

- La corrida siguiente vuelve a intentarlo sola con las cuotas que siguen en gracia, y no cobra dos veces.
- Las que terminan su gracia hoy no llegan a otra corrida. Hay que avisarles a esas personas que paguen desde la app:

  ```sql
  SELECT o.id AS obligacion_id, p.encendido_por AS usuario_id
    FROM aportes.obligacion_aporte o
    JOIN aportes.preferencia_pago_automatico p ON p.participante_id = o.participante_id AND p.activo
   WHERE o.tipo = 'APORTE_PERIODICO' AND o.estado IN ('PENDIENTE', 'PAGADO_PARCIAL')
     AND o.fecha_vencimiento <= current_date AND o.fecha_fin_gracia = current_date
     AND NOT EXISTS (SELECT 1 FROM aportes.pago q WHERE q.obligacion_id = o.id AND q.estado = 'EN_PROCESO');
  ```

## Validación

- La línea de la corrida siguiente dice `sinDatos=0 fallidas=0`. Reiniciar `aportes` también apaga la alarma, sin haber resuelto nada: hay que mirar esa línea.

## Escalamiento

- A Tesorería, el mismo día, si hay cuotas que terminan su gracia hoy.
