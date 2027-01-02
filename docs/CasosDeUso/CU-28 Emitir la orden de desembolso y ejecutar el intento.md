---
tags:
  - caso-uso
  - modulo/04-entregas-de-fondo
  - modulo/03-aportes-pagos-qr-y-conciliacion
codigo: CU-28
criticidad: alta
actores: [Sistema, Tesorería, Proveedor de pago, Participante]
normas: [ASFI conciliación, BCB pagos, contabilidad]
---

# CU-28 — Emitir la orden de desembolso y ejecutar el intento

> **Objetivo.** Que la plata salga una sola vez hacia la cuenta correcta, que cada
> intento fallido quede escrito con su motivo, y que el estado que ve el
> participante sea el real y no un optimismo del sistema.

## Actores y disparador

- **Actor principal:** el sistema, tras autorizarse una entrega.
- **Disparadores:** [[entrega_fondo]] autorizada ([[CU-22 Liquidar y entregar el fondo]]);
  [[orden_retiro]] aprobada ([[CU-11 Retirar saldo]]); devolución por disolución
  ([[CU-67 Disolver el grupo anticipadamente]]).

## Precondiciones

1. La entrega o el retiro está **autorizado**, con el neto ya calculado y las
   deducciones aplicadas.
2. Existe [[cuenta_bancaria_beneficiario]] con `estado_verificacion = 'VERIFICADA'`
   y fuera de la ventana de enfriamiento
   ([[CU-18 Registrar y verificar una cuenta bancaria de destino]]).
3. Hay [[proveedor_pago]] activo que atienda esa entidad y esa moneda, con saldo
   operativo suficiente en la cuenta de custodia.
4. El monto está **retenido** ([[retencion_saldo]]): no se ordena un desembolso
   contra saldo que otra operación puede gastar mientras tanto.
5. El período de la entrega **sigue recaudado según su dueño** (EJEC-20b, R20-01, reglas 98.4.2 y 91.3): justo
   antes de emitir, fuera de toda transacción, CU-28 vuelve a preguntar `GET /aportes/periodos/{id}/recaudo`. El
   fondeo es una foto: entre el fondeo y el desembolso una reversa (CU-14), un reembolso (CU-19) o la compensación de
   núcleo (CU-21) pueden devolver cuotas a pendiente. Con faltante mayor que el pendiente del fondeo → `AP-CU28-23`;
   sin respuesta de `aportes` (o con el recaudo de otro período) → `AP-CU28-24`. El reintento con la misma clave
   devuelve la orden existente sin volver a preguntar.
   En el mismo momento `grupos` confirma que el turno sigue teniendo dueño: si se retiró → `AP-CU28-26` y no se paga;
   sin respuesta, o con otro dueño que la copia local todavía no conoce → `AP-CU28-27`.

## Flujo principal

1. Se crea [[orden_desembolso]] con `entrega_id`, `proveedor_id`,
   `cuenta_destino_id`, `monto`, `moneda`, `glosa` y **`clave_idempotencia` derivada
   de la entrega**, en estado `CREADA`. Esa clave es la que impide pagar dos veces
   aunque el trabajo corra dos veces (`R-BIL-06`).
2. Se registra [[intento_desembolso]] número 1 con `iniciado_en` y se llama al
   proveedor. Cada llamada al proveedor es un intento, y cada intento deja fila:
   `resultado`, `codigo_error`, `mensaje_proveedor` y `reintentable_en`.
3. Según la respuesta:
   - **aceptada** → `ENVIADA`, se guarda `referencia_proveedor` y se espera el
     acuse de acreditación;
   - **rechazo definitivo** (cuenta inexistente, titular no coincide, cuenta
     cerrada) → `RECHAZADA`, **sin reintento**: reintentar un rechazo definitivo
     solo gasta intentos y confunde al usuario;
   - **error transitorio o sin respuesta** → se programa el reintento con espera
     creciente y tope de intentos.
4. Al llegar el acuse de acreditación, **en la misma transacción**:
   - la orden pasa a `ACREDITADA` con `acreditada_en`;
   - se libera la retención y se debita efectivamente el saldo;
   - se registra el [[movimiento_custodia]] y el [[asiento_contable]];
   - se emite `evento_dominio` `desembolso.acreditado`.
5. **Cada transición escribe [[historial_estado_entrega]]** con estado anterior,
   nuevo, motivo y quién la ejecutó. El participante ve esa misma línea de tiempo,
   sin traducciones piadosas.
6. Si el desembolso se traba —rechazado, sin acuse, acreditado por monto distinto—
   se abre [[incidencia_entrega]] con `tipo`, `severidad`, `sla_horas` y
   **`fecha_limite_sla` guardada**, asignada a un responsable con nombre.
