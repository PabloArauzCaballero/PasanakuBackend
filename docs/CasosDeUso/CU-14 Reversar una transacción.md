---
tags:
  - caso-uso
  - modulo/10-billetera-custodia-y-dinero-electronico
  - modulo/09-auditoria-reportes-y-cumplimiento
codigo: CU-14
criticidad: alta
actores: [Operador, Supervisor]
normas: [Ley 393 (conservación e integridad), ASFI riesgo operativo]
---

# CU-14 — Reversar una transacción

> **Objetivo.** Corregir un error **sin borrar ni editar nada**: el error y su
> corrección conviven en el extracto, que es lo que exige cualquier contabilidad
> seria y lo que espera un auditor.

## Actores y disparador

- **Actor principal:** operador de soporte u operaciones.
- **Actor secundario:** supervisor que autoriza.
- **Disparadores:** error operativo; contracargo del proveedor; anulación de una
  entrega; orden de autoridad.

## Precondiciones

1. Existe la [[transaccion_billetera]] original en estado `APLICADA`.
2. No existe ya un reverso ejecutado sobre ella (`R-BIL-15`).
3. La cuenta afectada tiene saldo suficiente si el reverso implica debitar.

## Flujo principal

1. Se crea [[reverso_transaccion]] con `tipo` (`ANULACION`, `CONTRACARGO`,
   `ERROR_OPERATIVO`, `ORDEN_AUTORIDAD`), `motivo` y `monto_reversado`.
2. Otra persona autoriza, en otra petición y con su propio token (`autorizada_por` ≠
   `solicitada_por`, `R-SEG-04`, `R-BIL-27`, P-13). La solicitud se registra primero en
   [[solicitud_reverso]] (`POST /billetera/reversos`) y no mueve saldo; la autorización
   (`POST /billetera/reversos/{solicitudId}/autorizacion`) la ejecuta una sola vez.
3. **En una sola transacción**:
   - se crea una nueva [[transaccion_billetera]] `tipo='REVERSO'` con los
     [[movimiento_billetera]] espejados (débito donde hubo crédito y viceversa);
   - la original **no se modifica**: solo se enlaza por `transaccion_original_id`;
   - se genera el [[asiento_contable]] de reversa con `asiento_reversa_id` (CU-24 `reversar`: inverso exacto,
     `REVERSADO`), **si la original tenía asiento**, y la transacción `REVERSO` nace apuntándolo
     (`asiento_contable_id`); una original sin asiento no lo tiene y su reverso tampoco (B-47). Un asiento se
     reversa una sola vez (`R-AUD-15`): si otro camino ya lo reversó, se adopta ese contra-asiento (R7-15). Una
     transacción y su asiento van 1:1 (`R-BIL-33`);
   - si el reverso afecta un devengo, se dispara
     [[CU-33 Devolver comisión y emitir nota de crédito]];
   - se emite `evento_dominio` `TRANSACCION_REVERSADA`.
4. Si el motivo es `ERROR_OPERATIVO`, se registra además
   [[CU-54 Registrar un evento de riesgo operativo]] con la pérdida asociada.
