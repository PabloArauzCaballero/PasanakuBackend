# Plan — Saldo máximo por nivel (condición 92, E18)

- Fecha: 2026-12-25 · Repos afectados: este · Predecesor: decisión C de Pablo (CU-10, 2026-12-10)
- Rama: `claude/e18-saldo-maximo-20261225`, sobre 99ea7709f (UIF, condición 88), que a su vez va sobre #1162: reusa su consumo de eventos en cumplimiento
- Resultado observable: a una persona no le entra por una carga ni por una transferencia más plata que el máximo de su nivel, y se
  entera antes de pagar. Lo que se le debe (su turno, una devolución, un reverso) le llega siempre.
- Kill-test: con el máximo del nivel en 600 y 500 de saldo, pedir una carga de 200 hoy genera un QR.

## Hechos
- `catalogo.limite_operativo_billetera` ya tiene `SALDO_MAXIMO` por nivel, solo en BOB, marcado PROVISIONAL. Ningún código lo lee.
- `SaldoMaximoDeBilletera` frena cargas (AP-CU10-02) contra un tope único por moneda, de configuración, y cuenta lo ya prometido por otras órdenes.
- `CU12TransferirSaldo` no mira el saldo del destino. Por él pasan la transferencia y el pago a una persona por QR.
- Turno, rescate, devolución, reembolso, reverso y reparto acreditan por otros casos de uso.
- El nivel de una billetera puede cambiar (condición 106): se lee de la fila, con la fila tomada.

## Alcance
- IN: tope por nivel en la carga y en la transferencia entrante; mensaje con margen en la carga; la app lo muestra.
- OUT: valores (los valida Cumplimiento), frenar un cobro de turno, una devolución o un reverso, y sacar plata a quien ya está por encima.
- Ambigüedades:
  - En una transferencia **no se dice el margen**: le mostraría a quien envía cuánto tiene la otra persona. Supuesto: el margen es solo para la propia carga. Confirmado por la orquestadora el 2026-12-25.
  - Sin fila para ese nivel y moneda se rechaza (CU-40, 1a: denegar por omisión). Hoy no hay filas en USD. A confirmar: Cumplimiento.
  - Una carga ya pagada se acredita aunque en el medio haya entrado otra plata: el dinero ya es de la persona.
  - Agregado por la orquestadora el 2026-12-25: tope de intentos, mismo rechazo que cualquier otro «no puede recibir», aviso a Cumplimiento cuando una carga ya pagada pasa el máximo.
  - El tope de rechazos (5) y su ventana (24 h) son provisorios. A confirmar: Cumplimiento.
  - M10 a M12 salieron de la revisión de R4 (2026-12-25).
  - El tope de configuración sigue valiendo: rige el menor de los dos.

## H1 — El máximo del nivel se cumple
**CA:** Dada una persona cerca del máximo de su nivel, cuando carga o le transfieren de más, entonces no se cobra ni se mueve nada y el saldo nunca lo supera, aunque lleguen dos a la vez.
**DoD:** `:servicios:nucleo-financiero:{test,integrationTest,webTest,contractTest,testBarrido}` y suite de la app en verde; verificadores en 0.
**Estado:** HECHO

### H1.S1 — Regla en el libro
**CA:** Carga y transferencia entrante respetan el máximo del nivel; lo que se debe entra igual.
**DoD:** `integrationTest --tests '*SaldoMaximo*'` en verde.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Tope por nivel en la carga | Rige el del nivel vigente; sin fila se rechaza; justo en el máximo pasa | `integrationTest --tests '*SaldoMaximoPorNivel*'` → verde | HECHO |
| H1.S1.M2 | Margen en el mensaje de la carga | Dice cuánto se puede cargar todavía, o que ya se llegó al máximo | el mismo → verde | HECHO |
| H1.S1.M3 | Transferencia entrante | Si el destino se pasaría, no se mueve nada y el texto no dice cuánto tiene | el mismo → verde | HECHO |
| H1.S1.M4 | Dos a la vez | Dos cargas, dos transferencias, y una de cada una: entra lo que cabe, nunca más | `integrationTest --tests '*SaldoMaximoALaVez*'` → verde | HECHO |
| H1.S1.M6 | Quien envía no sabe por qué no entra | Congelada, máximo o demasiados intentos: mismo código, texto y orden de controles | `integrationTest --tests '*CU12SaldoMaximo*'` → verde | HECHO |
| H1.S1.M7 | Tope de rechazos | Al llegar al tope se rechaza todo por un rato, solo a esa persona y hacia esa billetera; ocho a la vez no lo pasan | `integrationTest --tests '*SaldoMaximo*'` → verde | HECHO |
| H1.S1.M8 | La carga ya pagada se acredita y avisa | Pasa el máximo, sale un aviso sin importes, no puede cargar más hasta bajar | `integrationTest --tests '*CU10SaldoMaximo*'` → verde | HECHO |
| H1.S1.M9 | Cumplimiento recibe el aviso | Una sola alerta por carga, por Kafka real; apagable por regla; a la persona no se le avisa | `:servicios:cumplimiento:integrationTest --tests '*SaldoMaximo*'` → verde | HECHO |
| H1.S1.M10 | Un rechazo usa una sola conexión | 60 personas rechazadas a la vez con las 20 conexiones del servicio: todas reciben su rechazo y quedan anotadas; la confirmación no se gasta | `integrationTest --tests '*PoolReal*' --tests 'CU12TransferenciaConfirmada*'` → verde | HECHO |
| H1.S1.M11 | Repetir la misma cuenta una vez | Misma clave: misma respuesta y un solo rechazo anotado; otro importe cuenta aparte | `integrationTest --tests '*CU12SaldoMaximo*'` → verde | HECHO |
| H1.S1.M12 | La vigencia del máximo es en días de Bolivia | A las 23:59 del día anterior no rige; a las 00:00 sí | `integrationTest --tests '*PoolReal*'` → verde | HECHO |
| H1.S1.M5 | Lo que se debe entra igual | Reverso y devolución del cierre acreditan por encima del máximo, y ninguna otra entrada de plata lo consulta | `integrationTest --tests '*SaldoMaximoPorNivel*'` → verde | HECHO |

### H1.S2 — Contrato y app
**CA:** La persona entiende por qué no puede y qué hacer.
**DoD:** suite de la app en verde (solo cambian dos textos).
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Contrato y fichas | Código nuevo en CU-12, CU-10 y CU-40 al día | `verificar_boveda.py` y `verificar_criterios.py` → 0 | HECHO |
| H1.S2.M2 | La app | El rechazo se muestra con su texto y no pide reintentar | `bash apps/movil/scripts/test_front.sh` → verde | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Quien envía puede deducir que al otro le entra poco | Pista sobre un saldo ajeno | Primero se mira su propio saldo: no puede probar con importes que no tiene; el texto no da cifras; a los cinco rechazos se corta por 24 h |
| Los valores son provisorios | Rechazos de más o de menos | Los valida Cumplimiento antes de producción; se cambian en el catálogo |
