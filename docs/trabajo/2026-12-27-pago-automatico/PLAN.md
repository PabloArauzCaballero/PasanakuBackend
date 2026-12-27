# Plan — El pago automático de la cuota, sobre la tercera tanda

- Fecha: 2026-12-27 · Servicio: `aportes` · Rama: `claude/f1-pago-automatico-20261227`, desde `claude/f1-tanda-tres-20261226` (`59570f1f7`)
- Origen: #1061 (punta `46b9cfc38`). Predecesor en la base: #1052 (una cuota figura pagada solo con el débito hecho)
- Resultado observable: con el interruptor encendido, a quien activó el pago automático se le cobra la cuota completa el día que vence, a su nombre y una sola vez; si no le alcanza, no se le cobra nada y se entera.
- Kill-test: dos pagos de la misma cuota, o una cuota pagada sin débito.
- **El interruptor queda apagado** (`PAGO_AUTOMATICO_HABILITADO=false`).

## Qué commits de #1061 son propios
#1061 está apilado sobre otras ramas: de sus más de cien commits, solo estos tratan del cobro automático. No se une la rama: se aplican estos cambios sobre la base.

| Commit | Qué trae | Se trae |
|---|---|---|
| `640ce99f3` | El cobro a nombre de la persona, `encendido_por`, el pacto con `grupos`, el interruptor | Sí |
| `6821859f4` | Limpieza de sus pruebas y su reporte | Sí, las pruebas |
| `7c27cee2b` | `automatico` y `avisar`: solo el primer fallo y el del último día | Sí |
| `4ab0eb354` | Vuelve a mirar la preferencia en la transacción del cobro; métrica `aportes.debitos` | Sí |
| `845b35215` | Unión con dev. Lo agregado a mano: el pacto del aviso con los dos campos | Solo eso |
| `08c3179ac` | Unión con la rama de #1149. Lo agregado a mano: la prueba de la espera de 24 horas | No: se apoya en la confirmación de #1060 |
| `46b9cfc38` | Evidencia de esa unión | No: es de otra base; acá se vuelve a correr |

Todo lo demás es de otras ramas: #1060 (`163c42d37` y sus uniones), #1149, #977 y el alta de proveedores, o ya está en la base (#1052, #1080).

### De qué dependía y no viene
`PagoAutomaticoDeLaPersona` de #1061 pide el segundo factor al encender con piezas de #1060 (`ConfirmacionDePago`, `ActoConfirmado`). Por decisión del dueño (27/12) #1060 no se trae, y encender conserva la confirmación que tenga la base: ninguna propia, solo la sesión y ser titular de la participación. Consultado a la coordinadora el 27/12 antes de rehacer nada; mientras tanto se sigue con lo que la base ya hace.

## Hallazgos
- `consultarTitularParaCobro` (persona de hoy y período abierto) **no existía** en `grupos` (se agregó en el hito 2). Existe `consultarTitularDelParticipante`, que admite a `aportes` y dice la persona, pero no el período. Se mantiene el pacto propuesto, con un doble en tres niveles.
- `notificaciones` ya respeta `avisar`.
- Un pago pedido y sin débito impide otro de la misma cuota (AP-CU21-18), a mano o automático.

## Alcance
- IN: `aportes` (cobro, preferencia, aviso, métrica, interruptor), su columna nueva, su pacto, sus pruebas, su guía de habilitación y los derivados.
- OUT: `grupos` y `notificaciones` (entraron después, en el hito 2), `nucleo-financiero`, la app; el segundo factor; encender el interruptor; cobrar cuotas en mora.
- Ambigüedades: si encender debe pedir confirmación antes de habilitarlo (coordinadora). Un intento por día hasta la mora, con dos avisos: decisión provisional ya registrada en #1061.