5. Se notifica al titular con la explicación en lenguaje llano.

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 3a | El saldo ya se gastó y quedaría negativo | El reverso genera una obligación de restitución en lugar de saldo negativo: **nunca se permite descubierto** (`R-BIL-02`) |
| 2a | No hay segundo aprobador | La reversa no se ejecuta: la solicitud queda `SOLICITADA` |
| 2b | Quien pidió intenta autorizar su propia solicitud | `AP-CU14-02`; nada se mueve (`R-BIL-27`) |
| 2c | Se autoriza dos veces la misma solicitud | `AP-CU14-05`; el reverso existe una sola vez |
| 2d | El asiento ya tiene un contra-asiento que no es su inverso exacto | `AP-CU14-06`; nada se escribe |
| 2f | Se reversa la cuota de alguien que se fue de un grupo que ya terminó, o el pago de ese reparto | `AP-CU14-01`; esa plata ya se repartió ([[CU-215 Repartir lo que queda al terminar el grupo]]) |
| 2e | Se reversa una inversión que ya se rescató, entera o en parte | `AP-CU14-07`; no se paga dos veces el mismo capital (`R-BIL-39`). Primero se reversa el rescate. Reversar un rescate devuelve ese capital a su orden y se puede volver a rescatar |
| 2f | Se reversa (con el interruptor encendido) una cuota pagada con QR y la persona no tiene billetera activa, o la cuota no está en el mayor | `AP-CU14-14`; no se mueve nada |
| 2g | El movimiento ya se devolvió por otra vía, entero o en parte | `AP-CU14-01`, al pedir y al autorizar; entre todas las vías no vuelve más de lo que se movió (`R-BIL-51`) |
| 2h | Quien pide o quien autoriza tiene una billetera en la transacción, propia, de su negocio o de su grupo | `AP-CU14-08`; nada se mueve (`R-BIL-46`) |
| 2i | No se puede comprobar si el negocio o el grupo de la transacción es suyo | `AP-CU14-09`; nada se mueve |
| 2j | La solicitud no se va a autorizar | La rechaza quien la pidió, u otra persona con el permiso y sin parte, con su motivo: queda `RECHAZADA` con quién, cuándo y por qué, no mueve saldo y se puede pedir de nuevo |
| 2k | Al autorizarla, quien la pidió tiene parte (o pasó a tenerla) | `AP-CU14-10`: la solicitud queda `CADUCADA`, nada se mueve y otra persona la pide de nuevo |
| 2l | Se pide o se autoriza a mano la reversa de una compra entregada o de un pago con QR | `AP-CU14-11` o `AP-CU14-12`; nada se mueve. Una solicitud pendiente de esas se puede rechazar |
| 2m | Se pide o se autoriza a mano la reversa de una cuota pagada con QR | `AP-CU14-13`; nada se mueve y el caso va a Finanzas. Una pagada con saldo se reversa como siempre |
| 2n | Se quiere deshacer un reverso, de lo que sea | `AP-CU14-01`, al pedir y al autorizar, y lo frena la base (`R-BIL-53`); nada se mueve. El mensaje dice qué hacer: registrar la operación, pagar la cuota o pedir el reembolso de nuevo |
| 1a | Se intenta reversar dos veces | Rechazo por unicidad (`R-BIL-15`) |
| — | Se reversa un débito de inversión, un rescate o el pago de una compra del mercado | Es el mismo espejo: cada pata vuelve en sentido contrario (la custodia de inversión o el vendedor devuelven lo recibido), la original queda íntegra y, si la contraparte ya gastó, se genera la obligación de restitución. Probado en `CU13InversionTest`, `CU13MercadoTest` y `CU12RescateTest` (casos `compensa`) |
| — | Contracargo del proveedor | Además del reverso, se abre disputa y se evalúa cargo al usuario según contrato |

## Postcondiciones

- La transacción original sigue existiendo, íntegra y visible.
- El extracto del usuario muestra el movimiento y su corrección.

## Contrato · `openapi/nucleo-financiero.yaml`

`listarReversosPendientes` (3.13.0): lo que espera la segunda firma, con el asiento que saldría y por qué quien mira no puede autorizar. No autoriza nada: al firmar se comprueba todo otra vez.

`listarSolicitudesDeReverso` (3.32.0, `CONTABILIDAD_LIBRO_LEER`): todo reverso pedido en cualquier estado, con quién lo pidió, quién lo resolvió, su cuota y la transacción que devolvió la plata. Los de antes de [[solicitud_reverso]] salen sin solicitante. Deja rastro de lectura. Se pide desde la operación del libro (`verOperacionContable` trae `reverso`, con su impedimento si hoy no se puede) con `REVERSO_SOLICITAR`, que pide y no autoriza ni rechaza lo ajeno. Desde 3.57.0 `REVERSO_AUTORIZAR` autoriza o rechaza y ya no pide: ningún rol sembrado lleva los dos.

