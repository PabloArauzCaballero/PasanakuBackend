> **AVANCE: 14 / 14 — 100 %.**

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
| H1.S1.M10 | El rechazo se anota en la misma transacción y conexión que lo decidió. Con 20 conexiones y 60 personas rechazadas a la vez, todas reciben su rechazo; con la forma anterior la misma prueba da error por falta de conexiones | `… --tests '*PoolReal*' --tests 'CU12TransferenciaConfirmada*'` | PASS |
| H1.S1.M11 | Repetir la misma transferencia con su clave cuenta una vez y contesta lo mismo | `… --tests '*CU12SaldoMaximo*'` | PASS |
| H1.S1.M12 | El máximo rige desde la medianoche de Bolivia | `… --tests '*PoolReal*'` | PASS |
| H1.S2.M1 | Contrato nucleo-financiero 3.37.0, CU-10, CU-12 y CU-40 al día | todos los `scripts/verificar_*.py` | 0 fallas |
| H1.S2.M2 | La app dice qué pasó y no invita a repetir | `bash apps/movil/scripts/test_front.sh` | 2331, 0 fallas |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
- [`evidencia/pruebas.txt`](./evidencia/pruebas.txt): 2.242 pruebas de servicios y comunes, 0 fallas y 0 salteadas.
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
- Prueba: `CU12SaldoMaximoPorNivelTest`, con el rol de base del servicio. `rechazo_de_recepcion` guarda una huella de la transferencia, no el importe.
- Riesgo residual: el tope y la ventana son provisorios, y se cuentan por persona. Varias cuentas suman intentos.

## No cubierto
- Los servicios juntos en un servidor. El aviso por Kafka se probó del lado de cumplimiento con un mensaje igual al del pacto.
- Una billetera en dólares: hoy no hay máximos en dólares y se rechaza.
- La billetera de un negocio que cobra por QR no tiene nivel de persona y no se mide: puede pasar cualquier máximo.
- La prueba de conexiones usa un tope de 20 igual al del servicio, no su pool.

## Desvíos del plan
- Se sumaron M6 a M9 por pedido de la orquestadora.
- El rechazo a quien envía usa AP-CU12-03, que ya existía, y no un código nuevo: un código propio diría el motivo.
- La rama pasó a ir sobre la de UIF, para no escribir otra vez el consumo de eventos en cumplimiento.

## Riesgos residuales
- Una persona que recibe seguido y está cerca de su máximo va a generar rechazos a quien le manda. El texto no le dice a quien envía qué hacer, a propósito.
- El turno se paga hoy a la cuenta del banco, no a la billetera. El día que entre a la billetera no lo frena este control; lo cuida la prueba de arquitectura.

## Decisiones y ambigüedades
**Antes de PRODUCCIÓN, Cumplimiento tiene que contestar las cuatro primeras.** Hasta entonces este control no se da por cerrado.

| Tema | Supuesto tomado | A quién confirmar |
|---|---|---|
| Valores de `SALDO_MAXIMO` por nivel | Los del catálogo, provisorios | Cumplimiento |
| Tope de rechazos y ventana | 5 en 24 horas | Cumplimiento |
| Máximos en dólares | Sin valor se rechaza por omisión: hoy nadie puede cargar ni recibir dólares | Cumplimiento |
| Billetera de un negocio que cobra por QR | No se mide | Cumplimiento |
| Severidad de la alerta | MEDIA, solo alertar | Cumplimiento |
