# Módulo 10 — Billetera, Custodia y Dinero Electrónico

> **Pregunta de negocio que responde este módulo:**
> *Si la plataforma guarda plata de la gente, ¿dónde está esa plata, de quién es,
> quién puede moverla, y cómo se demuestra —cualquier día, ante cualquiera— que
> está completa?*

Este módulo es el que convierte al sistema de una **herramienta de organización**
en un **proveedor de servicios de pago**. Es un salto de categoría, no una
funcionalidad más: desde el momento en que un usuario tiene saldo, la plataforma
deja de ser un cuaderno compartido y pasa a ser depositaria de dinero ajeno, con
todo lo que eso arrastra —encaje, límites, conciliación diaria, órdenes de
autoridad, extractos, reclamos y reportes al regulador.

Los tres principios que gobiernan el módulo:

> **1. El saldo no se guarda: se deriva.**
> No existe un `UPDATE cuenta SET saldo = saldo - 500`. Existe un libro de
> movimientos *append-only* y una columna de saldo que es apenas una caché con
> bloqueo optimista. Si la caché y el libro difieren en un centavo, el sistema
> alerta; no ajusta.

> **2. El dinero se mueve por partida doble, también adentro.**
> Un aporte no es "restar 500". Es débito de Bs 500 a la billetera del
> participante y crédito de Bs 500 a la billetera del grupo, en la misma
> transacción atómica. El dinero nunca aparece ni desaparece: cambia de cuenta.

> **3. Todo el dinero electrónico está respaldado peso por peso.**
> La suma de todos los saldos de billetera tiene que ser igual —todos los días—
> al saldo real de la cuenta de custodia en el banco. El dinero de los usuarios
> **no es patrimonio de la plataforma**: es un pasivo exigible.

---

## Por qué este módulo no podía resolverse "agregando un campo saldo"

La tentación obvia es `usuario.saldo DECIMAL(14,2)`. Cuesta cinco minutos y falla
el primer día que algo va mal. Estas son las cinco preguntas que un campo `saldo`
no puede responder y que este módulo sí:

| Pregunta real | Quién la hace | Qué entidad la responde |
| --- | --- | --- |
| "¿Por qué tengo Bs 340 y no Bs 500?" | el usuario | [[movimiento_billetera]] |
| "¿Cuánto tenía esta persona el 31 de marzo?" | un juez, un auditor | [[saldo_diario_billetera]] |
| "¿La plata de los usuarios está o no está?" | el regulador | [[conciliacion_custodia]] |
| "¿Este retiro lo autorizó el titular?" | el área de fraude | [[evaluacion_antifraude]] |
| "¿Por qué no le devolvieron su saldo?" | el defensor del consumidor | [[bloqueo_saldo]] |

Cada una de esas preguntas llega tarde o temprano. La diferencia entre poder
responderla en treinta segundos y no poder responderla nunca está decidida hoy,
en el modelo de datos.

---

## Paquete: Cuentas de billetera

### `CuentaBilletera` / `cuenta_billetera` — Raíz de agregado

> **MKT Ola 2 (CU-148, ADR-065).** Tipo `SOCIO_COMERCIAL`: el saldo **por socio**, que reemplaza a la
> cuenta común `OBLIGACION_ALIADOS` para las compras nuevas. `socio_comercial_id` (por valor, sin FK
> entre servicios) dice de qué socio es; una por socio y moneda (R-BIL-34). Su `cuenta_contable_id` es
> la misma obligación con aliados: el mayor sigue teniendo una sola cuenta de pasivo y el detalle por
> socio vive en los movimientos de billetera.

**Qué es.** El contenedor de saldo. Una por titular y moneda.

**Para qué sirve (negocio).** Es la pieza que permite que el pasanaku funcione
como funciona en la vida real —plata que entra, se junta y sale— sin que nadie
tenga que confiar en la cuenta bancaria personal de otro. Cuatro familias de
cuentas, y las cuatro son necesarias:

- **`USUARIO`**: el saldo de una persona. Es lo que ve en la app.
- **`GRUPO`**: **la bolsa del pasanaku tiene cuenta propia.** Este es el cambio
  más importante que introduce el módulo respecto del modelo anterior. Antes, el
  dinero del grupo era una abstracción contable; ahora es un saldo real con
  titular jurídico definido: el grupo, no el organizador. El organizador puede
  operarla dentro del reglamento, pero **no es titular y no puede retirar hacia
  una cuenta propia** (RN-18 sigue viva y ahora es estructural).
- **`PLATAFORMA_INGRESOS`** y **`PLATAFORMA_IMPUESTOS_POR_PAGAR`**: donde caen la
  comisión y los impuestos retenidos. Separadas a propósito: el IVA cobrado no es
  ingreso, es plata del fisco que la plataforma solo transporta.
- **`SUSPENSO_NO_IDENTIFICADO`**: llegó dinero que no se sabe de quién es. Sin
  esta cuenta, ese depósito se "acomoda" en algún lado y se pierde la trazabilidad.
  Con ella, queda visible hasta que alguien lo identifique o se devuelva.

**Por qué debe existir.** Sin cuenta de grupo, el dinero del pasanaku vuelve a
depender de que alguien lo tenga en su cuenta personal —que es exactamente el
problema que el producto promete resolver. Sin cuenta de plataforma separada, los
ingresos por comisión se mezclan con el dinero de los usuarios y el encaje deja
de ser demostrable.

**A nivel de sistema.**
- `UNIQUE (usuario_id, moneda, tipo)` para cuentas de usuario; `UNIQUE (grupo_id,
  moneda)` para las de grupo.
- `CHECK`: una cuenta de usuario exige `usuario_id`; una de grupo exige `grupo_id`;
  las de plataforma exigen ambos nulos. Es imposible una cuenta huérfana o con
  doble titular.