7. Toda orden se cruza contra el [[extracto_bancario]] en la conciliación diaria; lo
   que no cruza es [[excepcion_conciliacion]] y **bloquea el cierre** (`R-BIL-12`).

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 2a | El trabajo se ejecuta dos veces | La `clave_idempotencia` única corta la segunda: una orden por entrega |
| 3a | El proveedor responde éxito y después reporta rechazo | Manda el último acuse; se revierte el estado, se repone la retención y se abre incidencia |
| 3b | Se agotan los reintentos | La orden queda `FALLIDA`, el dinero **vuelve a estar disponible** para el beneficiario y se le ofrece otra cuenta o retiro por otro canal |
| 4a | El proveedor acredita un monto distinto | Excepción de conciliación con la diferencia; no se cierra el día hasta resolverla |
| 4b | Acreditado en la cuenta equivocada por error del proveedor | Incidencia de severidad alta, gestión de recupero con el proveedor y [[evento_riesgo_operativo]] si hay pérdida |
| 5a | El beneficiario dice que no le llegó y el proveedor dice que sí | Se pide el comprobante de acreditación al proveedor y se resuelve con evidencia; mientras tanto la incidencia queda abierta con su SLA corriendo |
| — | Cambio de proveedor a mitad de camino | Se cierra la orden y se emite una nueva; **nunca se reasigna una orden viva a otro proveedor** |
| — | Desembolso a cuenta en otra moneda | Se aplica el [[tipo_cambio]] del día, se guarda cuál se usó, y la diferencia de cambio va a su propia cuenta contable |
| — | El beneficiario tiene una medida vigente sobre su cuenta (CU-134, D-11) | No se emite la orden (`ENTREGA_RETENIDA_POR_MEDIDA`); la entrega sigue AUTORIZADA y su saldo retenido. La consulta a identidad se hace fuera de la transacción y, si no responde, se retiene |
| — | Al beneficiario no se le puede ordenar un pago por ahora ([[pagos_a_persona]]) | Igual que la fila anterior, con el mismo código y texto: desde esta operación no se distingue la causa. Se paga una sola vez cuando se levanta |

- **Cuenta destino que deja de estar apta con la orden en vuelo (R10-18, `R-DES-07`).** Antes de acreditar o de
  reintentar se vuelve a mirar la cuenta: si ya no está apta, la orden queda `RETENIDA` (no se acredita ni se
  reintenta; incidencia del sistema). Un operador distinto de quien la emitió y de quien cobra la entrega, con su segundo factor, la anula
  (`POST /desembolsos/{ordenId}/anulacion` → `CANCELADA`) y la entrega admite otra orden. No se anula una `RETENIDA`
  con pago informado (AP-CU28-16): se resuelve por la incidencia.
- **Anular una orden que llegó al proveedor (R10-23, nunca dos pagos).** Si la `RETENIDA` tiene un intento abierto
  (PENDIENTE o TIMEOUT), se le pide la cancelación al proveedor fuera de la transacción: confirma → `CANCELADA` con su
  referencia; no contesta o no se sabe → `ANULACION_PENDIENTE` (sigue viva: la entrega no admite otra orden); rechaza →
  vuelve a `RETENIDA` con incidencia CRITICA (AP-CU28-21). La base no deja pasar a `CANCELADA` una orden con intento
  abierto sin esa referencia.

- **El banco devuelve la plata (`R-DES-10`).** Llega por el mismo aviso firmado, con tipo `DEVOLUCION`. La orden queda
  `DEVUELTA_POR_BANCO`, que es final; la entrega vuelve a `AUTORIZADA`, sin fecha ni monto pagado, y se paga con otra orden, a otra cuenta si el motivo es de la cuenta (`AP-CU28-29`). Quién la ordena está por decidir: la ruta manual está retirada (410) y el pago automático usa una sola orden por período. Salen el
  contra-asiento (`entregas.entrega_reversada`), el aviso para el turno (`entregas.turno_devuelto`) y el de la persona (`entregas.desembolso_devuelto`).
  El pago y su devolución van por temas distintos y pueden llegar en cualquier orden: `desembolso_acreditado` y `entrega_reversada` llevan `numeroDePago`
  (1 el primero, 2 el que sale después de una devolución), para que un pago nuevo no se tome por uno repetido.
  Si llega antes que la confirmación, nunca se dio por entregada: sale solo el aviso de la persona. Una devolución repetida no hace nada. Una parcial, con otra referencia o sobre una orden
  anulada o rechazada no mueve nada: abre una incidencia CRITICA.
  Tampoco una con la referencia que ya usó otra orden o de más de 80 caracteres: se mira antes de marcar.
- **El proveedor aclara un pago del que no se sabía.** «No ejecutada» (los códigos de `ReintentoDeDesembolso.NO_EJECUTADA`) cierra el último intento
  sin desenlace, uno por aviso, también con la orden `ACREDITADA` o `RETENIDA`; el aviso repetido no cierra otro. Después se recalcula `R-DES-10`: si
  una devolución por conciliar ya cubre todo, se aplica. Que siga sin saberse no suma otro pago posible a una orden detenida.

## Volver a enviar una orden que el banco rechazó (`R-DES-11`)

Decisión del dueño del 2027-01-01: operación nueva, con la constancia del banco de que la orden anterior no se pagó, pedida por
una persona y aprobada por otra. La ruta manual `emitirOrdenDesembolso` sigue retirada (410).

1. Quien tiene `ENTREGA_EJECUTAR` carga, por cada orden `RECHAZADA` de la entrega que ningún reenvío cubrió, la referencia
   de la constancia del banco y su fecha (entre el día de la orden y hoy), y pide el reenvío. Queda quién la cargó y cuándo.
   La referencia no lleva números de cuenta ni de documento, y no va a la URL ni a los logs.
2. Otra persona con `ENTREGA_AUTORIZAR` —ni quien pidió ni quien cargó una constancia— lo aprueba con segundo factor
   (acto `EMITIR_DESEMBOLSO`, atado a la entrega y a su neto). El segundo factor se exige siempre, sin convivencia.
3. Sale una sola orden nueva, por las mismas barreras de la emisión, al proveedor de la orden rechazada y a la cuenta apta
   vigente de quien cobra. La marca de aprobación se escribe en la misma transacción, con la precondición en el `UPDATE`.
