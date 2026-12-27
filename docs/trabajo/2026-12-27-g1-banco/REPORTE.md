# Banco: entregas devueltas, cuentas por verificar y a quién se transfiere — reporte

> **AVANCE: 3 / 3 — 100 % del código de las tres piezas.** Falta la revisión de otra persona, unir con las ramas que comparten números de
> contrato y las decisiones del final. No se desplegó ni se encendió nada: el proveedor bancario sigue apagado.

Rama `claude/f1-g1-banco-20261227`, con `dev` en `4d162bbba` ya unido.

## Qué quedó

| Pieza | Commits | Qué hace |
|---|---|---|
| 1 · entrega devuelta (#1064, #1078) | `01bce18c2`, `a2f9e9809`, `cb89a2301`, `51fcd2453`, `a9ba9d17f`, `4ea80053f` | La orden queda devuelta, la entrega vuelve a estar por pagar, sale el contra-asiento y el turno se reabre |
| 2 · cuentas por verificar (#1086) | `11a30df80`, `d6f602621`, `4ea80053f` | La lista del operador, la que más espera primero; al elegir una, el foco va al título |
| 3 · a quién se transfiere (#1138) | `494f8ccfa`, `d34f43972`, `10764bb6f` | El servicio: con dos personas del mismo nombre no elige, admite el destino por participante y devuelve nombre y grupo. **La app todavía no lo usa** |

De #1138 ya estaban en `dev` la búsqueda por nombre visible y el código `AP-CU12-20` en `grupos`; se sumó el resto. No se tocaron #1181,
#1185 ni #1119.

**Pendiente de la pieza 3: la pantalla de la app.** La app no elige de la lista del grupo ni muestra el nombre y el grupo antes de confirmar una
transferencia. Su único cambio es tratar `AP-CU12-20` como rechazo definitivo: con dos personas del mismo nombre, desde la app sigue sin poder
transferirse. Falta usar el destino `PARTICIPANTE`, `nombreEnElGrupo` y `grupoNombre`, con sus capturas.

## Segunda revisión

Commits `048b927b6` a `80b15f296`, más el de este reporte.

| Punto | Qué cambió | Prueba |
|---|---|---|
| 1 · entrega devuelta que no se hace de nuevo | `grupos` lo dice en `grupos.reparto_del_cierre` (`sinNuevaEntrega`); `nucleo-financiero` reserva solo las que se pagan de nuevo. Si pasa con el grupo ya repartido, sale otro aviso y se suma solo lo nuevo | `CU65RepartoConDevueltaTest` (3) y `CU215SinNuevaEntregaTest` (4), con el mismo ejemplo del pacto |
| 2 · misma referencia, dos hechos | Un pago se reconoce por su hecho: ni una devolución ni el mismo pago por otro importe lo tapan | `CU28PagoDeOtroImporteTest`, 2 casos nuevos |
| 3 · intento sin desenlace | «No ejecutada» cierra uno por aviso, también en `ACREDITADA` y `RETENIDA`, y se recalcula | `CU28AclaracionDeIntentoTest` (6) |
| 4 · clientes Dart | Regenerados | — |
| 5 · referencia usada o larga | Se mira antes de marcar; queda un caso | `CU28ReferenciaDeDevolucionTest` (3) |

De paso, en el mismo reparto: un turno devuelto que conserva dueño sigue en la lista (si no, perdería lo que falte de su bolsa), y quien se
retiró después de cobrar y espera su pago nuevo no figura además entre quienes recuperan lo aportado.

## Tercera revisión

| Punto | Qué cambió | Prueba |
|---|---|---|
| De quién es un turno devuelto | Lo dice `solicitud_retiro.ya_habia_cobrado`, guardado al irse, y no la posición. Neutra o deudora sin cobrar ya no quedan como dueñas | `CU65DeQuienEsElTurnoDevueltoTest`: 8 filas sin haber cobrado y 4 habiendo cobrado, con el dato y sin él |
| Volver a mandar el aviso del cierre | `GRUPOS_REPARTO_REEMITIR_DESDE`, vacía por omisión | `volverAMandar`: uno más, una sola vez; `AvisoDelRepartoDelCierreTest` lee el `application.yml` real |
| Un pago devuelto frena a los demás | Tesorería lo ve: `FALTA_PAGAR_UNA_ENTREGA_DEVUELTA` en los cierres por revisar | `CU215CierreQueSeRetomaTest` y la pantalla del backoffice |
| Segundo aviso con alguien ya liquidado | Solo la prueba que faltaba: el código ya lo hacía bien | `CU215SinNuevaEntregaTest` |
| Restricción de `ANULADO` | Se quita una sola vez | Esquema aplicado dos veces |

### Últimos retoques

| Punto | Qué cambió | Prueba |
|---|---|---|
| Motivo de una entrega devuelta | El texto dice «hay que pagarla de nuevo o confirmar de quién es». El código del contrato no cambia | `cierres-por-revisar.spec.ts` |
| «No se sabe» de quién es | Alarma propia, `ALR-72`: cuántos grupos y desde cuándo, sin datos de personas | `CU65AlarmaDeTurnoSinDuenoTest` (2) y el ensayo de abajo |
| «Una sola vez» | Se dice que depende del candado, y que repetir no mueve plata | — |
| Dos pruebas que faltaban | Una devuelta que no se hace de nuevo deja de figurar por pagar; el pago nuevo que llega antes que la devolución del anterior | `CU215CierreQueSeRetomaTest`, `CU65DeQuienEsElTurnoDevueltoTest` |
| De quién es un turno | La prueba pregunta con identidad de sistema | `BaseDeTurnoDevuelto` |

**Ensayo de `ALR-72`**, con las consultas reales entrando como `rol_alarmas` (`despliegue/alertas/probar_con_el_rol.py`, que corre en el CI):
suena con uno que no se sabe, y calla si el dato está o si el cupo ya tiene otro dueño; 52 consultas, 0 fallas. De punta a punta, en una
base propia con catálogos: en orden → disparada para `TESORERIA` → sigue vigente sin repetirse → resuelta al escribir la respuesta con la
sentencia del procedimiento, que la segunda vez no cambia nada.

### Retiros de antes, sin el dato

Se completa con el primer aviso sobre un turno suyo, antes de aplicarlo. `ACREEDORA` es siempre «no». Las demás salen de cuándo se entregó
algún turno suyo y de cuándo `grupos` anotó que cobró: si los dos son anteriores al retiro, «sí»; si los dos son posteriores, «no».

**Si no coinciden o falta uno, queda vacío y no se supone nada**: ese turno no se paga, no se anula ni se reparte, y el grupo espera. Suena
`ALR-72`, con la cantidad y la fecha del más viejo. Qué hacer: `docs/operacion/alarmas/ALR-72-entrega-devuelta-sin-saber-de-quien.md`. Para
verlos:

```sql
SELECT s.id AS solicitud, s.posicion, s.solicitado_en, t.id AS turno, t.confirmado_en AS entregado,
       (SELECT c.consumido_en FROM grupos.evento_consumido c
         WHERE c.id_evento = s.participante_id AND c.consumidor = 'grupos.turno-entregado.cobro') AS anotado
  FROM grupos.solicitud_retiro s JOIN grupos.turno t ON t.cobrado_por = s.participante_id
 WHERE s.ya_habia_cobrado IS NULL AND t.estado <> 'COBRADO' AND t.devuelto_en IS NOT NULL;
```

Dos personas lo contrastan con la entrega en el libro y escriben `ya_habia_cobrado` en esa fila, con registro. El grupo sigue solo.

### Si el orden de despliegue no se respeta

**`nucleo-financiero` va antes que `grupos`, y es obligatorio.** Un `nucleo-financiero` sin este cambio guarda el aviso y descarta
`sinNuevaEntrega`; `grupos` ya lo dio por enviado. Pasa igual si se vuelve atrás `nucleo-financiero` con `grupos` nuevo. Ese cierre **queda
trabado y no se destraba solo**, ni al volver a subir la versión: la plata no se pierde, queda apartada en la billetera del grupo.

Para destrabarlo, con `nucleo-financiero` ya en esta versión:

1. En `grupos`, poner `GRUPOS_REPARTO_REEMITIR_DESDE` con la hora en que `nucleo-financiero` quedó arriba, con
   zona: `2026-12-28T10:00:00-04:00`. Mal escrita, `grupos` no levanta. Una hora futura espera a que llegue.
2. En la vuelta siguiente (cada 10 minutos) sale otra vez cada aviso con `sinNuevaEntrega` anterior a esa hora. Uno solo por grupo,
   también si el servicio se reinicia. Con varias réplicas, que sea uno solo **depende del candado** del trabajo
   (`grupos-reparto-del-cierre`) y de la fila del grupo, tomada hasta confirmar: ninguna restricción de la base lo impide.
3. `nucleo-financiero` suma solo lo que no sabía: el que ya lo tenía no cambia nada. Repetir el aviso, por el motivo que sea,
   no mueve plata, así que se puede volver a mandar con otra hora.
4. Comprobar en los cierres por revisar que esos grupos salieron. Después se puede quitar la variable.

### Una entrega devuelta frena a los demás

En los cierres por revisar se lee «El banco devolvió una entrega: hay que pagarla de nuevo o confirmar de quién es». Se intenta pagar por
`entregas` (quién lo ordena es la decisión 1), y su respuesta dice cuál de las dos es:

- **La acepta**: el turno tiene dueño. Al asentarse el pago, el grupo sigue solo.
- **La rechaza con `AP-CU28-26`**: hoy ese turno no tiene dueño. **No insistir ni pagar por otro lado.** Mirar en `grupos` por qué:
  1. Suena `ALR-72`, o el grupo está en su consulta: no se sabe si quien se retiró ya había cobrado. Seguir ese procedimiento. Si había
     cobrado, el turno es suyo y se paga; si no, `grupos` avisa que no se hace y su plata entra al reparto.
  2. No está ahí: `grupos` ya sabe que no se hace, y `nucleo-financiero` no lo tiene. Esperar una vuelta (10 minutos). Si sigue, el aviso lo
     recibió una versión anterior: volver a mandarlo con `GRUPOS_REPARTO_REEMITIR_DESDE` (arriba).
- **La rechaza con otro código**: es una condición del pago (la cuenta, los topes, la doble autorización). Se resuelve esa y se vuelve a pedir.

Mientras no se resuelva, los demás de ese grupo no reciben lo suyo aunque haya plata: su parte no se
puede calcular sin ese asiento. Tesorería lo ve con su motivo. Pagar a los demás antes es una regla nueva:
queda como decisión.

### Condiciones antes de encender el proveedor

1. **Pedirle el número de intento en cada aviso.** Sin él, «no ejecutada» no dice cuál aclara: el mismo hecho avisado dos veces con dos
   identificadores cierra dos intentos, y la misma respuesta «no sé» repetida suma un pago posible cada vez. Lo segundo solo traba; lo
   primero hay que cerrarlo antes de encender.
2. Tener la conciliación de dos personas (abajo).
3. Resolver las órdenes devueltas de antes, sin datos, y las entregas que nunca se asentaron.
4. Validar también la referencia de un pago: su largo, y que otra orden no la haya usado.
5. Contar los turnos `COBRADO` sin `cobrado_por` y completarlos: si el banco devuelve uno, no hay a quién mirar.

### Falta: cuando el banco nunca aclara

Un intento sin desenlace que el proveedor no aclara sigue trabando la devolución. No se resuelve solo a propósito. Lo que hace falta es una
conciliación de dos personas:

1. Una pide y otra autoriza, con segundo factor atado a la orden y al importe, y ninguna es quien emitió la orden ni quien cobra.
2. Se declara qué pasó con ese intento (no se pagó, o se pagó y volvió) y con qué constancia del banco.
3. La resolución cierra ese intento o esa incidencia y llama al mismo recálculo (`DevolucionDelBanco.recalcular`).

Lleva tabla, permiso, contrato y pantalla propios: por eso va aparte. Sirve también para cerrar un pago de otro importe.

### Avisos de la revisión

- **Cuenta que baja a cero sin el aviso del banco** (A3): resuelto cuando la baja un aviso del proveedor; se recalcula en cada uno. Cuando la
  baja una persona al cerrar una incidencia, todavía hace falta que el banco repita el aviso, hasta que exista la conciliación de arriba.
- **Entregas que nunca se asentaron** (A5): su reversa no tiene asiento que deshacer y va a la cola muerta (`AP-CU24-06`). Hay que revisarlas y
  asentarlas antes de encender el proveedor.
- La referencia de un **pago** (no de una devolución) tampoco valida su largo ni si otra orden la usó. No se tocó: conviene hacerlo antes de
  encender el proveedor.

## Órdenes devueltas de antes, sin datos

El estado `DEVUELTA_POR_BANCO` existía sin fecha, referencia ni motivo. Consulta de solo lectura para contarlas en TEST (no se corrió ahí; se
probó en una base propia):

```sql
SELECT o.estado,
       (o.acreditada_en IS NOT NULL)        AS estuvo_acreditada,
       (o.referencia_proveedor IS NOT NULL) AS con_referencia_de_pago,
       e.estado                             AS estado_de_la_entrega,
       EXISTS (SELECT 1 FROM entregas.orden_desembolso n
                WHERE n.entrega_id = o.entrega_id AND n.id <> o.id AND n.creada_en > o.creada_en) AS tiene_otra_orden_despues,
       count(*)                             AS ordenes,
       min(o.creada_en)::date               AS desde,
       max(o.creada_en)::date               AS hasta
  FROM entregas.orden_desembolso o
  LEFT JOIN entregas.entrega_fondo e ON e.id = o.entrega_id
 WHERE o.estado = 'DEVUELTA_POR_BANCO'
   AND (o.devuelta_en IS NULL OR o.devolucion_ref IS NULL OR o.motivo_devolucion IS NULL)
 GROUP BY 1, 2, 3, 4, 5
 ORDER BY ordenes DESC;
```

Qué hacer:

1. **Cero filas**: validar la restricción con `ALTER TABLE entregas.orden_desembolso VALIDATE CONSTRAINT ck_orden_desembolso_devuelta`.
2. **Filas de semillas** (dev y volumen): dejarlas. La restricción no las revisa y nadie les va a mandar un aviso.
3. **Filas reales**: completar fecha, referencia y motivo con el extracto del banco, entre dos personas y con registro. No inventar una
   referencia. Hasta entonces la base rechaza **cualquier** cambio sobre esa fila, también anotar un pago que informe el proveedor: hay que
   resolverlas antes de encenderlo.
4. Las que dicen `estuvo_acreditada` y siguen con la entrega `ENTREGADA` no tuvieron contra-asiento: se revisan una por una con el libro.

## Dinero

- Importes `Dinero`/`numeric` con moneda. Los asientos solo se agregan: una devolución es un contra-asiento.
- El contra-asiento se anota como devolución de su movimiento en la misma transacción (R-BIL-51). CU-14 rechaza después ese movimiento
  (`AP-CU14-01`), y una entrega ya devuelta por otra vía no se devuelve otra vez.
- La orden se libera solo cuando cada pago hecho o posible tiene su devolución (R-DES-10). La cuenta es
  `máximo(hechos + posibles − devoluciones, 0) + pagos de otro importe sin cerrar`, escrita una vez en la base; el servicio la llama.

| Caso | Prueba |
|---|---|
| La misma devolución dos veces | `CU24EntregaDevueltaKafkaTest`, `CU28DevolucionDelBancoTest` |
| Devolución antes de la confirmación, y las dos a la vez | `CU28DevolucionConIntentosTest`, `CU24EntregaDevueltaKafkaTest` |
| Devolución de otro importe | `CU28DevolucionDelBancoTest`, `CU28PagoDeOtroImporteTest` |
| Saldo ya gastado | `CU24EntregaDevueltaEnBilleteraTest`: no queda a medias (`AP-CU12-01`) |
| 0, 1 y 2 pagos × 0, 1 y 2 devoluciones × intento sin desenlace × orden de llegada | `CU28CadaPagoConSuDevolucionTest`, 36 casos |
| Pago de otro importe × 0, 1 y 2 devoluciones; repetida; de otra orden | `CU28PagoDeOtroImporteTest`, 16 casos |
| Avisos repetidos o en otro orden entre servicios | `CU24EntregaDevueltaKafkaTest` (Kafka real) y las del turno en `grupos` |

## Pruebas

Última corrida de cada módulo, sin fallos ni omitidas. PostgreSQL y rol de servicio reales; Kafka real en la unión con el mayor.

| Módulo | Unidad | Web | Contrato | Integración |
|---|---|---|---|---|
| entregas | 115 | 132 | 12 | 328 (CU-28 207; CU-18, CU-133 y lectores 121) |
| nucleo-financiero | 301 | 246 | 30 | 528 (CU-24 y CU-215 212; CU-12, CU-14, consumidores y todo movimiento con asiento 316) |
| grupos | 163 | 265 | 13 | 524 (la suite completa) |
| notificaciones | 217 | 109 | 1 | 152 (CU-80 y movimientos) |

Además: backoffice, cuentas destino, 36; `packages/simulado`, 820. `notificaciones`, backoffice y simulado son de la primera
revisión; en la tercera se repitieron los del simulado (820) y los de repartos y cierres del backoffice (8). `entregas` no se tocó en la tercera. En `entregas` y `nucleo-financiero` la integración es la de lo tocado, no la suite completa.

Pruebas que fallan sin el cambio: 7 de 21 de la devolución con otros intentos; 8 de CU-24 y CU-215 sin la anotación; 28 de 36 de la
tabla antes de la regla única; 6 de 14 del pago de otro importe antes de separarlo; la del foco en el backoffice. En la segunda revisión, con el código
anterior: 10 de 25 en `entregas` (2 del pago, 5 de la aclaración y 3 de la referencia), 1 de 4 en `nucleo-financiero` y 2 de 3 en `grupos`.
En la tercera, quitando cada arreglo: 8 de 14 en `grupos` y 2 de 12 en `nucleo-financiero`. Las de quien sí había cobrado y la de `ACREEDORA` pasan
con y sin el cambio, como corresponde.

En los últimos retoques se repitieron unidad, web y contrato de `grupos` y `nucleo-financiero` (los mismos conteos), `CU65*` (66) y
`CU215*` (36) con base y rol reales, `comun-pruebas` (72), el simulado (820) y repartos y cierres del backoffice (8). Sin
`completarSiYaHabiaCobrado` al marcar el cobro falla solo la prueba del pago nuevo que llega antes; sin mirar `sinNuevaEntrega` en los
cierres por revisar, solo la de la devuelta que no se hace de nuevo.

`scripts/regenerar.sh --rapido` al día, esquema aplicado dos veces sin error y los 17 `scripts/verificar_*.py` en verde.

**Sin comprobar:** no hay Flutter en este entorno, así que la línea de la app (`AP-CU12-20` como rechazo definitivo) no se compiló ni se
probó. `typecheck` del backoffice da 33 errores, todos por el cliente de `publicidad`, que aquí no se generó. Sin capturas de pantalla.

## Base y contratos

- `orden_desembolso`: `devuelta_en`, `devolucion_ref` (única), `motivo_devolucion` y estado `DEVUELTA_POR_BANCO`. `turno`: `devuelto_en`.
  `cuenta_bancaria_beneficiario`: `en_espera_desde` e índice de la cola. Función `fn_des_pagos_sin_devolver` y su disparador; `fn_ops_devueltas_sin_saber_de_quien`, solo para `rol_alarmas`.
- `entregas` 6.5.0 (`listarCuentasPorVerificar`), `grupos` 3.14.0 (`identificarCompanero`, `participanteId`), `nucleo-financiero` 3.49.0
  (destino `PARTICIPANTE`, `nombreEnElGrupo`, `grupoNombre`). Todos compatibles, sin campos obligatorios nuevos.
- `nucleo-financiero` 3.48.0 ya lo usa `claude/f1-g2-tarifas-20261227`: por eso esta va en 3.49.0.
- `reparto_del_cierre` admite el estado `ANULADO`; la restricción se rehace también en una base que ya existe. Columna nueva: `solicitud_retiro.ya_habia_cobrado`, opcional.
- Pactos: `grupos.reparto_del_cierre` suma `sinNuevaEntrega`, opcional; `entregas.turno_devuelto` ya traía `entregaId` y ahora `grupos` lo exige.
  Sin cambio de versión de los contratos HTTP.
- `nucleo-financiero` 3.49.0 suma además el motivo `FALTA_PAGAR_UNA_ENTREGA_DEVUELTA` en `listarCierresPorRevisar`.
- Eventos nuevos: `entregas.entrega_reversada`, `entregas.turno_devuelto`, `entregas.desembolso_devuelto`.

## Orden de despliegue

1. Esquema y semillas (plantillas del aviso).
2. `despliegue/host/crear-topicos.sh`: toma los tres temas nuevos y sus colas muertas del código.
3. `notificaciones` y `nucleo-financiero`, y **recién después** `grupos`. Es obligatorio: ver «Si el orden de despliegue no se respeta».
   Para volver atrás, al revés: primero `grupos`.
4. `entregas`, después de los tres.
5. Backoffice y app.

## Seguridad

- La lista exige sesión de operador con `VERIFICACION_RESOLVER`: número enmascarado, sin documento, y la lectura queda registrada. El titular
  no decide su cuenta.
- `identificarCompanero` usa el token de quien envía y su política de fila; ajena, retirada, inexistente y propia contestan lo mismo.
- Sin importes ni datos personales en bitácoras, direcciones ni en el aviso de la pantalla bloqueada.

## Decisiones pendientes

1. Quién ordena volver a pagar una entrega devuelta y con qué clave: la automática `desembolso-auto-<periodoId>` devuelve la orden anterior.
2. Devolución parcial: hoy no se aplica y queda para una persona.
3. La conciliación de dos personas y su pantalla (arriba): quién la pide, quién la autoriza y qué constancia del banco se exige.
4. Con dos pagos y una devolución la orden sigue `ACREDITADA`: la persona conserva uno.
5. Si a los demás se les puede pagar antes de volver a pagarle a quien le devolvieron el pago.
6. Quien cobró, pagó todo y se retiró sigue siendo dueño de su turno si el banco devuelve el pago. Quien se retiró antes de cobrar recupera lo
   que aportó. Confirmar las dos reglas. Lo que sobre en el grupo queda como plata sin dueño, a la vista de Tesorería.
7. El aviso del banco no dice qué pago devuelve. Se empareja por orden e importe; conviene pedirle esa referencia al proveedor.
8. Cómo unir con `claude/f1-cuentas-rechazadas-20261227`: está en el PLAN.
