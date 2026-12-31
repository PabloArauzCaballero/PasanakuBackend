---
tags:
  - caso-uso
  - modulo/03-aportes-pagos-qr-y-conciliacion
  - modulo/10-billetera-custodia-y-dinero-electronico
codigo: CU-21
criticidad: alta
actores: [Participante, Sistema]
normas: [ASFI conciliación y contabilidad, UIF]
---

# CU-21 — Cobrar el aporte del período

> **Objetivo.** Que "pagué" signifique "el dinero está en la cuenta del grupo",
> nunca una declaración del usuario, y que un reintento no cobre dos veces.

## Actores y disparador

- **Actor principal:** participante.
- **Disparadores:** apertura del período; recordatorio; débito programado (todavía no disponible)
  autorizado.

## Precondiciones

1. Existe [[periodo]] abierto y [[obligacion_aporte]] generada por cupo
   (`R-GRP-03`: una obligación de tipo `APORTE_PERIODICO` por período y cupo).
2. La cuenta del participante está operativa.

## Flujo principal

1. Al abrir el período se generan las [[obligacion_aporte]] con `monto_esperado`,
   `fecha_vencimiento` y `fecha_fin_gracia` según [[politica_mora]] (H8.S1.M1): **una por cupo**
   (`R-GRP-03`), con su titular (`participante_id`), el turno (número de período) y el estado
   `PENDIENTE`. Quién es titular de cada cupo y cuánto aporta lo afirma `grupos`, no el cliente.
   La fecha **contractual** es la del reglamento; `fecha_vencimiento` guarda la de **liquidación**:
   si la contractual cae en feriado o fin de semana se corre al siguiente día hábil ([[CU-59 Mantener el calendario de días no hábiles]]), el fin de gracia conserva su largo, y se avisa al grupo.
   Generar dos veces —o a la vez— no duplica nada y no emite un segundo evento.
   El hecho lo publica `grupos`: `GET /grupos/periodos/{periodoId}/calendario-de-aportes` (titulares de los cupos
   OCUPADOS, importe de cada uno, turno y fechas del reglamento; permiso `ADMIN_PLATAFORMA`, cuyo token viaja en la
   llamada; un periodo inexistente responde `AP-CU21-08`). `aportes` lo consume con tiempo máximo y *circuit breaker*, y
   si no contesta rechaza (flujo alternativo 1a).
   **Disparo automático (B-15):** `grupos` abre cada período (el 1 al iniciar el grupo; los siguientes el día de su
   `fecha_inicio`) y en la misma transacción publica el aviso `grupos.periodo_abierto` con ese mismo calendario; al recibirlo,
   `aportes` genera las obligaciones con las mismas reglas, sin que operaciones las pida. Si el aviso no se llegó a procesar
   (por ejemplo, `aportes` o su base estuvieron caídos, o el broker ya no lo retiene), la **reconciliación de cuotas** de
   `grupos` lo detecta cada hora contra la fuente de verdad: por cada período `ABIERTO` le pregunta a `aportes` si ya tiene
   obligaciones y, si no tiene, vuelve a publicar el aviso; `aportes` las genera una sola vez. La cantidad de períodos
   abiertos sin obligaciones queda a la vista para alertar.
2. El participante elige medio de pago:
   - **saldo** → [[CU-12 Transferir saldo entre billeteras]] hacia la cuenta del grupo;
   - **QR / pasarela** → se emite [[orden_cobro]] con `clave_idempotencia` y
     [[qr_cobro]]; el pago llega como [[pago]] y se concilia ([[conciliacion]]).
   Pagar con **saldo** tiene dos pasos: el pago nace `EN_PROCESO` y la cuota no cambia; cuando
   `nucleo-financiero` debita, el pago pasa a `ACREDITADO` y recién ahí la cuota queda pagada.
3. **En la misma transacción** que acredita:
   - se actualiza `obligacion_aporte.monto_pagado` y su `estado`;
   - se crea la [[transaccion_billetera]] con crédito a la cuenta del grupo;
   - se registra el [[asiento_contable]].
4. Si hay débito programado (todavía no disponible: ninguna cuota se cobra sola), la [[retencion_saldo]] creada el día de la
   autorización se ejecuta en la fecha ([[CU-13 Retener y liberar saldo]]).