4. **Confirmación tardía de la orden vieja.** Antes de aprobar, frena (`PAGO_INFORMADO`). Después de enviada la nueva no se
   puede desenviar: queda la incidencia CRITICA y la orden vieja no se acredita.

5. **Otros avisos del banco** (`AVISO_SIN_CONCILIAR`). Una devolución sobre una orden rechazada, total o parcial, no anota
   referencia de pago: deja una incidencia. Si alguna orden de la entrega tiene una devolución anotada o una incidencia
   abierta que la nombre, no se pide ni se aprueba; **la devolución frena aunque su incidencia se cierre** (también una total ya
   conciliada: es conservador a propósito). Se comprueba con las órdenes bloqueadas, y el aviso toma el mismo
   candado.
6. **La cuenta** (`CUENTA_RECHAZADA`). Quien mira el reenvío ve el banco y la cuenta enmascarada a la que saldría la plata,
   y la aprobación lleva esa cuenta: si cambió, `AP-CU28-34`. Si el banco la rechazó por un motivo que no cambia esperando
   (cuenta inexistente, cerrada, inactiva, de otro titular o de otra moneda), no se reenvía a ella.
7. **Firmas en la base** (`R-DES-12`). Con el rol de un servicio, cada dato del reenvío lo firma quien tiene la sesión;
   aprobado, la constancia, el pedido y la aprobación no cambian. Antes de aprobar, cambiar una constancia anula el pedido
   (el número de pedido lo pone la base y no se repone): se aprueba lo que se vio.
8. **Rastro de lectura** (regla 90.2.7). Consultar o pedir un reenvío muestra la cuenta de quien cobra: queda en
   `comun.registro_acceso_datos` quién la miró, de quién y desde dónde, también con el interruptor apagado.

Interruptor `aportaya.entrega-reenvio.habilitado` (`ENTREGAS_REENVIO_HABILITADO`), **apagado por omisión**: apagado, la
consulta responde `REENVIO_APAGADO` y pedir o aprobar se rechazan.

Abierto, para Contabilidad: qué asiento lleva un pago que el banco informa sobre una orden `RECHAZADA`. Hasta que se decida,
una entrega con ese pago informado no se vuelve a enviar.

## Postcondiciones

- Por cada entrega autorizada existe exactamente una orden, con su historia de
  intentos completa.
- Ningún saldo queda debitado sin acuse ni acreditado sin conciliar.

## Contrato · `openapi/entregas.yaml`

