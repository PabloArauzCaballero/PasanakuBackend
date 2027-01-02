---
tags:
  - caso-uso
  - modulo/08-garantia-incumplimiento-cobranza-y-sanciones
  - modulo/01-identidad-usuarios-y-seguridad
codigo: CU-27
criticidad: alta
actores: [Sistema, Cobranza, Oficial de cumplimiento, Usuario]
normas: [ASFI Consumidor Financiero, protección de datos, debido proceso]
---

# CU-27 — Restringir al deudor e incluirlo en la lista interna

> **Objetivo.** Que un deudor confirmado no siga entrando a grupos nuevos mientras
> no regularice, con una restricción proporcional, temporal y reversible — y que
> salir de la lista al pagar sea automático, no un favor que haya que pedir.

## Actores y disparador

- **Actor principal:** el sistema; **quien levanta** una restricción es cobranza o
  el oficial de cumplimiento, nunca quien la aplicó.
- **Disparadores:** incumplimiento `CONFIRMADO`; deuda vencida más allá del plazo de
  política; orden de autoridad; hallazgo de fraude confirmado.

## Precondiciones

1. Existe [[registro_incumplimiento]] confirmado o [[deuda_participante]] vencida.
2. Existe política vigente que define qué nivel de restricción corresponde a qué
   situación. **La restricción se aplica por regla escrita, no por criterio del
   operador de turno.**

## Flujo principal

1. Se crea [[lista_restriccion_interna]] con `usuario_id`, `registro_origen_id`,
   `motivo`, `nivel_restriccion`, `monto_adeudado` y `vigente_hasta`.
2. En paralelo se crean las [[restriccion_usuario]] concretas, que son las que el
   sistema realmente consulta, con `tipo`, `origen`, `referencia_origen_id`,
   `valor_limite` y vigencia:
   - `SIN_GRUPOS_NUEVOS` — no puede postular ni aceptar invitaciones;
   - `TOPE_DE_APORTE` — puede seguir, con `valor_limite` reducido;
   - `SIN_ORGANIZAR` — no puede crear ni administrar grupos;
   - `SOLO_LECTURA` — reservada a fraude confirmado u orden de autoridad.
3. **La restricción nunca alcanza el dinero propio**: el usuario siempre puede ver
   su saldo, recibir lo que le corresponde, pagar lo que debe y reclamar. Restringir
   la operatoria comercial es legítimo; retener el dinero de alguien porque debe en
   otro lado, no.
4. Se notifica al usuario con el motivo exacto, el monto que lo saca de la lista y
   **cómo pagarlo en un toque**. Una restricción que no explica cómo levantarla es
   una sanción encubierta.
5. Cada evaluación de ingreso a un grupo ([[CU-68 Postular a un grupo y ser emparejado]])
   y cada alta de organizador ([[CU-90 Postular a organizador y habilitarse]])
   consultan estas restricciones antes de decidir.
6. **Al saldarse la deuda**, en la misma transacción que acredita el último pago:
   - se escribe `retirado_en`, `retirado_por` y `motivo_retiro` en la lista;
   - se cierra la vigencia de las restricciones asociadas;
   - se emite `evento_dominio` `restriccion.levantada` y se notifica.
7. La fila **no se borra nunca** (`R-AUD-01`): queda el histórico de que estuvo
   restringido, cuánto y por qué, con su fecha de salida.

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 1a | El incumplimiento está en apelación | Se aplica el nivel mínimo mientras se resuelve; la apelación no es un permiso para seguir endeudándose, pero tampoco justifica el máximo |
| 2a | Ya existe restricción vigente del mismo tipo | Se actualiza el monto y la vigencia; no se acumulan dos restricciones idénticas |
| 4a | El usuario paga parcialmente | El nivel baja según la escalera de la política, pero no se levanta hasta el saldo cero |
| 6a | Prospera la apelación después del levantamiento | Se registra la revocación con motivo y **se compensa la reputación**; el histórico muestra que la restricción fue indebida |
| — | La deuda se castiga por incobrable | La restricción **sigue vigente**: castigar contablemente no es perdonar |
| — | Acuerdo de quita homologado | Se levanta al cumplirse el plan, no al firmarlo ([[plan_regularizacion]]) |
| — | Orden de autoridad | Se aplica `SOLO_LECTURA` por [[CU-17 Bloquear saldo por orden de autoridad]] y solo se levanta con otra orden |
| — | El usuario reclama la restricción | Va por [[CU-52 Atender un reclamo en plazo]]; la restricción sigue mientras se resuelve, y si el reclamo prospera se revierte con compensación |

