---
tags:
  - caso-uso
  - modulo/02-grupos-cupos-turnos-y-gobernanza
codigo: CU-65
criticidad: media
actores: [Participante, Grupo, Organizador]
normas: [Consumidor financiero, gobernanza del grupo]
---

# CU-65 — Retirarse de un grupo

> **Objetivo.** Que irse sea posible y ordenado. Un pasanaku no es una prisión,
> pero tampoco una suscripción que se cancela: **lo que ya se recibió se devuelve y
> lo que se aportó se liquida**, y el grupo tiene que poder seguir.

## Actores y disparador

- **Actor principal:** participante.
- **Actores secundarios:** el grupo (aprueba si el reglamento lo exige).
- **Disparador:** solicitud desde la app.

## Precondiciones

1. El [[participante]] está `ACTIVO`.
2. El grupo está `EN_CURSO` (si está `CONFORMADO` y no arrancó, el retiro es
   simple: se libera el cupo y no hay nada que liquidar).

## Flujo principal

1. Se crea [[solicitud_retiro]] con `motivo` y estado `PENDIENTE`.
2. El sistema calcula la **posición del participante**, que es la pregunta que
   define todo:
   - **ya cobró su turno** → debe al grupo los aportes restantes del ciclo:
     posición deudora;
   - **no cobró** → el grupo le debe lo aportado, neto de deuda y recargos:
     posición acreedora.
3. Se muestra el número exacto antes de confirmar, con el desglose línea por línea.
4. Según la posición y el reglamento:
   - **acreedora y hay reemplazo disponible** → [[CU-64 Traspasar un cupo]];
   - **acreedora sin reemplazo** → se liquida al cierre del ciclo, no antes: sacar
     plata de la bolsa a mitad de camino perjudica a los que faltan cobrar;
   - **deudora** → se exige plan de pago o garantía antes de aceptar el retiro.
5. Aprobado, **en la misma transacción**:
   - el participante pasa a `RETIRADO` con `motivo_salida` y `fecha_salida`;
   - el cupo queda `LIBRE` o se traspasa;
   - se crea [[liquidacion_participante]] con el detalle;
   - se registra [[evento_reputacion]] según cómo se fue;
   - se emite `evento_dominio` `participante.retirado`.

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 4a | Posición deudora y no acepta plan de pago | El retiro no se aprueba; sigue como participante con sus obligaciones, y si no paga entra el circuito de [[CU-23 Cubrir un incumplimiento con el fondo]] |
| 4b | El grupo rechaza el retiro | Puede insistir una vez; el reglamento define si el retiro unilateral es posible |
| 2a | El grupo no arrancó | Retiro inmediato: se libera el cupo, se devuelve lo aportado íntegro y no hay evento de reputación negativo |
| — | Retiro por fuerza mayor documentada | El grupo puede condonar por [[acuerdo]]; queda registrado el motivo |
| — | El participante deja de responder | No es retiro: es incumplimiento. Va por [[CU-66 Reemplazar a un participante moroso]] |

## Postcondiciones

- La posición económica quedó liquidada o formalizada como deuda con plan.
- El cupo está libre, traspasado o en reemplazo: el grupo puede continuar.

## Contrato · `openapi/grupos.yaml`

`GET /grupos/{grupoId}/retiros/previa` (`consultarPreviaDeRetiro`): cuánto se le devolvería y desde cuándo, antes de pedirlo. No escribe nada.

`GET /grupos/mis-retiros` (`listarMisRetirosDeGrupos`): qué pasa con lo que aportó quien se fue y desde cuándo puede esperarlo.