5. Se evalúan umbrales UIF sobre la operación.
6. Si vence sin pagar, se aplica recargo como **obligación nueva** que apunta a la
   original (`obligacion_origen_id`), nunca modificando el monto original.

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 2a | Webhook duplicado | Idempotencia: un solo pago acreditado (`R-BIL-06`) |
| 2b | Pago por monto distinto | Se acredita como parcial (`PAGADO_PARCIAL`) o genera excepción de conciliación |
| 1a | `grupos` no contesta, contesta por otro periodo o informa cupos o importes inutilizables | Rechazo `PERIODO_NO_CONFIRMADO`: no se genera nada |
| 1b | No hay calendario de feriados cargado para el año del vencimiento | Rechazo `CALENDARIO_NO_DISPONIBLE`: no se calcula, no se cuenta corrido |
| 1c | El período no está `ABIERTO` | Rechazo `PERIODO_CERRADO` |
| 3b | El pago sale de la billetera y `nucleo-financiero` no puede debitarlo: no alcanza el saldo (`AP-CU12-01`) o la billetera está cerrada o congelada (`AP-CU12-03`) | `nucleo-financiero` no mueve nada y publica `aporte_no_aplicado`; el pago pasa de `EN_PROCESO` a `RECHAZADO`. La cuota nunca dejó de estar pendiente. Si ya venció, la mora la decide el trabajo diario, no el rechazo |
| 3c | `nucleo-financiero` no contesta | El pago sigue `EN_PROCESO`: la persona lee «procesando», no puede pagar esa cuota otra vez y no corren la mora ni el recargo. Al volver, se debita una sola vez |
| 3a | El pago no concilia con el extracto bancario | [[excepcion_conciliacion]] abierta; **bloquea el cierre diario** (`R-BIL-12`) |
| 6a | Vence el plazo de gracia | Se genera recargo, hasta el tope del grupo (`R-GRP-24`) y nunca mientras la cuenta está suspendida (`R-GRP-26`; si los avisos llegaron tarde, lo anulado de más se vuelve a sumar una sola vez y con `aportes.recargo_repuesto`, salvo que la cuota ya no lo sostenga o el atraso se haya desestimado), y, superado el umbral, [[registro_incumplimiento]] |
| 2c | El cliente manda monto, canal, referencia, recargo o proveedor en `pagarCuotaConSaldo` | 400 por campo no declarado: el monto es el pendiente que lee el servidor, el canal es el saldo (P-06) y la referencia la fija el servidor (F1.L1.M11) |
| 2e | Pide el QR externo de su cuota (`emitirOrdenDeCobroDeCuota`) | Orden por el pendiente, sin comisión, con vencimiento. Una sola vigente por cuota: repetir devuelve la misma. La cuota se acredita solo con el aviso firmado de la pasarela; importe o moneda distintos quedan sin aplicar (CU-173) |
| 2d | Quien pidió pagar no recibió respuesta y pregunta con la misma clave (condición 194) | Si el pago existe, se le dice cómo está. Si no, la clave se cierra y el pedido demorado se rechaza con 409 `AP-CU00-06`: no hay pago (R-BIL-61). La app dice «No sabemos si tu pago salió» y ofrece «Comprobar el pago»: el primer minuto repite ese mismo pago; después, pregunta. Si no salió lo dice, y pagar de nuevo es otro pago |
| — | El participante paga de más | El excedente queda como saldo a favor, no se "pierde" |

## Postcondiciones

- La obligación refleja exactamente lo pagado, lo condonado y lo cubierto.
- La bolsa del grupo creció en el importe acreditado, con asiento espejo.

## Contrato · `openapi/aportes.yaml`

