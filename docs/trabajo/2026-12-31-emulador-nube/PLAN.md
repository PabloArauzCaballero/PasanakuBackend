# Plan — Emulador Android en la nube para las filas que esperan un teléfono

- Fecha: 2026-12-31 · Repos afectados: este · Predecesor: `2026-12-11-dispositivo-en-mac`, `2026-12-31-final-recorridos`
- Resultado observable: un workflow de GitHub Actions arranca un emulador Android con cámara virtual, la app lee un QR con su cámara y paga contra servicios reales de la pila local.
- Kill-test: si la pantalla de confirmación aparece sin que la cámara haya leído nada (QR inyectado por la prueba), esto no está hecho.

## Alcance
- IN: workflow `emulador-android.yml`, `scripts/emulador/`, `apps/movil/integration_test/emulador/`, `SOLO_SERVICIOS` en el guion de la pila, filas que la evidencia cubra.
- OUT: rendimiento en gama media, umbrales con 10 personas, rostros reales, iPhone/TestFlight, servidor de TEST, código de producto, goldens.
- Ambigüedades registradas: (1) la matriz de t2 dice «pendiente de un teléfono real»; su criterio («ninguna fila en sin probar») no lo exige. Supuesto: la cámara virtual de un emulador que lee un QR en pantalla la cumple, y se declara que fue emulador. A confirmar con Pablo. (2) Filas cuyo texto pide teléfono físico quedan A MEDIAS aunque el emulador muestre el resultado.

## H1 — La app paga un QR leído con la cámara del emulador
**CA:** Dado un QR de cobro dentro de la escena de la cámara virtual, cuando la persona abre «Pagar», entonces la app lo lee, pide el segundo factor y paga una sola vez.
**DoD:** corrida de `emulador-android.yml` en verde con capturas y saldo antes/después.
**Estado:** TODO

### H1.S1 — Banco de pruebas
**CA:** el workflow corre sin Mac y sin TEST. **DoD:** enlace de la corrida. **Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Emulador con cámara virtual y QR o imagen sintética en la escena | la captura muestra la imagen en el visor | corrida del workflow, job `camara` | TODO |
| H1.S1.M2 | Pila local reducida en el runner | servicios sanos | job `pago`, paso de la pila | TODO |
| H1.S1.M3 | Pagar el QR leído: feliz, doble toque, código malo, QR usado | `FILA|…|PASS` y un solo débito | job `pago` | TODO |

## H2 — Filas cerradas solo con evidencia
**CA:** cada fila marcada HECHO enlaza una salida literal. **DoD:** tabla del REPORTE. **Estado:** TODO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Guías sobre la cámara en el alta (H6.S3.M5) | capturas de documento, selfie y prueba de vida sobre la imagen de la cámara | job `camara` | TODO |
| H2.S1.M2 | Visor y vista previa del grupo leída por cámara (H6.S2.M10) | la tarjeta del grupo aparece tras escanear | job `pago` | TODO |
| H2.S1.M3 | Filas que ya cubre una corrida anterior | salida literal citada | `gh api …/logs` | TODO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| El runner no aguanta pila y emulador | job de pago sin terminar | levantar solo los servicios del recorrido |
| La cámara virtual no encuadra el QR | no se lee | verificar con captura antes de seguir |