```ts
export const EntradaCU65 = z.object({
  claveIdempotencia: z.string().uuid(),
  participanteId:    z.string().uuid(),
  motivo:            z.string().min(10).max(400),
  aceptaPlanDePago:  z.boolean().default(false),
}).strict()

export const SalidaCU65 = z.object({
  solicitudId: z.string().uuid(),
  posicion:    z.enum(['ACREEDORA','DEUDORA','NEUTRA']),
  montoNeto:   MontoSchema,
  desglose:    z.array(z.object({ concepto: z.string(), monto: MontoSchema })),
  momentoDeLiquidacion: z.enum(['INMEDIATO','AL_CIERRE_DEL_CICLO']),
  estado:      z.enum(['PENDIENTE','APROBADA','RECHAZADA','EJECUTADA']),
}).strict()

export const ErroresCU65 = {
  PARTICIPANTE_NO_ACTIVO:  'AP-CU65-01',
  POSICION_DEUDORA_SIN_PLAN:'AP-CU65-02',
  RETIRO_RECHAZADO_POR_GRUPO:'AP-CU65-03',
  TURNO_EN_CURSO:          'AP-CU65-04',
  CUOTAS_POR_CONFIRMAR:    'AP-CU65-05',
  CUOTA_VENCIDA:           'AP-CU65-06',
  CUOTAS_NO_DISPONIBLES:   'AP-CU65-07',
  CUENTA_CAMBIO:           'AP-CU65-08',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `PARTICIPANTE_NO_ACTIVO` | Ya está retirado, expulsado o el cupo cambió de manos |
| `POSICION_DEUDORA_SIN_PLAN` | Cobró su turno y quiere irse sin plan de pago ni garantía |
| `RETIRO_RECHAZADO_POR_GRUPO` | El acuerdo requerido por el reglamento fue rechazado |
| `TURNO_EN_CURSO` | El período de su turno está abierto y todavía no se entregó: hasta saber si cobró no se sabe si le deben o si debe |
| `CUOTAS_POR_CONFIRMAR` | Hay un período abierto cuyas cuotas aportes todavía no confirmó: no figuran en lo que debe. La confirmación corre cada hora |
| `CUOTA_VENCIDA` | Todavía no cobró y tiene una cuota cuya fecha ya pasó, en mora o en gracia. Dice cuánto. Pagándola puede salir |
| `CUENTA_CAMBIO` | Lo que se le devolvería ya no es lo que vio antes de confirmar: se le muestra de nuevo y vuelve a decidir |
| `CUOTAS_NO_DISPONIBLES` | `aportes` no respondió (503): no se sabe qué debe y no se retira a nadie |

**Cómo se sabe quién cobró y si el grupo arrancó (2026-12-25).** `entregas.turno_entregado` marca el turno `COBRADO` y el período
`LIQUIDADO`. Un grupo arrancó cuando alguno de sus períodos abrió; el nombre de su estado no alcanza, porque iniciar lo deja
`CONFORMADO`. A quien ya cobró se le cuentan también las cuotas de los períodos que todavía no abrieron. El período de un turno
cuyo dueño se retiró cierra sin entrega al pasar su fecha, y el grupo puede terminar. Lo que los demás pagan en ese período queda en la billetera
del grupo: `entregas` le pregunta a `grupos` si el turno tiene dueño antes de fondear y otra vez antes de ordenar el pago.

**Si el banco devuelve el pago (2026-12-25).** `entregas.turno_devuelto` vuelve el turno a pendiente y su período a abierto: el grupo no
termina hasta que se pague de nuevo. Los dos avisos pueden llegar al revés; decide la fecha. Quien se había ido **antes** de cobrar vuelve
a esperar lo que aportó. Quien cobró, pagó todas sus cuotas y **después** se fue sigue siendo el dueño de ese turno, y se le paga otra vez.

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `calcularPosicionDeSalida(aportes, cobros, deuda, recargos)` | El número y su desglose; puro, con pruebas de propiedad sobre el cuadre |
| Molécula | `LiquidacionRepositorio` · `ParticipanteRepositorio` | |
| Organismo | `CU65RetirarParticipante` | Transacción y liquidación |
| Página | `POST /participantes/:id/retiro` | |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `retiro.solicitado` | Notificación al grupo y al organizador | `PARTICIPANTE` |
| `participante.retirado` | Liquidación programada al cierre del ciclo si corresponde | `GRUPO_ADMINISTRAR` |

## Interfaz

- **App:** *Mi grupo → Salir*: muestra la posición y el desglose **antes** de
  confirmar, nunca después.
- **Backoffice:** cola de retiros por aprobar, con la posición calculada.

## Restricciones aplicables

`R-GRP-11` · `R-GRP-12` · `R-AUD-05`

## Evidencia que deja

[[solicitud_retiro]] · [[liquidacion_participante]] · [[participante]] ·
[[evento_reputacion]] · [[asiento_contable]] de la liquidación

## Criterios de aceptación

```gherkin
Dado un participante que aún no cobró y aportó Bs 1.500 sin deuda
Cuando solicita el retiro
Entonces la posición es ACREEDORA por Bs 1.500
Y el momento de liquidación es AL_CIERRE_DEL_CICLO

Dado un participante que ya cobró su turno y todavía debe aportes
Cuando solicita el retiro
Entonces se rechaza con AP-CU65-02 y su estado no cambia

Dado un participante que ya cobró su turno y no debe nada
Cuando solicita el retiro
Entonces se retira al instante, sin esperar el cierre

Dado quien ya cobró en un grupo a mitad de ciclo
Cuando pide su retiro
Entonces se rechaza con lo que le falta aportar, contando los períodos que todavía no abrieron

Dado quien se retira a mitad de ciclo sin haber cobrado
Cuando pasa la fecha de su turno
Entonces el período cierra sin entrega, el grupo termina y recién ahí se anuncia lo suyo

Dado un grupo de tres con sus tres entregas confirmadas
Cuando corre el cierre
Entonces los turnos quedan COBRADO, los períodos LIQUIDADO y el grupo termina una sola vez

