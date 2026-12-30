---
tags:
  - caso-uso
  - modulo/03-aportes-pagos-qr-y-conciliacion
  - modulo/10-billetera-custodia-y-dinero-electronico
codigo: CU-19
criticidad: alta
actores: [Usuario, Soporte, Supervisor, Proveedor de pago]
normas: [ASFI Consumidor Financiero, reglas de marca y contracargo, contabilidad]
---

# CU-19 — Reembolsar un pago y atender una disputa desde la pasarela

> **Objetivo.** Que un pago que no debió entrar vuelva por donde vino, con asiento y
> evidencia; y que un contracargo del emisor se responda dentro del plazo con la
> prueba que ya teníamos guardada, en vez de improvisarla.

## Actores y disparador

- **Actor principal:** soporte, con autorización de supervisor por encima del monto
  que fija la política.
- **Disparadores:** pago duplicado; cobro por monto equivocado; reclamo procedente
  ([[CU-52 Atender un reclamo en plazo]]); aviso de disputa del proveedor.

## Precondiciones

1. Existe [[pago]] acreditado y conciliado ([[conciliacion]]).
2. El [[proveedor_pago]] soporta reembolso, o existe procedimiento manual con
   evidencia.
3. Quien aprueba no es quien solicitó (`R-SEG-04`), ni quien pagó la cuota o es su titular (`R-BIL-57`).

## Flujo principal

1. Se crea [[reembolso]] con `pago_id`, `monto`, `motivo` —`DUPLICADO`,
   `MONTO_ERRONEO`, `NO_RECONOCIDO`, `SERVICIO_NO_PRESTADO`—, `solicitado_por` y
   estado `SOLICITADO`. **El monto nunca supera lo pagado ni lo ya reembolsado**.
2. El supervisor aprueba (`aprobado_por`). Sin esa firma el reembolso no sale.
3. **En la misma transacción** que ejecuta:
   - se debita la cuenta que recibió el dinero, con `clave_idempotencia` derivada
     del `reembolso.id`;
   - si el pago saldaba una [[obligacion_aporte]], la obligación **vuelve a quedar
     pendiente** por ese importe: reembolsar no es condonar;
   - se registra el [[asiento_contable]] espejo;
   - se emite `evento_dominio` `pago.reembolsado`.
4. Se llama al proveedor con la referencia original. La respuesta queda en
   `referencia_proveedor` y `fecha_ejecucion`. El estado sigue el ciclo
   `SOLICITADO → APROBADO → ENVIADO → ACREDITADO`, y **el dinero no se da por
   devuelto hasta el acuse**.
5. Si la comisión ya se había devengado y facturado, se encadena
   [[CU-33 Devolver comisión y emitir nota de crédito]]: la nota de crédito y el
   reembolso son dos hechos distintos y ambos tienen que ocurrir.
6. **Disputa entrante.** Cuando el proveedor avisa un contracargo se crea
   [[disputa_pago]] con `tipo`, `monto_disputado`, `evidencias` y
   **`fecha_limite_respuesta` calculada y guardada al recibirla**, que es el plazo
   que manda y que casi siempre es corto.
7. Se arma el descargo con lo que el sistema ya tiene: [[orden_cobro]], [[qr_cobro]],
   [[intento_pago]], acuses de [[evento_entrega_mensaje]], sesión y aparato desde el
   que se operó. Se envía y se espera el veredicto.
