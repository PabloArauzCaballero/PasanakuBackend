> **AVANCE: 8 / 8 — 100 %.**
>
> Actualizado el 2026-12-27: GET de invitaciones sin usar (grupos 3.20.0) y su lista en la app, con pruebas de servidor y de pantalla en verde y capturas miradas. H1.S1.M6 hecho por decisión de la coordinadora: botón «Invitar a un número» desde el grupo. Las secciones de abajo describen el estado anterior; el detalle vigente está en [el reporte del cierre](../2026-12-27-cierre-ramas/REPORTE.md).

# Reporte — Invitaciones en la app (309, 311, 312)

- Fecha: 2026-12-26 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e4-app-invitaciones-20261226`
- Peldaño de evidencia alcanzado: `TESTED`, con capturas miradas. El servidor de las pruebas es un doble.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | 309: la invitación que no se puede usar se explica, sin decir de quién es, y ofrece «Ver mis grupos» y «Escanear otro QR». Sin «Reintentar». Un 5xx o la falta de red lo conservan | `flutter test test/pasanaku/pantalla_unirse_test.dart` | PASS |
| H1.S1.M2 | 311: cada pedido (número, canal y nombre) lleva su clave; repetirlo o volver a él usa la misma. Un rechazo que dice «no se hizo» la suelta, porque el servidor anula el enlace de esa clave | `flutter test test/pasanaku/invitar_clave_por_numero_test.dart` | PASS |
| H1.S1.M3 | 312: «Anular la invitación», con confirmación, al crearla y cuando el número ya tiene una vigente hecha en la misma sesión | `flutter test test/pasanaku/anular_invitacion_test.dart` | PASS |
| H1.S1.M4 | Regresión de la app, sobre `0a97cafe4` | `test:front`, `test:a11y`, `test:goldens`, `dart analyze --fatal-infos` | PASS |
| H1.S1.M7 | Los teléfonos invitados se borran al cambiar la sesión, y una respuesta que llega después no se guarda ni se muestra | `flutter test test/pasanaku/invitaciones_y_sesion_test.dart` | PASS |
| H1.S1.M8 | Volver al mismo pedido usa su primera clave; los textos dicen «anular»; con una vigente de otra sesión, la app dice que vence sola a los 7 días; cada código que suelta la clave tiene su prueba | las pruebas de invitaciones | PASS |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M5 | BLOQUEADO | Una ruta en grupos que liste las invitaciones vigentes de quien invita. Hoy el identificador llega solo al crear: al cerrar la app ya no se puede anular desde ahí y la invitación vence sola a los 7 días |
| H1.S1.M6 | BLOQUEADO (`DECISION_REQUIRED`) | El dueño: ninguna pantalla lleva hoy a «Invitar a un número» (`/pasanaku/grupos/:id/invitar/numero`). Las condiciones 311 y 312 se ven solo entrando a esa dirección |

## Evidencia
- [Rojo sin el arreglo](./evidencia/rojo-sin-el-arreglo.txt): 12 de 16, primera entrega.
- [Rojo de la revisión](./evidencia/rojo-de-la-revision.txt): cada corrección quitada por separado, con las pruebas que fallan.
- [Verde con el arreglo](./evidencia/verde-con-el-arreglo.txt): invitaciones, unirse, errores e idempotencia; análisis, formato y `verificar_frontend.py`.
```text
yarn workspace @aportaya/movil test:front     16:09 +2575: All tests passed!
yarn workspace @aportaya/movil test:a11y      00:12 +36: All tests passed!
yarn workspace @aportaya/movil test:goldens   02:10 +546: All tests passed!
dart analyze --fatal-infos                    No issues found!
```
- Capturas miradas: celular, tablet y escritorio, claro y oscuro, de la invitación que no corresponde y de anular (botón, confirmación y error). No se versionan. Ninguna imagen de referencia cambió.

## No cubierto
- La suite completa después de la revisión y de unir la primera tanda: la corre el CI. Los totales de arriba son de `0a97cafe4`.
- Capturas del texto nuevo de `AP-CU69-09`.
- Un servidor real, un teléfono y un emulador.
- Lector de pantalla. `test:a11y` no incluye estas dos pantallas.

## Desvíos del plan
- Los clientes Dart se copiaron de otro árbol de trabajo con los mismos OpenAPI, en vez de generarlos: la cola de Gradle estaba ocupada. `clientes_dart_completos.py`: 855 de 855.
- M5 y M6 se agregaron al descubrir que faltaban; M7 y M8, por la revisión independiente.
- La primera entrega decía que los teléfonos se borraban al cambiar de sesión. No era cierto: quedaban en el nombre de la clave de idempotencia, y una respuesta tardía los volvía a guardar. M7 lo corrige.
- `errores_grupos_test.dart` pedía «revocada» en el texto de `AP-CU69-05`; ahora pide «anulada», la palabra unificada.

## Riesgos residuales
- Al abrir una invitación, grupos contesta `AP-CU69-05` también si identidad está caída. La app no puede distinguirlo y no ofrece reintentar; volver a abrir el enlace sí funciona.
- Al aceptar, el mismo código cubre además «cambió el reglamento» y verificación insuficiente, y la app muestra el texto de invitación no válida. Ya era así.

## Decisiones y ambigüedades
- «No corresponde» incluye vencida, usada, anulada y de otro número: el servidor contesta igual y no conviene que las distinga. También un enlace mal copiado.
- Los teléfonos invitados quedan solo en memoria y se borran al cambiar la sesión o cerrar la app. La clave de idempotencia sobrevive a la sesión, así que se guarda con un nombre al azar, sin teléfono ni nombre; las de otras operaciones no se tocan.
- La app ofrece anular solo si el servidor dejó crear la invitación. Quién puede hacerlo lo decide el servidor.