```ts
export const EntradaCU28 = z.object({
  claveIdempotencia: z.string().uuid(),
  entregaId:  z.string().uuid(),
  cuentaDestinoId: z.string().uuid(),
  proveedorId: z.string().uuid().optional(),   // si se omite, enruta por prioridad
}).strict()

export const SalidaCU28 = z.object({
  ordenId: z.string().uuid(),
  estado:  z.enum(['CREADA','ENVIADA','ACREDITADA','RECHAZADA','FALLIDA','REVERSADA']),
  intentos: z.number().int(),
  referenciaProveedor: z.string().nullable(),
  proximoReintento: z.string().datetime().nullable(),
  incidenciaId: z.string().uuid().nullable(),
}).strict()

export const ErroresCU28 = {
  ENTREGA_NO_AUTORIZADA:  'AP-CU28-01',
  CUENTA_NO_VERIFICADA:   'AP-CU28-02',
  SIN_PROVEEDOR_DISPONIBLE:'AP-CU28-03',
  SALDO_NO_RETENIDO:      'AP-CU28-04',
  ORDEN_YA_EXISTE:        'AP-CU28-05',
  RECHAZO_DEFINITIVO:     'AP-CU28-06',
  FILTRO_DE_LISTADO_INVALIDO: 'AP-CU28-07',
  ENTREGA_RETENIDA_POR_MEDIDA: 'AP-CU28-08',
  // 09–22: los declaro EJEC-10 en openapi/entregas.yaml; EJEC-20b los suma aca para que la bóveda siga correlativa
  ORDEN_VIVA_EXISTENTE: 'AP-CU28-09',
  STEP_UP_REQUERIDO: 'AP-CU28-10',
  STEP_UP_INVALIDO: 'AP-CU28-11',
  CUENTA_NO_ES_DEL_BENEFICIARIO: 'AP-CU28-12',
  TITULAR_NO_CONFIRMADO: 'AP-CU28-13',
  SOLO_OPERADOR: 'AP-CU28-14',
  ORDEN_NO_RETENIDA: 'AP-CU28-15',
  ORDEN_PAGADA_NO_SE_ANULA: 'AP-CU28-16',
  EMISOR_NO_ANULA: 'AP-CU28-17',
  MOTIVO_DE_ANULACION_INVALIDO: 'AP-CU28-18',
  STEP_UP_ANULACION_REQUERIDO: 'AP-CU28-19',
  STEP_UP_ANULACION_INVALIDO: 'AP-CU28-20',
  CANCELACION_RECHAZADA: 'AP-CU28-21',
  PAGO_SIN_CONCILIAR: 'AP-CU28-22',
  PERIODO_NO_RECAUDADO:   'AP-CU28-23',
  RECAUDO_NO_CONFIRMADO:  'AP-CU28-24',
  EMISION_RETIRADA:       'AP-CU28-25',
  TURNO_SIN_TITULAR:      'AP-CU28-26',
  DUENO_NO_CONFIRMADO:    'AP-CU28-27',
  BENEFICIARIO_NO_DECIDE: 'AP-CU28-28',
  CUENTA_DEVUELTA_POR_EL_BANCO: 'AP-CU28-29',
  REENVIO_APAGADO:          'AP-CU28-30',
  CONSTANCIA_DE_NO_PAGO_INVALIDA: 'AP-CU28-31',
  NO_REENVIABLE:            'AP-CU28-32',
  REENVIO_MISMA_PERSONA:    'AP-CU28-33',
  PEDIDO_DE_REENVIO_CAMBIADO: 'AP-CU28-34',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `ENTREGA_NO_AUTORIZADA` | La entrega o el retiro todavía no fue autorizado |
| `CUENTA_NO_VERIFICADA` | La cuenta destino está pendiente, rechazada o en enfriamiento |
| `SIN_PROVEEDOR_DISPONIBLE` | Ningún proveedor activo atiende esa entidad y moneda |
| `SALDO_NO_RETENIDO` | Falta la retención previa: no se ordena contra saldo suelto |
| `ORDEN_YA_EXISTE` | Reintento con la misma clave; se devuelve la orden existente |
| `RECHAZO_DEFINITIVO` | El proveedor rechazó por un motivo que no se reintenta |
| `FILTRO_DE_LISTADO_INVALIDO` | La bandeja recibió un estado desconocido, o `antesDe` sin `antesDeId` (o al revés) |
| `ENTREGA_RETENIDA_POR_MEDIDA` | El beneficiario tiene una medida vigente sobre su cuenta, o identidad no pudo confirmar que no la tenga: la entrega queda AUTORIZADA con su saldo retenido y se desembolsa al levantarse la medida ([[CU-134 Directorio y ficha del participante, y suspensión o bloqueo de su cuenta por seguridad con debido proceso]], D-11) |
| `REENVIO_APAGADO` | Volver a enviar está apagado (`ENTREGAS_REENVIO_HABILITADO`) |
| `CONSTANCIA_DE_NO_PAGO_INVALIDA` | Falta la constancia de alguna orden rechazada, o su referencia o fecha no sirven |
| `NO_REENVIABLE` | La orden no está rechazada, ya se reenvió, hay otra orden, se informó un pago, hay un aviso del banco sin conciliar, la cuenta es la que el banco rechazó o la entrega no está autorizada |
| `REENVIO_MISMA_PERSONA` | Quiere aprobar quien pidió o cargó la constancia |
| `PEDIDO_DE_REENVIO_CAMBIADO` | El pedido o la cuenta destino que se aprueban ya no son los vigentes |
| `ORDEN_VIVA_EXISTENTE` | 409: la entrega ya tiene una orden viva y el pedido trae OTRA clave (R-DES-01) |
| `STEP_UP_REQUERIDO` | Emitir sin `evidenciaMfa` (obligatoria desde el fin de la convivencia) |
| `STEP_UP_INVALIDO` | `evidenciaMfa` ajena, vencida, ya usada, o de otro acto, entrega o monto |
| `CUENTA_NO_ES_DEL_BENEFICIARIO` | La cuenta destino no es del beneficiario de la entrega (R10-01) |
| `TITULAR_NO_CONFIRMADO` | No se puede confirmar el usuario titular del cobro: no se paga (R10-01) |
| `SOLO_OPERADOR` | 403: emitir o anular desde una sesión que no es de operador (H9) |
| `ORDEN_NO_RETENIDA` | Anular una orden que no está RETENIDA, o que cambió mientras se anulaba |
| `ORDEN_PAGADA_NO_SE_ANULA` | El proveedor informó que la orden se pagó: no se anula (habilitaría un segundo pago) |
| `EMISOR_NO_ANULA` | Quien emitió la orden no la anula (R-SEG-04) |
| `BENEFICIARIO_NO_DECIDE` | Quien cobra la entrega no anula su orden de desembolso (R-DES-07, condición 105) |
| `MOTIVO_DE_ANULACION_INVALIDO` | Motivo de anulación vacío o fuera de largo |
| `STEP_UP_ANULACION_REQUERIDO` | Anular sin `evidenciaMfa` (fin de la convivencia) |
| `STEP_UP_ANULACION_INVALIDO` | `evidenciaMfa` de anulación inválida, ya usada o atada a otro recurso que la orden |
| `CANCELACION_RECHAZADA` | 409: el proveedor no canceló la orden (puede haberla pagado): sigue RETENIDA con incidencia CRITICA |
| `PAGO_SIN_CONCILIAR` | 409: una orden anterior CANCELADA o RECHAZADA tiene un pago informado sin conciliar (R10-43) |
| `PERIODO_NO_RECAUDADO` | `aportes` informa HOY un faltante del período mayor que el pendiente del fondeo (una reversa, un reembolso o una compensación devolvió cuotas a pendiente después del fondeo): no sale la plata (R20-01) |
| `RECAUDO_NO_CONFIRMADO` | `aportes` no respondió, o respondió el recaudo de otro período: denegar por omisión; reintentar con la misma clave |
| `EMISION_RETIRADA` | `POST /desembolsos` (410): con el pozo fondeado la orden la emite el sistema |
| `TURNO_SIN_TITULAR` | El dueño del turno ya no está en el grupo: no se le paga la bolsa, aunque la entrega ya estuviera autorizada |
| `DUENO_NO_CONFIRMADO` | `grupos` no respondió, o nombra a otra persona que la copia local todavía no conoce: se reintenta |
| `CUENTA_DEVUELTA_POR_EL_BANCO` | El banco ya devolvió esta entrega porque esa cuenta no la puede recibir (cerrada, inexistente, de otro titular, de otra moneda o inactiva): hace falta otra cuenta del beneficiario |

**Bandeja de desembolsos (backoffice carril A · H8).** `GET /desembolsos` (`listarDesembolsos`,
`ENTREGA_EJECUTAR` o `AUDITORIA_LEER`) muestra por omisión las excepciones que esperan a una persona
—`RECHAZADA`, `DEVUELTA_POR_BANCO` y `EN_PROCESO`—, con el monto y su moneda, la cantidad de intentos y
el resultado y código de error del último. No devuelve cuenta destino, glosa ni referencia del
proveedor. Pagina por `(creadaEn, id)` de la más reciente a la más antigua.

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `esReintentable(codigoError)` | Clasifica el error del proveedor; puro y con tabla explícita |
| Átomo | `proximoIntento(numero, politica)` | Espera creciente con jitter; puro |
| Molécula | `OrdenDesembolsoRepositorio` · `IntentoDesembolsoRepositorio` | Persistencia y unicidad por clave |
| Molécula | `EnrutadorDeProveedores` | Elige proveedor por entidad, moneda, prioridad y salud |
| Molécula | `AdaptadorDesembolso` | Uno por proveedor, misma interfaz |
| Organismo | `CU28EmitirOrden` · `CU28ProcesarAcuse` | Transacción: estado, retención, custodia, asiento y evento |
| Página | Trabajo `desembolsar` · `POST /webhooks/:proveedor/desembolsos` | Traduce y delega |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `desembolso.ordenado` | Trabajo de ejecución con reintentos y aviso al beneficiario | `TESORERIA_OPERAR` |
| `desembolso.acreditado` | Liberación de retención, asiento, conciliación y aviso | — |
| `desembolso.fallido` | Reposición del saldo, incidencia con SLA y aviso con alternativa | — |
| — | Trabajo que vence SLA de incidencias y escala al responsable | — |

## Interfaz

- **App:** *Mi entrega*: la línea de tiempo real —autorizada, enviada al banco,
  acreditada— con la fecha de cada paso y, si algo falla, qué se está haciendo y
  qué puede hacer él.
- **Backoffice:** cola de desembolsos por estado y antigüedad, con los intentos y el
  mensaje literal del proveedor, e incidencias ordenadas por SLA restante.

## Restricciones aplicables

`R-BIL-01` · `R-BIL-02` · `R-BIL-06` · `R-BIL-09` · `R-BIL-12` · `R-AUD-01` ·
`R-AUD-05` · `R-DES-01` · `R-DES-02` · `R-DES-07`

## Evidencia que deja

[[orden_desembolso]] · [[intento_desembolso]] · [[historial_estado_entrega]] ·
[[incidencia_entrega]] · [[movimiento_custodia]] · [[asiento_contable]] ·
[[excepcion_conciliacion]] · `evento_dominio`

## Criterios de aceptación

```gherkin
Dada una entrega autorizada con cuenta destino verificada
Cuando se emite la orden de desembolso
Entonces existe una orden_desembolso con clave_idempotencia
Y un intento_desembolso número 1

