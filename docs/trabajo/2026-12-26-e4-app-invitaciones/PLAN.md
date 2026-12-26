# Plan — Invitaciones en la app: la que no corresponde, el pedido repetido y anular (309, 311, 312)

- Fecha: 2026-12-26 · Repos afectados: este (`apps/movil`) · Predecesor: `2026-12-26-e12ze-invitar-por-numero` (condición 302) y `2026-12-26-e4-invitacion-que-no-se-creo`
- Resultado observable: quien abre una invitación que no puede usar lee qué pasó y sale a sus grupos o a otro QR; quien invita y cambia el número manda un pedido nuevo; quien invitó a un número puede anular esa invitación.
- Kill-test: contestar 422 `AP-CU69-05` y buscar «Reintentar»; invitar a dos números y comparar las claves; buscar «Anular la invitación» después de crearla.
- Skills leídas: `movil-flutter`, `pasanaku-app-movil-ux`, `flutter-testing`.

## Hechos
- `POST /grupos/invitaciones/enlace/consultar` contesta 422 `AP-CU69-05` y nada más, sea vencida, usada, anulada o de otro número (`CU69Enlace`, `InvitacionesWeb.exigirEnlaceValido`).
- La app usaba una sola clave por grupo (`cu69-invitar-<grupo>`), sin mirar el contenido.
- `POST /grupos/{grupoId}/invitaciones/{invitacionId}/revocacion`: 204, idempotente; 422 si no se puede. El `invitacionId` solo llega en la respuesta de crear: no hay ruta que liste las invitaciones.

## Alcance
- IN: `pantalla_unirse`, `pantalla_invitar`, `invitacion_creada`, sus casos de uso, textos y pruebas.
- OUT: servidor y contratos; sumar una entrada nueva a «Invitar a un número» (la pantalla «Invitar» quedó solo con QR y enlace por decisión del 2026-10-28).
- Ambigüedades registradas: ver REPORTE.

## H1 — Las tres condiciones en la app
**CA:** Dado cada caso de arriba, cuando la persona usa la app, entonces ve el resultado observable descrito.
**DoD:** pruebas nuevas en verde y en rojo sin el arreglo; `flutter analyze` limpio; `test:front`, `test:a11y` y `test:goldens` en verde.
**Estado:** EN CURSO

### H1.S1 — Arreglos
**CA:** el de H1. **DoD:** las cuatro filas. **Estado:** EN CURSO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | 309 · la invitación que no corresponde | Dado un 422 `AP-CU69-05` al abrir, entonces explica, ofrece salida y no hay «Reintentar»; un 5xx lo conserva | `flutter test test/pasanaku/pantalla_unirse_test.dart` → verde | TODO |
| H1.S1.M2 | 311 · clave por número y contenido | Dado un cambio de número, entonces otra clave; el mismo pedido repetido, la misma | `flutter test test/pasanaku/invitar_clave_por_numero_test.dart` → verde | TODO |
| H1.S1.M3 | 312 · anular con confirmación | Dado que se creó, cuando confirma, entonces sale la revocación; si cancela, no sale nada; quien no administra no ve la opción | `flutter test test/pasanaku/anular_invitacion_test.dart` → verde | TODO |
| H1.S1.M4 | Regresión de la app | Nada más cambia | `test:front`, `test:a11y`, `test:goldens`, `flutter analyze` → verde | TODO |

`SIMULACION-65`: el servidor es un doble declarado del contrato de grupos. Correcto: 200, 201, 204. Límite: sin respuesta y repetición. Inválido: 422 `AP-CU69-05`, `-07` y `-09`.

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Soltar la clave de más | Dos invitaciones | Solo se suelta con un código que dice «no se hizo»; el servidor además guarda una sola viva por número |
