# Pago automático de la cuota: a quién se le apagó

El pago automático todavía no cobra ninguna cuota. Encenderlo se rechaza con `AP-CU21-16`. A quien ya lo tenía encendido, el trabajo de las 00:30 (La Paz) se lo apaga y le avisa una sola vez.

## Antes de la primera corrida: quién lo tiene encendido

```sql
SELECT p.participante_id, p.actualizado_en AS encendido_el
  FROM aportes.preferencia_pago_automatico p
 WHERE p.activo
 ORDER BY p.actualizado_en, p.participante_id;
```

## Después: a quién se le apagó, y qué cuotas le quedan impagas

```sql
SELECT b.entidad_id AS participante_id, b.fecha_hora AS apagado_el, o.id AS obligacion_id, o.estado, o.fecha_vencimiento
  FROM comun.bitacora_evento b
  LEFT JOIN aportes.obligacion_aporte o
    ON o.participante_id = b.entidad_id AND o.tipo = 'APORTE_PERIODICO' AND o.saldo_pendiente > 0
 WHERE b.entidad = 'preferencia_pago_automatico' AND b.actor_rol = 'SISTEMA'
 ORDER BY b.fecha_hora, b.entidad_id, o.fecha_vencimiento;
```

Las dos consultas devuelven identificadores, sin nombres ni importes. Si una cuota de la segunda lista figura `EN_MORA`, la persona pudo haber creído que se pagaba sola: tenelo en cuenta en su descargo.
