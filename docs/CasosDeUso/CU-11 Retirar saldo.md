---
tags:
  - caso-uso
  - modulo/10-billetera-custodia-y-dinero-electronico
codigo: CU-11
criticidad: alta
actores: [Usuario, Proveedor de pago, Aprobador]
normas: [BCB, UIF art. 52 inc. i, antifraude]
---

# CU-11 — Retirar saldo (cash-out)

> **Objetivo.** Que el titular pueda sacar su dinero cuando quiera, y que nadie más
> pueda. Es la operación de mayor riesgo del sistema y por eso es **pesimista**:
> primero se reserva, después se paga.

## Actores y disparador

- **Actor principal:** titular de la cuenta.
- **Actores secundarios:** proveedor de pago.
- **Disparador:** solicitud de retiro desde la app.

## Precondiciones

1. Cuenta `ACTIVA` o `LIMITADA` (retirar el propio saldo siempre debe ser posible,
   salvo bloqueo de autoridad) y salidas habilitadas para la persona ([[salidas_de_persona]]).
2. [[instrumento_fondeo]] destino verificado, `titular_coincide=true` y
   `bloqueado_hasta` vencido (`R-BIL-09`).
3. Sin [[bloqueo_saldo]] vigente que afecte el importe.
4. `saldo_disponible >= monto_solicitado + costo_retiro`.

## Flujo principal

> **2.2.0 (2026-12-25).** El destino es la cuenta de cobro propia que vive en `entregas` (CU-18): `nucleo-financiero`
> la consulta en cada retiro con el token de la persona y exige que esté verificada, en la moneda del retiro y pasado
> su enfriamiento. El segundo factor se valida igual en todos los perfiles. Si no hay proveedor de desembolso
> habilitado, se rechaza **antes** de retener. El despacho al proveedor lo hace el trabajo `DespachoDeRetiros`.

1. Se cotiza el costo con [[CU-30 Cotizar la comisión antes de operar]] y se muestra
   el neto final.
2. Se evalúan límites ([[CU-40 Evaluar límites antes de una operación]]) y
   antifraude ([[evaluacion_antifraude]]).
3. Se exige MFA ([[CU-04 Autenticar con MFA y registrar dispositivo]]);
   `orden_retiro.mfa_verificado=true`.
4. **En la misma transacción**: se crea [[orden_retiro]] con `clave_idempotencia` y
   se crea la [[retencion_saldo]] por el importe total
   (`motivo='ENTREGA_EN_CURSO'`), moviendo el importe de disponible a retenido.
5. No hay aprobación humana (F2.L4.M01, ADR-055/P-09, D5): la orden nace `AUTORIZADA` y se respeta
   `ventana_enfriamiento_hasta`.
6. Se envía la instrucción al proveedor con la misma clave de idempotencia.
7. Al confirmarse el pago, **en una transacción**:
   - se ejecuta la retención (`estado='EJECUTADA'`);
   - se crea [[transaccion_billetera]] `tipo='RETIRO'` con débito al usuario y
     crédito a `PUENTE_CUSTODIA`;
   - se registra el [[cargo_comision]] del costo de retiro si el tarifario lo
     define;
   - se genera el asiento contable y el `evento_dominio` `RETIRO_PAGADO`.
8. Se evalúan umbrales UIF (retiro de billetera acumulado) →
   [[CU-41 Detectar umbral y registrar formulario PCC-01]].

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 2a | Antifraude decide `REVISAR` | La orden queda `EN_REVISION`; la retención se mantiene; se notifica plazo al usuario |
| 2b | Antifraude decide `RECHAZAR` | Se libera la retención y se registra el motivo; el usuario puede reclamar ([[CU-52 Atender un reclamo en plazo]]) |
| 6a | El proveedor falla o rechaza | Se libera la retención (`estado='LIBERADA'`) y el saldo vuelve a disponible. **Nunca queda dinero en el limbo** |
| 6b | Timeout sin respuesta | Se consulta estado por idempotencia; sin confirmación, la retención vence por `expira_en` y se libera |
| 6c | Quien pidió no recibió respuesta y pregunta con la misma clave (condición 194) | Si el retiro existe, se le dice cómo está. Si no, la clave se cierra: el pedido demorado que llegue después se rechaza con 409 `AP-CU00-06`, no se retiene nada y no se gasta su código. Mientras se está procesando, 409 `AP-CU00-02`. Lo mismo para transferir y pagar por QR |
| 3a | Instrumento agregado hoy | `bloqueado_hasta` impide el retiro: enfriamiento anti-toma de cuenta |
| 6c | La persona queda sin salidas antes de despachar | La orden sigue `AUTORIZADA` con su importe apartado y sale cuando se habiliten; la que ya está en el proveedor se completa |
| — | Existe [[bloqueo_saldo]] parcial | Solo se puede retirar el excedente no bloqueado |