- `saldo_disponible >= 0` salvo `permite_saldo_negativo`, que solo se habilita en
  cuentas técnicas de liquidación. **Ninguna billetera de usuario puede quedar en
  descubierto**: eso sería crédito, y dar crédito requiere otra licencia.
- `saldo_total = saldo_disponible + saldo_retenido` (columna generada).
- `cuenta_contable_id` enlaza con [[cuenta_contable]] (M3): cada billetera tiene
  su espejo en el mayor, y el mayor y el libro de billetera se cuadran entre sí.

---

### `PoliticaBilletera` / `politica_billetera` — Política configurable

**Qué es.** Los parámetros de comportamiento de las billeteras, versionados.

**Para qué sirve (negocio).** Que "el retiro tiene 24 horas de enfriamiento" o
"desde Bs 500 se pide MFA" sean **filas, no constantes en el código**. El día que
el área de riesgos quiera bajar el umbral de MFA a Bs 200 porque apareció una
modalidad de fraude nueva, eso es un `INSERT` con nueva vigencia y efecto
inmediato, no un despliegue con ventana de cambio.

**Por qué debe existir.** Porque los parámetros de riesgo cambian con la realidad
del fraude, que se mueve más rápido que un ciclo de release. Y porque cuando el
regulador pregunta "¿desde cuándo aplicaban ese umbral?", `vigente_desde` responde
con fecha exacta.

---

### `SaldoDiarioBilletera` / `saldo_diario_billetera` — append-only

**Qué es.** La foto del saldo de cada cuenta al cierre de cada día, encadenada por
hash.

**Para qué sirve (negocio).** Responder "¿cuánto tenía esta persona el 31 de
marzo?" sin recorrer millones de movimientos, y —más importante— **poder probar
que la respuesta no fue fabricada después**. `hash_registro` incluye el hash del
día anterior: alterar el saldo de un día obliga a recalcular todos los días
siguientes, lo que es detectable de inmediato.

**Por qué debe existir.** Un embargo, una sucesión, una auditoría o un reclamo
siempre preguntan por una fecha pasada. Sin esta tabla la única respuesta posible
es "recalculamos y nos dio esto", que es exactamente la respuesta que un auditor
no acepta.

**A nivel de sistema.** `UNIQUE (cuenta_billetera_id, fecha)`. append-only. Job de
cierre diario; si falla, no se abre el día siguiente hasta resolverlo.

---

## Paquete: Libro de movimientos

### `TransaccionBilletera` / `transaccion_billetera` — Raíz de agregado, append-only

**Qué es.** El sobre atómico que agrupa los movimientos de una operación.

**Para qué sirve (negocio).** Es **la unidad de "algo pasó con el dinero"**. Doce
tipos, cada uno con un hecho de negocio detrás: recarga, retiro, aporte a grupo,
entrega de fondo, cobro de comisión, cobro de impuesto, transferencia entre
personas, cobertura del fondo de garantía, reposición, devolución, ajuste
operativo y reverso.

Que la transacción sea una entidad separada de sus movimientos es lo que permite:

1. **Idempotencia real.** `UNIQUE (clave_idempotencia)`. Si la app reintenta
   porque se cortó el 4G, o si la pasarela reenvía el webhook, la segunda vez no
   pasa nada. Este es el defecto más caro y más común de los sistemas de pago
   caseros: acreditar dos veces.
2. **Reversar en vez de editar.** Nunca se corrige un movimiento. Se emite una
   transacción de tipo `REVERSO` que lo compensa, y ambas quedan visibles. El
   extracto del usuario muestra el error *y* su corrección, que es lo que exige
   cualquier norma contable seria.
3. **Contexto forense.** `sesion_id`, `dispositivo_id`, `ip_origen` y `canal`
   quedan pegados a la transacción. Cuando alguien dice "yo no hice esa
   transferencia", esa fila es la que contesta.

**Por qué debe existir.** Sin sobre transaccional, cada movimiento sería
independiente y no habría forma de garantizar que un aporte deje la bolsa
cuadrada: podría acreditarse el crédito al grupo y fallar el débito al
participante.

**A nivel de sistema.**
- append-only, con `secuencia BIGSERIAL` y encadenamiento por hash.
- `origen_tipo` / `origen_id` polimórficos hacia [[obligacion_aporte]] (M3),
  [[entrega_fondo]] (M4), `devengo_comision` (M11) y
  [[cobertura_incumplimiento]] (M8). Se validan por aplicación, no por FK, para
  no acoplar el libro al esquema de los módulos que lo alimentan.
- `asiento_contable_id` conecta con la doble partida del mayor (M3): cada
  transacción de billetera genera su asiento, y el cierre diario cruza ambos.

---

### `MovimientoBilletera` / `movimiento_billetera` — append-only

**Qué es.** Cada débito o crédito individual sobre una cuenta.

**Para qué sirve (negocio).** Es **el extracto**. Lo que el usuario ve cuando
abre "mis movimientos", y lo que el auditor recorre cuando quiere reconstruir un
saldo desde cero. `saldo_disponible_posterior` guarda el saldo resultante de cada
movimiento: eso permite que el extracto muestre la columna de saldo corrido sin
recalcular, y permite detectar de inmediato una inconsistencia (si el saldo
posterior del movimiento N no coincide con el saldo previo del N+1, algo se
insertó fuera de orden).

**Por qué debe existir.** Es el registro primario del que se deriva todo lo demás.
Si se elimina, no hay sistema.

**A nivel de sistema.** Trigger `AFTER` por transacción:
`SUM(monto WHERE sentido='DEBITO') = SUM(monto WHERE sentido='CREDITO')`.
`REVOKE UPDATE, DELETE`. Índice por `(cuenta_billetera_id, registrado_en DESC)`
para el extracto, e índice `BRIN` por fecha para los barridos de auditoría.