```ts
export const EntradaCU14 = z.object({
  claveIdempotencia: z.string().uuid(),
  transaccionOriginalId: z.string().uuid(),
  tipo:   z.enum(['ANULACION','CONTRACARGO','ERROR_OPERATIVO','ORDEN_AUTORIDAD']),
  motivo: z.string().min(20).max(300),
}).strict()   // sin autorizador: lo da el token de la segunda petición (P-13)

export const SalidaSolicitudCU14 = z.object({
  solicitudId: z.string().uuid(),
  estado: z.enum(['SOLICITADA','EJECUTADA']),
}).strict()

export const SalidaCU14 = z.object({
  reversoId: z.string().uuid(),
  transaccionReversoId: z.string().uuid(),
  generaObligacionDeRestitucion: z.boolean(),
}).strict()

export const ErroresCU14 = {
  TRANSACCION_NO_REVERSABLE: 'AP-CU14-01',
  FALTA_AUTORIZACION: 'AP-CU14-02',
  SALDO_INSUFICIENTE_PARA_REVERSO: 'AP-CU14-03',
  FILTRO_DE_LISTADO_INVALIDO: 'AP-CU14-04',
  SOLICITUD_NO_PENDIENTE: 'AP-CU14-05',
  CONTRA_ASIENTO_NO_INVERSO: 'AP-CU14-06',
  INVERSION_YA_RESCATADA: 'AP-CU14-07',
  BENEFICIARIO_NO_DECIDE: 'AP-CU14-08',
  INTERES_NO_VERIFICABLE: 'AP-CU14-09',
  SOLICITUD_CADUCADA: 'AP-CU14-10',
  COMPRA_ENTREGADA_SIN_REVERSA: 'AP-CU14-11',
  PAGO_CON_QR_SIN_REVERSA: 'AP-CU14-12',
  CUOTA_CON_QR_SIN_REVERSA: 'AP-CU14-13',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `TRANSACCION_NO_REVERSABLE` | No está aplicada, ya fue reversada (R-BIL-15), ya se devolvió por otra vía (R-BIL-51) o es un reverso (R-BIL-53) |
| `FALTA_AUTORIZACION` | Quien autoriza no puede ser quien solicita (R-SEG-04, R-BIL-27) |
| `SALDO_INSUFICIENTE_PARA_REVERSO` | Se generó obligación de restitución en su lugar |
| `FILTRO_DE_LISTADO_INVALIDO` | El listado recibió un estado desconocido, o `antesDe` sin `antesDeId` (o al revés) |
| `SOLICITUD_NO_PENDIENTE` | La solicitud no existe o ya fue resuelta: autorizarla de nuevo no ejecuta otra vez |
| `CONTRA_ASIENTO_NO_INVERSO` | El asiento ya tiene un contra-asiento (escrito por otro camino) que no es su inverso exacto: no se adopta, nada se escribe y la solicitud sigue pendiente hasta que se corrija el mayor (R7-18) |
| `INVERSION_YA_RESCATADA` | Esa inversión ya se rescató: devolverla otra vez saldría del capital de otra persona |
| `BENEFICIARIO_NO_DECIDE` | Quien pide o quien autoriza tiene una billetera en la transacción: propia, de su negocio o de un grupo que integra, integró o creó (R-BIL-46) |
| `INTERES_NO_VERIFICABLE` | `publicidad` o `grupos` no contestó si el negocio o el grupo es de esa persona: no se reversa hasta saberlo |
| `SOLICITUD_CADUCADA` | Al autorizar se vio que quien la pidió tiene parte: la solicitud se cerró sola y se pide de nuevo |
| `COMPRA_ENTREGADA_SIN_REVERSA` | La transacción es el pago de una compra ya entregada: no se reversa a mano, el caso se registra en Soporte |
| `PAGO_CON_QR_SIN_REVERSA` | Es un pago con QR: no se reversa a mano mientras `REVERSO_DE_PAGO_CON_QR_HABILITADO` esté apagado |
| `CUOTA_CON_QR_SIN_REVERSA` | Es una cuota pagada con QR: no se reversa a mano mientras `REVERSO_DE_CUOTA_CON_QR_HABILITADO` esté apagado |

**Listado de reversos (backoffice carril A · H8).** `GET /contabilidad/reversos` (`listarReversos`,
`AUDITORIA_LEER`) filtra por `estados` (sin filtro: todos) y pagina por `(solicitadaEn, id)` del más
reciente al más antiguo. El monto viaja como cadena **sin moneda** (la tabla no la modela; ambigüedad
A-7 del carril).

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `espejarMovimientos` | Invierte débitos y créditos; puro |
| Molécula | `ReversoRepositorio` | Expediente del reverso |
| Molécula | `TransaccionBilleteraRepositorio` | Alta de la transacción compensatoria |
| Organismo | `CU14ReversarTransaccion` | Transacción: compensación, asiento de reversa y riesgo operativo |
| Página | `POST /billetera/transacciones/:id/reverso` | Traduce y delega, sin lógica |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `transaccion.reversada` | Asiento de reversa, devolución de comisión y aviso | `REVERSO_AUTORIZAR` |
| `riesgo.evento_registrado` | Base de pérdidas si el motivo es error operativo | — |

## Interfaz

- **App:** El extracto muestra el movimiento y su corrección, nunca solo el resultado.
- **Backoffice:** Formulario de reverso con doble aprobación y motivo obligatorio.

## Restricciones aplicables

`R-AUD-01` · `R-AUD-03` · `R-AUD-06` · `R-AUD-15` · `R-BIL-33` · `R-BIL-02` · `R-BIL-15` · `R-BIL-27` · `R-BIL-39` · `R-BIL-51` · `R-SEG-04`

## Evidencia que deja

[[reverso_transaccion]] · dos [[transaccion_billetera]] enlazadas ·
[[asiento_contable]] de reversa · [[evento_riesgo_operativo]] (si aplica)

## Criterios de aceptación

```gherkin
Dada una inversión de 1000 ya rescatada
Cuando dos personas la reversan
Entonces se rechaza con AP-CU14-07 y la custodia conserva lo ajeno