```ts
export const EntradaCU21 = z.object({
  claveIdempotencia: z.string().uuid(),
  obligacionId: z.string().uuid(),
  monto: MontoSchema,
  medio: z.enum(['SALDO','QR','TRANSFERENCIA']),
}).strict()

export const SalidaCU21 = z.object({
  pagoId: z.string().uuid().nullable(),
  ordenCobroId: z.string().uuid().nullable(),
  estado: z.enum(['PENDIENTE','PAGADO_PARCIAL','PAGADO','EN_VERIFICACION']),
  saldoPendiente: MontoSchema,
  qr: z.object({ payloadEmv: z.string() }).nullable(),
}).strict()

export const SalidaGenerarCU21 = z.object({         // POST /aportes/periodos/{periodoId}/obligaciones
  periodoId: z.string().uuid(), grupoId: z.string().uuid(), turno: z.number().int().min(1),
  fechaContractual: z.string().date(), fechaDeLiquidacion: z.string().date(),
  corridaPorNoHabil: z.boolean(), creadas: z.number().int().min(0),
  diasSalteados: z.array(z.object({ fecha: z.string().date(), motivo: z.string() })),
  obligaciones: z.array(z.object({
    obligacionId: z.string().uuid(), cupoId: z.string().uuid(), titularParticipanteId: z.string().uuid(),
    turno: z.number().int(), monto: MontoSchema, estado: z.string(),
    fechaContractual: z.string().date(), fechaDeLiquidacion: z.string().date(),
    finDeGracia: z.string().date(), esNueva: z.boolean(),
  })),
}).strict()

export const ErroresCU21 = {
  OBLIGACION_NO_VIGENTE: 'AP-CU21-01',
  MONTO_NO_COINCIDE: 'AP-CU21-02',
  SALDO_INSUFICIENTE: 'AP-CU21-03',
  PERIODO_CERRADO: 'AP-CU21-04',
  RECAUDO_INCONSISTENTE: 'AP-CU21-05',
  OBLIGACION_AJENA: 'AP-CU21-06',
  NO_VERIFICABLE: 'AP-CU21-07',
  PERIODO_NO_CONFIRMADO: 'AP-CU21-08',
  CALENDARIO_NO_DISPONIBLE: 'AP-CU21-09',
  LO_FIJA_EL_SERVIDOR: 'AP-CU21-10',
  OPERACION_RETIRADA: 'AP-CU21-11',
  COMISION_NO_DISPONIBLE: 'AP-CU21-12',
  CONFIRMACION_REQUERIDA: 'AP-CU21-13',
  CONFIRMACION_INVALIDA: 'AP-CU21-14',
  SALDO_NO_VERIFICABLE: 'AP-CU21-15',
  PAGO_AUTOMATICO_NO_DISPONIBLE: 'AP-CU21-16',
  GRUPO_POSTERIOR_A_LA_CLAVE: 'AP-CU21-17',
  PAGO_EN_PROCESO: 'AP-CU21-18',
  SALDO_COMPROMETIDO: 'AP-CU21-19',
  OBLIGACION_INEXISTENTE: 'AP-CU21-20',
  COBRO_POR_QR_NO_DISPONIBLE: 'AP-CU21-21',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `OBLIGACION_NO_VIGENTE` | Está anulada, condonada o ya saldada |
| `MONTO_NO_COINCIDE` | No coincide con lo esperado y el grupo no acepta parcial |
| `SALDO_INSUFICIENTE` | Paga con saldo y no le alcanza para el pendiente. Se comprueba antes de cobrar: no queda ningún pago |
| `SALDO_NO_VERIFICABLE` | (`AP-CU21-15`) `nucleo-financiero` no contesta cuánto tiene: no se cobra y se puede reintentar |
| `PERIODO_CERRADO` | El período ya se liquidó, o no está abierto al generar las obligaciones |
| `RECAUDO_INCONSISTENTE` | El período no tiene obligaciones, o mezcla monedas, al medir el recaudo |
| `OBLIGACION_AJENA` | La obligación no es de quien paga |
| `NO_VERIFICABLE` | `grupos` no contesta al verificar la obligación: se deniega. Repetir un pago propio con su misma clave no le pregunta: devuelve el original |
| `PERIODO_NO_CONFIRMADO` | `grupos` no confirma el período o sus cupos al generar las obligaciones |
| `CALENDARIO_NO_DISPONIBLE` | No hay calendario de feriados cargado para el año del vencimiento |
| `LO_FIJA_EL_SERVIDOR` | El cobro trajo un canal que no es el saldo, un recargo, un proveedor o `esManual`: los fija el servidor (F1.L1.M11). Ya no aplica a `cobrarAporte`, retirada (D28) |
| `OPERACION_RETIRADA` | (410, `AP-CU21-11`) `cobrarAporte` (`POST /aportes/obligaciones/{id}/pagos`) ya no existe: la app vieja debe actualizarse y pagar con `pagarCuotaConSaldo` (D28) |
| `COMISION_NO_DISPONIBLE` | (`AP-CU21-12`) Retirado: la cuota por QR ya no lleva comisión, así que la orden no consulta a `tarifas` |
| `CONFIRMACION_REQUERIDA` | (`AP-CU21-13`) Reservado para la confirmación con segundo factor; todavía no se emite |
| `CONFIRMACION_INVALIDA` | (`AP-CU21-14`) Reservado para la confirmación con segundo factor; todavía no se emite |
| `PAGO_AUTOMATICO_NO_DISPONIBLE` | (`AP-CU21-16`) Quiere encender el pago automático y todavía no cobra ninguna cuota, o la persona no firmó el reglamento |
| `GRUPO_POSTERIOR_A_LA_CLAVE` | (`AP-CU21-17`) Reservado para la espera tras recuperar la clave; todavía no se emite |
| `PAGO_EN_PROCESO` | (`AP-CU21-18`) Esa cuota ya tiene un pago con saldo esperando el débito: no se paga dos veces, ni con saldo ni por QR |
| `SALDO_COMPROMETIDO` | (`AP-CU21-19`) El saldo alcanza para esta cuota pero no también para otra que ya está en proceso |
| `OBLIGACION_INEXISTENTE` | (404, `AP-CU21-20`) Otro servicio pregunta por una obligación que no está. Solo ese código quiere decir «no existe»: un 404 sin él es «no contestó» y no da por saldada ninguna cuota |
| `COBRO_POR_QR_NO_DISPONIBLE` | (`AP-CU21-21`) La cuota por QR externo está apagada (`CUOTA_POR_QR_HABILITADO=false`, el valor por omisión) |

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `aplicarPagoAObligacion` | Distribuye el pago entre capital y recargo; puro |
| Átomo | `clasificarMora` | Días de atraso y su severidad según política |
| Molécula | `ObligacionRepositorio` | Toma la obligación para actualizar, con bloqueo |
| Molécula | `OrdenCobroRepositorio` | Emite la orden y su QR conciliable |
| Molécula | `ConciliacionRepositorio` | Cruce contra el extracto bancario |
| Organismo | `CU21CobrarAporte` | Transacción: pago, obligación, movimientos y asiento |
| Página | `POST /aportes` | Traduce y delega, sin lógica |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `aporte.confirmado` | Reputación, tablero del grupo y cancelación de recordatorios | `BILLETERA_OPERAR` |
| `aporte.vencido` | Recargo y, superado el umbral, incumplimiento | — |
| `aporte_compensado` | Aviso a la persona de que su aporte no se aplicó por falta de saldo. Trae `automatico` y `avisar`: de los intentos automáticos se avisa el primer fallo y el del último día de gracia; con `avisar` en `false` no se manda nada | — (consume `nucleo_financiero.aporte_no_aplicado`) |
| `aportes.recargo_generado` | Un aviso por recargo, con el importe en la app y el correo y no en el teléfono; si el recargo ya se quitó, no sale. `usuarioId` va vacío si no se sabe de quién es la cuota, y no se avisa. Pacto `aportes-notificaciones-recargo-generado` | — (trabajo diario) |
| `aportes.cuota_en_mora` | **P-16** (Pablo, 2026-12-03): cada cuota impaga pasa a `EN_MORA` (una vez) el día siguiente al fin de su gracia (trabajo diario, `disparador = VENCIMIENTO_DE_GRACIA`, R19-01) o al abrir un periodo posterior si ya estaba vencida (`APERTURA_DE_PERIODO`). Si un movimiento de saldo deja impaga una cuota con la gracia vencida (pago parcial `COBRO_PARCIAL`, reversa CU-14 `REVERSA_DE_APORTE`, reembolso CU-19 `REEMBOLSO`, compensación `COMPENSACION`), pasa a `EN_MORA` por el mismo punto (R19-07). Un solo aviso por cuota en toda su vida, aunque salga de la mora y vuelva a entrar. Este hecho abre el expediente de [[CU-25 Declarar el incumplimiento con descargo y evidencia]] en `garantia` (origen `AUTOMATICO_VENCIMIENTO`, con su plazo de descargo; R19-02). Pacto: `contratos/pactos/aportes-garantia-cuota-en-mora.json`. No sanciona ni toca importes | — (trabajo diario y `grupos.periodo_abierto`) |

> **Cómo se mueve el dinero (carril I).** `aportes` no escribe el libro (invariante 12): al acreditar emite
> `aportes.aporte_cobrado` (`pagoId`, `obligacionId`, `grupoId`, `participanteId`, `usuarioId`, `monto`, `moneda`, `canal`, `tipo` y, desde B-58, `grupoNombre` y `periodoNumero` cuando grupos los informa en la admisibilidad) por outbox y
> `nucleo-financiero` lo CONSUME (`ConsumoDeAportes`). Con canal `BILLETERA_MOVIL` debita la billetera del participante, acredita la
> del grupo (`APORTE_A_GRUPO`) y asienta DEBE 2.1.01 / HABER 2.1.02 en la misma transacción; el consumidor es idempotente por evento y
> por pago, y un rechazo (sin cuenta, sin saldo, moneda sin cuenta en el plan) no escribe nada ni marca el evento. Con saldo insuficiente (`AP-CU12-01`) el rechazo es
> DEFINITIVO: nucleo publica `nucleo_financiero.aporte_no_aplicado` y `aportes` compensa el pago (flujo alternativo 3b, `CU21CompensarAporte`).
> Siguen pendientes, sin inventarse: los canales distintos de `BILLETERA_MOVIL` (entran por la conciliación y su propio asiento) y los
> límites por concepto de [[CU-40 Evaluar límites antes de una operación]] sobre el aporte (decisión de Riesgos).

> **Cómo se mueve el dinero (carril I).** `aportes` no escribe el libro (invariante 12): al acreditar emite
> `aportes.aporte_cobrado` (`pagoId`, `obligacionId`, `grupoId`, `participanteId`, `usuarioId`, `monto`, `moneda`, `canal`, `tipo` y, desde B-58, `grupoNombre` y `periodoNumero` cuando grupos los informa en la admisibilidad) por outbox y
> `nucleo-financiero` lo CONSUME (`ConsumoDeAportes`). Con canal `BILLETERA_MOVIL` debita la billetera del participante, acredita la
> del grupo (`APORTE_A_GRUPO`) y asienta DEBE 2.1.01 / HABER 2.1.02 en la misma transacción; el consumidor es idempotente por evento y
> por pago, y un rechazo (sin cuenta, sin saldo, moneda sin cuenta en el plan) no escribe nada ni marca el evento. Queda como decisión
> pendiente cómo se compensa en `aportes` un aporte `PAGADO` que el libro no pudo aplicar.

## Interfaz

- **App:** *Mi aporte*: monto, fecha límite y un botón; con saldo es instantáneo.
- **Backoffice:** Estado de cobranza por grupo y período, con la brecha para completar la bolsa.

## Restricciones aplicables

`R-BIL-61` · `R-GRP-03` · `R-GRP-22` · `R-BIL-01` · `R-BIL-06` · `R-BIL-37` · `R-BIL-66` · `R-AUD-01` · `R-AUD-05` · `R-UIF-02`

## Evidencia que deja

[[obligacion_aporte]] · [[orden_cobro]] · [[pago]] · [[conciliacion]] ·
[[transaccion_billetera]] · [[asiento_contable]]

## Criterios de aceptación

```gherkin
Dado un aporte de Bs 500 pagado con saldo que nucleo-financiero no pudo aplicar por falta de saldo
Cuando aportes consume el aviso aporte_no_aplicado
Entonces el pago queda REVERSADO y la obligación vuelve a PENDIENTE con Bs 0 pagados