---

### `RetencionSaldo` / `retencion_saldo`

**Qué es.** Plata que sigue siendo del titular pero deja de estar disponible.

**Para qué sirve (negocio).** Resuelve seis situaciones que sin ella se resuelven
mal:

- **`APORTE_PROGRAMADO`**: el participante autorizó el débito automático del día
  10. Se retiene el 10 y se ejecuta cuando corresponde. Sin retención, el usuario
  puede gastar el saldo el día 9 y el grupo se queda corto.
- **`ENTREGA_EN_CURSO`**: la bolsa está lista para desembolsar; se congela para
  que nadie la mueva mientras se autoriza.
- **`DISPUTA`** y **`ANTIFRAUDE`**: hay un reclamo o una alerta abierta sobre esa
  plata.
- **`ORDEN_AUTORIDAD`**: llegó un oficio judicial.
- **`COMISION_PENDIENTE`**: la comisión devengada que todavía no se cobró.

**Por qué debe existir.** Sin retenciones, la única forma de "apartar" plata es
moverla a otra cuenta, lo que ensucia el extracto del usuario con movimientos que
no entiende y rompe la trazabilidad. La retención es visible, reversible y
explicable: *"Bs 500 reservados para tu aporte del 10 de marzo"*.

**A nivel de sistema.** `saldo_retenido` de la cuenta = `SUM(retenciones VIGENTES)`.
Las retenciones vencidas se liberan por job; `expira_en` es obligatorio salvo en
las de autoridad.

---

### `ReversoTransaccion` / `reverso_transaccion`

**Qué es.** El expediente de por qué se deshizo una operación.

**Para qué sirve (negocio).** Separar el *hecho* (la transacción compensatoria) de
la *justificación* (quién lo autorizó, por qué, con qué respaldo). Cuatro tipos:
anulación, contracargo, error operativo y orden de autoridad. Cada uno tiene
consecuencias distintas: un error operativo alimenta el registro de pérdidas por
riesgo operativo (M12); un contracargo puede generar cargo al usuario.

**Por qué debe existir.** Sin él, en el libro solo se ve que hubo un movimiento
inverso, pero no por qué. Y "por qué" es la primera pregunta de toda auditoría.

---

### `SolicitudReverso` / `solicitud_reverso`

**Qué es.** El primer acto de un reverso: quién lo pidió, sobre qué transacción, de qué
tipo y por qué. No mueve saldo.

**Para qué sirve (negocio).** Que un reverso lo hagan dos personas distintas, cada una
con su propio token (P-13, `R-BIL-27`). Una persona pide; otra, en otra petición,
autoriza. Recién entonces se escribe el espejo y nace el [[reverso_transaccion]]. La
solicitud guarda a las dos, y la base rechaza que sean la misma.

**Por qué debe existir.** Si el autorizador viaja en el cuerpo de una sola petición,
cualquiera escribe el identificador de otra persona y los cuatro ojos son uno. Separar
el pedido del hecho deja el reverso (`reverso_transaccion`) como registro de lo
ejecutado, siempre con su autorizador, como exige `R-SEG-04`.

---

## Paquete: Entrada y salida de dinero

**Retención de una compra a un aliado (MKT Ola 2).** `socio_comercial_id` guarda, por valor, el socio
de la compra retenida: con eso «por liberar» del portal del socio sale de las retenciones vigentes y
no de una suma sobre las compras (regla 91.1.5).

### `LiberacionDeDevolucion` / `liberacion_de_devolucion`

**Qué es.** El permiso de una sola vez para que salga una devolución concreta de un negocio frenado.

**Para qué sirve (negocio).** Que se pueda devolver una compra sin levantar el freno del negocio. Lo pide una persona de Cumplimiento y lo aprueba otra (CU-14, condición 84).

**Por qué debe existir.** Sin esta fila, la única forma de devolver sería liberar al negocio entero. No mueve saldo: la devolución sigue siendo el [[reverso_transaccion]].

**A nivel de sistema.** `R-BIL-65`: dos personas, una por solicitud de reverso, y una vez usada no se toca. Nace apagada: con `SOCIOS_DEVOLUCION_UNICA_HABILITADA` en falso no se pide ni se honra.

### `ActoDeRestitucion` / `acto_de_restitucion`

**Qué es.** Cada paso para cerrar un reverso que no se pudo hacer porque la plata ya se había gastado: lo recuperado, un acuerdo en pagos, cada pago, la pérdida que asume la empresa o la corrección de uno de esos.

**Para qué sirve (negocio).** Que una deuda así no quede abierta para siempre, que se vea cuánto falta y que nadie la cierre solo (CU-245).

**Por qué debe existir.** El [[reverso_transaccion]] dice que no se movió plata; no dice qué pasó después, quién lo decidió ni con qué constancia.

**A nivel de sistema.** `R-BIL-62`: lo pide una persona y lo autoriza otra, ninguna de las dos participó en el reverso ni tiene una billetera en la operación; hay un solo pedido vivo por reverso y lo resuelto no se edita. `R-BIL-63`: no se registra más de lo que falta. Un acto que mueve el libro guarda su `asiento_id`. No descuenta ni acredita ninguna billetera.

### `AvisoDeRestitucion` / `aviso_de_restitucion`

**Qué es.** El aviso a una persona que debe por un reverso sin plata, con su plazo, su reclamo y lo que se resolvió.

**Para qué sirve (negocio).** Que a nadie se le cobre sin haberse enterado y sin poder reclamar antes (CU-245).

**Por qué debe existir.** El [[acto_de_restitucion]] dice qué se cobró; no dice si la persona fue avisada ni qué contestó.