Dado un rescate de 1000 reversado por error
Cuando se vuelve a rescatar
Entonces se acreditan los 1000 y ni un centavo más

Dada una transacción aplicada por Bs 300
Cuando se reversa
Entonces existe una nueva transaccion_billetera de tipo REVERSO por Bs 300
Y la transacción original conserva sus movimientos sin cambios

Dado un intento de UPDATE sobre movimiento_billetera
Cuando lo ejecuta el rol de aplicación
Entonces la base de datos lo rechaza (R-AUD-01)

Dado un reverso que dejaría el saldo negativo
Cuando se ejecuta
Entonces se genera una obligación de restitución
Y el saldo_disponible no baja de cero

Dado un reverso que no se pudo hacer porque la plata ya se gasto
Cuando Tesorería lista los reversos
Entonces sale como pendiente de restitución, sin fecha de ejecución, y no entre los ejecutados

# Reverso de una recarga con cargo
Dada una recarga acreditada con un cargo cotizado
Cuando se reversa
Entonces existe un contra-asiento nuevo que cuadra, el original queda intacto y la orden queda REVERSADA
Y se avisa el cargo una sola vez citando su cotización

Dada una recarga acreditada sin costo
Cuando se reversa
Entonces no hay cargo que avisar
Y la recarga igual queda REVERSADA

Dada una recarga con cargo cuyo saldo acreditado ya se gastó
Cuando se reversa
Entonces el reverso se convierte en obligación de restitución
Y el cargo no se avisa y la orden sigue ACREDITADA

Dada una solicitud de reverso creada por la persona A
Cuando la persona B, con su propio token, la autoriza
Entonces el reverso se ejecuta
Y la base guarda a A como solicitante y a B como autorizador