## Postcondiciones

- O el usuario recibió el dinero y su saldo bajó, o el saldo volvió íntegro a
  disponible. No hay tercer estado.

## Contrato · `openapi/nucleo-financiero.yaml`

```ts
export const EntradaCU11 = z.object({
  claveIdempotencia: z.string().uuid(),
  cuentaBilleteraId: z.string().uuid(),
  monto:             MontoSchema,
  instrumentoDestinoId: z.string().uuid(),
  factorMfa:         z.string().min(6).max(8),
}).strict()

export const SalidaCU11 = z.object({
  ordenRetiroId: z.string().uuid(),
  estado:        z.enum(['PENDIENTE','EN_REVISION','AUTORIZADA','PAGADA','RECHAZADA']),
  costoRetiro:   MontoSchema,
  montoNeto:     MontoSchema,
  retencionId:   z.string().uuid(),
}).strict()

export const ErroresCU11 = {
  SALDO_INSUFICIENTE: 'AP-CU11-01',
  MFA_REQUERIDO: 'AP-CU11-02',
  INSTRUMENTO_EN_ENFRIAMIENTO: 'AP-CU11-03',
  TITULAR_NO_COINCIDE: 'AP-CU11-04',
  BLOQUEO_DE_AUTORIDAD: 'AP-CU11-05',
  ENCAJE_INCUMPLIDO: 'AP-CU11-06',
  MFA_INVALIDO: 'AP-CU11-07',
  ORDEN_NO_INSTRUIBLE: 'AP-CU11-08',
  PAGO_NO_CONFIRMABLE: 'AP-CU11-09',
  RETIRO_AUTOAPROBACION_PROHIBIDA: 'AP-CU11-10',
  RETIRO_YA_RESUELTO: 'AP-CU11-11',
  COSTO_NO_MENOR_AL_IMPORTE: 'AP-CU11-12',
  CLAVE_DE_OTRA_PETICION: 'AP-CU11-13',
  CURSOR_INCOMPLETO: 'AP-CU11-14',
  PROVEEDOR_DE_DESEMBOLSO_NO_CONFIGURADO: 'AP-CU11-15',
  RETIRO_NO_ENCONTRADO: 'AP-CU11-16',
  SOLO_OPERADOR: 'AP-CU11-17',
  DESTINO_NO_VERIFICABLE: 'AP-CU11-18',
  DESEMBOLSO_DE_PRUEBA_NO_APLICA: 'AP-CU11-19',
  CURSOR_NO_VALIDO: 'AP-CU11-20',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `SALDO_INSUFICIENTE` | El disponible no cubre monto más costo (R-BIL-02) |
| `MFA_REQUERIDO` | No se envió evidencia de segundo factor (R-BIL-09) |
| `RETIRO_IGUAL_RECIENTE` | (AP-CU11-25) Hay un retiro de la misma billetera, importe y destino en camino, o ya pagado y pedido hace menos de diez minutos. No lo prohíbe: con `esOtro` sale |
| `INSTRUMENTO_EN_ENFRIAMIENTO` | El destino se agregó dentro de la ventana de enfriamiento |
| `TITULAR_NO_COINCIDE` | El instrumento no es del titular |
| `BLOQUEO_DE_AUTORIDAD` | Hay saldo inmovilizado por oficio |
| `ENCAJE_INCUMPLIDO` | El sistema está en modo restringido (R-BIL-11) |
| `MFA_INVALIDO` | Se envió evidencia de segundo factor, pero la firma, el vencimiento, el propósito o el `jti` no son válidos (R-BIL-09, H2) |
| `ORDEN_NO_INSTRUIBLE` | Se intenta instruir al proveedor una orden que no está `AUTORIZADA`: otra instrucción ya la adelantó |
| `PAGO_NO_CONFIRMABLE` | Se confirma el pago de una orden que no está `EN_PROCESO`, o el proveedor responde algo que no coincide con la orden (queda para revisión) |
| `RETIRO_AUTOAPROBACION_PROHIBIDA` | Retirado en 2.0.0 (F2.L4.M01): ya no se emite |
| `RETIRO_YA_RESUELTO` | Retirado en 2.0.0 (F2.L4.M01): ya no se emite |
| `COSTO_NO_MENOR_AL_IMPORTE` | La cotización devuelve un costo que iguala o supera el importe del retiro |
| `CLAVE_DE_OTRA_PETICION` | La `Idempotency-Key` ya identifica otra petición (otro retiro) |
| `CURSOR_INCOMPLETO` | Retirado en 2.0.0 (F2.L4.M01): la bandeja ya no existe |
| `PROVEEDOR_DE_DESEMBOLSO_NO_CONFIGURADO` | Fuera de `local`/`test` todavía no hay proveedor de desembolso contratado (P-15): desde 2.2.0 el retiro se rechaza antes de retener |
| `RETIRO_NO_ENCONTRADO` | La orden no existe o no es de quien pregunta: 404 igual en los dos casos |
| `SOLO_OPERADOR` | Retirado en 2.0.0 (F2.L4.M01): ya no se emite |
| `DESTINO_NO_VERIFICABLE` | `entregas` no contesta o contesta incompleto: no se retiene nada |
| `DESEMBOLSO_DE_PRUEBA_NO_APLICA` | Simulación de prueba: el retiro ya terminó de otra forma |
| `CURSOR_NO_VALIDO` | El cursor de «mis retiros» no es legible |
| `RETIRO_PROPIO` | (AP-CU11-27) Solo ambientes de prueba: un operador quiso simular la respuesta del banco a un retiro que pidió, o que es de su billetera o de un negocio donde trabaja |
| `NEGOCIO_SIN_COMPROBAR` | (AP-CU11-28) Solo ambientes de prueba: no se pudo saber si el operador trabaja en el negocio de ese retiro; no se contesta |

**Sin segunda aprobación (F2.L4.M01).** Se retiraron `GET /billetera/retiros` (bandeja), `POST /billetera/retiros/{ordenId}/aprobacion`, el estado `EN_REVISION` y el permiso de aprobación; contrato 2.0.0. Los códigos AP-CU11-10, AP-CU11-11, AP-CU11-14 y AP-CU11-17 quedan reservados, sin emitirse.

Hay además un rechazo `AP-CU11-22` (`CUENTA_NO_DISPONIBLE`): de esa billetera no sale dinero por ahora. Es el mismo sea cual
sea la causa, y no la dice. Entra a la tabla cuando se integre el código anterior, que viene por otra rama.

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `calcularNetoDeRetiro` | Monto menos costo, con redondeo declarado; puro |
| Átomo | `puedeRetirar` | Reúne las condiciones duras y devuelve el motivo del rechazo |
| Molécula | `OrdenRetiroRepositorio` | Alta y transiciones |
| Molécula | `RetencionSaldoRepositorio` | Reserva y liberación del importe |
| Molécula | `DesembolsoAdaptador` | Instrucción al proveedor con la misma clave de idempotencia |
| Organismo | `CU11RetirarSaldo` | Transacción: retención primero, pago después; nunca al revés |
| Página | `POST /billetera/retiros` | Traduce y delega, sin lógica |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `retiro.solicitado` | Retención del importe y evaluación antifraude | `BILLETERA_OPERAR` |
| `retiro.pagado` | Transacción de billetera, asiento y umbrales UIF | — |
| `retiro.rechazado` | Liberación de la retención y aviso | — |
| `retiro.autorizado` (al nacer la orden) | Despacho al proveedor | — |
| — (lectura de una orden de retiro, auditada) | — | `AUDITORIA_LEER` |

## Interfaz

- **App:** *Retirar*: destino, monto, costo y neto a la vista antes de confirmar con biometría.
- **Backoffice:** sin cola ni pantalla de aprobación de retiros (F2.L4.M01).

## Restricciones aplicables

`R-BIL-01` · `R-BIL-02` · `R-BIL-06` · `R-BIL-07` · `R-BIL-08` · `R-BIL-09` ·
`R-BIL-11` · `R-BIL-19` · `R-BIL-20` · `R-BIL-60` · `R-LIM-01` · `R-AUD-01` ·
`R-AUD-03` · `R-UIF-02`

## Evidencia que deja

[[orden_retiro]] · [[retencion_saldo]] · [[evaluacion_antifraude]] ·
[[transaccion_billetera]] · [[movimiento_billetera]] · [[asiento_contable]] ·
[[respuesta_idempotente]] ·
[[registro_operacion_relevante]] (si aplica) ·
[[discrepancia_proveedor]]

## Criterios de aceptación

```gherkin
Dado un usuario con saldo suficiente y MFA verificado
Cuando solicita un retiro
Entonces se crea una retencion_saldo VIGENTE por el importe total
Y el saldo_disponible disminuye y el saldo_retenido aumenta en el mismo monto