**A nivel de sistema.** Una fila por reverso y persona. `R-BIL-64`: con reclamo abierto no se cobra, y lo resuelto no se edita.

---

### `CuotaDeRestitucion` / `cuota_de_restitucion`

**Qué es.** Cada pago prometido en un acuerdo: cuándo y cuánto.

**Para qué sirve (negocio).** Saber si el acuerdo va al día. Mientras va al día, no suena la alarma; si se atrasa, vuelve a sonar.

**Por qué debe existir.** Sin fechas, un acuerdo apagaría la alarma para siempre.

**A nivel de sistema.** Se escribe con el acuerdo y no cambia. Las cuotas suman exactamente lo que faltaba al pedirlo (`R-BIL-63`).

### `InstrumentoFondeo` / `instrumento_fondeo`

**Qué es.** El medio por el que entra o sale plata: cuenta bancaria, tarjeta, QR,
agente, efectivo.

**Para qué sirve (negocio).** Que el usuario no tenga que tipear su cuenta cada
vez, y que la plataforma pueda exigir **coincidencia de titularidad**:
`titular_coincide` es la bandera que impide sacar plata hacia la cuenta de un
tercero. Ese solo control corta de raíz el uso de la billetera como puente de
lavado y la mayoría de las estafas de "prestame tu cuenta".

**Por qué debe existir.** Es también el punto donde se decide qué se guarda y qué
no: se persiste `token_proveedor` y `hash_identificador`, **nunca el número
completo de tarjeta ni de cuenta en claro**.

**A nivel de sistema.** `UNIQUE (usuario_id, hash_identificador)`.

**Cuenta del negocio de un socio (MKT Ola 2, CU-149).** `socio_comercial_id` (por valor, sin FK
entre servicios) identifica la cuenta bancaria del negocio de un socio comercial; en esa fila
`usuario_id` es `NULL` y el titular es la razón social. Exactamente uno de los dos (R-BIL-35). Registrar
o cambiar la cuenta fija `bloqueado_hasta` con el enfriamiento configurable (72 h, D15). La misma cuenta
(por su hash) no se registra para dos socios: el `UNIQUE (usuario_id, hash_identificador)` es `NULLS NOT
DISTINCT` y en la fila del socio `usuario_id` es `NULL` (una cuenta, un negocio; A2-12).
`bloqueado_hasta` implementa el período de enfriamiento al dar de alta un
instrumento nuevo: si alguien toma control de la cuenta, no puede sacar el dinero
inmediatamente hacia una cuenta recién agregada.

---

### `RepartoDelCierre` / `reparto_del_cierre`

**Qué es.** Un pago que corresponde al terminar un grupo: completar una bolsa que salió corta o devolverle lo aportado a quien se retiró.

**Para qué sirve (negocio).** Cuando alguien se va a mitad de ciclo, el turno que sigue cobra de menos y la plata de su propio turno queda
en el grupo. Esta tabla dice a quién le toca cada peso y si ya lo recibió.

**Por qué debe existir.** Si la plata no alcanza, el pago tiene que quedar a la vista y nunca figurar hecho. Sin la fila, lo que falta pagar
no está escrito en ningún lado.

**A nivel de sistema.** Una fila por turno y otra por retiro (`R-BIL-50`). `PAGADO` exige su transacción. El importe sale del libro propio,
no del aviso. No se borra: si el banco devolvió esa entrega y ya no se hace de nuevo, completar su bolsa queda `ANULADO`.

---

### `CierreDeGrupo` / `cierre_de_grupo`

**Qué es.** El aviso de que un grupo terminó, guardado al recibirlo, y lo que queda en su billetera sin que le corresponda a nadie.

**Para qué sirve (negocio).** Un grupo terminado tiene que quedar en cero. Mientras espera el asiento de una entrega, o si le queda plata sin
dueño, Tesorería lo ve.

**Por qué debe existir.** El aviso llega una sola vez y puede llegar antes que los asientos, y una cuota puede debitarse después del cierre.
Sin guardarlo, esa plata quedaría en el grupo sin que nadie lo supiera.

**A nivel de sistema.** Una fila por grupo (`R-BIL-52`). Un trabajo la vuelve a mirar cuando se mueve la billetera del grupo.

---

### `ClaveCerrada` / `clave_cerrada`

**Qué es.** La constancia de que un pedido de retirar, transferir o pagar no se hizo y ya no se puede hacer.

**Para qué sirve (negocio).** Quien no recibió respuesta pregunta y le contestan algo definitivo. Sin esto, «no se hizo» podía dejar de ser
cierto un minuto después, cuando el pedido demorado llegaba, y la persona ya había pedido otro.

**Por qué debe existir.** No alcanza con buscar y no encontrar: hay que impedir que aparezca después.

**A nivel de sistema.** Una por clave (`R-BIL-60`). Se anota con el mismo candado que toma la operación, y un disparador impide que entre una
operación con la clave cerrada. No guarda importes ni cuentas de destino. No se edita, no se borra ni se purga.

---

### `DevolucionDeMovimiento` / `devolucion_de_movimiento`

**Qué es.** La constancia de que la plata de un movimiento volvió, cuánto y por qué camino: un reembolso, un reverso del operador o la
devolución al terminar el grupo. Sirve para cualquier movimiento: un aporte, una compra, un cobro por QR o una transferencia.

**Para qué sirve (negocio).** Lo devuelto por todos los caminos juntos nunca supera lo que se movió. Lo que se devolviera de más saldría
de la plata de otra persona.

**Por qué debe existir.** Cada devolución la decide gente distinta en momentos distintos. Con un solo lugar donde anotarlas, ningún camino
puede ignorar a los otros, y uno nuevo tampoco: su transacción no se confirma sin su fila.