Dado un período ya entregado al que le falta una cuota atrasada
Cuando se pregunta si admite el pago
Entonces lo admite, y uno cancelado no

Dado un grupo que todavía no arrancó
Cuando un participante se retira
Entonces el cupo queda LIBRE y se le devuelve lo aportado íntegro, al instante

Dado un período abierto cuyas cuotas aportes todavía no confirmó
Cuando alguien pide su retiro
Entonces espera con AP-CU65-05, y confirmadas las cuotas se resuelve

Dado un turno cuyo dueño se retiró
Cuando otro servicio pregunta de quién es
Entonces grupos contesta que de nadie, y con dueño lo nombra

Dado quien se retiró y terminó cobrando su turno
Cuando el grupo termina
Entonces no se le anuncia además la devolución

Dado alguien que se retira con plata a favor
Cuando mira sus retiros
Entonces ve que espera al cierre, cuánto y desde cuándo, y nadie más lo ve

Dado un grupo que termina con alguien retirado
Cuando corre el aviso del reparto
Entonces sale una sola vez, con la bolsa completa, los turnos cobrados y quien se fue

Dado un grupo que termina sin que nadie se vaya
Cuando corre el aviso del reparto
Entonces no lleva retirados

Dado quien piensa en retirarse
Cuando pregunta cómo quedaría
Entonces ve cuánto se le devolvería y desde cuándo, sigue en el grupo, y al pedirlo recibe esa misma cuenta

Dado quien confirma su retiro con una cuenta que ya cambió
Cuando lo pide
Entonces se rechaza con AP-CU65-08 y sigue en el grupo, y con la cuenta de ahora puede irse

Dado quien tiene una cuota vencida, aunque esté en su plazo de gracia
Cuando pide retirarse
Entonces se rechaza con el importe que debe, sigue en el grupo con su cupo y, al pagarla, puede irse

Dado quien mandó a pagar una cuota que todavía no se debitó
Cuando pregunta cómo quedaría o pide su retiro
Entonces espera con AP-CU65-05 y sigue en el grupo

Dado alguien que se fue sin nada a favor
Cuando el grupo termina
Entonces el aviso también lo nombra, y el libro dice si se le debe algo

Dado un turno pagado que el banco devolvió
Cuando llega el aviso
Entonces vuelve a estar pendiente y el grupo no termina hasta que se paga de nuevo

Dado quien se fue sin haber cobrado y a quien igual se le pagó
Cuando el banco devuelve ese pago
Entonces al cerrar el ciclo se le anuncia lo que aportó, una sola vez

Dado quien cobró, pagó todo y se fue
Cuando el banco devuelve su pago
Entonces el turno sigue siendo suyo y el grupo espera a que se le pague de nuevo

Dado quien se fue sin cobrar y a quien igual se le pagó
Cuando el banco devuelve ese pago y el grupo termina
Entonces el aviso dice que no se hace de nuevo y nombra a quien se fue, como en el pacto

Dado un grupo que ya avisó su cierre
Cuando el banco devuelve el pago de quien se había ido
Entonces sale otro aviso con esa entrega, una sola vez

Dado un pago devuelto de quien todavía lo tiene que cobrar, siga en el grupo o se haya ido después de cobrar
Cuando el grupo avisa su cierre
Entonces sigue en la lista de turnos y no se le devuelve además lo que aportó

Dado quien se fue sin haber cobrado, le haya quedado algo a favor, nada o una deuda
Cuando el banco devuelve lo que igual se le pagó
Entonces el turno no es suyo, el grupo termina y su plata entra al reparto

Dado quien cobró y después se fue, sin deuda o con ella
Cuando el banco devuelve su pago una vez y otra
Entonces el turno sigue siendo suyo y el grupo lo espera

Dado quien cobró y después se fue, sin el dato guardado
Cuando su pago nuevo llega antes que la devolución del anterior
Entonces no se olvida que ya había cobrado, y si vuelve también el nuevo el turno sigue siendo suyo

Dado un retiro de antes del que no se puede saber si ya había cobrado
Cuando el banco devuelve su pago
Entonces no se paga, no se anula ni se reparte, queda contado y sigue cuando una persona lo aclara

Dado un pago devuelto que no se sabe de quién es
Cuando corre la alarma
Entonces cuenta el grupo con la misma regla que lo frena, y desde cuándo, sin decir cuál ni quién

Dado un aviso de cierre que recibió una versión anterior
Cuando se pide volver a mandar los de antes de un momento
Entonces sale uno más con lo mismo, una sola vez, y uno futuro espera
```

## Ver también

[[CU-29 Devolver los aportes del fondo de garantía]] · [[CU-64 Traspasar un cupo]] · [[CU-66 Reemplazar a un participante moroso]] · [[CU-67 Disolver el grupo anticipadamente]] · [[CU-215 Repartir lo que queda al terminar el grupo]]
