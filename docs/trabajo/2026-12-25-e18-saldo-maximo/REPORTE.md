> **AVANCE: 11 / 11 — 100 %.**

# Reporte — Saldo máximo por nivel (condición 92, E18)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e18-saldo-maximo-20261225`, sobre la de UIF (99ea7709f)
- Peldaño de evidencia: REGRESSION_VERIFIED en local. No se probó en un servidor.

A una persona no le entra por una carga ni por una transferencia más plata que el máximo de su nivel. En la carga se entera antes
de pagar y la respuesta dice cuánto puede cargar. Quien le transfiere recibe el mismo rechazo que ante cualquier otra billetera que
no puede recibir. Lo que se le debe a la persona le llega siempre.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Rige el menor entre el máximo del nivel y el del servicio; sin valor para el nivel y la moneda no se acepta | `:servicios:nucleo-financiero:integrationTest --tests '*SaldoMaximo*'` | PASS |
| H1.S1.M2 | El rechazo de la carga (AP-CU10-02) dice cuánto se puede cargar todavía, en texto y como dato (`disponible`, `moneda`) | el mismo | PASS |
| H1.S1.M3 | La transferencia que haría pasar el máximo no mueve nada; cuentan las cargas pendientes | el mismo | PASS |
| H1.S1.M4 | Dos cargas, dos transferencias, o una y una a la vez: entra una sola (cinco vueltas cada caso) | el mismo | PASS |
| H1.S1.M5 | Reverso y devolución del cierre entran por encima del máximo; una prueba de arquitectura impide que otra entrada de plata lo consulte | el mismo | PASS |
| H1.S1.M6 | Billetera congelada, máximo, nivel sin valor o demasiados intentos: mismo código (AP-CU12-03), mismo texto, mismo momento | el mismo | PASS |
| H1.S1.M7 | Tope de rechazos por persona y billetera de destino | el mismo | PASS |
| H1.S1.M8 | La carga ya pagada se acredita aunque pase el máximo, avisa y no deja cargar más hasta bajar | el mismo | PASS |
| H1.S1.M9 | Cumplimiento recibe una alerta por carga, sin importes, por Kafka real. Se apaga desde la regla `SALDO_MAXIMO_SUPERADO` | `:servicios:cumplimiento:integrationTest --tests '*SaldoMaximo*'` | PASS |
| H1.S2.M1 | Contrato nucleo-financiero 3.37.0, CU-10, CU-12 y CU-40 al día | todos los `scripts/verificar_*.py` | 0 fallas |
| H1.S2.M2 | La app dice qué pasó y no invita a repetir | `bash apps/movil/scripts/test_front.sh` | 2331, 0 fallas |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
- [`evidencia/pruebas.txt`](./evidencia/pruebas.txt): 2.235 pruebas de servicios y comunes, 0 fallas y 0 salteadas.
- [`evidencia/esquema.txt`](./evidencia/esquema.txt): el esquema y las semillas, aplicados dos veces, dan lo mismo (1350 filas las dos veces); humo 173 de 173.
- Artifact de capturas: ninguno. En la app solo cambian dos textos.

### Dinero (regla 91.6)
- Asientos: este cambio no crea ni modifica ninguno. Rechaza antes de escribir o deja pasar por el mismo camino.
- Idempotencia: repetir una solicitud ya aceptada devuelve la misma y no vuelve a medir (`CU10SimulacionSaldoMaximoTest`, `CU12ConcurrenciaTest`).
- Cuadre: las pruebas suman el saldo desde los movimientos del libro, no desde la columna guardada.
- Reversa: `SaldoMaximoReversoRepositorioTest`.
- Redondeo: no hay divisiones.

### Seguridad (regla 90.6)
- Amenaza: que quien envía averigüe el saldo, el nivel o el estado de otra persona.
- Control: `QuienPuedeRecibir`. Los rechazos quedan en `rechazo_de_recepcion`, que solo lee el sistema, sin importe ni motivo.
- Prueba: `CU12SaldoMaximoPorNivelTest`, con el rol de base del servicio también en la transacción que anota el rechazo.
- Riesgo residual: el tope y la ventana son provisorios; los fija Cumplimiento.

## No cubierto
- Los servicios juntos en un servidor. El aviso por Kafka se probó del lado de cumplimiento con un mensaje igual al del pacto.
- Una billetera en dólares: hoy no hay máximos en dólares y se rechaza.
- La billetera de un negocio que cobra por QR no tiene nivel de persona y no se mide.

## Desvíos del plan
- Se sumaron M6 a M9 por pedido de la orquestadora.
- El rechazo a quien envía usa AP-CU12-03, que ya existía, y no un código nuevo: un código propio diría el motivo.
- La rama pasó a ir sobre la de UIF, para no escribir otra vez el consumo de eventos en cumplimiento.

## Riesgos residuales
- Una persona que recibe seguido y está cerca de su máximo va a generar rechazos a quien le manda. El texto no le dice a quien envía qué hacer, a propósito.
- El turno se paga hoy a la cuenta del banco, no a la billetera. El día que entre a la billetera no lo frena este control; lo cuida la prueba de arquitectura.

## Decisiones y ambigüedades
| Tema | Supuesto tomado | A quién confirmar |
|---|---|---|
| Valores de `SALDO_MAXIMO` por nivel | Los del catálogo, provisorios | Cumplimiento |
| Tope de rechazos y ventana | 5 en 24 horas | Cumplimiento |
| Máximos en dólares | Sin valor se rechaza | Cumplimiento |
| Severidad de la alerta | MEDIA, solo alertar | Cumplimiento |
