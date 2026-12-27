# ALR-70 · Hay avisos de mora que no se pueden confirmar

Regla: `despliegue/alertas/reglas.yml` (`ALR-70`, severidad ALTA). Responsable: rol `SYSTEMS_ADMIN`.
Escala a: `ADMIN_PLATAFORMA`. Umbral **provisorio**: un día.

Antes de avisarle a una persona que su cuota está en mora, `garantia` le pregunta a `aportes` si todavía se debe (R-GAR-31). Si no lo
puede confirmar, espera y vuelve a intentar solo.

## Síntomas

- Cuotas atrasadas cuya persona no recibió el aviso ni ve un expediente. Su plazo para responder todavía no corre: no pierde días.

## Diagnóstico

Cuántos son, y por qué esperan (desde la conexión de administración, sólo conteos):

```sql
SELECT aportes.fn_ops_avisos_de_mora_demorados();

SELECT estado, coalesce(espera, 'NADIE_LO_RETOMA') AS espera, count(*), min(coalesce(esperando_desde, proximo_intento_en)) AS desde
  FROM garantia.aviso_de_mora
 WHERE estado IN ('PENDIENTE', 'POR_CONFIRMAR')
   AND (esperando_desde < now() - interval '1 day' OR proximo_intento_en < now() - interval '1 day')
 GROUP BY 1, 2;
```

- **`SIN_RESPUESTA`**: `aportes` no contesta. Mirar si está sano y si `garantia` llega a él.
- **`PAGO_EN_CURSO`**: hay un pago de esa cuota que no termina. Seguir
  [pago-en-proceso-trabado](../pago-en-proceso-trabado.md).
- **`SIN_TITULAR`**: `grupos` no dice de quién es el lugar. Mirar si está sano.
- **`FALLO`**: buscar «aviso de mora» y «no se pudo resolver» en la bitácora de `garantia`: dice la causa.
- **`NADIE_LO_RETOMA`, o todos con `proximo_intento_en` viejo**: el trabajo que los retoma no corre. Mirar si `garantia` está arriba, si
  `aportaya.garantia.expediente-automatico.habilitado` está en `true` y si el turno `garantia-avisos-de-mora` quedó tomado (se libera a
  los diez minutos).

## Acciones seguras

- Levantar el servicio que falta. Los avisos se retoman solos, sin repetir expedientes ni avisos.
- **No** cambiar el estado de un aviso a mano: se le avisaría a alguien sin saber si debe, o no se le avisaría nunca.
- **No** abrir el expediente a mano para adelantar: cuando se confirme, el aviso sale solo.

## Recuperación

- Sola, en la vuelta siguiente a que se pueda confirmar. A quien ya pagó, el expediente se le anula sin avisarle.

## Validación

- La función da cero.

## Escalamiento

- Si pasan dos días, o si el motivo es `FALLO` y se repite: `ADMIN_PLATAFORMA`.