## H1 — La cuota se cobra sola, una vez y a nombre de la persona
**CA:** Dada una cuota con el pago automático encendido, cuando vence y hay saldo, entonces queda pagada con un solo débito a nombre de quien lo encendió. **DoD:** pruebas con PostgreSQL y el rol real, regresión de `aportes`, verificadores en verde. **Estado:** HECHO

### H1.S1 — Traer lo propio de #1061
**CA:** `aportes` hace lo de #1061 sin nada de #1060. **DoD:** compila y sus pruebas pasan. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Aplicar los cambios propios | Compila; no aparece `ConfirmacionDePago` | `./gradlew :servicios:aportes:testClasses` → rc 0 | HECHO |
| H1.S1.M2 | Columna `encendido_por` desde el modelo | Se aplica dos veces sobre una base anterior | `psql -f sql/aplicar.sql` dos veces → rc 0 | HECHO |
| H1.S1.M3 | Interruptor apagado por omisión | Apagado, encender da AP-CU21-16; encendido sin cuenta de servicio, no arranca | `integrationTest --tests '*ArranquePagoAutomatico*' --tests '*CU21PagoAutomaticoBitacora*'` | HECHO |

### H1.S2 — Los casos pedidos, con base y rol reales
**CA:** cada caso tiene su prueba y falla si se quita el cuidado. **DoD:** `:servicios:aportes:integrationTest --tests '*CU21PagoAutomatico*'`. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S2.M1 | El mismo cobro dos veces | Un pago y un pedido de débito, seguidos o a la vez | el de la subtarea | HECHO |
| H1.S2.M2 | A mano y automático a la vez | Un solo pago, gane quien gane | idem | HECHO |
| H1.S2.M3 | Saldo insuficiente | Nada debitado y la cuota igual que antes | idem, y en `nucleo-financiero` | HECHO |
| H1.S2.M4 | La participación cambió de manos | Ni a la persona de antes ni a la nueva | idem | HECHO |
| H1.S2.M5 | Apagado en medio | Después de apagarlo no aparece ningún pago | idem | HECHO |
| H1.S2.M6 | Cuota en mora | No se intenta | idem | HECHO |
| H1.S2.M7 | Avisos | Solo el primer fallo y el del último día | idem | HECHO |
| H1.S2.M8 | Caída entre el débito y la cuota pagada | Al volver queda pagada una vez; en el medio no se pide otro débito ni pasa a mora | idem | HECHO |

### H1.S3 — Regresión y derivados
**CA:** nada de lo anterior se rompe. **DoD:** los comandos. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S3.M1 | Derivados | La segunda corrida no cambia nada | `bash scripts/regenerar.sh` | HECHO |
| H1.S3.M2 | Regresión de `aportes` y `notificaciones` | 0 fallas | `./gradlew :servicios:aportes:check :servicios:notificaciones:check` | HECHO |
| H1.S3.M3 | Verificadores | Todos en verde | `for v in scripts/verificar_*.py` | HECHO |

## H2 — Lo que faltaba para poder encenderlo
Pedido por la coordinadora el 27/12, después de la primera entrega. Amplía el alcance a `grupos` (una ruta), `notificaciones` (un aviso) y las alertas.

**CA:** Dada la función apagada, cuando se la quiera encender, entonces `grupos` ya contesta de quién es la participación, la persona se entera de cada cambio y Operación se entera si algo falla. **DoD:** los de abajo y la regresión. **Estado:** HECHO