Dada una orden ya emitida
Cuando el trabajo se ejecuta de nuevo con la misma clave
Entonces se devuelve la orden existente y no se crea una segunda

Dado un proveedor que responde cuenta inexistente
Cuando se procesa la respuesta
Entonces la orden queda RECHAZADA sin programar reintento
Y el saldo vuelve a estar disponible para el beneficiario

Dada una orden acreditada que no cruza con el extracto bancario
Cuando se intenta cerrar el día
Entonces el cierre no puede marcarse cuadrado

# Bandeja de desembolsos (backoffice carril A)
Dadas una orden RECHAZADA y una ACREDITADA
Cuando Tesorería abre la bandeja de desembolsos sin filtro
Entonces ve solo la rechazada, con su último código de error

Dadas dos órdenes rechazadas
Cuando Tesorería recorre la bandeja de a una
Entonces ve cada una una sola vez, de la más reciente a la más antigua, y la última página cierra sin cursor

Dado un beneficiario con una medida vigente sobre su cuenta
Cuando se emite la orden de desembolso
Entonces se rechaza con ENTREGA_RETENIDA_POR_MEDIDA
Y la entrega sigue AUTORIZADA sin ninguna orden_desembolso

Dada una entrega retenida por una medida de CU-134
Cuando la emisión se reintenta con la misma clave y luego la medida se libera
Entonces mientras está retenida no hay orden ni evento de desembolso
Y liberada la misma clave emite una sola orden por el neto de la entrega

# Segundo factor de Tesorería y bitácora sin datos de la persona (EJEC10)
Dada una entrega autorizada
Cuando Tesorería emite la orden con su segundo factor
Entonces nace la orden y ese segundo factor queda usado

Dada una entrega autorizada y vencida la convivencia del segundo factor
Cuando Tesorería emite la orden sin segundo factor o con el de otra persona
Entonces se rechaza con AP-CU28-10 o AP-CU28-11 y no nace ninguna orden

Dada una entrega autorizada por una persona
Cuando esa misma persona intenta emitir la orden con su segundo factor
Entonces se rechaza con AP-CU22-04 y su segundo factor no se gasta

Dado un beneficiario que registra su cuenta y cobra su entrega
Cuando se fondea, se autoriza y se emite la orden
Entonces la bitácora del sistema no guarda importes ni datos de la persona

# Orden en vuelo hacia una cuenta que dejó de estar apta (EJEC10, R10-18)
Dada una orden en vuelo cuya cuenta destino dejó de estar verificada
Cuando el proveedor informa que pagó
Entonces la orden queda RETENIDA, no se acredita y la entrega no se da por entregada
Y se abre una incidencia CRITICA del sistema

