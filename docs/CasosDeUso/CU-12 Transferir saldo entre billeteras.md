---
tags:
  - caso-uso
  - modulo/10-billetera-custodia-y-dinero-electronico
codigo: CU-12
criticidad: alta
actores: [Usuario, Sistema]
normas: [UIF art. 53 inc. g, límites BCB]
---

# CU-12 — Transferir saldo entre billeteras

> **Objetivo.** Mover saldo de una cuenta a otra de forma instantánea y sin costo
> de red bancaria. Es el mecanismo por el que **el aporte al pasanaku se vuelve un
> toque**, y también el vector de lavado más obvio: por eso se monitorea.

## Actores y disparador

- **Actor principal:** usuario ordenante.
- **Disparadores:** envío a otra persona; movimiento interno
  del sistema (cobertura, comisión, devolución).

## Precondiciones

1. Ambas [[cuenta_billetera]] existen, están `ACTIVA` y comparten `moneda`; el ordenante tiene salidas habilitadas ([[salidas_de_persona]]).
2. `politica_billetera.permite_transferencia_p2p = true` para el ordenante.
3. Saldo disponible suficiente; sin bloqueos que afecten el importe.

## Flujo principal

1. Se resuelve la cuenta destino (alias público) y se muestra al ordenante
   **a quién le está enviando** antes de confirmar.
2. Se evalúan límites ([[CU-40 Evaluar límites antes de una operación]]) y
   antifraude.
3. **En una sola transacción**:
   - se crea [[transaccion_billetera]] `tipo='TRANSFERENCIA_P2P'`, con `clave_idempotencia`;
   - se crean dos [[movimiento_billetera]]: débito al ordenante, crédito al
     destino (suma cero);
   - se crea [[transferencia_p2p]] con `concepto`. Una transferencia **no paga una cuota**: si dice cuál, se
     rechaza sin mover nada (`AP-CU12-23`). Una cuota se paga por [[CU-21 Cobrar el aporte del período]].
     A un grupo tampoco se le transfiere (`AP-CU12-24`): esa plata entraba al pozo sin imputarse a nadie;
   - se emite `evento_dominio` `TRANSFERENCIA_EJECUTADA`.
4. El motor de umbrales evalúa acumulados de transferencia desde billetera →
   [[CU-42 Detectar umbral y registrar ROG]].
5. Se notifica a ambas partes.

## Confirmación con segundo factor (3.0.0)

Transferir y pagar por QR se confirman siempre con segundo factor, sin importar el monto (decisión del usuario, 2026-12-25). Antes de confirmar, la app pide el `destinoDeConfirmacion` (`POST /billetera/transferencias/destino` o la lectura del QR) y lo liga en el desafío de identidad (`TRANSFERENCIA` o `PAGO_QR`) junto con la billetera, el importe, la moneda y la clave. La evidencia se gasta en la transacción del movimiento.

## Pago a un negocio por su QR (2.2.0)

1. El negocio (ADMIN o VENTAS, socio ACTIVO) emite su QR: estático para el mostrador o dinámico con importe.
2. La persona lo lee y ve el nombre verificado del negocio, consultado a `publicidad` en ese momento.
3. Confirma con su segundo factor (3.0.0), siempre y también si cobra una persona: la evidencia queda ligada a la billetera, el QR y su destinatario, el importe, la moneda y la clave, y sirve una sola vez.
4. Al pagar se debita su saldo y el negocio lo tiene **disponible al instante**, sin retención: la compra en la tienda, en cambio, sigue retenida hasta confirmar la entrega.
5. En la misma transacción nace el asiento (debe saldo de usuarios; haber obligación con aliados y comisión, si la hay).

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 1a | Alias inexistente o cuenta cerrada | Se rechaza antes de mover nada |
| 1b | Dos compañeros se ven con ese nombre en sus grupos | `AP-CU12-20`: no se mueve nada ni se elige por la persona; lo elige de la lista del grupo (destino `PARTICIPANTE`) y ve su nombre y el grupo que comparten antes de confirmar. El servicio ya lo admite; la pantalla de la app está pendiente |
| 2a | Antifraude detecta circularidad (A→B→A en minutos) | Se retiene la operación y se genera [[alerta_monitoreo_lft]] |
| 3a | Saldo insuficiente | Rechazo por `R-BIL-02`; no se crea transacción parcial |
| 3b | La transferencia dice qué cuota paga | Rechazo `AP-CU12-23`; no se mueve saldo |
| 3c | El destino es un grupo | Rechazo `AP-CU12-24`, también al consultar el destino; no se mueve saldo y el mensaje lleva a pagar la cuota |
| 3d | Ya mandó lo mismo a esa persona hace menos de cinco minutos, con otra clave | Aviso `AP-CU12-25` con cuál fue; no se mueve saldo ni se gasta el segundo factor. Si es otra, la persona lo confirma |
| 4a | Se supera el umbral acumulado | Se registra la operación relevante; la transferencia **no se bloquea** por ese solo hecho |

