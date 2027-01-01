# Plan — Emulador Android en la nube para las filas que esperan un teléfono

- Fecha: 2026-12-31 · Repos afectados: este · Predecesor: `2026-12-11-dispositivo-en-mac`, `2026-12-31-final-recorridos`
- Resultado observable: un workflow de GitHub Actions arranca un emulador Android con cámara virtual, la app lee un QR con su cámara y paga contra servicios reales de la pila local.
- Kill-test: si la pantalla de confirmación aparece sin que la cámara haya leído nada (QR inyectado por la prueba), esto no está hecho.

## Alcance
- IN: workflow `emulador-android.yml`, `scripts/emulador/`, `apps/movil/integration_test/emulador/`, `SOLO_SERVICIOS` en el guion de la pila, filas que la evidencia cubra.
- OUT: rendimiento en gama media, umbrales con 10 personas, rostros reales, iPhone/TestFlight, servidor de TEST, goldens. (El código de producto entró con la revisión del PR #1290: H3.)
- Ambigüedades registradas: (1) la matriz de t2 decía «pendiente de un teléfono real»; pagar por QR se anota como visto en emulador, y se declara así. A confirmar con Pablo. (2) Filas cuyo texto pide teléfono físico quedan A MEDIAS aunque el emulador muestre el resultado.

## H1 — La app paga un QR leído con la cámara del emulador
**CA:** Dado un QR de cobro dentro de la escena de la cámara virtual, cuando la persona abre «Pagar», entonces la app lo lee, pide el segundo factor y paga una sola vez.
**DoD:** corrida de `emulador-android.yml` en verde con capturas y saldo antes/después.
**Estado:** HECHO

### H1.S1 — Banco de pruebas
**CA:** el workflow corre sin Mac y sin TEST. **DoD:** enlace de la corrida. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Emulador con cámara virtual y QR o imagen sintética en la escena | la captura muestra la imagen en el visor | corrida del workflow, job `camara` | HECHO — [camara.txt](evidencia/camara.txt), corrida 53101887458 |
| H1.S1.M2 | Pila local reducida en el runner | servicios sanos | job `pago`, paso de la pila | HECHO — corrida 53093718473, job pago |
| H1.S1.M3 | Pagar el QR leído: feliz, doble toque, código malo, QR usado | `FILA|…|PASS` y un solo débito | job `pago` | HECHO — [pago.txt](evidencia/pago.txt) |

## H2 — Filas cerradas solo con evidencia
**CA:** cada fila marcada HECHO enlaza una salida literal. **DoD:** tabla del REPORTE. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Guías sobre la cámara en el alta (H6.S3.M5) | capturas de documento, selfie y prueba de vida sobre la imagen de la cámara | job `camara` | HECHO — [camara.txt](evidencia/camara.txt) |
| H2.S1.M2 | Visor y vista previa del grupo leída por cámara (H6.S2.M10) | la tarjeta del grupo aparece tras escanear | job `pago` | HECHO — 2027-01-01 (segunda tanda): la tarjeta del grupo aparece tras escanear con la cámara del EMULADOR ([salida](../2027-01-01-emulador-2/evidencia/emulador.txt), [corrida 53146971424](https://github.com/PabloArauzCaballero/PasanakuBackend/actions/runs/53146971424), job `grupo`) |
| H2.S1.M3 | Filas que ya cubre una corrida anterior | salida literal citada | `gh api …/logs` | HECHO — [iOS](evidencia/semantica-ios-job.txt), [dec7-atlas](evidencia/dec7-atlas-dobles-en-ci.txt) |

## H3 — Correcciones de la revisión del PR #1290
**CA:** Dado el informe de la revisión, cuando se vuelve a leer el PR, entonces ninguna afirmación excede su evidencia y la cámara no pisa sus textos.
**DoD:** pruebas de widget en verde, corrida de `emulador-android.yml` y capturas miradas.
**Estado:** HECHO

### H3.S1 — Hallazgos
**CA:** cada hallazgo corregido o declarado. **DoD:** tabla del REPORTE. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H3.S1.M1 | La guía de la cámara entre cabecera y pie | sin solaparse en pixel_6 y 320×568, claro y oscuro | `flutter test test/widget/pantalla_camara_encuadre_test.dart` | HECHO — [revision.txt](evidencia/revision.txt) |
| H3.S1.M2 | 429 y 503 al cargar y retirar | la app no da la operación por hecha | `flutter test test/widget/dinero_con_limite_o_servicio_caido_test.dart` | HECHO — [revision.txt](evidencia/revision.txt) |
| H3.S1.M3 | Matriz sin la frase falsa y filas devueltas a A MEDIAS | el `grep` citado coincide | `grep -c -i "sin probar"` sobre la matriz | HECHO — 22 líneas |
| H3.S1.M4 | `entrar()` espera la billetera cargada; pip fijado | el job `pago` entra y paga | `emulador-android.yml` | HECHO — corrida 53101887458, job pago, [revision.txt](evidencia/revision.txt) |
| H3.S1.M5 | Goldens de la cámara al día | job «App — goldens (Linux)» en verde | CI | HECHO — corrida 53114433427 en `16e45e702`, [job](https://github.com/PabloArauzCaballero/PasanakuBackend/actions/runs/53114433427/job/164476857412) en verde; las 6 imágenes `h10-camara-concedida-*` salen de la corrida de Linux 53113329455 y se miraron |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| El runner no aguanta pila y emulador | job de pago sin terminar | levantar solo los servicios del recorrido |
| La cámara virtual no encuadra el QR | no se lee | verificar con captura antes de seguir |