Dada una obligación de Bs 500 pendiente
Cuando el participante paga con saldo
Entonces monto_pagado es 500 y estado es PAGADO
Y la cuenta del grupo aumentó Bs 500

Dada una cuota de Bs 100 y saldo que alcanza
Cuando se paga
Entonces responde EN_PROCESO y sigue pendiente
Y recién con el débito queda PAGADO

Dada una cuota con pago automático, sin saldo y tres días de gracia
Cuando se intenta cada día hasta el último antes de la mora
Entonces se avisa solo el primer fallo y el del último día
Y después de la gracia no se intenta más

Dada una cuota con la gracia vencida y un pago en proceso
Cuando corre la mora
Entonces espera
Y si el débito no ocurre, primero se ve pendiente

Dada una obligación de Bs 100 pendiente
Cuando el participante paga la cuota con saldo sin decir el monto
Entonces se registra un pago de Bs 100 por BILLETERA_MOVIL con la referencia del servidor

Dada una obligación de Bs 100 con Bs 30 ya pagados
Cuando el participante paga la cuota con saldo
Entonces se registra un pago de Bs 70 y la obligación queda PAGADO

Dada una cuota ya pagada con saldo
Cuando la persona repite el pago con grupos y nucleo caídos
Entonces recibe el mismo pago y no se cobra otra vez