Dada una solicitud de reverso creada por la persona A
Cuando A intenta autorizarla
Entonces se rechaza con AP-CU14-02
Y no se mueve saldo

Dada una persona con una billetera en la transacción
Cuando pide su reverso
Entonces se rechaza con AP-CU14-08 y no queda solicitud

Dada una solicitud de reverso hecha por otra persona
Cuando la autoriza quien tiene una billetera en la transacción
Entonces se rechaza con AP-CU14-08 y no se mueve saldo

Dado un pago a un negocio
Cuando un miembro del negocio pide o autoriza su reverso
Entonces se rechaza con AP-CU14-08 y no se mueve saldo
Y si no se puede saber si es miembro se rechaza con AP-CU14-09

Dada una transacción que toca la billetera de un grupo
Cuando un integrante del grupo pide o autoriza su reverso
Entonces se rechaza con AP-CU14-08
Y si no se puede saber si lo integra se rechaza con AP-CU14-09

Dada una solicitud de reverso cuyo solicitante pasó a tener parte en la transacción
Cuando otra persona sin parte la autoriza
Entonces se rechaza con AP-CU14-10, la solicitud queda CADUCADA sin mover saldo y el reverso se puede pedir de nuevo y ejecutar

Dada una solicitud de reverso pendiente
Cuando quien la pidió, u otra persona sin parte, la rechaza explicando por qué
Entonces queda RECHAZADA con quién y por qué, no se mueve saldo y el reverso se puede pedir de nuevo

Dada una compra ya entregada y pagada al aliado
Cuando alguien pide o autoriza a mano su reversa
Entonces se rechaza con AP-CU14-11 y no se mueve saldo

Dado un pago con QR
Cuando alguien pide o autoriza a mano su reversa
Entonces se rechaza con AP-CU14-12 y no se mueve saldo

Dada una cuota pagada con QR
Cuando alguien pide o autoriza a mano su reversa
Entonces se rechaza con AP-CU14-13 y no se mueve saldo, y una pagada con saldo se reversa como siempre

Dada una solicitud de reverso pendiente
Cuando la rechaza quien tiene parte en la transacción
Entonces se rechaza con AP-CU14-08 y la solicitud sigue pendiente

# Listado de reversos (backoffice carril A)
Dados reversos en estado SOLICITADO y EJECUTADO
Cuando Auditoría lista los reversos filtrando por EJECUTADO
Entonces solo recibe los ejecutados, con el monto y quien lo autorizó

# Moneda del monto (EJEC-7, regla 91.1.2): la de la transacción original del mayor, nunca un BOB supuesto
Dado un reverso de una transaccion en USD
Cuando Auditoría lista los reversos
Entonces el monto viaja con moneda USD, la de la transacción original del mayor

# Contra-asiento en el mayor (B-47, reglas 91.1.3 y 91.1.5)
Dado un aporte con su asiento en el mayor
Cuando otra persona autoriza su reverso
Entonces el espejo en billetera y el contra-asiento en el mayor se escriben juntos y los dos libros cuadran

Dado un reverso ya ejecutado
Cuando se autoriza otra vez o se pide de nuevo
Entonces se rechaza y el mayor sigue con un solo contra-asiento

Dadas dos personas que autorizan el mismo reverso a la vez
Cuando las dos autorizaciones llegan juntas
Entonces una lo ejecuta, la otra se rechaza y queda un solo contra-asiento

Dada una transferencia entre billeteras sin asiento en el mayor
Cuando se reversa
Entonces el espejo se escribe y no se inventa ningún asiento

# Tres fuentes (R5-17): billetera y mayor aquí; la obligación es de aportes y se le publica el hecho (98.1, 98.3)
Dado un aporte reversado
Cuando se publica el reverso
Entonces billetera y mayor cuadran y el evento lleva a aportes la obligación, el importe y el contra-asiento