Dado un retiro cuyo proveedor responde error definitivo
Cuando se procesa la respuesta
Entonces la retención queda LIBERADA
Y el saldo_disponible vuelve a su valor original

Dadas dos cuentas con la misma clave de idempotencia
Cuando cada una solicita un retiro
Entonces cada una recibe una orden distinta

Dada una orden de retiro con costo registrado
Cuando se reintenta con la misma clave y otro costo
Entonces se devuelve el costo registrado

Dado un instrumento de fondeo agregado hace una hora
Cuando el usuario intenta retirar hacia él
Entonces la operación se rechaza por período de enfriamiento

Dado un retiro grande que pasa los controles automaticos
Cuando se solicita
Entonces nace AUTORIZADA, nunca EN_REVISION, y se instruye al proveedor sin intervencion humana

Dado un retiro bajo el umbral
Cuando se solicita y queda AUTORIZADA
Entonces las metricas withdrawal_requested_total y withdrawal_approved_total suman, y withdrawal_failed_total no

Dado un retiro que no pasa una condicion dura
Cuando se rechaza antes de crear la orden
Entonces solo suma la metrica withdrawal_failed_total, nunca requested ni approved

# Segundo factor ligado al retiro (F1.L4.M17): una evidencia sirve para un solo retiro
Dada una evidencia de segundo factor firmada para este retiro (cuenta, destino, importe y clave)
Cuando se solicita ese mismo retiro
Entonces se crea una sola orden

