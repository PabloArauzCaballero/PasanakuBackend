# Plan — Cuando la plata no llega, la persona sabe qué pasó, dónde está y qué corregir

- Fecha: 2026-12-25 · Repos afectados: pasanakubackend · Rama: `claude/e12-autenticador-20261225-h11`, encima de `-h6` · Predecesor: `-h6`
- Resultado observable: quien esperaba una entrega, un retiro o una recarga que falló recibe un aviso con las tres cosas.
- Kill-test: publicar `entregas.desembolso_rechazado` y que la beneficiaria no tenga ningún aviso.

## Alcance
- IN: campos que faltan en `entregas.desembolso_rechazado` y `nucleo_financiero.recarga_rechazada`; tres avisos en `notificaciones`.
- OUT: el reintento automático del envío; la cuenta de cobro cambiada, que ya se avisa en `-h6` (`CUENTA_DE_RETIRO_REGISTRADA`).
- Ambigüedades registradas: ninguna.

## Hallazgos
- `entregas.desembolso_rechazado` sale solo cuando ya no hay otro intento, con el código del banco, y no dice de quién es.
- `nucleo_financiero.recarga_rechazada` lleva solo la billetera. También sale si la persona cierra su propia recarga: ese caso no se avisa.
- `RETIRO_FALLIDO` ya se avisa, sin decir qué corregir.

## H1 — Avisos
**CA:** Dado un envío, un retiro o una recarga que falló, entonces la persona sabe qué pasó, dónde está la plata y qué hacer. **DoD:** pruebas con base real y regresión. **Estado:** HECHO
### H1.S1 — Eventos y textos
**CA:** cada evento avisa una vez. **DoD:** la tabla. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | `desembolso_rechazado` dice de quién es y en qué moneda | la carga cumple el pacto | `entregas:integrationTest --tests *DesembolsoRechazado*` → verde | HECHO |
| H1.S1.M2 | `recarga_rechazada` dice de quién es, el importe y quién la cerró | la carga cumple el pacto | `nucleo-financiero:integrationTest --tests *LibroTitularEnLosEventos*` → verde | HECHO |
| H1.S1.M3 | Entrega que no se pudo enviar | motivo en palabras, dónde está la plata y qué corregir | `AvisosDePlataQueNoLlegoRepositorioTest` → verde | HECHO |
| H1.S1.M4 | Recarga que el banco no confirmó | no avisa si la cerró la persona | el mismo → verde | HECHO |
| H1.S1.M5 | Retiro fallido, con qué revisar | versión nueva del texto, persona y negocio | el mismo → verde | HECHO |
### H1.S2 — Gates
**CA:** todo en verde. **DoD:** salidas pegadas. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Regresión de `entregas`, `nucleo-financiero` y `notificaciones` | 0 fallos | suites completas | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Un código del banco desconocido | texto equivocado | se dice en general: nunca el código |