**A nivel de sistema.** La base la controla al insertar, con un candado por movimiento (`R-BIL-51`). Deshacer una devolución la descuenta.
Una sola fila `CIERRE` por movimiento; después de ella no entra ninguna otra. No se edita ni se borra.

---

### `OrdenRecarga` / `orden_recarga` y `OrdenRetiro` / `orden_retiro`

**Qué son.** El *cash-in* y el *cash-out*: los dos puntos donde el dinero cruza la
frontera entre el mundo bancario y el saldo de la app.

**Para qué sirven (negocio).** Son las operaciones de mayor riesgo del sistema, y
por eso son asimétricas a propósito:

- **La recarga es optimista**: se acredita cuando el banco confirma, se enlaza con
  [[pago]] (M3) y con el movimiento real de la cuenta de custodia.
- **El retiro es pesimista**: exige MFA verificado, puede exigir doble aprobación
  por monto, tiene ventana de enfriamiento configurable y reserva el saldo con una
  retención antes de intentar el pago. Si el proveedor falla, la retención se
  libera; el saldo nunca queda "perdido en el limbo".

**Por qué deben existir separadas de [[pago]] y [[orden_desembolso]].** Porque
esas entidades hablan de *obligaciones del grupo*; estas hablan de *saldo del
titular*. Un retiro no es una entrega de fondo: es una persona sacando su propio
dinero, sin relación con ningún pasanaku.

**A nivel de sistema.** `UNIQUE (clave_idempotencia)` en ambas;
`UNIQUE (referencia_externa)` para que el mismo depósito bancario no se acredite
dos veces. En retiro, `UNIQUE (retencion_id)`: una retención respalda un solo
retiro.

---

### `TransferenciaP2P` / `transferencia_p2p`

**Qué es.** Movimiento de saldo entre dos billeteras.

**Para qué sirve (negocio).** Es el mecanismo por el que **el aporte al pasanaku
se vuelve instantáneo y gratuito**: el participante ya tiene saldo, el grupo tiene
cuenta, y el aporte es una transferencia interna que no toca la red bancaria, no
paga comisión de pasarela y se acredita en el acto. Ese es el argumento comercial
central de la billetera.

`obligacion_id` enlaza la transferencia con la [[obligacion_aporte]] que salda,
para que un aporte hecho desde saldo tenga exactamente la misma trazabilidad que
uno hecho por QR.

---

### ~~`PuntoAtencion` / `ArqueoPuntoAtencion`~~ — retiradas del modelo

> [!danger] Retiradas por [[ADR-039 Sin efectivo · la plataforma no opera dinero físico]] · 20 de agosto de 2026
> La plataforma **no opera dinero en efectivo**. Estas dos tablas ya no existen, y
> [[CU-57 Operar un punto de atención y arquear el efectivo]] quedó obsoleto con su número
> reservado. La sección se conserva **porque contiene el argumento en contra**, y ese argumento
> sigue siendo válido.

**Qué eran.** La red física —agencias, agentes corresponsales, cajeros— y su cuadre de caja
diario.

**El argumento que sostenían, y que la decisión acepta perder.** En Bolivia una parte grande del
público carga y retira en efectivo. Sin red física, **la billetera solo sirve a quien ya está
bancarizado, que es justamente quien menos necesita el pasanaku digital.** Eso no dejó de ser
cierto porque se haya tomado la decisión contraria: es el costo que
[[ADR-039 Sin efectivo · la plataforma no opera dinero físico]] declara explícitamente en sus
consecuencias.

**Lo que se puso del otro lado de la balanza.** La coherencia de la propuesta de valor —evitar
complicaciones—, un alcance de licencia más chico ante ASFI, y sacarse de encima el umbral
PCC-01 por efectivo, el arqueo, la custodia física y el faltante de caja como evento de riesgo.
La compensación es la **interoperabilidad del QR**, que el reglamento del BCB (RD 079/2022)
exige para todo el sistema financiero nacional: cualquiera con una cuenta en cualquier banco
puede fondear.

**Si el efectivo vuelve**, este texto y `CU-57` son el punto de partida: no hay que reconstruir
el razonamiento, solo revertir la decisión con otro ADR y una migración sobre tablas vacías.

---

## Paquete: Custodia y encaje

Este paquete es el corazón regulatorio del módulo.

### `CuentaCustodia` / `cuenta_custodia`

**Qué es.** La cuenta bancaria real donde está depositado el dinero que respalda
todo el saldo de todas las billeteras.

**Para qué sirve (negocio).** Materializa la separación patrimonial: **el dinero
de los usuarios no está en la caja de la empresa**. Está en una cuenta específica,
idealmente en fideicomiso, cuyo único propósito es respaldar dinero electrónico.
Si la plataforma quiebra, ese dinero no forma parte de la masa concursal.

**Por qué debe existir.** Porque sin ella el encaje es una afirmación, no un
hecho verificable. Y porque es la primera cosa que revisa cualquier supervisión:
"muéstrenme la cuenta y muéstrenme el extracto".

---

### `MovimientoCustodia` / `movimiento_custodia` — append-only

**Qué es.** Cada movimiento real de esa cuenta bancaria.

**Para qué sirve (negocio).** Es el lado "banco" de la conciliación. Se enlaza con
[[movimiento_bancario]] (M3) para reutilizar la ingesta de extractos que ya
existe: no hay dos pipelines de conciliación, hay uno.

---

### `ConciliacionCustodia` / `conciliacion_custodia` — Raíz de agregado

**Qué es.** El cuadre diario entre lo que el sistema dice que la gente tiene y lo
que el banco dice que hay.

**Para qué sirve (negocio).** Es **la prueba diaria de solvencia del dinero
electrónico**. Tres cifras y una división:

