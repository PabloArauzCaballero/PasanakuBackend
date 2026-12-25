# Plan — Tesorería ve los retiros que esperan

- Fecha: 2026-12-25 · Servicio: `nucleo-financiero` · Predecesor: #1113 (b54635335) · Origen: condición 133, parte de TEST
- Resultado observable: un operador ve qué retiros, de personas y de negocios, no salieron todavía y hace cuántas horas.
- Kill-test: pedir un retiro de negocio y que no aparezca en `GET /contabilidad/retiros-pendientes`.

## Hallazgos
- El despacho automático solo toma los retiros de personas; el de un negocio queda AUTORIZADA y nadie lo ve.

## Alcance
- IN: la lectura. OUT: el despacho de los de negocio (#1125, PRODUCCIÓN), la pantalla (E6).
- Ambigüedades: ninguna.

## H1 — Lo que espera, a la vista
**CA:** Dado un retiro sin terminar, cuando un operador con AUDITORIA_LEER abre la lista, entonces lo ve con sus horas de espera. **DoD:** los de abajo. **Estado:** EN CURSO

### H1.S1 — La lectura
**CA:** sin nombres, cuentas ni destino. **DoD:** los de abajo. **Estado:** EN CURSO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | La ruta | Del que más espera al más nuevo, de a páginas; una persona recibe 403 | `*CU11RetirosPendientes*` | TODO |
| H1.S1.M2 | El de un negocio | Aparece al pedirse y deja de verse al pagarse | `*CU149RetiroALaVista*` | TODO |
| H1.S1.M3 | Regresión | 0 fallas | cinco corredores y `testBarrido` | TODO |