# Bordes del contra-asiento (REV-7, R7-15 y R7-17)
Dado un asiento que ya fue reversado por otro camino
Cuando se autoriza el reverso de su transacción
Entonces se adopta ese contra-asiento, el reverso queda ejecutado y el mayor sigue con uno solo

Dado un asiento con un contra-asiento escrito por fuera que no es su inverso
Cuando se autoriza el reverso
Entonces se rechaza con AP-CU14-06 y no se escribe nada

# R7-27 (EJEC-7c, 2026-12-02): las formas de «casi inverso» que tampoco se adoptan
Dado un asiento con un contra-asiento escrito por fuera que cuadra pero difiere del inverso en la moneda, en una cuenta o en una línea de más
Cuando se autoriza el reverso
Entonces se rechaza con AP-CU14-06, no se escribe nada y la solicitud sigue pendiente

Dado un asiento de dos líneas
Cuando por fuera se escribe un contra-asiento con una línea de menos
Entonces la base lo rechaza por descuadrado y el reverso autorizado escribe su propio inverso exacto

Dado un aporte en dólares con su asiento
Cuando se reversa
Entonces el contra-asiento y el evento van en USD

Dado un aporte cuyo grupo ya gastó el dinero
Cuando se reversa
Entonces se genera la restitución y ni la billetera ni el mayor se mueven

Dado el reverso de cualquier operación
Cuando se pide o se autoriza deshacerlo
Entonces se rechaza con AP-CU14-01, dice qué hacer y no se mueve nada

# Una sola devolución entre todas las vías (R-BIL-51)
Dada una cuota ya reembolsada, entera o en parte
Cuando se pide o se autoriza su reverso
Entonces se rechaza con AP-CU14-01 y no vuelve más de lo que se movió

# Condición 84 y R-BIL-65 · una sola devolución de un negocio frenado (apagado hasta que Cumplimiento confirme)
Dado un reverso que sacaría plata de un negocio frenado
Cuando dos personas de Cumplimiento piden y aprueban el permiso y se autoriza el reverso
Entonces sale esa devolución, una sola vez, y el negocio sigue frenado

Dado el permiso de una sola devolución apagado
Cuando se lo pide, o se autoriza un reverso con un permiso aprobado antes
Entonces no se pide ni se honra y no se mueve nada

Dado un reverso de un negocio frenado
Cuando firma una persona sola, alguien con parte, sin poder saberlo, sin motivo o sin freno
Entonces no hay permiso

Dado un permiso pedido
Cuando por fuera de la aplicación se lo aprueba quien lo pidió, se edita, se usa sin aprobar o se borra
Entonces la base lo rechaza


# Salvo el de un recargo que salió del fondo de garantía: ese se rechaza (AP-CU14-01)
Dado un reembolso hecho por error
Cuando se lo reversa
Entonces la cuota se puede devolver otra vez, una sola

# Lo que hace aportes con la cuota está en CU-19
Dada una cuota pagada por la billetera
Cuando se reversa su aporte
Entonces el aviso a aportes dice qué pago se devolvió

Dado un permiso aprobado
Cuando una de las dos personas que firmaron pasa a tener parte en el negocio
Entonces no se lo puede gastar y queda sin usar

Dado un permiso aprobado y un firmante que pasó a tener parte
Cuando se autoriza el reverso
Entonces responde AP-CU14-17, no se mueve plata y el permiso queda sin usar

Dado un reverso de un negocio frenado
Cuando se mira antes de firmar
Entonces se ve el importe, la moneda y a qué billetera vuelve, y la solicitud con permiso no cambia de transacción

```

## Ver también

[[CU-13 Retener y liberar saldo]] (reversa lo que ejecuta una retención con destino) · [[CU-19 Reembolsar un pago y atender una disputa]] · [[CU-33 Devolver comisión y emitir nota de crédito]] · [[CU-54 Registrar un evento de riesgo operativo]] · [[CU-245 Cerrar una restitución pendiente]] · [[Restricciones]]