```
ratio_cobertura = saldo_custodia / saldo_dinero_electronico
cumple_encaje   = ratio_cobertura >= 1.0000
```

Cuando el ratio baja de 1, el sistema entra en modo restringido de forma
automática: se siguen aceptando recargas y aportes (que aumentan la cobertura),
se suspenden los retiros discrecionales, y el descuadre escala como incidente
operativo (M9) y como evento de riesgo operativo (M12).

**Por qué debe existir.** Porque el modo de fallar de todas las billeteras que
quebraron es el mismo: el descuadre existió durante meses y nadie lo vio, porque
nadie lo calculaba todos los días. Esta tabla obliga a calcularlo todos los días
y deja rastro de cada cálculo.

**A nivel de sistema.** `UNIQUE (cuenta_custodia_id, fecha)`. El
[[cierre_diario]] (M3) no puede marcarse `cuadrado` si existe una conciliación de
custodia `DESCUADRADA` de esa fecha. `saldo_en_transito` separa el dinero que
salió del banco pero todavía no impactó (o viceversa) del descuadre real: sin esa
columna, todo desfase temporal se vería como faltante.

---

### `DescuadreCustodia` / `descuadre_custodia`

**Qué es.** El expediente de cada diferencia detectada.

**Para qué sirve (negocio).** Distingue los cuatro tipos de diferencia —faltante,
sobrante, desfase temporal y error de registro— porque cada uno tiene un dueño y
un plazo distintos. Y obliga a escribir la explicación y el plan de acción: un
descuadre sin explicación queda abierto y visible para siempre.

**Por qué debe existir.** Porque "hubo una diferencia de Bs 1.240 el 12 de mayo"
sin expediente es exactamente el tipo de cabo suelto que aparece en una inspección
dos años después, cuando ya nadie recuerda qué pasó.

---

## Paquete: Límites, fraude y medidas restrictivas

### `LimiteOperativoBilletera` / `limite_operativo_billetera` — Política configurable

**Qué es.** Los techos de operación por nivel de debida diligencia y ventana de
tiempo.

**Para qué sirve (negocio).** Es la traducción operativa del principio "a menos
conocimiento del cliente, menos capacidad de operación". Una persona verificada
solo con celular puede tener saldo bajo y mover poco; una con documento validado y
domicilio verificado puede más. Eso es lo que permite ofrecer apertura de cuenta
en dos minutos **sin** que la plataforma se convierta en un canal cómodo para
mover plata anónima.

**Por qué debe existir como tabla y no como constante.** Porque los techos cambian
por norma y por decisión de riesgo, y cambiar un techo no puede requerir un
despliegue. `base_normativa` guarda la referencia al artículo que obliga cada
techo: cuando el supervisor pregunta "¿de dónde sacaron este límite?", la
respuesta está en la fila.

**A nivel de sistema.** `UNIQUE (concepto, nivel_debida_diligencia, ventana)` con
vigencias. Nunca se borra un límite: se cierra su vigencia y se crea el nuevo, de
modo que siempre se puede reconstruir qué límite regía el día de una operación
cuestionada.

---

### `ConsumoLimite` / `consumo_limite`

**Qué es.** Cuánto lleva consumido cada cuenta de cada límite en la ventana actual.

**Para qué sirve (negocio).** Poder decir "te quedan Bs 1.400 de tu límite mensual
de retiro" antes de que el usuario intente la operación, en vez de rechazarla al
final. Y poder auditar por qué una operación fue rechazada un día concreto.

**A nivel de sistema.** `UNIQUE (cuenta_billetera_id, limite_id, ventana_inicio)`.
Se actualiza en la misma transacción que el movimiento; si el movimiento se
reversa, el consumo se devuelve.

---

### `ReglaAntifraude` / `regla_antifraude` y `EvaluacionAntifraude` / `evaluacion_antifraude`

**Qué son.** El motor de decisión en tiempo real y el registro de cada decisión.

**Para qué sirven (negocio).** La regla es **declarativa** (`expresion JSONB`):
"más de tres retiros en una hora hacia un instrumento agregado hoy" se escribe
como dato, no como `if`. La evaluación guarda el resultado, el puntaje, qué reglas
se dispararon y cuánto tardó.

Guardar la evaluación importa por dos razones opuestas: cuando el motor **acertó**,
justifica ante el cliente por qué se le pidió MFA o se le rechazó una operación;
cuando **se equivocó**, permite medir la tasa de falsos positivos y afinarlo. Sin
registro, el motor antifraude es una caja negra que nadie puede mejorar ni
defender.

---

### `BloqueoSaldo` / `bloqueo_saldo`

**Qué es.** Una orden de autoridad —judicial, de la unidad de inteligencia
financiera, del supervisor— que inmoviliza saldo.

**Para qué sirve (negocio).** Cumplir el oficio **sin mentirle al usuario ni
perder el rastro del dinero**. El bloqueo se materializa como una retención: la
plata sigue siendo del titular y sigue apareciendo en su saldo total, pero no está
disponible, y la app puede explicar por qué.

**Por qué debe existir.** Porque llegan oficios, y la alternativa habitual —bajar
el saldo a mano o "congelar la cuenta" con una bandera— destruye la contabilidad y
deja a la empresa sin defensa cuando el titular reclama. Aquí quedan el número de
oficio, la autoridad, el alcance, el documento y su hash.

**A nivel de sistema.** `UNIQUE (numero_oficio)`. Un bloqueo vigente impide cerrar
la cuenta y bloquea el retiro por el monto afectado, no por el total (salvo alcance
`TOTAL`).

---

## Paquete: Servicio al titular

### `EstadoCuentaBilletera` / `estado_cuenta_billetera`

