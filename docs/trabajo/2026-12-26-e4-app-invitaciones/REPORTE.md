> **AVANCE: 4 / 6 — 66,7 %.**

# Reporte — Invitaciones en la app (309, 311, 312)

- Fecha: 2026-12-26 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e4-app-invitaciones-20261226`
- Peldaño de evidencia alcanzado: `TESTED`, con capturas miradas. El servidor de las pruebas es un doble.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | 309: la invitación que no se puede usar se explica, sin decir de quién es, y ofrece «Ver mis grupos» y «Escanear otro QR». Sin «Reintentar». Un 5xx o la falta de red lo conservan | `flutter test test/pasanaku/pantalla_unirse_test.dart` | PASS |
| H1.S1.M2 | 311: cada número lleva su clave; repetir el mismo pedido usa la misma. Un rechazo que dice «no se hizo» la suelta, porque el servidor anula el enlace de esa clave | `flutter test test/pasanaku/invitar_clave_por_numero_test.dart` | PASS |
| H1.S1.M3 | 312: «Anular la invitación», con confirmación, al crearla y cuando el número ya tiene una vigente hecha en la misma sesión | `flutter test test/pasanaku/anular_invitacion_test.dart` | PASS |
| H1.S1.M4 | Regresión de la app | `test:front`, `test:a11y`, `test:goldens`, `dart analyze --fatal-infos` | PASS |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M5 | BLOQUEADO | Una ruta en grupos que liste las invitaciones vigentes de quien invita. Hoy el identificador llega solo al crear: al cerrar la app ya no se puede anular desde ahí y la invitación vence sola a los 7 días |
| H1.S1.M6 | BLOQUEADO (`DECISION_REQUIRED`) | El dueño: ninguna pantalla lleva hoy a «Invitar a un número» (`/pasanaku/grupos/:id/invitar/numero`). Las condiciones 311 y 312 se ven solo entrando a esa dirección |

## Evidencia
- [Rojo sin el arreglo](./evidencia/rojo-sin-el-arreglo.txt): 12 de 16. [Verde con el arreglo](./evidencia/verde-con-el-arreglo.txt): 16 de 16.
```text
yarn workspace @aportaya/movil test:front     16:09 +2575: All tests passed!
yarn workspace @aportaya/movil test:a11y      00:12 +36: All tests passed!
yarn workspace @aportaya/movil test:goldens   02:10 +546: All tests passed!
dart analyze --fatal-infos                    No issues found!
```
- Capturas miradas: celular, tablet y escritorio, claro y oscuro, de la invitación que no corresponde y de anular (botón, confirmación y error). No se versionan. Ninguna imagen de referencia cambió.

## No cubierto
- Un servidor real, un teléfono y un emulador.
- Lector de pantalla. `test:a11y` no incluye estas dos pantallas.

## Desvíos del plan
- Los clientes Dart se copiaron de otro árbol de trabajo con los mismos OpenAPI, en vez de generarlos: la cola de Gradle estaba ocupada. `clientes_dart_completos.py`: 855 de 855.
- M5 y M6 se agregaron al descubrir que faltaban.

## Riesgos residuales
- Al abrir una invitación, grupos contesta `AP-CU69-05` también si identidad está caída. La app no puede distinguirlo y no ofrece reintentar; volver a abrir el enlace sí funciona.
- Al aceptar, el mismo código cubre además «cambió el reglamento» y verificación insuficiente, y la app muestra el texto de invitación no válida. Ya era así.
- `verificar_frontend.py movil` falla por tres archivos de más de 200 líneas que ya venían así y este cambio no toca: `avisos_push_firebase.dart`, `pantalla_de_bandeja.dart`, `anuncio_del_lugar.dart`.

## Decisiones y ambigüedades
- «No corresponde» incluye vencida, usada, anulada y de otro número: el servidor contesta igual y no conviene que las distinga. También un enlace mal copiado.
- Los teléfonos invitados quedan solo en memoria hasta cerrar la app o cambiar de sesión; no se guardan en el dispositivo.
- La app ofrece anular solo si el servidor dejó crear la invitación. Quién puede hacerlo lo decide el servidor.