Dadas dos obligaciones con la misma clave de idempotencia
Cuando se acredita cada pago
Entonces cada obligación recibe un pago distinto

Dado un pago no conciliado con el extracto
Cuando se intenta cerrar el día
Entonces el cierre_diario no puede marcarse cuadrado

Dados dos grupos con topes distintos y la misma cuota vencida
Cuando corre el recargo diario
Entonces cada uno paga hasta su propio tope, a la tasa de siempre

Dado un grupo en dolares con la cuota vencida
Cuando corre el recargo diario
Entonces paga hasta su tope en dolares, o hasta el general leido en dolares

Dado un grupo que no fijo su tope
Cuando se inicia y corre el recargo diario
Entonces rige la politica general y no nace una politica del grupo

Dado un aporte vencido con política de mora
Cuando corre el proceso diario
Entonces se crea una obligación de tipo RECARGO_MORA con obligacion_origen_id

Dado un período abierto con tres cupos ocupados y un aporte de Bs 500
Cuando se generan las obligaciones del período
Entonces existe una obligación APORTE_PERIODICO por cupo con su titular, el turno, Bs 500 y estado PENDIENTE
Y el calendario las enumera sin duplicar

Dado un período cuyo vencimiento contractual cae en feriado
Cuando se generan las obligaciones del período
Entonces fecha_vencimiento es el siguiente día hábil y la fecha contractual queda explícita
Y el evento avisa al grupo del corrimiento

Dadas las obligaciones de un período ya generadas
Cuando se generan otra vez, también a la vez
Entonces no se crea ninguna obligación nueva ni un segundo evento

Dado que una persona genera a mano las obligaciones de un período
Cuando lo pide, aunque ya existan
Entonces la bitácora dice quién lo pidió, por qué y cuántas se crearon

Dado un pago a las 21:00 de La Paz del último día de gracia, que en UTC ya es el día siguiente
Cuando se acredita el pago parcial
Entonces la obligación no está vencida
Y a la medianoche de La Paz sí lo está

Dado un período con tres cuotas periódicas de Bs 500 y dos ya pagadas
Cuando se acredita la última
Entonces queda un único aviso periodo_recaudado COMPLETO del período, sin importes

Dado un período con una cuota pendiente
Cuando se acreditan las demás y la última se paga a medias
Entonces no queda ningún aviso periodo_recaudado

Dado el pago que completó el período
Cuando el mismo pago llega otra vez con la misma clave
Entonces sigue habiendo un solo aviso periodo_recaudado

Dado un período recaudado y avisado
Cuando una reversa devuelve una cuota a PENDIENTE
Entonces el aviso no se retracta y el recaudo vuelve a informar faltante
Y el nuevo pago de esa cuota avisa otra vez

Dado un período ya recaudado
Cuando se paga un recargo de mora del período
Entonces no queda otro aviso periodo_recaudado

Dadas las obligaciones generadas de un período con pagos acreditados y un extracto del banco
Cuando se concilia el lote
Entonces lo conciliado coincide con el recaudo confirmado del período
Y las diferencias quedan con su causa y su responsable, sin crear ni mover ningún pago

Dado un grupo iniciado con tres cupos ocupados y Bs 500 de aporte
Cuando llega grupos.grupo_iniciado
Entonces existe la obligación PENDIENTE de la cuota 1 de cada cupo
Y se emite un solo evento de generación

Dado el mismo evento entregado dos veces
Cuando se procesa la segunda
Entonces responde DUPLICADO sin crear obligaciones ni emitir nada

Dado un inicio re-emitido con otro id de evento
Cuando se procesa
Entonces la unicidad periodo + cupo deja cero obligaciones nuevas y no se emite otro evento

Dado un grupo con la cuota 1 abierta y un cupo que ya la pagó
Cuando grupos pregunta por la primera cuota
Entonces ese cupo está en pagados y los otros dos en pendientes, con el período de la cuota 1