## Levantamiento al pagar (criterio 3)

El abono que salda la deuda levanta la restricción en la misma transacción: `retirado_en`, `motivo_retiro`
(«CU-27: se acredito el ultimo pago de la deuda»), sin persona en `retirado_por` (el sistema), línea en el historial
del expediente y `garantia.restriccion_levantada` con `levantadaPor = SISTEMA`. Vale para la reposición, el sobrante
y la imputación de un pago; dos pagos a la vez se ordenan por persona y un evento repetido no abona ni avisa.

Restringir y levantar por pago van en fila por persona, no por expediente: dos expedientes no restringen a la vez y
restringir mientras se acredita el ultimo pago no deja restringido a quien ya no debe (un expediente de cobranza con su
deuda pagada y sin nada mas pendiente se rechaza con `AP-CU27-01`). La tabla no impide dos filas vigentes: el pago las
tolera, levanta las de cobranza y deja las demas; la consulta dice el nivel mas severo y solo promete que pagando se
levanta si todas son de cobranza.

El levantamiento a mano y el del expediente que se resuelve a favor de la persona **no** toman ese candado: cada uno es
una sola escritura condicionada a que la fila siga sin levantar (gana uno y sale un solo aviso) y solo quita filas; el del
expediente corre ademas con el candado de ese expediente, y pedir ahi el de la persona invertiria el orden
persona-expediente de CU-27, con riesgo de interbloqueo. Consecuencia: una restriccion pedida justo mientras Cobranza
levanta la anterior puede responder con la que se esta levantando, como si hubiera llegado antes que el levantamiento.

**No** se levanta: si la restricción no es de cobranza; con deuda viva, dada por perdida o sin confirmar; con otro
expediente abierto sin deuda registrada; ni con un pago que ya estaba revertido.

Abierto, sin regla escrita (a decidir por el dueño):

- Si el pago se revierte **después** de levantar, la deuda vuelve y la restricción no.
- Un atraso que el fondo no cubrió no tiene fila de deuda: pagar la cuota tarde no cierra el expediente y el
  levantamiento sigue siendo de Cobranza.

## Postcondiciones

- Ningún usuario restringido entra a un grupo nuevo mientras dure la causa.
- Ningún usuario queda restringido después de pagar, sin que nadie tenga que
  acordarse de sacarlo.

> **H3.S6.M1 · solo se restringe un incumplimiento FIRME** (regla 91.4, supuesto A1 *a confirmar con Pablo*): el plazo de descargo venció sin descargo, o el descargo fue rechazado y venció el plazo de apelación, o la apelación fue rechazada. Con un descargo sin resolver, una apelación abierta o el expediente cerrado a favor de la persona, el caso de uso rechaza con `AP-CU27-08 INCUMPLIMIENTO_NO_FIRME`. La deducción vive en `Firmeza` (función pura con el reloj por argumento).

## Contrato · `openapi/garantia.yaml`