8. Resuelta la disputa:
   - **a favor nuestro** → se cierra y el saldo se libera;
   - **en contra** → el importe se debita, se registra el asiento de pérdida y se
     abre [[evento_riesgo_operativo]] ([[CU-54 Registrar un evento de riesgo operativo]]).

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 1a | Se pide reembolsar más de lo pagado | Rechazo `MONTO_EXCEDE_PAGO`; el acumulado de reembolsos previos también cuenta |
| 2c | La persona del cargo no lo aprueba | Lo rechaza con su motivo: queda `RECHAZADO`, no se mueve plata, lo que tomaba del pago queda libre y no cambia más (`R-BIL-56`). Se puede pedir otro |
| 2d | Quien lo pidió se arrepiente | Lo retira mientras está `SOLICITADO`; no cuenta como firma. El de otra persona se contesta como inexistente |
| 2e | Se aprueba y se rechaza a la vez | Gana uno solo; el otro recibe `AP-CU19-03` |
| 2f | Lo quiere aprobar quien pagó la cuota, aunque lo haya pedido otra persona | `AP-CU19-09`: sigue pedido y lo decide otra. Si `grupos` no dice de quién es la cuota, no se aprueba |
| 1b | El pago no salió de la billetera | `AP-CU19-20`, al pedir y al aprobar; la cuota sigue pagada. Uno pedido antes no se aprueba, pero se puede rechazar o retirar. Lo cambia `REEMBOLSO_DE_OTROS_CANALES_HABILITADO`, apagado |
| 1c | Se pide desde un reclamo o un caso de soporte (`origen`, `R-BIL-58`) | Su dueño confirma que es de quien pide: uno ajeno o inexistente es `AP-CU19-10`; sin respuesta, `AP-CU19-11` (503) y no se pide |
| 2g | Se rechaza o se retira uno que vino de un caso | Aviso `aportes.reembolso_rechazado`: el reclamo recibe una tarea ([[CU-52 Atender un reclamo en plazo]]); el caso de soporte, una nota interna y, si estaba resuelto o esperando a la persona, vuelve a quien lo atiende. Cerrado no se reabre |
| 3a | El beneficiario ya gastó el saldo | El reembolso deja la cuenta en deuda, no en saldo negativo: se crea [[deuda_participante]] y entra a cobranza (`R-BIL-02`) |
| 2a | La persona se fue y la cuota vuelve con el reparto al terminar el grupo ([[CU-215 Repartir lo que queda al terminar el grupo]]) | `AP-CU19-07`; los reembolsos ya pedidos quedan `RECHAZADO`. Si uno se aprobó y el libro no lo hizo, también pasa a `RECHAZADO` y la cuota recupera lo pagado |
| 2b | Un operador reversa ese mismo pago ([[CU-14 Reversar una transacción]]) antes de que se apruebe el reembolso | La plata vuelve por la reversa; el pedido queda `RECHAZADO` como atendido por la reversa, se le avisa a la persona y ya no se puede aprobar (`AP-CU19-01`) |
| 2c | La persona pagó un recargo por mora y después le aceptaron el descargo ([[CU-25 Declarar el incumplimiento con descargo y evidencia]]) | El pago queda en la lista de Tesorería; una persona pide la devolución (`DESCARGO_ACEPTADO`) y otra la aprueba. Devuelto, el recargo queda anulado y no se vuelve a cobrar |
| 4a | El proveedor rechaza el reembolso | Queda `RECHAZADO` con el motivo; se resuelve por transferencia manual con evidencia y aprobación adicional |
| 4b | El proveedor no responde | Reintento con espera creciente; agotado, se abre [[excepcion_conciliacion]] y **bloquea el cierre diario** (`R-BIL-12`) |
| 6a | La disputa llega vencida por retraso del proveedor | Se responde igual y se deja constancia de la fecha de recepción real: el plazo se cuenta desde que lo supimos |
| 7a | No hay evidencia suficiente | Es un hallazgo en sí mismo: significa que el flujo de cobro no dejó rastro y se registra como [[hallazgo_auditoria]] |
| 8a | Disputa perdida sobre un aporte ya entregado al ganador del turno | La pérdida la absorbe la plataforma o el [[fondo_garantia]] según reglamento; **nunca se le quita el dinero al que ya cobró su turno** |
| — | Reintento de la solicitud con la misma `Idempotency-Key` | Devuelve la misma solicitud (mismo `reembolsoId`); no se crea otra (`R-BIL-28`) |
| — | Reintento del webhook de disputa | La clave del proveedor lo hace idempotente: una disputa por aviso |

## Postcondiciones

- Todo reembolso tiene solicitante, aprobador, asiento y acuse del proveedor.
- Toda disputa tiene plazo guardado, descargo enviado y veredicto registrado.

## Contrato · `openapi/aportes.yaml`

`listarReembolsosPendientes` (2.4.0): lo que espera la segunda firma, con el importe del pago, sus otros reembolsos y lo que queda. No autoriza nada: al aprobar se comprueba todo otra vez.

`listarReembolsosPorDevolver` (5.1.0): lo aprobado que el libro todavía no confirmó, del más viejo al más nuevo (los mismos de ALR-75). Solo lectura, para Tesorería y Auditoría.

`listarReembolsos` (5.2.0, `CONTABILIDAD_LIBRO_LEER`): todo reembolso pedido en cualquier estado, con quién lo pidió, quién lo resolvió, el motivo del rechazo y su cuota. `porLaBilletera` en falso dice que no tiene movimiento en el libro. Deja rastro de lectura a nombre de quien lo pidió.
`rechazarReembolso` (2.4.0): la otra salida de `SOLICITADO`, con motivo de 20 letras o más.