Dado un grupo sin obligaciones
Cuando grupos pregunta por la primera cuota
Entonces las dos listas vienen vacías y no hay período

Dado un evento sin cupos
Cuando se procesa
Entonces se rechaza sin tocar la base ni marcarse consumido

Dado un cupo con aporte en cero
Cuando se procesa
Entonces se rechaza entero: ningún cupo queda con obligación

Dado un evento cuyo período no es el 1
Cuando se procesa
Entonces se rechaza: el inicio del grupo abre la cuota 1 y ninguna otra

Dado un período que se abre con tres cupos ocupados
Cuando aportes recibe el aviso de apertura del período
Entonces cada cupo tiene su obligación del período PENDIENTE por el aporte pactado
Y se avisa una sola vez que las obligaciones se generaron

Dado un aviso de apertura que llega dos veces
Cuando se procesa el segundo
Entonces no se crea ninguna obligación nueva ni se repite el aviso de generación

Dado un período cuyas obligaciones ya existen, aunque las haya creado otro camino
Cuando llega otro aviso de apertura del mismo período
Entonces no se crea ninguna obligación nueva ni se repite el aviso de generación

Dado un aviso de apertura de un período que no está abierto
Cuando se procesa
Entonces se rechaza por PERIODO_CERRADO sin crear obligaciones ni darlo por procesado

Dado un aviso de apertura sin cupos
Cuando se procesa
Entonces se rechaza sin crear obligaciones ni darlo por procesado

Dado un período con tres obligaciones vigentes y otro sin ninguna
Cuando grupos pregunta cuántas cuotas tiene cada período
Entonces recibe tres y cero, sin datos de personas ni importes

Dado el pago de la cuota del período 2 de un grupo que grupos informa con su nombre
Cuando aportes avisa que el aporte se cobró
Entonces el aviso trae el nombre del grupo y el número del período, además de lo que ya traía

Dado el pago de una cuota cuyo nombre de grupo y número de período grupos no informó
Cuando aportes avisa que el aporte se cobró
Entonces el aviso sale como antes, sin nombre de grupo ni número de período supuestos

Dado un período recaudado completo con un aporte de Bs 500 pagado con saldo
Cuando nucleo-financiero avisa que no lo pudo aplicar y se compensa
Entonces el recaudo que consulta entregas vuelve a informar faltante de Bs 500

Dado un grupo con todas las cuotas del periodo 1 pagadas
Cuando se abre el periodo 2
Entonces se generan sus cuotas y ninguna pasa a mora ni se avisa mora

Dado un grupo con una cuota del periodo 1 vencida e impaga
Cuando se abre el periodo 2
Entonces la apertura procede, esa cuota pasa a EN_MORA con su rastro y un aviso cuota_en_mora para el expediente, y las pagadas no cambian

Dado un grupo con todas las cuotas del periodo 1 vencidas e impagas
Cuando se abre el periodo 2
Entonces la apertura procede y las tres pasan a EN_MORA, cada una con un rastro y un aviso

Dado una cuota del periodo 1 pagada en parte y vencida
Cuando se abre el periodo 2
Entonces pasa a EN_MORA sin tocar ningun importe y el aviso lleva lo que falta

Dado un grupo CONFORMADO (sin turnos sorteados) cuyo periodo 2 llega abierto
Cuando aportes lo procesa
Entonces genera las cuotas y pasa a mora igual: aportes no ve el estado del grupo; frenarlo es de grupos (anotado en el REPORTE)

Dado una cuota del periodo 1 impaga cuya gracia vence HOY
Cuando se abre el periodo 2
Entonces sigue PENDIENTE: todavia no esta vencida

Dado una apertura ya procesada
Cuando el mismo aviso llega otra vez (reintento)
Entonces no cambia nada: ni otra cuota, ni otro rastro, ni otro aviso de mora

Dado una apertura ya procesada
Cuando el mismo periodo llega reabierto con otro id de evento
Entonces se procesa sin crear cuotas ni volver a pasar a mora ni avisar de nuevo

Dado dos aperturas del mismo periodo procesadas a la vez con distinto id
Cuando terminan
Entonces cada cuota impaga paso a mora UNA vez, con un rastro y un aviso, y el periodo 2 tiene una cuota por cupo

Dado otro grupo con una cuota vencida e impaga
Cuando se abre el periodo 2 de este grupo
Entonces la cuota del otro grupo no se toca

Dado una apertura del periodo 2 que llega sin cupos
Cuando se procesa
Entonces se rechaza entera: la cuota impaga del periodo 1 sigue PENDIENTE y no queda aviso de mora

Dado el calendario real de grupos (gracia 3 dias) y la cuota del periodo 1 impaga
Cuando se abre el periodo 2 el dia en que empieza y despues vence la gracia del 1
Entonces la apertura todavia no la toca y el vencimiento diario del dia siguiente a la gracia la pasa a EN_MORA una sola vez

Dado el ultimo periodo de un grupo con una cuota impaga y otra pagada
Cuando vence su gracia y no se abre ningun periodo mas
Entonces el vencimiento diario pasa la impaga a EN_MORA y la pagada no cambia