## Postcondiciones

- La suma de saldos del sistema no cambió: el dinero cambió de cuenta.
- Ninguna cuota cambió: eso es de `aportes`.

## Contrato · `openapi/nucleo-financiero.yaml`

```ts
export const EntradaCU12 = z.object({
  claveIdempotencia: z.string().uuid(),
  cuentaOrigenId:    z.string().uuid(),
  destino:           z.object({ tipo: z.enum(['ALIAS','GRUPO']), valor: z.string() }),
  monto:             MontoSchema,
  concepto:          z.string().max(140),
  obligacionId:      z.string().uuid().optional(),
  esOtro:            z.boolean().optional(),
}).strict()

export const SalidaCU12 = z.object({
  transaccionId: z.string().uuid(),
  saldoDespues:  MontoSchema,
  destinatario:  z.object({ nombre: z.string(), tipo: z.string() }),
  obligacionSaldada: z.boolean(),
}).strict()

export const ErroresCU12 = {
  SALDO_INSUFICIENTE: 'AP-CU12-01',
  DESTINO_INEXISTENTE: 'AP-CU12-02',
  CUENTA_DESTINO_NO_OPERATIVA: 'AP-CU12-03',
  LIMITE_EXCEDIDO: 'AP-CU12-04',
  P2P_NO_HABILITADO: 'AP-CU12-05',
  CLAVE_DE_OTRO_RESCATE: 'AP-CU12-06',
  CUSTODIA_NO_CONFIGURADA: 'AP-CU12-07',
  SOLO_SERVICIO: 'AP-CU12-08',
  QR_YA_USADO: 'AP-CU12-09',
  QR_INTEROPERABLE_NO_HABILITADO: 'AP-CU12-10',
  IMPORTE_NO_CONFIRMADO: 'AP-CU12-11',
  NEGOCIO_NO_VERIFICABLE: 'AP-CU12-12',
  NEGOCIO_NO_HABILITADO: 'AP-CU12-13',
  REPARTO_NO_VERIFICABLE: 'AP-CU12-14',
  SEGUNDO_FACTOR_REQUERIDO: 'AP-CU12-15',
  SEGUNDO_FACTOR_INVALIDO: 'AP-CU12-16',
  INVERSION_NO_IDENTIFICADA: 'AP-CU12-17',
  EXCEDE_EL_CAPITAL: 'AP-CU12-18',
  DESTINO_NO_VERIFICABLE: 'AP-CU12-19',
  ALIAS_AMBIGUO: 'AP-CU12-20',
  DESTINO_PROPIO: 'AP-CU12-21',
  IMPORTE_CERO: 'AP-CU12-22',
  LA_CUOTA_SE_PAGA_EN_APORTES: 'AP-CU12-23',
  DESTINO_GRUPO: 'AP-CU12-24',
  TRANSFERENCIA_IGUAL_RECIENTE: 'AP-CU12-25',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `SALDO_INSUFICIENTE` | No alcanza el disponible (R-BIL-02) |
| `DESTINO_INEXISTENTE` | El alias o el grupo no existe |
| `CUENTA_DESTINO_NO_OPERATIVA` | Una de las dos cuentas no opera, o de la del ordenante no sale dinero por ahora. No dice la causa |
| `LIMITE_EXCEDIDO` | Supera el techo de transferencia del nivel |
| `P2P_NO_HABILITADO` | La política de la cuenta no permite transferencias |
| `CLAVE_DE_OTRO_RESCATE` | La clave, o el rescate, ya identifica otro importe o destino |
| `CUSTODIA_NO_CONFIGURADA` | No hay custodia de inversión activa en esa moneda |
| `SOLO_SERVICIO` | Acreditar un rescate lo hace la identidad de servicio de inversiones, nunca el titular que lo espera |
| `QR_YA_USADO` | El QR dinámico ya se pagó |
| `QR_INTEROPERABLE_NO_HABILITADO` | El QR es de otro sistema de pagos: no se procesa |
| `IMPORTE_NO_CONFIRMADO` | El importe falta, es cero o no es el del QR |
| `NEGOCIO_NO_VERIFICABLE` | `publicidad` no pudo decir si el negocio puede cobrar: no se paga |
| `NEGOCIO_NO_HABILITADO` | El negocio del QR no existe o no está activo |
| `REPARTO_NO_VERIFICABLE` | `tarifas` no contestó la comisión del pago al negocio: no se paga |
| `SEGUNDO_FACTOR_REQUERIDO` | Pagar por QR o transferir sin evidencia de segundo factor |
| `SEGUNDO_FACTOR_INVALIDO` | La evidencia venció, ya se usó, o confirma otro destino, importe, billetera, clave o acto |
| `INVERSION_NO_IDENTIFICADA` | (`AP-CU12-17`) Reservado para el rescate de inversiones; todavía no se emite |
| `EXCEDE_EL_CAPITAL` | (`AP-CU12-18`) Reservado para el rescate de inversiones; todavía no se emite |
| `DESTINO_NO_VERIFICABLE` | No se pudo comprobar a quién pertenece el alias en este momento: no se transfiere, y no se dice que no existe |
| `ALIAS_AMBIGUO` | Más de una persona de sus grupos se ve con ese nombre: hay que elegirla de la lista |
| `DESTINO_PROPIO` | El alias es de quien transfiere |
| `IMPORTE_CERO` | El importe tiene que ser mayor que cero |
| `LA_CUOTA_SE_PAGA_EN_APORTES` | La transferencia dice qué cuota paga. No se admite: la plata salía y la cuota seguía impaga. Una cuota se paga con `pagarCuotaConSaldo` ([[CU-21 Cobrar el aporte del período]]) |
| `DESTINO_GRUPO` | A un grupo no se le transfiere: se paga la cuota desde el grupo. Repetir la clave de una ya hecha devuelve la original |
| `TRANSFERENCIA_IGUAL_RECIENTE` | (AP-CU12-25) Ya mandó el mismo importe a la misma persona hace menos de cinco minutos. No lo prohíbe: con `esOtro` sale. Una reversada no cuenta |

El rescate de una inversión tiene además dos rechazos: `AP-CU12-17`, si no dice de qué orden sale o esa orden no es del titular
que cobra, y `AP-CU12-18`, si el importe supera el capital de **esa** orden que queda en la custodia (`R-BIL-39`). Entran a la
tabla con #976, que trae los códigos 12 a 16.

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `componerParDeMovimientos` | Débito y crédito que suman cero; puro |
| Átomo | `aplicarAObligacion` | Cuánto del monto salda la obligación y cuánto queda a favor |
| Molécula | `TransferenciaRepositorio` | Alta de la transferencia |
| Molécula | `ObligacionRepositorio` | Actualiza el aporte si la transferencia lo salda |
| Organismo | `CU12TransferirSaldo` | Transacción: par de movimientos, obligación y asiento |
| Página | `POST /billetera/transferencias` | Traduce y delega, sin lógica |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `transferencia.ejecutada` | Umbrales UIF, asiento y aviso a ambas partes | `BILLETERA_OPERAR` |
| `aporte.confirmado` | Actualiza el tablero del grupo | — |

## Interfaz

- **App:** Enviar con confirmación de a quién: nombre y foto antes de aceptar.
- **Backoffice:** Trazabilidad de transferencias entre cuentas para investigación.

## Restricciones aplicables

`R-BIL-01` · `R-BIL-02` · `R-BIL-06` · `R-BIL-19` · `R-BIL-20` · `R-BIL-21` · `R-GRP-03` ·
`R-BIL-24` · `R-LIM-01` · `R-AUD-01` · `R-AUD-03` · `R-AUD-05` · `R-UIF-02` · `R-CTB-19`

La transferencia nace con su asiento, en la misma transacción: debe y haber en el pasivo con las personas, por el mismo
importe. A un grupo no se transfiere (`AP-CU12-24`). Sin cuenta del plan en esa moneda no se transfiere (`AP-CU24-02`). El
concepto que escribe la persona no llega al mayor. *Cuentas provisorias hasta que Contabilidad las confirme.*

## Evidencia que deja

[[transaccion_billetera]] · [[movimiento_billetera]] · [[transferencia_p2p]] ·
[[obligacion_aporte]] · [[asiento_contable]] · [[registro_operacion_relevante]] ·
[[qr_transferencia]]

## Criterios de aceptación

```gherkin
Dada una transferencia de Bs 500 entre dos cuentas activas
Cuando se ejecuta
Entonces existen dos movimiento_billetera que suman cero
Y el saldo total del sistema permanece constante