**Qué es.** La constancia de cada extracto emitido: qué período, con qué saldos,
quién lo pidió y con qué huella. El archivo no se guarda.

**Para qué sirve (negocio).** No basta con que el usuario pueda ver sus
movimientos en pantalla: hay que **emitir** el extracto, guardarlo con su hash y
poder demostrar que se puso a disposición. Esa es una obligación típica de
transparencia con el consumidor financiero, y también lo que el usuario necesita
para un trámite de crédito o un juicio.

**Cómo se comprueba.** Cada documento lleva un código al azar. Acá solo queda su
huella: quien lee la tabla no puede fabricar un documento que pase por auténtico.
`motivo_tercero` dice por qué lo bajó un operador; vacío, lo bajó su titular. La
fila no se edita ni se borra: corregir un extracto es emitir otro (R-CTB-21).
El nombre del titular sale impreso y no se guarda acá: esta fila no se puede borrar si
la persona se da de baja, y para comprobar el archivo alcanza su huella.

---

### `CertificadoSaldo` / `certificado_saldo`

**Qué es.** Un documento con folio que certifica el saldo a una fecha.

**Para qué sirve (negocio).** Trámites de terceros: visas, créditos, procesos
judiciales. `folio` + `hash_documento` permiten que quien lo recibe verifique su
autenticidad contra la plataforma, lo que evita el certificado falsificado en
Photoshop.

---

### `SolicitudCierreBilletera` / `solicitud_cierre_billetera`

**Qué es.** El proceso de cerrar la cuenta y devolver el saldo.

**Para qué sirve (negocio).** El derecho a irse con la plata es tan importante
como el derecho a abrir. La solicitud valida que no queden obligaciones abiertas
—aportes pendientes, deuda, retenciones vigentes, grupos activos— y deja
constancia del destino del saldo.

**Por qué debe existir.** Porque el cierre de cuenta es el momento de mayor
fricción y el que más reclamos genera. Sin expediente, es la palabra del usuario
contra la del soporte.

---

## Cómo se conecta con el resto del modelo

| Con | Por dónde | Para qué |
| --- | --- | --- |
| **M1 Identidad** | `usuario_id`, `sesion_id`, `dispositivo_id` | saber quién operó, desde dónde y con qué factor |
| **M2 Grupos** | `grupo_id` en [[cuenta_billetera]] | la bolsa del grupo es una cuenta con titular propio |
| **M3 Pagos** | `pago_id`, `movimiento_bancario_id`, `cuenta_contable_id`, `asiento_contable_id` | la recarga reutiliza el circuito de pagos y todo espeja al mayor |
| **M4 Entregas** | `origen_id` de la transacción | la entrega de fondo se paga desde la cuenta del grupo |
| **M8 Garantía** | transacciones de cobertura y reposición | el fondo de garantía también es una billetera |
| **M9 Auditoría** | `incidente_operativo_id`, evento de dominio | los descuadres escalan como incidentes |
| **M11 Tarifas** | `origen_id` = `devengo_comision.id` | la comisión se cobra debitando la billetera |
| **M12 Cumplimiento** | límites por nivel de debida diligencia, bloqueos | el saldo es el objeto que la norma vigila |

---

## Lo que este módulo hace posible y antes no lo era

1. **Aportar en un toque, sin comisión bancaria.** El aporte se vuelve una
   transferencia interna instantánea.
2. **Cobrar el turno sin dar tu número de cuenta a nadie.** La bolsa se acredita a
   tu billetera; retirás cuando querés y a donde querés.
3. **Deducir la comisión sin perseguir a nadie.** La plataforma cobra donde ya
   tiene el dinero, no emitiendo una factura que alguien tiene que ir a pagar.
4. **Demostrar solvencia todos los días**, con una cifra, ante cualquiera.
5. **Cumplir un oficio judicial en minutos** y poder probar que se cumplió.

Y el costo, dicho con todas las letras: **desde el momento en que hay saldo, la
plataforma custodia dinero de terceros.** Eso exige licencia, encaje, límites,
reportes y supervisión. Este módulo, junto con el 11 y el 12, existe para que ese
costo sea un requisito cumplido y no una sorpresa.


---

## Tablas incorporadas después de la redacción original

> Fichas escritas para el catálogo de datos (trabajo `docs/trabajo/2026-10-16-tableros-por-rol`, H7). Cada
> afirmación sale de la fuente que se cita al pie de la ficha: no agregan reglas, las explican.

### `DiscrepanciaProveedor` / `discrepancia_proveedor`

**Qué es.** Una respuesta del proveedor de pagos que no se puede creer: firma inválida, estado que contradice al libro, monto o referencia distintos, o una respuesta mal formada.

**Para qué sirve (negocio).** Que una recarga o un retiro dudoso ni se acredite ni se descarte en silencio: queda para que una persona lo revise.

**Por qué debe existir.** No es lo mismo que un proveedor que no contesta. Un timeout deja el resultado desconocido y se vuelve a consultar; una firma que no coincide es evidencia y se conserva.

**A nivel de sistema.** Apunta a una `ORDEN_RECARGA` u `ORDEN_RETIRO`. `huella` es el SHA-256 de lo recibido: identifica la evidencia sin guardarla entera, y con `referencia_id` y `tipo` evita registrar dos veces la misma. Append-only.

*Fuente: CU-10, CU-11; `servicios/nucleo-financiero/.../DiscrepanciaDelProveedor.java`.*

### `RecargaSinAcreditar` / `recarga_sin_acreditar`

**Qué es.** Un pago de una recarga que el banco cobró y que no se pudo sumar al saldo: el importe es otro, supera un tope, la billetera está cerrada, la orden ya no admite pagos o ya estaba pagada.