```ts
export const EntradaCU27 = z.object({
  usuarioId: z.string().uuid(),
  origen:    z.enum(['INCUMPLIMIENTO','DEUDA_VENCIDA','FRAUDE','ORDEN_AUTORIDAD']),
  referenciaOrigenId: z.string().uuid(),
  nivelRestriccion:   z.enum(['LEVE','MODERADA','SEVERA']),
  montoAdeudado:      MontoSchema,
  vigenteHasta:       z.string().datetime().nullable(),
}).strict()

export const EntradaLevantarCU27 = z.object({
  listaId: z.string().uuid(),
  motivoRetiro: z.string().min(10).max(300),
}).strict()

export const SalidaCU27 = z.object({
  listaId: z.string().uuid(),
  restricciones: z.array(z.object({
    tipo: z.enum(['SIN_GRUPOS_NUEVOS','TOPE_DE_APORTE','SIN_ORGANIZAR','SOLO_LECTURA']),
    valorLimite: MontoSchema.nullable(),
    vigenteHasta: z.string().datetime().nullable(),
  })),
  montoParaLevantar: MontoSchema,
  puedeOperarSuSaldo: z.literal(true),
}).strict()

export const ErroresCU27 = {
  SIN_CAUSA_VIGENTE:     'AP-CU27-01',
  RESTRICCION_DUPLICADA: 'AP-CU27-02',
  DEUDA_NO_SALDADA:      'AP-CU27-03',
  MISMO_OPERADOR:        'AP-CU27-04',
  NIVEL_DESPROPORCIONADO:'AP-CU27-05',
  APLICA_EL_RESTRINGIDO: 'AP-CU27-06',
  RECLAMO_EN_CURSO:       'AP-CU27-07',
  INCUMPLIMIENTO_NO_FIRME:'AP-CU27-08',
  RECLAMO_SIN_CONFIRMAR:  'AP-CU27-09',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `SIN_CAUSA_VIGENTE` | No hay incumplimiento confirmado, deuda vencida ni orden que la sustente |
| `RESTRICCION_DUPLICADA` | Ya existe una vigente del mismo tipo y origen |
| `DEUDA_NO_SALDADA` | Se intenta levantar con saldo pendiente |
| `MISMO_OPERADOR` | Quien levanta es quien aplicó (`R-SEG-04`) |
| `NIVEL_DESPROPORCIONADO` | El nivel pedido excede el que la política asigna a esa causa |
| `APLICA_EL_RESTRINGIDO` | Quien aplica la restriccion es el propio restringido (`R-SEG-04`) |
| `RECLAMO_EN_CURSO` | La persona tiene un reclamo que frena la deuda ejecutable: una restriccion no queda firme sobre una deuda en reclamo (H13.S1.M6, regla 91.4). `garantia` pregunta con su cuenta de servicio (`RECLAMO_FRENO_LEER`) y recibe solo sí o no |
| `INCUMPLIMIENTO_NO_FIRME` | (422, `AP-CU27-08`) El expediente sigue en plazo de descargo o apelación: no se sanciona antes de que esté FIRME |
| `RECLAMO_SIN_CONFIRMAR` | (503, `AP-CU27-09`) `cumplimiento` no contestó algo entendible: no se sabe si hay un reclamo. No se aplica la restricción y se puede reintentar |

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `nivelSegunPolitica(causa, monto, antiguedad)` | Traduce la situación al nivel que corresponde; puro |
| Átomo | `restriccionesDe(nivel)` | Expande el nivel en las restricciones concretas; puro |
| Molécula | `ListaRestriccionRepositorio` · `RestriccionUsuarioRepositorio` | Persistencia y consulta de vigentes |
| Molécula | `EvaluadorDeRestricciones` | Responde "¿puede hacer X?" con el motivo, para que la interfaz lo explique |
| Organismo | `CU27AplicarRestriccion` · `CU27LevantarRestriccion` | Transacción: lista, restricciones, notificación y evento |
| Página | `POST /restricciones` · `DELETE /restricciones/:id` | Traduce y delega |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `restriccion.aplicada` (`garantia.usuario_restringido`) | Aviso por la app, el teléfono y el correo: quedó limitada, hasta cuándo y que pagar sigue abierto. Ni el motivo escrito ni el monto van en el aviso: se ven en la app, en «Tus casos». Pacto `garantia-notificaciones-usuario-restringido` | `COBRANZA_GESTIONAR` |
| `restriccion.levantada` (`garantia.restriccion_levantada`) | Aviso y rehabilitación inmediata. Si llega antes que el de restringida, ese ya no sale. Pacto `garantia-notificaciones-restriccion-levantada` | Automático al saldar, o `COBRANZA_GESTIONAR` |
| — | Trabajo diario que vence restricciones cumplidas y revisa saldos cero | — |

## Interfaz

- **App:** aviso persistente pero no bloqueante con el motivo, el monto y el botón
  de pago. Al intentar postular a un grupo, el mensaje dice **por qué** no puede y
  **qué** lo habilita, no un "no disponible" seco.
- **Backoffice:** lista interna con antigüedad, monto y causa, y el botón de
  levantamiento con doble firma.

## Restricciones aplicables

`R-SEG-03` · `R-SEG-04` · `R-AUD-01` · `R-AUD-04` · `R-GAR-05` · `R-CON-05`

## Evidencia que deja

[[lista_restriccion_interna]] · [[restriccion_usuario]] ·
[[registro_incumplimiento]] · [[deuda_participante]] · [[bitacora_evento]] ·
`evento_dominio`

## Criterios de aceptación

```gherkin
Dado un incumplimiento confirmado con deuda de Bs 800
Cuando se aplica la restricción
Entonces existe una restriccion_usuario de tipo SIN_GRUPOS_NUEVOS vigente
Y el usuario sigue pudiendo consultar y retirar su propio saldo