### H2.S1 — Las tres piezas
**CA:** cada pieza tiene prueba. **DoD:** los comandos. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Unir dev `4d162bbba` | Es parte de la rama | `git merge-base --is-ancestor 4d162bbba HEAD` | HECHO |
| H2.S1.M2 | `consultarTitularParaCobro` en `grupos`, aditiva, solo para la cuenta de servicio de `aportes` | El productor y el consumidor cumplen el mismo pacto; cualquier otra sesión, 403 | `./gradlew :servicios:grupos:webTest :servicios:grupos:integrationTest --tests '*TitularParaCobro*'` | HECHO |
| H2.S1.M3 | Aviso a la persona cuando lo enciende o lo apaga | Un aviso por cambio; repetir lo mismo no avisa | `integrationTest --tests '*PagoAutomatico*'` en `aportes` y `notificaciones` | HECHO |
| H2.S1.M4 | Dos alertas, con su procedimiento | Suenan con el caso y callan sin él | `AlarmasContratoTest` y `promtool test rules` | HECHO |
| H2.S1.M5 | El pago automático contra el proceso real de `grupos` (agregada en el camino, regla 98.8) | Cobra una vez, y con `grupos` caído no cobra y después lo retoma | `integrationTest --tests '*ContraGruposReal*'` | HECHO |

### H2.S2 — Cierre
**CA:** nada se rompe. **DoD:** los comandos. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H2.S2.M1 | Derivados y verificadores | La segunda corrida no cambia nada; todos en verde | `scripts/regenerar.sh`, `scripts/verificar_*.py` | HECHO |
| H2.S2.M2 | Regresión de `aportes`, `notificaciones`, `grupos`, `auditoria` y `comun-pruebas` | 0 fallas | `./gradlew` de cada uno | HECHO |

Versiones de contrato: `grupos.yaml` pasa a 3.15.0, porque `claude/f1-g1-banco-20261227` usa 3.14.0 y `claude/f1-g3-mora-20261227` usa 3.12.0; `aportes.yaml`, a 4.13.0, porque mora usa 4.12.0.

## H3 — Lo que pidió la revisión de `47b0cdfa5`
La revisión lo dio apto para entrar apagado. Esto es lo que falta para poder encenderlo; va en commits aparte, así `47b0cdfa5` sigue siendo una versión válida. El interruptor sigue apagado.

**CA:** Dada una corrida con problemas, cuando `grupos` vuelve, entonces cada cuota se pide el mismo día una sola vez, y Operación se entera si algo quedó sin pedir o la corrida no se hizo, aunque `aportes` se reinicie. **DoD:** los de abajo, cada uno con una prueba que falla sin el arreglo. **Estado:** HECHO

### H3.S1 — Los once puntos
**CA:** uno por fila. **DoD:** los comandos. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Repetir la corrida durante el día | Lo que `grupos` no contestó se pide en la corrida siguiente del mismo día; lo ya intentado hoy no se vuelve a pedir | `:servicios:aportes:integrationTest --tests '*CU21PagoAutomatico*'` | HECHO |
| H3.S1.M2 | Cuotas por lotes y candado que se renueva | Más cuotas que un lote: todas pedidas, y el candado se renueva entre lotes | idem | HECHO |
| H3.S1.M3 | Constancia de cada corrida en la base (`corrida_pago_automatico`, solo de agregar) | Queda día, hora y resultado; si no terminó, también | idem, y `psql -f sql/aplicar.sql` dos veces | HECHO |
| H3.S1.M4 | ALR-62 lee la constancia | Suena si quedó algo sin pedir o si falta la corrida de hoy; calla apagado o sin nadie encendido | `integrationTest --tests '*CU21PagoAutomaticoAlarmas*'` y `AlarmasContratoTest` | HECHO |
| H3.S1.M5 | El 404 de quien ya no participa es «no corresponde» | No suena la alarma; un 404 de una ruta que no existe sigue siendo «sin datos» | `test --tests '*TitularParaCobroPorHttp*'` y `'*ContraGruposReal*'` | HECHO |
| H3.S1.M6 | ALR-61 lee la base | Cuenta el débito rechazado y el que no tiene pago, aunque `aportes` se caiga; se apaga al revertirlo | `integrationTest --tests '*CU21PagoAutomaticoAlarmas*'` | HECHO |
| H3.S1.M7 | Encender y apagar en la bitácora | Quién, cuándo y qué, en la misma transacción; repetir no agrega | `integrationTest --tests '*PagoAutomaticoBitacora*'` | HECHO |
| H3.S1.M8 | El último aviso, por la fecha del rechazo | Un rechazo que llega terminada la gracia se avisa; en el último día se avisa una sola vez | `'*CU21PagoAutomatico*'` | HECHO |
| H3.S1.M9 | Apagar con sesión restringida | Apagar y consultar, 200; encender, 403 AP-SEG-02 | `webTest --tests '*PagoAutomaticoWeb*'` | HECHO |
| H3.S1.M10 | Grupo cancelado con el período abierto | No se cobra solo; el pago a mano no cambia | `:servicios:grupos:integrationTest --tests '*TitularParaCobro*'` | HECHO |
| H3.S1.M11 | `pedidas` cuenta solo las nuevas, y el comentario de `apagarTodas` dice lo que hace | Una cuota que ya pidió otra réplica no se cuenta | `'*CU21PagoAutomatico*'` | HECHO |
| H3.S1.M12 | Procedimientos de ALR-61 y ALR-62 y guía | Las consultas usan el último estado del pago y corren sobre la base | `psql` de cada consulta → rc 0 | HECHO |

