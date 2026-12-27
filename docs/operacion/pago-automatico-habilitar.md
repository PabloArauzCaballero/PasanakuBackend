# Habilitar el pago automático de la cuota

Está apagado por omisión (`PAGO_AUTOMATICO_HABILITADO=false`). Apagado, encenderlo desde la app responde `AP-CU21-16`, y a quien lo tenía encendido se le apaga con un aviso.

## Orden

Antes de empezar, el dueño decide si encenderlo pide un código. Hoy no lo pide.

1. La base, con la columna `aportes.preferencia_pago_automatico.encendido_por`, la tabla `aportes.corrida_pago_automatico` y las funciones `fn_ops_pago_automatico` y `fn_ops_debitos_sin_cuota`.
2. `grupos` con la ruta `consultarTitularParaCobro` (pacto `aportes-grupos-titular-para-cobro.json`).
3. La cuenta de servicio de `aportes` en `identidad` (`APORTES_SERVICIO_TELEFONO`, `_CLAVE` y `_TOTP_SEMILLA`). Sin ella, `aportes` no arranca con el interruptor encendido.
4. `notificaciones` con los avisos de encendido y apagado, y las alarmas ALR-61 y ALR-62.
5. `aportes` con `PAGO_AUTOMATICO_HABILITADO=true`.
6. La app que lo ofrece.

## Cómo comprobar que cobra

La corrida del día es a las 00:30 (La Paz) y se repite cada tres horas, para pedir lo que ese día no se pudo. Cada una deja una fila:

```sql
SELECT dia, corrida_en, terminada, pedidas, no_corresponde, sin_datos, fallidas
  FROM aportes.corrida_pago_automatico ORDER BY corrida_en DESC LIMIT 10;
```

- **`terminada` tiene que ser verdadero, y `sin_datos` y `fallidas`, 0.** Si no, o si falta la de hoy, suena la alarma ALR-62 y hay que mirarla el mismo día: esas personas creen que su cuota se paga sola.
- `pedidas` no es «cobradas»: falta que `nucleo-financiero` debite.
- `no_corresponde`: el período o el grupo se canceló, la persona ya no participa, o la participación cambió de manos y la persona nueva no lo encendió; o en el medio la persona lo apagó o pagó a mano.

## Apagarlo

Con el interruptor en `false`, la corrida siguiente apaga todas las preferencias y avisa. Volver a habilitarlo **no** las enciende: cada persona lo enciende otra vez.

Una persona puede apagar el suyo cuando quiera, también con la cuenta suspendida. Con la cuenta suspendida no lo puede encender. Cada cambio queda en `comun.bitacora_evento`, con la entidad `preferencia_pago_automatico`: quién, cuándo y qué.
