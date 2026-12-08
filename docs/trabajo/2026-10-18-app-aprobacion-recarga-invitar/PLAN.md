# Plan — App: subir lo pendiente, aprobación sin reingresar, recargar pantallas, invitar de verdad

- Fecha: 2026-10-18 · Repo: PasanakuBackend, rama `claude/app-kyc-diferido-y-pin-20261018` (desde `origin/test`) · Predecesores: `alta-atlas-sesion-work/docs/trabajo/2026-10-17-kyc-diferido`, `2026-10-17-correcciones-app-v5`
- Pedido del usuario (2026-10-18), en su orden:
  1. ¿Se desplegó? → el backend #126 ya estaba en TEST (verificado con un alta sin carnet que llega a la validación del correo).
  2. Goldens del CI.
  3. Subir lo pendiente (la app vivía sin commit en `alta-atlas-sesion-work`).
  4. Al aprobar la cuenta, la app no se entera hasta salir y volver a entrar.
  5. Recargar las pantallas (p. ej. Grupos tras crear uno) sin salir.
  6. Invitar: el enlace `aportaya://…` no sirve y «Le va a llegar a +591…» es falso (no hay SMS/WhatsApp conectados).
  7. Pruebas por partes.
- Kill-test: aprobar una cuenta desde el backoffice y que la app siga con el aviso «Estamos verificando» después de un minuto; o compartir una invitación y que WhatsApp no la muestre como enlace tocable.

## Alcance
- IN: traslado de la app (apps/movil, packages/diseno_flutter, packages/tokens) desde `alta-atlas-sesion-work` con merge de tres vías contra `test`; vigilante de aprobación; RefreshIndicator en las pantallas de datos; enlace https de invitación + compartir nativo (WhatsApp/SMS/otra app) sin dependencias nuevas; goldens regenerados en Linux (CI) solo para pantallas cambiadas a propósito.
- OUT: proveedor real de SMS/WhatsApp desde el servidor; Android App Links verificados (assetlinks); iOS nativo de compartir (cae a copiar).
- Ambigüedades: «recargar esa pantalla» → deslizar hacia abajo (pull-to-refresh) en grupos, mi estado, billetera y perfil. Confirmar con el usuario.

## H1 — Subir la app pendiente
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.M1 | Traslado + merge de tres vías; resolver conflictos (traducción de errores movida a `traduccion_de_errores.dart`, ingreso por `identificador`) | `flutter analyze` limpio | `flutter analyze` → No issues found | HECHO |
| H1.M2 | Suite no visual de la app en verde | 0 fallas nuevas | `flutter test` (sin goldens/capturas) → +709 −7 (las 7 son píxeles, `evidencia/h1-suite-no-visual.txt`) | HECHO |

## H2 — Aprobación sin reingresar
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H2.M1 | Vigilante: con la cuenta sin habilitar, consulta el estado cada 30 s y al volver a la app; si está verificada renueva el acceso solo | Aprobada → el aviso desaparece sin tocar nada | `flutter test test/navegacion/vigilante_de_aprobacion_test.dart` → +4 (aprobada / en revisión / sin red / ya habilitada) | HECHO |

## H3 — Recargar pantallas
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H3.M1 | Deslizar hacia abajo recarga Grupos (y el resto de pantallas con datos) | Al soltar, vuelve a pedir los datos | `flutter test test/pasanaku` → +27 (incluye «deslizar hacia abajo vuelve a pedir los grupos y muestra el nuevo») | HECHO |

## H4 — Invitar de verdad
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H4.M1 | Enlace https a la app web (`#/pasanaku/unirse/<código>`) armado desde el del servidor | WhatsApp lo muestra como enlace | `flutter test test/pasanaku/enlace_para_compartir_test.dart test/unidad/lectura_de_qr_test.dart` → PASS (correcto / límite / inválido) | HECHO |
| H4.M2 | Canal nativo `bo.aportaya/compartir`: WhatsApp al número, SMS al número, hoja de compartir | Abre la app elegida con el mensaje | compila en el APK (ver H5.M2); prueba en teléfono pendiente del usuario | A MEDIAS — Qué anda: el canal nativo `bo.aportaya/compartir` compila en el APK de CI. Qué no anda: nadie probó en teléfono que abra WhatsApp o SMS con el mensaje. Qué falta exactamente: tocar «Compartir» en un teléfono y comprobar WhatsApp al número, SMS al número y hoja de compartir. Dónde quedó: código en `dev`; falta solo la corrida en TEST/dispositivo (Mac de Pablo). |
| H4.M3 | Textos honestos: sin «Le va a llegar»; botones Enviar por WhatsApp / SMS / otra app / Copiar | Texto nuevo visible | `flutter test test/pasanaku` → +74 con desborde (WhatsApp / canal primero / app que no abre) | HECHO |

## H5 — CI y entrega
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H5.M1 | PR a `test`, goldens regenerados en Linux para las pantallas cambiadas | CI verde | `gh pr checks` | DESCARTADO 2026-12-08: superada; confirmar con Pablo. El PR se mergeó hace tiempo y las goldens las compara el job `app-goldens` de `.github/workflows/ci.yml` |
| H5.M2 | APK v8 en Descargas | Archivo existe | `ls` | DESCARTADO 2026-12-08: superada; confirmar con Pablo. «APK v8 en Descargas» lo reemplaza `apk-de-prueba.yml` |