**Para qué sirve (negocio).** Que ninguna plata que entró quede sin dueño. La persona pagó y tiene derecho a saber dónde está; Tesorería la ve y la resuelve.

**Por qué debe existir.** Antes quedaba una [[discrepancia_proveedor]] sin importe ni asiento, o nada. La discrepancia es evidencia de que el banco y el libro no coinciden; esto es plata que le debemos a alguien.

**A nivel de sistema.** Una fila por cobro del banco (`transaccion_proveedor` único). `asiento_contable_id` es el asiento que la dejó por aplicar; vacío si esa moneda no tiene cuenta. Lo recibido no se edita:
solo avanza de `PENDIENTE` a `ACREDITADA` o `ANULADA`, una vez (`R-BIL-42`).

*Fuente: E6 (2026-12-25), condición 123 de producción.*

### `ResolucionRecargaSinAcreditar` / `resolucion_recarga_sin_acreditar`

**Qué es.** La propuesta de una persona de Tesorería para resolver una recarga sin acreditar, y quién la aprobó o la rechazó.

**Para qué sirve (negocio).** Mover plata de alguien sin una segunda mirada es la forma más simple de desviarla o de equivocarse.

**Por qué debe existir.** Sin la propuesta guardada, la segunda persona no sabría qué está aprobando ni quedaría rastro de quién decidió.

**A nivel de sistema.** Una sola propuesta `PENDIENTE` por recarga (`uq_resolucion_recarga_sin_acreditar_viva`). La base impide que quien propone revise. A dónde vuelve la plata que no se puede acreditar no está
decidido: no hay acción para eso.

*Fuente: E6 (2026-12-25); R-SEG-04.*

### `EvidenciaMfaConsumida` / `evidencia_mfa_consumida`

**Qué es.** La marca de que una evidencia de segundo factor (el `jti` del JWT de step-up) ya se usó.

**Para qué sirve (negocio).** Que una verificación de segundo factor autorice una sola operación sensible (un retiro, un cambio de cuenta): quien robe esa evidencia no puede reusarla.

**Por qué debe existir.** El JWT de evidencia es válido hasta que vence. Sin registrar su consumo, podría presentarse dos veces dentro de su vigencia.

**A nivel de sistema.** `jti` único: el `INSERT ... ON CONFLICT (jti) DO NOTHING` es la barrera, y de dos verificaciones simultáneas con el mismo `jti` solo una gana. Append-only con `UPDATE` y `DELETE` revocados. `proposito` ∈ RETIRO/CAMBIO_CUENTA/ADMIN.

*Fuente: CU-04; `servicios/nucleo-financiero/.../EvidenciaMfaConsumidaRepositorio.java`.*

### `QrTransferencia` / `qr_transferencia`

**Qué es.** Un QR de cobro que publica una billetera de Pasanaku, para que otra billetera le pague.

**Para qué sirve (negocio).** Cobrar entre personas o a un comercio dentro de la plataforma. El dinámico fija importe y vencimiento y se paga una sola vez; el estático no fija importe, no vence y se puede pagar muchas veces.

**Por qué debe existir.** Sin él, cobrar dentro de la plataforma exigiría pasar el número de billetera a mano. Además no se podría impedir que un QR dinámico se pague dos veces ni por un importe distinto del que se mostró.

**A nivel de sistema.** `modalidad` ∈ ESTATICO/DINAMICO; `estado` ∈ VIGENTE/USADO/ANULADO. El pago es una transferencia común (CU-12) en la misma transacción que marca el QR como usado (`transaccion_id`). No es un QR bancario: ese es el de `orden_cobro`.

*Fuente: CU-12; `servicios/nucleo-financiero/.../QrInterno.java`.*

### `SalidasDePersona` / `salidas_de_persona`

**Qué es.** Si de las billeteras de una persona puede salir dinero, según el último aviso recibido.

**Para qué sirve (negocio).** Que un control de otra área detenga retiros, transferencias, pagos, compras, inversiones y cuotas sin tocar el saldo ni lo que entra.

**Por qué debe existir.** `nucleo-financiero` no consulta a otro servicio en cada operación, y el aviso puede llegar antes de que la billetera exista. Es de la persona, no de la cuenta.

**A nivel de sistema.** Una fila por persona y por servicio que decide (`origen`); puede si ninguno lo impide, y sin fila, puede. `plazo_decidido_en` es la hora con que se avisó por última vez a quienes cuentan plazos: siempre crece para una persona. Solo se aplica una decisión posterior a la guardada (`decidida_en`). Se escribe con las billeteras de la persona bloqueadas y cada operación la lee después de ese mismo candado. La persona no puede leerla y el rechazo es el común de una cuenta que no opera.

*Fuente: CU-11, CU-12, CU-13; `servicios/nucleo-financiero/.../SalidasDePersonaRepositorio.java`.*

### `RespuestaIdempotente` / `respuesta_idempotente`

**Qué es.** La respuesta guardada de una operación de dinero, indexada por usuario, operación y clave de idempotencia.

**Para qué sirve (negocio).** Que si la app reintenta una recarga, un retiro o una aprobación porque se cortó la conexión, la persona reciba la misma respuesta y la plata no se mueva dos veces.

**Por qué debe existir.** La regla 91.1.4 exige idempotencia en toda operación de dinero. Sin la respuesta guardada, el reintento solo podría rechazarse, y la app no sabría si la primera vez salió bien.

**A nivel de sistema.** Única por (`usuario_id`, `operacion`, `clave_idempotencia`). `hash_solicitud` detecta la misma clave usada con otro pedido. Guarda `codigo_http` y `cuerpo_respuesta` para devolverlos tal cual. Vence en `expira_en`, con índice para la purga.

*Fuente: CU-10, CU-11; `docs/Restricciones.md`.*
