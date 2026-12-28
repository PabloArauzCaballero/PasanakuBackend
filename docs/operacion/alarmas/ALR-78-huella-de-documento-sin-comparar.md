# ALR-78 · Documentos que no se pueden comparar

Regla: `despliegue/alertas/reglas.yml` (`ALR-78`, severidad CRITICA). Responsable: rol `SYSTEMS_ADMIN`.
Escala a: `RESPONSABLE_SEGURIDAD`.

## Síntomas

- kyc recibió del alta un documento sin huella, o con la huella de otra clave.
- Las comparaciones de documentos de negocios contestan `SIN_COMPARAR` (métrica `aportaya_kyc_comparaciones_total`).

## Diagnóstico

1. En el servidor, comprobá que `identidad` y `kyc` reciben el **mismo** `DOCUMENTO_HUELLA_CLAVE`. Compará sin imprimirlo:
   `docker compose exec identidad sh -c 'printf %s "$DOCUMENTO_HUELLA_CLAVE" | sha256sum'` y lo mismo en `kyc`.
2. El motivo está en la etiqueta `motivo` de `aportaya_kyc_huella_sin_comparar_total`: `otra_clave` o `sin_huella`.
3. ¿Se cambió la clave hace poco? Los documentos anteriores quedan sin comparar hasta recalcularlos.

## Acciones seguras

- Poner la misma clave en los dos servicios y reiniciarlos. No borra ni cambia datos.
- No pegar el valor de la clave en ningún chat ni ticket.

## Recuperación

- Los documentos nuevos vuelven a compararse. Los ya guardados con la otra clave siguen en `SIN_COMPARAR`: hay que
  recalcular sus huellas (propuesta en `docs/trabajo/2026-12-27-avisos-erp-y-huella/REPORTE.md`).

## Validación

- Un alta de prueba no suma en la métrica.

## Escalamiento

- Cumplimiento, si hubo negocios aprobados mientras no se podía comparar.