Dados dos titulares con la misma clave de idempotencia
Cuando cada uno transfiere
Entonces cada uno recibe una transacción distinta

Dada una transferencia con 50 reintentos simultáneos
Cuando se procesan
Entonces se registra una sola transferencia

Dada una transferencia que dice qué cuota paga
Cuando se envía
Entonces se rechaza
Y no se mueve saldo

Dada una transferencia cuyo destino es un grupo
Cuando se consulta el destino o se envía
Entonces se rechaza con AP-CU12-24 y no se mueve saldo
Y repetir la clave de una hecha antes devuelve la original

Dado un usuario que acumula USD 1.000 en transferencias desde billetera en 3 días
Cuando ejecuta la que alcanza el umbral
Entonces existe un registro_operacion_relevante con formulario ROG-03

# Saldo disponible y doble gasto
Dada una billetera con Bs 500 de los cuales Bs 300 están retenidos
Cuando se intenta transferir Bs 250 y después Bs 200
Entonces solo los Bs 200 disponibles pueden gastarse y los Bs 250 se rechazan
Y los Bs 300 retenidos quedan intactos y todo cuadra desde el mayor

# Idempotencia: la clave es de cada titular
Dados dos titulares que usan la misma clave de idempotencia
Cuando cada uno transfiere desde su billetera
Entonces la clave es de cada titular y cada uno recibe su propio comprobante
Y la clave de uno no devuelve el comprobante del otro ni lo rompe