Dado un usuario restringido
Cuando intenta postular a un grupo
Entonces la postulación se rechaza indicando el motivo y el monto que la levanta

Dado un usuario restringido que paga la totalidad de su deuda
Cuando se acredita el último pago
Entonces la lista queda con retirado_en y motivo_retiro en la misma transacción
Y sus restricciones dejan de estar vigentes

Dada una deuda castigada por incobrable
Cuando corre el proceso de castigo
Entonces la restricción sigue vigente

# Lo que levanta la restriccion, por moneda (B-10, reglas 91.1.2 y 91.1.5)
Dado un restringido con dos deudas vivas en BOB
Entonces moneda BOB y porMoneda con la suma

Dado un restringido con deuda viva solo en USD
Entonces moneda USD: la moneda sale de la fila

Dado un restringido con deudas vivas en BOB y en USD
Entonces moneda vacia, montoQueLaLevanta null y una suma correcta por moneda; la deuda PAGADA no cuenta

Dado un restringido sin deudas vivas
Entonces moneda vacia, porMoneda vacio y monto cero

Dado un usuario con deuda viva pero sin restriccion vigente
Entonces no vigente y porMoneda vacio

Dado un incumplimiento sin descargo
Cuando el reloj pasa del plazo de descargo vigente al plazo vencido
Entonces no se restringe antes de vencer y sí después

Dado un descargo presentado y sin resolver
Cuando pasa el plazo de descargo
Entonces no se restringe a nadie

Dado un descargo rechazado
Cuando el reloj pasa del plazo de apelación vigente al plazo vencido
Entonces no se restringe antes de vencer y sí después

Dado un descargo rechazado y apelado
Cuando pasan todos los plazos con la apelación abierta
Entonces no se restringe a nadie

Dada una apelación aceptada por otra persona
Cuando se intenta restringir
Entonces el expediente queda subsanado y no se restringe nunca

Dada una apelación rechazada por otra persona
Cuando se restringe al deudor
Entonces la restricción se crea y la sanción queda firme con su fecha

# Levantar desde la pantalla de Cobranza (decision del dueño, 2027-01-01)
Dada una restricción vigente por una deuda
Cuando Cobranza la levanta con un motivo
Entonces queda levantada a su nombre y deja de listarse

Dada una restricción fuera del alcance de cobranza
Cuando Cobranza pide levantarla
Entonces no se lista y responde igual que una inexistente

Dada una restricción propia
Cuando la persona con permiso de cobranza la consulta o pide levantarla
Entonces no la ve ni la levanta

Dado un restringido cuya deuda sigue viva
Cuando se consulta
Entonces el importe figura en la lista y en lo que ve la persona

Dado un restringido con la deuda castigada
Cuando se consulta
Entonces figura como dada por perdida y no como sin deuda

