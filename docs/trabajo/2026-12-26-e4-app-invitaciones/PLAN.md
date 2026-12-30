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
**Estado:** HECHO

### H1.S1 — Arreglos
**CA:** el de H1. **DoD:** las filas de la tabla. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | 309 · la invitación que no corresponde | Dado un 422 `AP-CU69-05` al abrir, entonces explica, ofrece salida y no hay «Reintentar»; un 5xx lo conserva | `flutter test test/pasanaku/pantalla_unirse_test.dart` → verde | HECHO |
| H1.S1.M2 | 311 · clave por número y contenido | Dado un cambio de número, entonces otra clave; el mismo pedido repetido, la misma | `flutter test test/pasanaku/invitar_clave_por_numero_test.dart` → verde | HECHO |
| H1.S1.M3 | 312 · anular con confirmación | Dado que se creó, cuando confirma, entonces sale la revocación; si cancela, no sale nada; quien no administra no ve la opción | `flutter test test/pasanaku/anular_invitacion_test.dart` → verde | HECHO |
| H1.S1.M4 | Regresión de la app | Nada más cambia | `test:front`, `test:a11y`, `test:goldens`, `flutter analyze` → verde | HECHO |
| H1.S1.M7 | Los teléfonos invitados no pasan de una sesión a otra | Dado un cambio de sesión, también durante la espera, entonces no queda ninguno en memoria | `flutter test test/pasanaku/invitaciones_y_sesion_test.dart` → verde | HECHO |
| H1.S1.M8 | Observaciones de la revisión: volver al mismo pedido, «anular» en todos los textos, códigos que sueltan la clave | Cada una con su prueba | las pruebas de invitaciones → verde | HECHO |
| H1.S1.M5 | 312 · anular una invitación de otra sesión u otro teléfono | Dado que se cerró la app, entonces igual se puede anular | prueba de pantalla con la lista del servidor → verde | HECHO |
| H1.S1.M6 | 312 · llegar a «Invitar a un número» desde el grupo | Hay un botón que lleva a la pantalla | prueba de navegación → verde | HECHO |

M5: el contrato no tiene una ruta que liste las invitaciones; la destraba el servidor de grupos. Con el doble se cerró lo que el contrato sí ofrece (anular con el identificador que llega al crear). M6: decisión del dueño, porque el 2026-10-28 se pidió que «Invitar» quedara solo con QR y enlace.

`SIMULACION-65`: el servidor es un doble declarado del contrato de grupos. Correcto: 200, 201, 204. Límite: sin respuesta y repetición. Inválido: 422 `AP-CU69-05`, `-07` y `-09`.

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Soltar la clave de más | Dos invitaciones | Solo se suelta con un código que dice «no se hizo»; el servidor además guarda una sola viva por número |

## Cierre 2026-12-27 (rama `claude/f1-cierre-ramas-20261227`)
GET de invitaciones sin usar (grupos 3.20.0) y su lista en la app, con pruebas de servidor y de pantalla en verde y capturas miradas. H1.S1.M6: la coordinadora decidió el 2026-12-27 agregar el botón desde el grupo, visible solo para quien el servidor deja invitar; hecho, con `boton_invitar_a_un_numero_test`. El contrato quedó en grupos 3.20.0.