Dada una evidencia firmada para retirar 100.00 BOB
Cuando se usa para retirar 900.00 BOB
Entonces se rechaza y no se crea la orden

Dado un codigo de 6 digitos sin la evidencia firmada por identidad
Cuando se solicita el retiro con ese codigo
Entonces se rechaza y no se crea la orden

Dada una evidencia que ya autorizo un retiro
Cuando se reutiliza con otra clave de idempotencia
Entonces se rechaza y sigue habiendo una sola orden

# Idempotencia: la clave es de cada billetera
Dados dos titulares que usan la misma clave de idempotencia
Cuando cada uno solicita su retiro
Entonces cada billetera tiene su espacio de claves y cada uno tiene su propia orden
Y la clave de uno no devuelve la orden del otro ni la rompe

# Despacho al proveedor
Dado un retiro cuyo proveedor liquida pero pierde la respuesta
Cuando se despacha la orden
Entonces se consulta al proveedor en vez de reenviar y el libro paga una sola vez
Y repetir el despacho devuelve lo mismo sin otro envío

Dado un envío al proveedor que se pierde antes de llegar
Cuando se despacha la orden
Entonces queda en proceso con el dinero retenido y sin débito
Y el siguiente intento lo envía y, al confirmarse, el libro paga una vez

Dado un proveedor caído
Cuando se despacha la orden
Entonces no se envía nada: sin poder preguntar no hay un segundo envío a ciegas
Y la orden queda en proceso con el dinero retenido

Dada una orden despachada que el proveedor rechaza en firme
Cuando se resuelve la orden
Entonces la orden queda RECHAZADA, la retención se libera y el saldo disponible vuelve
Y el libro no se toca, tampoco al repetir la resolución