Dada una orden RETENIDA sin pago informado
Cuando otro operador, distinto de quien la emitió, la anula con su segundo factor
Entonces la orden queda CANCELADA y su incidencia resuelta
Y la entrega vuelve a admitir una orden hacia una cuenta apta

Dada una orden RETENIDA sin pago informado
Cuando la anula quien cobra la entrega
Entonces se rechaza con AP-CU28-28 y la orden sigue RETENIDA

Dada una orden enviada al proveedor
Cuando el proveedor contesta TIMEOUT
Entonces el intento queda TIMEOUT y no FALLIDO, porque no se sabe si pagó

Dada una orden enviada al proveedor
Cuando el proveedor contesta un error que no deja dudas
Entonces el intento queda FALLIDO

Dada una orden RETENIDA cuyo proveedor contestó un fallo sin código
Cuando se anula sin que el proveedor sepa si pagó
Entonces el intento queda TIMEOUT y la orden ANULACION_PENDIENTE, nunca CANCELADA

Dada una orden RETENIDA cuyo proveedor contestó un código que no es de no ejecutada
Cuando se anula sin que el proveedor sepa si pagó
Entonces el intento queda TIMEOUT y la orden ANULACION_PENDIENTE

Dada una orden enviada al proveedor
Cuando el proveedor contesta CUENTA_CERRADA
Entonces el intento queda FALLIDO y la orden RECHAZADA

Dada una orden RETENIDA cuyo proveedor contestó CUENTA_INACTIVA
Cuando se anula
Entonces el intento queda FALLIDO y la orden CANCELADA sin preguntarle al proveedor

# Sin intentos con desenlace desconocido (EJEC10, R10-33): no se libera sin conciliar
Dada una orden emitida
Cuando el proveedor contesta cuatro veces sin saber si pagó
Entonces la orden queda RETENIDA, no sale desembolso_rechazado, hay incidencia y la entrega no admite otra orden

Dada una orden cuyo proveedor contestó sin saber si pagó
Cuando después contesta CUENTA_CERRADA
Entonces la orden queda RETENIDA y no se anuncia el rechazo, porque el primer intento pudo pagarse

Dada una orden emitida
Cuando el proveedor declara no ejecutado cada intento hasta agotarlos
Entonces la orden queda RECHAZADA con su evento y la entrega admite otra orden

Dada una orden emitida
Cuando el proveedor contesta CUENTA_CERRADA en su único intento
Entonces la orden queda RECHAZADA con su evento

# El desenlace desconocido que se resuelve como pagado (EJEC10, R10-37)
Dada una orden RETENIDA por desenlace desconocido
Cuando el proveedor confirma el pago sobre una cuenta apta
Entonces la orden queda ACREDITADA, la entrega ENTREGADA, sale un desembolso_acreditado cuyo asiento cuadra y la incidencia de desenlace queda resuelta, sin incidencia de recupero

Dada una orden RETENIDA acreditada por el pago tardío
Cuando el proveedor repite la misma confirmación
Entonces no se acredita dos veces ni sale un segundo evento

Dada una orden RETENIDA por desenlace cuya cuenta destino dejó de estar apta
Cuando el proveedor confirma el pago
Entonces sigue RETENIDA, sin acreditar, con incidencia CRITICA

Dada una orden RETENIDA porque su cuenta dejó de estar apta (R10-18, no por desenlace)
Cuando la cuenta vuelve a estar apta y el proveedor informa un pago
Entonces sigue RETENIDA: la decide una persona

Dada una orden RETENIDA por desenlace
Cuando el proveedor confirma el pago con el monto exacto de la orden
Entonces se acredita una vez


# El pago confirmado durante la anulación pendiente, y el barrido de estados (EJEC10, R10-40, R10-42, R10-43)
Dada una orden en ANULACION_PENDIENTE
Cuando el proveedor confirma el pago sobre una cuenta apta
Entonces queda ACREDITADA una vez, la entrega ENTREGADA, el asiento cuadra y la anulacion queda sin efecto

Dada la orden acreditada durante la anulacion
Cuando el proveedor repite la confirmacion (con y sin monto)
Entonces no se acredita otra vez

Dada una anulacion en curso
Cuando el pago se confirma mientras se le pide la cancelacion al proveedor y este despues CONFIRMA la cancelacion
Entonces la orden sigue ACREDITADA, 409 AP-CU28-16 y una incidencia CRITICA por la contradiccion

Dada la orden acreditada durante la anulacion
Cuando el operador vuelve a anular con la cancelacion confirmada
Entonces 409 AP-CU28-15 y nada se mueve

Dada una orden en ANULACION_PENDIENTE
Cuando llegan cuatro confirmaciones a la vez (dos referencias)
Entonces se acredita una sola vez y la otra referencia abre ENTREGA_DUPLICADA

Dada la orden acreditada durante la anulacion
Cuando el proveedor informa OTRA referencia (con monto distinto)
Entonces nada se mueve y se abre ENTREGA_DUPLICADA una vez

Dada una orden en ANULACION_PENDIENTE
Cuando el proveedor informa un monto distinto
Entonces vuelve a RETENIDA con MONTO_NO_COINCIDE, sin acreditar ni datos de anulacion colgados

Dada una orden en ANULACION_PENDIENTE
Cuando el pago llega sobre una cuenta que dejo de estar apta
Entonces vuelve a RETENIDA con el pago anotado e incidencia CRITICA, sin acreditar

Dada una orden RECHAZADA (fallo definitivo)
Cuando el proveedor informa despues que pago
Entonces queda anotado con una incidencia CRITICA de posible doble pago (una sola), sin acreditar