Dado dos corridas del vencimiento diario a la vez (dos replicas)
Cuando las dos ven la misma cuota vencida
Entonces pasa a EN_MORA una sola vez, con un rastro y un aviso

Dada una cuota del periodo 1 vencida e impaga
Cuando la mora falla DESPUES de su UPDATE dentro de la apertura del periodo 2
Entonces no queda ni la marca del evento, ni las cuotas del 2, ni la mora, ni el aviso

Dada una cuota vencida que se esta pagando (fila tomada por el pago)
Cuando la apertura del periodo 2 llega a la vez
Entonces espera, ve la cuota PAGADO y no la pasa a mora ni avisa

Dada una cuota vencida y PAGADA
Cuando la reversa CU-14 le quita el pago
Entonces queda EN_MORA con UN aviso cuota_en_mora y su rastro, y el vencimiento diario no emite otro

Dada una cuota vencida que el trabajo diario todavia no paso
Cuando entra un pago PARCIAL (CU-21)
Entonces queda EN_MORA con UN aviso y el vencimiento diario no emite otro

Dada una cuota vencida y PAGADA
Cuando se aprueba el reembolso CU-19 de ese pago
Entonces queda EN_MORA con UN aviso

Dada una cuota vencida y PAGADA
Cuando nucleo avisa que el aporte no se aplico (compensacion CU-21)
Entonces queda EN_MORA con UN aviso

Dada una cuota que el vencimiento diario ya paso a EN_MORA y aviso
Cuando se paga entera y despues se revierte el pago
Entonces vuelve a EN_MORA y sigue habiendo UN solo aviso

Dada una cuota vencida
Cuando entran dos pagos PARCIALES seguidos y despues corre el vencimiento
Entonces queda EN_MORA con UN solo aviso

Dada una cuota NO vencida
Cuando entra un pago parcial
Entonces queda PAGADO_PARCIAL y sin aviso (la gracia no termino)

Dada una cuota vencida
Cuando se paga entera
Entonces queda PAGADO y sin aviso

Dada una cuota vencida y PAGADA
Cuando la reversa CU-14 la deja impaga y el aviso no se puede publicar
Entonces se revierte todo (pago ACREDITADO, cuota PAGADO, sin marca, sin rastro, sin aviso) y el reintento sano deja EN_MORA con UN aviso

Dada una cuota vencida
Cuando un pago parcial la deja EN_MORA y el aviso no se puede publicar
Entonces no queda ni el pago, ni la mora, ni la marca, ni el aviso


Dado quien tiene una cuota que venció ayer y otra que vence hoy
Cuando se pregunta qué tiene vencido
Entonces figura la de ayer, aunque esté en gracia, y no la de hoy

Dado quien se retira con una cuota vencida y otra por vencer
Cuando aportes recibe su retiro
Entonces la vencida se sigue debiendo y la otra se anula sin caer en mora

Dado un período al que solo le falta la cuota de quien se retira
Cuando aportes recibe su retiro
Entonces el período queda recaudado y avisa una sola vez

Dado quien pagó una parte de la cuota y se retira
Cuando aportes recibe su retiro
Entonces la cuota queda en lo que pagó, y esa plata sigue contando en el recaudo

Dado un retiro que se procesa antes que la apertura del período
Cuando llega la apertura con esa persona adentro
Entonces su cuota nace anulada y las demás no

Dada una cuota de Bs 500 con Bs 200 pagados
Cuando otro servicio pregunta cuánto le falta aportar a esa persona
Entonces la respuesta es Bs 300, y no figura como deuda vencida

Dado quien se retira con una cuota cuyo pago espera el débito
Cuando aportes recibe su retiro
Entonces la cuota no se toca, y se anula sola si el pago se rechaza o queda pagada si se confirma

Dado un pago mandado que todavía no se debitó
Cuando otro servicio pregunta cómo viene esa persona
Entonces dice que hay uno en proceso, y resuelto deja de decirlo

Dada una cuenta suspendida o bloqueada
Cuando corre el recargo
Entonces la cuota vence sin recargo

Dada una cuenta suspendida antes del vencimiento y devuelta hoy
Cuando corre el recargo
Entonces ningún día de atraso cuenta todavía

Dada una cuenta que volvió hace unos días
Cuando corre el recargo dos veces
Entonces suma solo el atraso posterior, una sola vez

Dado un aviso de acceso ya anotado
Cuando llega repetido o llega tarde uno más viejo
Entonces se anota una vez y no pisa al más nuevo

Dado un recargo sumado después de volver
Cuando los avisos de la suspensión y de la vuelta llegan en orden o al revés
Entonces el recargo legítimo se conserva

Dadas dos suspensiones
Cuando llega tarde el aviso de la primera, ya cerrada, y después el de la segunda
Entonces solo la segunda anula el recargo de su tramo

Dados la suspensión y la vuelta que llegan atrasadas, en ese orden
Cuando se anota la vuelta
Entonces el recargo sumado después de volver se repone

Dado un recargo anulado que se repone
Cuando la vuelta llega atrasada y se repite
Entonces sale un solo aviso de reposición