# Transferir por QR interno
Dado un QR dinámico de Bs 50
Cuando el pagador lo lee, confirma el importe y paga
Entonces leer no mueve nada, se paga una vez y queda el comprobante con el QR USADO
Y la transacción suma cero y toca exactamente las dos billeteras

Dado un QR estático
Cuando se paga varias veces, cada una con su importe y su clave, y pasa el tiempo
Entonces cada pago mueve su importe, repetir una clave no cobra de nuevo, y el QR nunca se consume ni vence
Y pagar sin importe o con importe cero se rechaza

# El libro manda, no la caché
Dada una billetera cuyo saldo en caché dice Bs 9.999 y cuyo libro dice Bs 100
Cuando se intenta transferir Bs 500
Entonces se rechaza con AP-CU12-01 porque manda el libro

# Rescate de una inversión (lo pide el servicio de inversiones)

Dadas dos personas con 1000 invertidos cada una
Cuando se rescatan 1005,63 de la primera
Entonces se rechaza con AP-CU12-18
Y cada una cobra sus 1000

Dada una custodia de inversión con fondos suficientes
Cuando el servicio de inversiones acredita un rescate de Bs 300 al titular
Entonces el titular recibe Bs 300 y la custodia baja Bs 300
Y la transacción cuadra

# Pago a un negocio por el QR del local (nucleo-financiero 2.2.0)
Dado un QR con importe emitido por un negocio verificado
Cuando la persona lo lee y lo paga con su saldo
Entonces ve el nombre del negocio, y el negocio tiene el importe disponible al instante, sin retención
Y queda un asiento: debe el saldo de la persona y haber la obligación con el negocio

Dado un pago a un negocio por QR y una tarifa cargada para la compra en la tienda
Cuando se paga
Entonces el negocio recibe el importe entero, porque el pago en el local no cobra comisión
Y no se le pregunta el precio a nadie

Dado un entorno de prueba con su negocio de prueba activo
Cuando se pide su QR
Entonces se paga por el mismo camino que el de cualquier negocio
Y si el negocio no está activo no se emite

Dado un pago a un negocio que se cobró por error
Cuando dos operadores lo reversan
Entonces la persona recupera el importe, el negocio lo pierde y nace el contra-asiento exacto

# Segundo factor del pago por QR (nucleo-financiero 3.0.0): siempre, sin importar el monto
Dado un QR de una persona o de un negocio
Cuando quien paga lo confirma con su segundo factor
Entonces se paga una vez y la evidencia queda gastada
Y repetir la misma clave devuelve el mismo pago sin pedir otra

# Segundo factor de la transferencia (nucleo-financiero 3.0.0): siempre, sin importar el monto
Dada una transferencia a otra persona
Cuando quien la envía la confirma con su segundo factor
Entonces se hace una vez y la evidencia queda gastada
Y repetir la misma clave devuelve la misma transferencia sin pedir otra

# Transferencia igual y reciente (nucleo-financiero 3.46.0)
Dada una transferencia recién hecha
Cuando se manda otra igual con otra clave
Entonces AP-CU12-25 con cuál es, y no se mueve nada ni se gasta el código
Y si la persona dice que es otra, sale con esa misma clave y el mismo código

Dado dos transferencias entre personas y el reverso de una
Cuando se calcula lo transferido del día
Entonces suma solo la que sigue en pie, leída del mayor
```

## Ver también

[[CU-13 Retener y liberar saldo]] (la acreditación de un rescate la origina el servicio de inversiones) · [[CU-21 Cobrar el aporte del período]] · [[CU-42 Detectar umbral y registrar ROG]] · [[CU-44 De alerta de monitoreo a reporte de operación sospechosa]]