Dada una orden CANCELADA con la cancelacion confirmada
Cuando el proveedor informa despues un pago
Entonces la orden siguiente se frena con 409 AP-CU28-22

Dada una orden CANCELADA sin pago informado
Cuando se emite otra
Entonces se emite (control R10-23)

Dada una RETENIDA por desenlace con un pago retenido por cuenta no apta
Cuando la cuenta vuelve a estar apta y el proveedor reenvia el pago
Entonces se acredita y la incidencia de recupero se resuelve

Dada una RETENIDA con monto en discusion sobre cuenta apta
Cuando llega otra referencia
Entonces la incidencia no manda «gestionar el recupero»

Dada una entrega autorizada cuyo período aportes informa recaudado completo
Cuando Tesorería emite la orden
Entonces CU-28 le pregunta el recaudo a aportes justo antes
Y la orden nace por el pozo

Dada una entrega autorizada cuyo período aportes informa con sobrante
Cuando Tesorería emite la orden
Entonces la orden nace

Dada una orden de desembolso emitida y un aviso del proveedor con firma válida y monto igual al de la orden
Cuando el receptor de avisos lo recibe
Entonces la orden queda ACREDITADA y se publica un solo desembolso_acreditado

Dada una orden ya acreditada por un aviso firmado
Cuando el mismo aviso llega por segunda vez
Entonces la orden sigue ACREDITADA y no se acredita de nuevo

Dado un aviso firmado con el timestamp en el borde de la ventana de cinco minutos
Cuando el receptor lo recibe
Entonces se acepta a ±300 segundos y se rechaza a ±301 sin efecto

Dado un aviso con firma mala, secreto ajeno, cuerpo alterado o timestamp cambiado tras firmar
Cuando el receptor lo recibe
Entonces se rechaza como firma inválida y la orden no cambia

Dado un aviso firmado con cuerpo ilegible o sobre una orden inexistente
Cuando el receptor lo recibe
Entonces se rechaza sin efecto

Dado un aviso firmado con monto o moneda distintos de los de la orden
Cuando el receptor lo recibe
Entonces no se acredita lo que vino y la orden no queda ACREDITADA

# La entrega pagada dice cuando y cuanto se pago (304)
Dada una entrega con descuentos y su orden emitida
Cuando el proveedor confirma el pago
Entonces la entrega guarda el neto pagado y la fecha de la orden acreditada, no la bolsa

Dada una orden retenida
Cuando el pago se confirma tarde
Entonces la entrega tambien guarda su fecha y su monto

Dada una orden emitida
Cuando el proveedor informa un pago por otro monto
Entonces no se acredita y la entrega sigue sin fecha ni monto

Dadas entregas pagadas antes sin fecha ni monto
Cuando se aplica la correccion de datos, una y otra vez
Entonces se completan desde su orden acreditada, sin pisar ni inventar

Dada una entrega ya confirmada
Cuando el banco devuelve la plata
Entonces la orden queda DEVUELTA_POR_BANCO, la entrega vuelve a estar por pagar y sale el contra-asiento exacto

Dada una entrega devuelta porque la cuenta está cerrada
Cuando se paga de nuevo
Entonces no se puede a la misma cuenta (AP-CU28-29), sí a otra, y se confirma una segunda vez

Dada una entrega ya confirmada
Cuando el banco devuelve un importe distinto del pagado
Entonces no se mueve nada y queda una sola incidencia crítica

Dada una entrega ya confirmada
Cuando el banco la devuelve por un motivo que no conocemos
Entonces se guarda como OTRO y se puede pagar de nuevo a la misma cuenta

Dada una orden devuelta por el banco
Cuando el proveedor informa otro pago de esa orden
Entonces queda una incidencia crítica y no se emite otra orden hasta conciliarla

Dada una orden con más de un intento sin desenlace conocido
Cuando el banco devuelve la plata de uno
Entonces la entrega no se libera y la orden queda RETENIDA para conciliar

Dada una orden que el banco había rechazado
Cuando llega una devolución de esa orden
Entonces la orden no cambia y queda una incidencia crítica

Dados unos pagos y unas devoluciones
Cuando llegan en cualquier orden
Entonces la entrega se libera solo si cada pago hecho o posible tiene su devolución

Dada una entrega confirmada con otro intento sin desenlace
Cuando el banco devuelve el pago
Entonces no se libera y queda una sola incidencia crítica

Dada una orden retenida con un pago informado y otro intento sin desenlace
Cuando el banco devuelve ese pago
Entonces sigue RETENIDA con sus incidencias abiertas

Dado un intento sin respuesta
Cuando el proveedor confirma tarde ese pago
Entonces se cierra ESE intento y la devolución que sigue se aplica

Dada una orden agotada sin desenlace que el banco devolvió
Cuando llega la confirmación tardía
Entonces no se da por entregada: puede ser la plata que volvió

Dado un pago de otro importe
Cuando llegan 0, 1 o 2 devoluciones, repetidas y en cualquier orden
Entonces la entrega no se paga otra vez y su incidencia sigue abierta hasta que la cierra una persona

Dada una devolución repetida o de otro importe
Cuando hay dos pagos
Entonces cuenta una sola vez, o ninguna, y no se libera

Dada una devolución ya usada por una orden
Cuando el banco la informa para otra
Entonces no cuenta: la otra no se libera y queda para conciliar

Dada una devolución por otro importe
Cuando llega un pago por otro importe con la misma referencia y después una devolución entera
Entonces el pago queda anotado y la entrega no se paga otra vez

