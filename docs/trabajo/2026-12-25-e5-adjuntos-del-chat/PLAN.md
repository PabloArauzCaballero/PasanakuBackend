# Plan — Las fotos y los audios del chat se ven

- Fecha: 2026-12-25 · Repos afectados: pasanakubackend · Rama: `claude/e5-soporte-20261225-h25` · Predecesor: `2026-12-25-e5-soporte`
- Resultado observable: quien participa de una conversación ve la foto y escucha el audio que le mandaron.
- Kill-test: subir una foto, pedir sus bytes como la otra parte y recibir 404.

## Alcance
- IN: `verContenidoDeAdjunto` en `conversaciones` 0.4.0, que la app ya pedía, y sus pruebas.
- OUT: retirar `verAdjunto`; el resto de `-h2`.
- Ambigüedades registradas: ninguna.

## H1 — Los adjuntos llegan
**CA:** Dada una foto o un audio enviados, cuando los abre quien participa, entonces llegan enteros; a cualquier otra persona, 404. **DoD:** `check` e `integrationTest` de `conversaciones`. **Estado:** HECHO
### H1.S1 — Servidor
**CA:** ídem. **DoD:** ídem. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Traer la operación (`c481a129b`) y subir el contrato | la ruta existe y los generados están al día | `scripts/regenerar.sh` dos veces, sin cambios | HECHO |
| H1.S1.M2 | Foto y audio enteros contra MinIO, para las dos partes | los mismos bytes y el tipo detectado al subir | `CU152AdjuntosMinioRealTest` | HECHO |
| H1.S1.M3 | Una persona ajena y quien ya no trabaja en el negocio no los ven | 404 | ídem | HECHO |
| H1.S1.M4 | El navegador no ejecuta nada | tipo fijo, `nosniff`, `sandbox`, sin caché | `MensajesWebTest` | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Queda otra ruta que la app pide y el servidor no tiene | otra pantalla en 404 | se compararon todas; no hay otra |