```ts
export const EntradaCU19 = z.object({
  claveIdempotencia: z.string().uuid(),
  pagoId: z.string().uuid(),
  monto:  MontoSchema,
  motivo: z.enum(['DUPLICADO','MONTO_ERRONEO','NO_RECONOCIDO','SERVICIO_NO_PRESTADO']),
  observacion: z.string().max(300),
}).strict()

export const EntradaDisputaCU19 = z.object({
  pagoId: z.string().uuid(),
  tipo:   z.enum(['CONTRACARGO','DESCONOCIMIENTO','FRAUDE_DECLARADO','ERROR_TECNICO']),
  montoDisputado: MontoSchema,
  fechaLimiteRespuesta: z.string().datetime(),
  evidenciasProveedor: z.record(z.unknown()),
}).strict()

export const SalidaCU19 = z.object({
  reembolsoId: z.string().uuid().nullable(),
  disputaId:   z.string().uuid().nullable(),
  estado: z.enum(['SOLICITADO','APROBADO','ENVIADO','ACREDITADO','RECHAZADO',
                  'EN_DESCARGO','GANADA','PERDIDA']),
  obligacionReabierta: z.boolean(),
  notaCreditoRequerida: z.boolean(),
}).strict()

export const ErroresCU19 = {
  PAGO_NO_CONCILIADO:  'AP-CU19-01',
  MONTO_EXCEDE_PAGO:   'AP-CU19-02',
  APROBACION_REQUERIDA:'AP-CU19-03',
  MISMO_SOLICITANTE:   'AP-CU19-04',
  PROVEEDOR_SIN_SOPORTE:'AP-CU19-05',
  DISPUTA_DUPLICADA:   'AP-CU19-06',
  CUOTA_DEVUELTA_AL_CIERRE: 'AP-CU19-07',
  MOTIVO_INSUFICIENTE: 'AP-CU19-08',
  TIENE_PARTE: 'AP-CU19-09',
  CASO_AJENO: 'AP-CU19-10',
  CASO_SIN_COMPROBAR: 'AP-CU19-11',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `PAGO_NO_CONCILIADO` | El pago todavía no cruzó con el extracto: no se devuelve lo que no se sabe si entró |
| `MONTO_EXCEDE_PAGO` | El monto, sumado a reembolsos previos, supera lo pagado (`R-TAR-11` por analogía) |
| `APROBACION_REQUERIDA` | Supera el techo que la política deja aprobar a soporte |
| `MISMO_SOLICITANTE` | Quien aprueba es quien solicitó (`R-SEG-04`) |
| `PROVEEDOR_SIN_SOPORTE` | El proveedor no admite reembolso automático; hay que ir por el procedimiento manual |
| `CUOTA_DEVUELTA_AL_CIERRE` | La cuota se devuelve con el reparto al terminar el grupo |
| `DISPUTA_DUPLICADA` | Ya existe disputa abierta para ese pago y tipo |
| `MOTIVO_INSUFICIENTE` | El rechazo no explica qué pasó |
| `TIENE_PARTE` | Quien pagó la cuota, o es su titular, no decide su reembolso (`R-BIL-57`) |
| `CASO_AJENO` | El caso de origen no existe o no es de quien pide; las dos cosas se contestan igual |
| `CASO_SIN_COMPROBAR` | El dueño del caso no contestó; se vuelve a intentar |

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `reembolsableRestante(pago, reembolsosPrevios)` | Cuánto queda por devolver; puro |
| Átomo | `armarDescargo(pago, intentos, acuses)` | Estructura el paquete de evidencia; puro |
| Molécula | `ReembolsoRepositorio` · `DisputaRepositorio` | Persistencia y estados |
| Molécula | `AdaptadorReembolsoProveedor` | Una implementación por pasarela, misma interfaz |
| Organismo | `CU19RechazarReembolso` | Transacción: rechazo con motivo y rastro, sin asiento |
| Organismo | `CU19EjecutarReembolso` · `CU19AtenderDisputa` | Transacción: débito, obligación, asiento y evento |
| Página | `POST /pagos/:id/reembolsos` · `POST /webhooks/:proveedor/disputas` | Traduce y delega |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `pago.reembolsado` | Aviso al usuario, nota de crédito y recálculo de la obligación | `PAGO_REEMBOLSAR` + aprobación |
| `disputa.abierta` | Trabajo con el plazo de respuesta y alerta al vencer la mitad | — |
| `disputa.resuelta` | Asiento de pérdida y evento de riesgo si fue en contra | `DISPUTA_GESTIONAR` |

## Interfaz

- **App:** *Movimientos → detalle del pago*: el reembolso aparece como movimiento
  propio, con su motivo y su fecha, nunca borrando el pago original.
- **Backoffice:** bandeja de reembolsos con doble firma y tablero de disputas
  ordenado por plazo restante, con el paquete de evidencia listo para adjuntar.

## Restricciones aplicables

`R-BIL-01` · `R-BIL-02` · `R-BIL-06` · `R-BIL-12` · `R-SEG-04` · `R-AUD-01` ·
`R-AUD-05` · `R-BIL-28` · `R-BIL-29` · `R-BIL-30` · `R-BIL-36` (el aviso de la pasarela es append-only y se cierra una sola vez) · `R-BIL-56` · `R-BIL-57` · `R-CON-01`

## Evidencia que deja

[[reembolso]] · [[historial_estado_reembolso]] · [[historial_estado_pago]] · [[disputa_pago]] · [[intento_pago]] · [[transaccion_billetera]] ·
[[asiento_contable]] · [[excepcion_conciliacion]] · `evento_dominio` ·
[[bitacora_evento]]

## Criterios de aceptación

```gherkin
Dado un pago acreditado de Bs 500
Cuando se pide un reembolso de Bs 0.01
Entonces queda SOLICITADO con Bs 499.99 disponibles para reembolsar