### H3.S2 — Cierre
**CA:** nada se rompe. **DoD:** los comandos. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H3.S2.M1 | Derivados y verificadores | La segunda corrida no cambia nada; todos en verde | `scripts/regenerar.sh`, `scripts/verificar_*.py` | HECHO |
| H3.S2.M2 | Regresión de los cinco módulos | 0 fallas, cobertura mínima | `./gradlew` de cada suite y `check` | HECHO |
| H3.S2.M3 | Quitar cada arreglo, de a uno | Cada uno lo detecta una prueba | `evidencia/cuidados-hito3.txt` | HECHO |

Decisiones: se repite cada tres horas (00:30 a 21:30) en vez de esperar al circuito dentro de la corrida; la clave del día impide el segundo cobro y el segundo intento. Las dos alarmas pasan a leer la base: la métrica vivía en la memoria de cada réplica.

## H4 — El último retoque de la revisión de `c210b37d7`
**CA:** Dada una corrida que trabaja, se corta o pierde el candado, cuando Operación mira ALR-62, entonces suena solo si quedó algo por resolver. **DoD:** los de abajo, cada uno con una prueba que falla sin el arreglo. **Estado:** HECHO

### H4.S1 — Los cuatro puntos y el cierre
**CA:** uno por fila. **DoD:** los comandos. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Bitácora de la primera vez | Encender y apagar a la vez, sin fila previa: la bitácora cuenta los dos cambios | `integrationTest --tests '*PagoAutomaticoBitacora*'` | HECHO |
| H4.S1.M2 | La que perdió el candado no cuenta | Calla si otra terminó después de que esa empezó; si no, suena | `'*PagoAutomaticoAlarmas*'` | HECHO |
| H4.S1.M3 | Apagado no cuenta nada | Al arrancar apagado no queda nadie encendido, y ALR-62 calla enseguida | `'*PagoAutomaticoApagado*'` y `'*PagoAutomaticoAlarmas*'` | HECHO |
| H4.S1.M4 | Constancia al empezar | No suena SIN_CORRIDA mientras trabaja; si no cierra en una hora, suena | `'*PagoAutomaticoRepetido*'` y `'*PagoAutomaticoAlarmas*'` | HECHO |
| H4.S1.M5 | Índice parcial para `fn_ops_debitos_sin_cuota` | La consulta por tipo lo puede usar | `EXPLAIN` | HECHO |
| H4.S1.M6 | Regresión, derivados y verificadores | 0 fallas; todos en verde | `./gradlew` de cada suite y `check`, `scripts/verificar_*.py` | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Se enciende antes de que `grupos` tenga la ruta | No cobra y la persona cree que sí | Orden de la guía; alarma ALR-62 |
| La base cambió desde #1061 | Se pierde algo de la base al aplicar | Se aplica como cambio sobre la base, nunca copiando archivos enteros |