Dado un restringido sin fila de deuda
Cuando se consulta
Entonces debe el monto involucrado del expediente

Dado un restringido sin fila de deuda y con el expediente cerrado
Cuando se consulta
Entonces el importe queda sin confirmar

Dado un restringido con la deuda pagada
Cuando se consulta
Entonces consta que no debe

Dada una restricción ya vencida
Cuando Cobranza pide levantarla
Entonces no la levanta ni avisa un levantamiento

Dado un restringido con su deuda pagada y otro expediente abierto
Cuando se consulta
Entonces no consta que no debe

Dado un restringido con deuda viva y otro expediente abierto
Cuando se consulta
Entonces el otro no se omite

Dado un restringido que pagar no levanta
Cuando consulta
Entonces ve su deuda sin la promesa de que pagando se levanta

Dado un restringido que paga una parte de su deuda
Cuando después completa el saldo y el evento del último pago llega dos veces
Entonces se levanta recién al completar y sale un solo aviso

Dado un restringido con dos deudas vivas
Cuando los dos últimos pagos se acreditan a la vez
Entonces se levanta exactamente una vez

Dado un restringido con otra deuda viva u otro expediente abierto
Cuando paga una de sus deudas
Entonces sigue restringido

Dado un pago de la deuda revertido
Cuando la reversa llega antes o después del abono
Entonces antes no levanta, y después la deuda vuelve sin restricción nueva

Dado un usuario restringido
Cuando Cobranza levanta la restricción a mano con un motivo
Entonces queda quién y por qué, y deja de estar restringido

Dado un restringido con dos restricciones vigentes por deuda
Cuando paga todo
Entonces el pago entra y se levantan las dos

Dado un restringido que además tiene una restricción de otro origen
Cuando paga todo
Entonces el pago entra, se levanta solo la de su deuda y la otra sigue

Dado un restringido con una deuda castigada
Cuando paga la otra
Entonces sigue restringido

Dado un restringido con un importe sin confirmar
Cuando paga la deuda registrada
Entonces sigue restringido

Dada una deuda ya pagada
Cuando se intenta restringir
Entonces se rechaza y no queda restricción

Dado un deudor sin restricción
Cuando se lo restringe mientras se acredita su último pago
Entonces no queda restringido

Dado un deudor con dos expedientes firmes
Cuando se lo restringe por los dos a la vez
Entonces queda una sola restricción vigente

Dado un restringido
Cuando se lo levanta a mano mientras se acredita su último pago
Entonces el pago entra y se levanta una sola vez

Dado un restringido con dos restricciones vigentes
Cuando se pregunta qué puede hacer
Entonces se le niega sin fallar y al pagar todo vuelve a poder

Dado dos restricciones de distinto nivel
Cuando la más severa es la más antigua o la más nueva
Entonces se informa siempre la más severa

Dado una restricción de un expediente que no es de cobranza
Cuando la persona paga toda su deuda
Entonces sigue restringida y pagar no se promete como salida

Dado un expediente que no es de cobranza con la deuda ya pagada
Cuando se restringe
Entonces la restricción se aplica

Dado el último pago sin confirmar
Cuando se intenta restringir
Entonces la restricción espera, ve la deuda pagada y no se aplica

Dado una restricción sin confirmar
Cuando se restringe por otro expediente de la misma persona
Entonces la segunda espera y devuelve la que ya hay

Dado el pago de una deuda sin confirmar
Cuando se acredita el de la otra
Entonces el segundo espera y la restricción se levanta una sola vez
```

## Ver también

[[CU-17 Bloquear saldo por orden de autoridad]] · [[CU-25 Declarar el incumplimiento con descargo y evidencia]] · [[CU-26 Ejecutar el aval y subrogar la deuda]] · [[CU-52 Atender un reclamo en plazo]] · [[CU-68 Postular a un grupo y ser emparejado]] · [[CU-97 Anticipar el riesgo con alertas tempranas]] · [[CU-134 Directorio y ficha del participante, y suspensión o bloqueo de su cuenta por seguridad con debido proceso]]