Dado un pago de Bs 500 sin reembolsos previos
Cuando soporte solicita reembolsar Bs 600
Entonces se rechaza con MONTO_EXCEDE_PAGO

Dado un reembolso aprobado sobre un pago que saldaba una obligación
Cuando se ejecuta
Entonces la obligacion_aporte vuelve a estado PENDIENTE por ese importe
Y existe un asiento_contable cuadrado que lo respalda

Dada una disputa recibida del proveedor
Cuando se registra
Entonces fecha_limite_respuesta queda guardada
Y aparece en el tablero ordenada por plazo restante

Dado un reembolso pedido por otra persona
Cuando lo quiere aprobar quien pagó la cuota
Entonces se rechaza y no se devuelve nada

Dada una cuota que no se pagó con la billetera
Cuando se pide o se aprueba su reembolso
Entonces se rechaza y la cuota sigue pagada

Dado un reembolso ya ejecutado
Cuando el webhook del proveedor llega dos veces
Entonces el saldo se debita una sola vez

Dada una cuota que se devolvió al terminar el grupo
Cuando se pide o se aprueba su reembolso
Entonces se rechaza, y el que estaba pedido queda RECHAZADO

Dado un reembolso aprobado que el libro no hizo
Cuando llega su rechazo
Entonces queda RECHAZADO y la cuota recupera lo pagado, una sola vez

Dado un período recaudado completo con un pago de Bs 500
Cuando se ejecuta un reembolso aprobado de ese pago
Entonces el recaudo que consulta entregas vuelve a informar faltante de Bs 500

Dada una cuota de quien ya se fue del grupo
Cuando se le reembolsa, entera o en parte
Entonces no se le vuelve a cobrar, y si el libro no hizo el reembolso queda como estaba

# Si un operador reversa el pago (CU-14): solo cuenta como devuelto lo que se devolvió
Dado un pago con un reembolso pedido y sin aprobar
Cuando se reversa ese pago
Entonces la cuota queda pendiente, el pedido se cierra solo con su aviso y ya no se puede aprobar

Dado un reembolso aprobado que el libro no hizo porque gano la reversa
Cuando llegan los dos avisos en cualquier orden
Entonces la cuota queda pendiente y la plata volvio una sola vez

Dada una cuota pagada en dos veces por el mismo importe
Cuando se reversa el primer pago
Entonces cambia ese y no el otro, y el reembolso del otro sigue en pie

Dada una cuota de quien ya se fue del grupo
Cuando se reversa su pago
Entonces queda anulada y no se le vuelve a cobrar

Dado un reembolso hecho por error
Cuando se reversa el reembolso
Entonces la cuota vuelve a figurar pagada, una sola vez, y se puede devolver de nuevo

Dado un reembolso SOLICITADO
Cuando otra persona del cargo lo rechaza con su motivo
Entonces queda RECHAZADO sin asiento y su importe se puede volver a pedir

Dado un reembolso pedido desde un caso
Cuando se rechaza
Entonces sale un solo aviso con los campos del pacto y sin importe

Dado un reembolso pedido sin caso
Cuando se rechaza o se repite su clave con otro caso
Entonces no hay aviso y el pedido con otro caso no cuenta como reintento
```

## Ver también

[[CU-173 Resolver un pago por QR sin aplicar]] · [[CU-14 Reversar una transacción]] · [[CU-33 Devolver comisión y emitir nota de crédito]] · [[CU-52 Atender un reclamo en plazo]] · [[CU-54 Registrar un evento de riesgo operativo]] · [[CU-99 Dar de alta un proveedor de pago y enrutar el cobro]]
