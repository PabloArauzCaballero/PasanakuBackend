# Plan — El ticket vencido que nadie tomó avisa a quien puede atenderlo (condición 306)

- Fecha: 2026-12-26 · Repos afectados: PasanakuBackend · Predecesor: `docs/trabajo/2026-12-25-e5-soporte/`
- Resultado observable: quien entra al backoffice con `TICKET_ATENDER` ve en la campana el ticket que venció sin que nadie lo tomara.
- Kill-test: vencer un ticket sin operador y pedir `GET /notificaciones/avisos-internos` con una sesión que solo trae `TICKET_ATENDER`. Hoy responde 403, y el aviso ni se crea.

## Hallazgos
- `AvisosInternosController.roles()` compara `rol_destinatario` con el rol **y con todos los permisos** del token. Un aviso con `rol_destinatario = 'TICKET_ATENDER'` ya llega a quien trae ese permiso: no hace falta columna nueva.
- Ningún código del catálogo es a la vez rol y permiso (53 roles, 131 permisos, 0 repetidos).
- Los dos roles con `TICKET_ATENDER` no tienen `AUDITORIA_LEER`: la campana les responde 403. Tampoco ven hoy el aviso del ticket que tienen a su nombre.
- El backoffice esconde la campana con la misma condición (`shell-financiero.ts`, `veAvisos`).
- `b327a4b0f` avisaba con una lista de roles escrita en el código; `6d8dae675` la sacó para no agrandar `rutas-por-rol.txt` (ADR-095).

## Alcance
- IN: el consumidor del ticket vencido, el permiso de las tres rutas de la campana, la condición de la campana en el backoffice, el contrato (1.7.0), pruebas y documentos.
- OUT: el esquema de la base, la semilla de roles, `rutas-por-rol.txt`, los demás avisos por rol, avisar por correo o push.
- Ambigüedades registradas: ninguna.

## H1 — El vencido sin tomar llega al equipo por permiso
**CA:** Dado un ticket vencido que nadie tomó, cuando alguien con `TICKET_ATENDER` mira la campana, entonces lo ve una vez; quien no tiene el permiso no lo ve, no lo cuenta ni lo marca.
**DoD:** pruebas unitarias, web e integración con `svc_notificaciones`, `RutasPorRolContratoTest`, contrato y generados al día.
**Estado:** HECHO

### H1.S1 — Servidor
**CA:** la autorización sale del token; el evento repetido no duplica.
**DoD:** las corridas de la tabla.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | El vencido sin operador crea un aviso para `TICKET_ATENDER` | uno por vencimiento, con el evento repetido y con otro `event_id` | `:servicios:notificaciones:integrationTest --tests '*AvisosDeSoporte*'` → verde | HECHO |
| H1.S1.M2 | Lo ve, cuenta y marca solo quien trae el permiso | sin el permiso: lista vacía, cuenta 0, marcar vacío | mismo comando → verde | HECHO |
| H1.S1.M3 | Las tres rutas de la campana aceptan `TICKET_ATENDER` | con permiso 200, sin permiso 403, sin sesión 401 | `:servicios:notificaciones:webTest` → verde | HECHO |
| H1.S1.M4 | Contrato 1.7.1 (une la primera tanda) y generados al día | los generadores no cambian nada al repetirlos | `bash scripts/regenerar.sh` → «Todo al dia» | HECHO |
| H1.S1.M5 | `rutas-por-rol.txt` no cambia | la prueba del contrato en verde con el archivo intacto | `:plataforma:comun-pruebas:contractTest --tests '*RutasPorRol*'` → verde | HECHO |

### H1.S2 — Backoffice
**CA:** la campana aparece con `TICKET_ATENDER`.
**DoD:** la prueba del shell.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S2.M1 | La campana se muestra con ese permiso | sin ninguno de los tres no aparece | `vitest run shell-financiero.spec.ts` → verde | HECHO |
| H1.S2.M2 | En el navegador, el aviso se ve y abre el ticket (agregada en el camino) | sin el permiso no se pide | `playwright test e2e/soporte` → verde | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Abrir la campana a otra población | ver avisos ajenos | el filtro por destinatario va en cada consulta; prueba negativa con un aviso de otro rol |
| El aviso es uno para todos | quien lo lee primero lo da por leído para el equipo | es lo que ya hacen los avisos por rol; el ticket sigue vencido en la bandeja |