Dado un pago ya anotado por su importe
Cuando llega con la misma referencia y otro importe
Entonces es otro hecho: queda para conciliar y ninguna devolución lo compensa

Dada una entrega confirmada con otro intento sin desenlace y una devolución por conciliar
Cuando el proveedor aclara que ese intento no se ejecutó
Entonces la devolución se aplica una sola vez y la entrega se puede pagar de nuevo

Dada una orden retenida sin saber si se pagó y una devolución por conciliar
Cuando el proveedor aclara el otro intento
Entonces la devolución se aplica y nada se da por entregado

Dada una orden en vuelo con un intento sin desenlace
Cuando el proveedor aclara que no se ejecutó
Entonces se cierra ese intento, sin inventar otro, y la orden queda rechazada

Dada una orden retenida sin saber si se pagó
Cuando el proveedor vuelve a decir que no sabe
Entonces no suma otro pago posible, y una devolución entera alcanza

Dada una referencia de devolución que otra orden ya usó
Cuando el banco la informa para una orden sin pagos
Entonces queda un solo caso para conciliar y ninguna de las dos cambia

Dada una referencia de más de 80 caracteres
Cuando el banco devuelve un pago
Entonces no se mueve nada, no cuenta como devolución y queda un caso por referencia

Dada una orden rechazada por el banco
Cuando una persona la pide con la constancia y otra la aprueba
Entonces sale una sola orden nueva, con un solo asiento que cuadra al acreditarse

Dado un pedido de reenvío
Cuando lo aprueba quien lo pidió, o se escribe así en la base
Entonces se rechaza con AP-CU28-33 y R-DES-11

Dada una orden rechazada
Cuando se pide sin la constancia del banco, con una fecha futura o de otra orden
Entonces se rechaza con AP-CU28-31 y no queda pedido

Dado el interruptor apagado
Cuando se consulta, se pide o se aprueba
Entonces dice REENVIO_APAGADO, rechaza con AP-CU28-30 y no escribe nada

Dado un reenvío
Cuando quien actúa no es operador, falta el segundo factor o el pedido no es el que se miró
Entonces se rechaza con AP-CU28-14, AP-CU28-10 o AP-CU28-34

Dado un reenvío aprobado
Cuando el mismo botón llega otra vez
Entonces devuelve la misma orden y no sale una segunda

Dada una orden nueva también rechazada
Cuando se la vuelve a pedir
Entonces solo la nueva necesita constancia y sale una tercera

Dado un pedido de reenvío
Cuando dos personas lo aprueban a la vez, o la misma dos veces a la vez
Entonces sale una sola orden nueva

Dado que el banco informa tarde el pago de la orden rechazada
Cuando todavía no se reenvió
Entonces frena con PAGO_INFORMADO y no sale ninguna orden ni asiento

Dado un reenvío ya aprobado
Cuando el banco informa tarde el pago de la orden vieja
Entonces queda una incidencia CRITICA y se acredita una sola vez

Dado un aviso de pago tardío que se está escribiendo
Cuando se aprueba a la vez
Entonces la aprobación lo espera y no sale otra orden

Dado un pedido de reenvío
Cuando se aprueba sin segundo factor o con el de otra persona
Entonces no sale nada; con el propio sale la orden y la evidencia queda gastada

Dada una orden rechazada con una devolución parcial o total del banco
Cuando se la quiere pedir
Entonces frena con AVISO_SIN_CONCILIAR

Dado un pedido de reenvío
Cuando antes de aprobarlo el banco devuelve plata de la orden rechazada
Entonces no sale otra orden

Dada una devolución que se está escribiendo
Cuando se aprueba a la vez
Entonces la aprobación la espera y no sale otra orden

Dada una orden rechazada por la cuenta
Cuando quien cobra no registró otra
Entonces no se puede volver a enviar a la misma

Dada otra cuenta verificada
Cuando se mira el reenvío
Entonces se ve el banco y solo los últimos dígitos, y la orden nueva sale a esa cuenta

Dado que la cuenta cambió desde que se miró
Cuando se aprueba con la anterior
Entonces se rechaza con AP-CU28-34

Dada una orden con constancia
Cuando la base rechaza una escritura sobre ella
Entonces el error no repite la referencia del banco

Dado un pedido de reenvío
Cuando quien lo hizo le pone otra firma en la base para aprobarlo
Entonces la base lo rechaza con R-DES-12

Dado un reenvío aprobado
Cuando se intenta borrar la aprobación o cambiar la constancia
Entonces la base lo rechaza con R-DES-12

Dado un pedido sin aprobar
Cuando otra persona lo vuelve a pedir
Entonces queda entero a su nombre y la primera lo puede aprobar

Dada una orden rechazada con un pago informado
Cuando se intenta escribir la aprobación
Entonces no se escribe

Dada una devolución cuya incidencia ya se resolvió
Cuando se quiere pedir o aprobar
Entonces sigue frenado

Dada la consulta de un reenvío
Cuando muestra la cuenta, también con el interruptor apagado
Entonces queda quién la leyó, de quién y desde dónde

Dado un pedido de reenvío
Cuando se cambia la constancia en la base antes de aprobar
Entonces ese pedido ya no se puede aprobar ni reponer
```

## Ver también

[[CU-11 Retirar saldo]] · [[CU-18 Registrar y verificar una cuenta bancaria de destino]] · [[CU-22 Liquidar y entregar el fondo]] · [[CU-50 Conciliar la custodia y verificar el encaje]] · [[CU-99 Dar de alta un proveedor de pago y enrutar el cobro]]