Dado un recargo repuesto
Cuando otra suspensión lo vuelve a quitar
Entonces sale otro aviso, marcado como posterior a la reposición

Dado un recargo quitado por una suspensión
Cuando se acepta su descargo
Entonces no se cuenta una segunda anulación

Dado un recargo anulado cuya cuota ya no lo sostiene o cuyo atraso se desestimó
Cuando llega la vuelta atrasada
Entonces no se repone

Dado un recargo anulado antes de que existiera la reposición
Cuando llega la vuelta atrasada
Entonces queda como estaba

Dado un recargo ya sumado
Cuando llega tarde el aviso de que la cuenta estaba suspendida, y se repite
Entonces el recargo sin pagar se anula una sola vez y no vuelve mientras siga suspendida

Dado una cuota propia pendiente de Bs 100 con el cobro por QR encendido
Cuando su dueño pide el QR
Entonces recibe una orden por Bs 100 sin comisión y con vencimiento, y la cuota sigue pendiente

Dado una cuota con su orden vigente
Cuando se pide otra vez con la misma clave o con otra
Entonces se devuelve la misma orden con el mismo QR

Dado una cuota pendiente sin orden
Cuando llegan ocho pedidos a la vez con claves distintas
Entonces queda una sola orden

Dado una orden que ya venció
Cuando se vuelve a pedir
Entonces la misma clave la muestra EXPIRADA sin QR y otra clave emite una nueva

Dado una orden de cobro emitida por la cuota
Cuando la pasarela entrega dos veces el mismo aviso firmado
Entonces la cuota se acredita una sola vez

Dado una orden de cobro de Bs 100
Cuando llega un aviso firmado por Bs 99,99
Entonces no se acredita, queda sin aplicar y la orden sigue abierta

Dado quien no tiene sesión, permiso o sesión plena, o manda campos
Cuando pide el QR de una cuota
Entonces se rechaza y no se emite ninguna orden

Dado una cuota ajena, inexistente o que no se puede verificar
Cuando se pide su QR
Entonces se rechaza y no se emite ninguna orden

Dado un período cerrado o un pendiente que cambió
Cuando se pide el QR
Entonces se rechaza, y con una clave nueva la orden sale por lo que falta

Dado el cobro por QR apagado
Cuando alguien pide el QR de su cuota
Entonces se rechaza con AP-CU21-21 sin emitir nada

Dado una cuota con su orden viva
Cuando se intenta insertar una segunda orden viva
Entonces la base la rechaza

Dado una orden viva
Cuando la persona paga con saldo
Entonces la orden queda ANULADA junto con el pago en proceso

Dado una orden viva
Cuando el pago con saldo se rechaza
Entonces la orden sigue viva

Dado una orden viva
Cuando cambia lo que falta o la cuota deja de cobrarse
Entonces la orden se cierra

Dado una orden viva
Cuando la cuota pasa a mora sin cambiar lo que falta
Entonces la orden sigue viva

Dado una orden vencida que nadie marco
Cuando se emite otra
Entonces la vieja queda EXPIRADA y hay una sola viva

Dado una cuota pendiente
Cuando llegan a la vez el pago con saldo y el pedido del QR veinte veces
Entonces nunca queda un pago en proceso con un QR vivo

Dado una orden vencida de una cuota que se sigue debiendo
Cuando llega dos veces el aviso firmado
Entonces se acredita una sola vez

Dado una orden anulada y la cuota todavia debida por ese importe o mas
Cuando llega el aviso firmado
Entonces hoy se acredita

Dado una orden anulada por un pago con saldo en proceso
Cuando llega el aviso firmado
Entonces queda sin aplicar y no hay un segundo pago

Dado una orden anulada de una cuota ya pagada con saldo
Cuando llega el aviso firmado
Entonces queda sin aplicar y no se acredita dos veces

Dado dos QR de la misma cuota, el viejo anulado y el nuevo
Cuando se pagan los dos
Entonces uno se acredita y el otro queda sin aplicar

Dado una orden anulada de una cuota anulada
Cuando llega el aviso firmado
Entonces queda sin aplicar

Dado el cobro por QR encendido
Cuando la app lee la cuota
Entonces se ofrece solo con sesion plena

Dado el cobro por QR apagado
Cuando la app lee la cuota
Entonces el servidor no lo ofrece

Dado una orden emitida y un pago con saldo en proceso
Cuando se repite el pedido
Entonces AP-CU21-18

Dado una orden emitida y el periodo ya cerrado
Cuando se repite el pedido
Entonces AP-CU21-04

Dado una orden emitida y la cuota anulada con el mismo pendiente
Cuando se repite
Entonces AP-CU21-01
```

## Ver también

[[CU-173 Resolver un pago por QR sin aplicar]] · [[CU-12 Transferir saldo entre billeteras]] · [[CU-22 Liquidar y entregar el fondo]] · [[CU-51 Ejecutar el cierre diario]] · [[CU-59 Mantener el calendario de días no hábiles]] · [[CU-81 Programar recordatorios de aporte]] · [[CU-82 Procesar una respuesta entrante]] · [[CU-99 Dar de alta un proveedor de pago y enrutar el cobro]]