Dada una orden despachada cuya respuesta del proveedor trae otro importe o referencia
Cuando se resuelve la orden
Entonces se registra una discrepancia MONTO_DISTINTO con el importe esperado y el informado
Y la orden sigue en proceso, el dinero retenido y no se debita nada

Dada una orden despachada cuya consulta al proveedor llega con firma inválida
Cuando se resuelve la orden
Entonces se registra una discrepancia FIRMA_INVALIDA
Y nada se paga y el dinero sigue retenido

Dada una orden ya pagada en el libro
Cuando el proveedor dice después que la rechazó
Entonces se registra un estado contradictorio
Y el pago no se deshace: sigue PAGADA con su único débito

# Contra el proveedor real
Dado el proveedor real que liquida y pierde la respuesta
Cuando se despacha la orden
Entonces la consulta por referencia encuentra la operación y el libro paga una sola vez
Y repetir el despacho devuelve lo mismo sin otra operación en el proveedor

Dado el proveedor real que muere con la orden pendiente
Cuando se resuelve la orden con el proveedor caído y luego vuelve con su archivo
Entonces caído el resultado es desconocido y el dinero sigue retenido
Y al volver se resuelve sin segundo envío: una operación y un débito

Dado un envío que se corta antes de llegar al proveedor real
Cuando se despacha la orden y se vuelve a intentar
Entonces la primera vez no hay operación en el proveedor y el dinero sigue retenido
Y el siguiente intento la crea una sola vez y el libro paga una vez

Dada una orden despachada que el proveedor real rechaza
Cuando se resuelve la orden
Entonces el dinero vuelve a estar disponible y no queda nada retenido
Y el libro no registra ningún débito

Dado un encaje roto en BOB
Cuando una orden BOB ya EN_PROCESO pasa a PAGADA
Entonces la transición se acepta

Dado un encaje roto en USD
Cuando se pide un retiro en BOB
Entonces el alta se acepta (otra moneda no afecta)

Dado un encaje roto en BOB
Cuando una orden BOB pendiente intenta pasar a AUTORIZADA
Entonces R-BIL-11 la rechaza

# Retiro de punta a punta (nucleo-financiero 2.2.0)
Dado un retiro hacia la cuenta de cobro propia, verificada y pasado su enfriamiento
Cuando el planificador lo despacha y el proveedor confirma el pago
Entonces la orden queda PAGADA con su asiento: debe el saldo de la persona y haber la custodia
Y repetir el despacho o la confirmación no paga ni asienta dos veces

Dada una persona con tres retiros
Cuando los lista de a dos
Entonces los ve del más nuevo al más viejo, sin repetir ni saltear
Y un cursor inventado se rechaza con AP-CU11-20

Dado un retiro PAGADA que el banco devolvió
Cuando dos operadores lo reversan
Entonces el saldo vuelve, la orden queda REVERSADA y nace el contra-asiento
Y las dos cuentas del mayor quedan en cero

Dado que no hay proveedor de desembolso habilitado
Cuando corre el planificador
Entonces no toca nada: la orden sigue AUTORIZADA y nadie recibe un envío

# Retiro igual y reciente (nucleo-financiero 3.22.0)
Dado un retiro recién pedido
Cuando se pide otro igual con otra clave
Entonces AP-CU11-25 con cuál es, y no se aparta nada
Y si la persona dice que es otro, sale con esa misma clave y el mismo código

Dado un retiro de 100.00 con un costo de 2.00
Cuando se paga
Entonces el asiento debe 100.00 al saldo de la persona y haber 98.00 de custodia y 2.00 de ingreso
```

## Ver también

[[CU-04 Autenticar con MFA y registrar dispositivo]] · [[CU-10 Recargar saldo]] · [[CU-13 Retener y liberar saldo]] · [[CU-16 Cerrar billetera y devolver saldo]] · [[CU-17 Bloquear saldo por orden de autoridad]] · [[CU-18 Registrar y verificar una cuenta bancaria de destino]] · [[CU-28 Emitir la orden de desembolso y ejecutar el intento]] · [[CU-40 Evaluar límites antes de una operación]] · [[CU-57 Operar un punto de atención y arquear el efectivo]]
