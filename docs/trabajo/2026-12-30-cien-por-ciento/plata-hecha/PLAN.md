# Plan — lote plata-hecha (cierre de filas pendientes)

- Fecha: 2026-12-30 · Rama: `claude/cien-plata-hecha-20261230`, desde `origin/dev` `737e740c3f` · Guía: `GUIA.md` (rama `claude/cien-guia-20261230`)
- Resultado observable: cada fila pendiente de los 26 planes del lote queda cerrada con una prueba corrida, o con lo que falta y quién.
- Kill-test: una fila marcada HECHO cuyo comando no se corrió sobre este código.

## Alcance
- IN: las filas pendientes de los planes del lote; pruebas que faltaban para cerrarlas.
- OUT: `garantia`, `aportes`, `tarifas` (sin ediciones), ERP, interruptores, despliegue, servidor de TEST.
- Ambigüedades registradas: ver el REPORTE.

## H1 — Filas del lote
**CA:** ninguna fila queda sin estado verificable.
**DoD:** las salidas en `evidencia/` de cada plan y de esta carpeta; `plan_status.py`.
**Estado:** A MEDIAS

### H1.S1 — Una fila por microtarea
**CA:** ídem.
**DoD:** ídem.
**Estado:** A MEDIAS

| ID | Plan · fila de origen | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | `2026-12-25-e11-cerrar-una-restitucion` · H1.S1.M1 | El de la fila de origen | El de la fila de origen, en `docs/trabajo/2026-12-25-e11-cerrar-una-restitucion/PLAN.md` | HECHO |
| H1.S1.M2 | `2026-12-25-e11-cerrar-una-restitucion` · H1.S1.M2 | El de la fila de origen | El de la fila de origen, en `docs/trabajo/2026-12-25-e11-cerrar-una-restitucion/PLAN.md` | HECHO |
| H1.S1.M3 | `2026-12-25-e11-cerrar-una-restitucion` · H1.S1.M3 | El de la fila de origen | El de la fila de origen, en `docs/trabajo/2026-12-25-e11-cerrar-una-restitucion/PLAN.md` | HECHO |
| H1.S1.M4 | `2026-12-25-e11-cerrar-una-restitucion` · H1.S1.M4 | El de la fila de origen | El de la fila de origen, en `docs/trabajo/2026-12-25-e11-cerrar-una-restitucion/PLAN.md` | HECHO |
| H1.S1.M5 | `2026-12-25-e11-cerrar-una-restitucion` · H1.S2.M1 | El de la fila de origen | El de la fila de origen, en `docs/trabajo/2026-12-25-e11-cerrar-una-restitucion/PLAN.md` | HECHO |
| H1.S1.M6 | `2026-12-25-e11-cerrar-una-restitucion` · H1.S2.M2 | El de la fila de origen | El de la fila de origen, en `docs/trabajo/2026-12-25-e11-cerrar-una-restitucion/PLAN.md` | HECHO |
| H1.S1.M7 | `2026-12-25-e11-cerrar-una-restitucion` · H1.S2.M3 | El de la fila de origen | El de la fila de origen, en `docs/trabajo/2026-12-25-e11-cerrar-una-restitucion/PLAN.md` | HECHO |
| H1.S1.M8 | `2026-12-25-e11-cerrar-una-restitucion` · H1.S2.M4 | El de la fila de origen | El de la fila de origen, en `docs/trabajo/2026-12-25-e11-cerrar-una-restitucion/PLAN.md` | HECHO |
| H1.S1.M9 | `2026-12-25-e11-cerrar-una-restitucion` · H1.S2.M5 | El de la fila de origen | El de la fila de origen, en `docs/trabajo/2026-12-25-e11-cerrar-una-restitucion/PLAN.md` | HECHO |
| H1.S1.M10 | `2026-12-25-e11-cerrar-una-restitucion` · H1.S3.M1 | El de la fila de origen | El de la fila de origen, en `docs/trabajo/2026-12-25-e11-cerrar-una-restitucion/PLAN.md` | HECHO |
| H1.S1.M11 | `2026-12-25-e11-cerrar-una-restitucion` · H1.S3.M2 | El de la fila de origen | El de la fila de origen, en `docs/trabajo/2026-12-25-e11-cerrar-una-restitucion/PLAN.md` | HECHO |
| H1.S1.M12 | `2026-12-25-e11-cerrar-una-restitucion` · H2.S1.M1 | El de la fila de origen | El de la fila de origen, en `docs/trabajo/2026-12-25-e11-cerrar-una-restitucion/PLAN.md` | HECHO |
| H1.S1.M13 | `2026-12-25-e11-cerrar-una-restitucion` · H2.S1.M2 | El de la fila de origen | El de la fila de origen, en `docs/trabajo/2026-12-25-e11-cerrar-una-restitucion/PLAN.md` | HECHO |
| H1.S1.M14 | `2026-12-25-e11-cerrar-una-restitucion` · H2.S1.M3 | El de la fila de origen | El de la fila de origen, en `docs/trabajo/2026-12-25-e11-cerrar-una-restitucion/PLAN.md` | HECHO |
| H1.S1.M15 | `2026-12-25-e11-cerrar-una-restitucion` · H3.S1.M1 | El de la fila de origen | El de la fila de origen, en `docs/trabajo/2026-12-25-e11-cerrar-una-restitucion/PLAN.md` | HECHO |
| H1.S1.M16 | `2026-12-25-e11-libro-asientos` · H3.S1.M3 | El de la fila de origen | El de la fila de origen, en `docs/trabajo/2026-12-25-e11-libro-asientos/PLAN.md` | HECHO |
| H1.S1.M17 | `2026-12-25-e11-reparto-del-cierre` · H1.S4.M4 | El de la fila de origen | El de la fila de origen, en `docs/trabajo/2026-12-25-e11-reparto-del-cierre/PLAN.md` | HECHO |
| H1.S1.M18 | `2026-12-25-e11-retencion-en-reclamo` · H1.S2.M2 | El de la fila de origen | El de la fila de origen, en `docs/trabajo/2026-12-25-e11-retencion-en-reclamo/PLAN.md` | HECHO |
| H1.S1.M19 | `2026-12-25-e11-retiro-con-cuota-vencida` · H1.S1.M6 | El de la fila de origen | El de la fila de origen, en `docs/trabajo/2026-12-25-e11-retiro-con-cuota-vencida/PLAN.md` | HECHO |
| H1.S1.M20 | `2026-12-25-e11-turno-devuelto` · H1.S2.M2 | El de la fila de origen | El de la fila de origen, en `docs/trabajo/2026-12-25-e11-turno-devuelto/PLAN.md` | HECHO |
| H1.S1.M21 | `2026-12-25-e15-contabilidad-extracto` · H2.S1.M7 | El de la fila de origen | El de la fila de origen, en `docs/trabajo/2026-12-25-e15-contabilidad-extracto/PLAN.md` | HECHO |
| H1.S1.M22 | `2026-12-25-e15-contabilidad-extracto` · H2b.S1.M1 | El de la fila de origen | El de la fila de origen, en `docs/trabajo/2026-12-25-e15-contabilidad-extracto/PLAN.md` | TODO |
| H1.S1.M23 | `2026-12-25-e15-contabilidad-extracto` · H2b.S1.M2 | El de la fila de origen | El de la fila de origen, en `docs/trabajo/2026-12-25-e15-contabilidad-extracto/PLAN.md` | TODO |
| H1.S1.M24 | `2026-12-25-e15-contabilidad-extracto` · H2b.S1.M3 | El de la fila de origen | El de la fila de origen, en `docs/trabajo/2026-12-25-e15-contabilidad-extracto/PLAN.md` | TODO |
| H1.S1.M25 | `2026-12-25-e15-contabilidad-extracto` · H2b.S1.M5 | El de la fila de origen | El de la fila de origen, en `docs/trabajo/2026-12-25-e15-contabilidad-extracto/PLAN.md` | TODO |
| H1.S1.M26 | `2026-12-25-e15-contabilidad-extracto` · H3.S1.M6 | El de la fila de origen | El de la fila de origen, en `docs/trabajo/2026-12-25-e15-contabilidad-extracto/PLAN.md` | HECHO |
| H1.S1.M27 | `2026-12-25-e1-dinero-servidor` · H4.S2.M9 | El de la fila de origen | El de la fila de origen, en `docs/trabajo/2026-12-25-e1-dinero-servidor/PLAN.md` | HECHO |
| H1.S1.M28 | `2026-12-25-e1-dinero-servidor` · H4.S2.M10 | El de la fila de origen | El de la fila de origen, en `docs/trabajo/2026-12-25-e1-dinero-servidor/PLAN.md` | HECHO |
| H1.S1.M29 | `2026-12-25-e1-dinero-servidor` · H4.S2.M11 | El de la fila de origen | El de la fila de origen, en `docs/trabajo/2026-12-25-e1-dinero-servidor/PLAN.md` | HECHO |
| H1.S1.M30 | `2026-12-25-e1-dinero-servidor` · H4.S2.M12 | El de la fila de origen | El de la fila de origen, en `docs/trabajo/2026-12-25-e1-dinero-servidor/PLAN.md` | DESCARTADO |
| H1.S1.M31 | `2026-12-25-e1-dinero-servidor` · H4.S2.M6 | El de la fila de origen | El de la fila de origen, en `docs/trabajo/2026-12-25-e1-dinero-servidor/PLAN.md` | A MEDIAS |
| H1.S1.M32 | `2026-12-25-e1-dinero-servidor` · H6.S1.M2 | El de la fila de origen | El de la fila de origen, en `docs/trabajo/2026-12-25-e1-dinero-servidor/PLAN.md` | HECHO |
| H1.S1.M33 | `2026-12-25-e1-dinero-servidor` · H6.S1.M3 | El de la fila de origen | El de la fila de origen, en `docs/trabajo/2026-12-25-e1-dinero-servidor/PLAN.md` | HECHO |
| H1.S1.M34 | `2026-12-25-e1-corrida-4-dinero` · H1.S1.M4 | El de la fila de origen | El de la fila de origen, en `docs/trabajo/2026-12-25-e1-corrida-4-dinero/PLAN.md` | HECHO |
| H1.S1.M35 | `2026-12-25-e1-corrida-4-dinero` · H1.S1.M5 | El de la fila de origen | El de la fila de origen, en `docs/trabajo/2026-12-25-e1-corrida-4-dinero/PLAN.md` | HECHO |
| H1.S1.M36 | `2026-12-25-e1-corrida-4-dinero` · H1.S1.M6 | El de la fila de origen | El de la fila de origen, en `docs/trabajo/2026-12-25-e1-corrida-4-dinero/PLAN.md` | HECHO |
| H1.S1.M37 | `2026-12-25-e4-corrida-5` · H1.S1.M3 | El de la fila de origen | El de la fila de origen, en `docs/trabajo/2026-12-25-e4-corrida-5/PLAN.md` | HECHO |
| H1.S1.M38 | `2026-12-25-e4-corrida-5` · H1.S1.M6 | El de la fila de origen | El de la fila de origen, en `docs/trabajo/2026-12-25-e4-corrida-5/PLAN.md` | HECHO |
| H1.S1.M39 | `2026-12-25-e12x-corrida-6` · H1.S2.M4 | El de la fila de origen | El de la fila de origen, en `docs/trabajo/2026-12-25-e12x-corrida-6/PLAN.md` | HECHO |
| H1.S1.M40 | `2026-12-25-e12x-corrida-6` · H1.S2.M6 | El de la fila de origen | El de la fila de origen, en `docs/trabajo/2026-12-25-e12x-corrida-6/PLAN.md` | HECHO |
| H1.S1.M41 | `2026-12-25-a1-auditoria` · H4.S4.M8c | El de la fila de origen | El de la fila de origen, en `docs/trabajo/2026-12-25-a1-auditoria/PLAN.md` | A MEDIAS |
| H1.S1.M42 | `2026-12-26-e1-saldo-convive-con-1191` · H1.S1.M4 | El de la fila de origen | El de la fila de origen, en `docs/trabajo/2026-12-26-e1-saldo-convive-con-1191/PLAN.md` | HECHO |
| H1.S1.M43 | `2026-12-26-e1-transferencia-igual-avisa` · H1.S1.M5 | El de la fila de origen | El de la fila de origen, en `docs/trabajo/2026-12-26-e1-transferencia-igual-avisa/PLAN.md` | HECHO |
| H1.S1.M44 | `2026-12-26-e13-ultima-union-para-test` · H1.S1.M6 | El de la fila de origen | El de la fila de origen, en `docs/trabajo/2026-12-26-e13-ultima-union-para-test/PLAN.md` | HECHO |
| H1.S1.M45 | `2026-12-27-cierre-dinero` · H1.S1.M13 | El de la fila de origen | El de la fila de origen, en `docs/trabajo/2026-12-27-cierre-dinero/PLAN.md` | HECHO |
| H1.S1.M46 | `2026-12-27-arreglos-dinero-2` · H1.S1.M6 | El de la fila de origen | El de la fila de origen, en `docs/trabajo/2026-12-27-arreglos-dinero-2/PLAN.md` | HECHO |
| H1.S1.M47 | `2026-12-27-arreglos-dinero-2` · H1.S1.M7 | El de la fila de origen | El de la fila de origen, en `docs/trabajo/2026-12-27-arreglos-dinero-2/PLAN.md` | HECHO |
| H1.S1.M48 | `2026-12-27-arreglos-dinero-2` · H1.S1.M8 | El de la fila de origen | El de la fila de origen, en `docs/trabajo/2026-12-27-arreglos-dinero-2/PLAN.md` | HECHO |
| H1.S1.M49 | `2026-12-27-tanda-seis` · H1.S2.M2 | El de la fila de origen | El de la fila de origen, en `docs/trabajo/2026-12-27-tanda-seis/PLAN.md` | HECHO |
| H1.S1.M50 | `2026-12-27-tanda-seis` · H1.S2.M3 | El de la fila de origen | El de la fila de origen, en `docs/trabajo/2026-12-27-tanda-seis/PLAN.md` | HECHO |
| H1.S1.M51 | `2026-12-27-tanda-seis` · H1.S2.M4 | El de la fila de origen | El de la fila de origen, en `docs/trabajo/2026-12-27-tanda-seis/PLAN.md` | HECHO |
| H1.S1.M52 | `2026-12-28-reversos-octava` · H2.S1.M4 | El de la fila de origen | El de la fila de origen, en `docs/trabajo/2026-12-28-reversos-octava/PLAN.md` | HECHO |
| H1.S1.M53 | `2026-12-28-reversos-octava` · H3.S1.M3 | El de la fila de origen | El de la fila de origen, en `docs/trabajo/2026-12-28-reversos-octava/PLAN.md` | HECHO |
| H1.S1.M54 | `2026-12-28-reversos-octava` · H4.S1.M1 | El de la fila de origen | El de la fila de origen, en `docs/trabajo/2026-12-28-reversos-octava/PLAN.md` | HECHO |
| H1.S1.M55 | `2026-12-28-reversos-octava` · H4.S1.M2 | El de la fila de origen | El de la fila de origen, en `docs/trabajo/2026-12-28-reversos-octava/PLAN.md` | HECHO |
| H1.S1.M56 | `2026-12-28-reversos-octava` · H4.S1.M4 | El de la fila de origen | El de la fila de origen, en `docs/trabajo/2026-12-28-reversos-octava/PLAN.md` | HECHO |
| H1.S1.M57 | `2026-12-28-cribado-apagado` · H1.S2.M2 | El de la fila de origen | El de la fila de origen, en `docs/trabajo/2026-12-28-cribado-apagado/PLAN.md` | HECHO |
| H1.S1.M58 | `2026-12-28-s1-octava-derechos` · H1.S1.M15 | El de la fila de origen | El de la fila de origen, en `docs/trabajo/2026-12-28-s1-octava-derechos/PLAN.md` | HECHO |
| H1.S1.M59 | `2026-12-10-dec7-corr-h3` · H1.S1.M1 | El de la fila de origen | El de la fila de origen, en `docs/trabajo/2026-12-10-dec7-corr-h3/PLAN.md` | HECHO |
| H1.S1.M60 | `2026-12-10-dec7-corr-h3` · H1.S1.M3 | El de la fila de origen | El de la fila de origen, en `docs/trabajo/2026-12-10-dec7-corr-h3/PLAN.md` | HECHO |
| H1.S1.M61 | `2026-12-10-dec7-corr-h3` · H1.S1.M5 | El de la fila de origen | El de la fila de origen, en `docs/trabajo/2026-12-10-dec7-corr-h3/PLAN.md` | HECHO |
| H1.S1.M62 | `2026-12-10-dec6-corr-h3b` · H3.S3.M8 | El de la fila de origen | El de la fila de origen, en `docs/trabajo/2026-12-10-dec6-corr-h3b/PLAN.md` | BLOQUEADO |
