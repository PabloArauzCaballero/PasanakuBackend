> **AVANCE: 42 / 42 — 100 %.**

# Reporte — El pago automático de la cuota, sobre la tercera tanda

- Fecha: 2026-12-27 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-pago-automatico-20261227`, desde `59570f1f7`
- Peldaño de evidencia (regla 30): `TESTED`, con PostgreSQL y los roles reales, y con `grupos` corriendo de verdad. No es más alto porque el recorrido entero, con Kafka y todos los servicios juntos, no se corrió.
- La versión revisada es `47b0cdfa5`. El hito 3 va después, en commits aparte. El hito 4 va después de `c210b37d7`.
- **El interruptor sigue apagado** (`PAGO_AUTOMATICO_HABILITADO=false`). Antes de encenderlo, el dueño tiene que decidir si activar el pago automático pide un código.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Lo propio de #1061 está sobre la base, sin nada de #1060 | `./gradlew :servicios:aportes:testClasses` | PASS |
| H1.S1.M2 | La columna `encendido_por` se agrega a una base anterior, y repetirlo no cambia nada | `psql -f sql/aplicar.sql`, dos veces | PASS · `evidencia/esquema.txt` |
| H1.S1.M3 | Apagado, encenderlo da AP-CU21-16. Habilitado sin la cuenta de servicio, `aportes` no arranca | `integrationTest` y `test` | PASS · `evidencia/pruebas.txt` |
| H1.S2.M1 | El mismo cobro dos veces, seguido o a la vez: un pago y un pedido de débito | `integrationTest --tests '*CU21PagoAutomatico*'` | PASS |
| H1.S2.M2 | A mano y automático a la vez, diez rondas: un solo pago | idem | PASS |
| H1.S2.M3 | Sin saldo suficiente no se debita nada y la cuota queda igual | idem, y `nucleo-financiero` `'*Aporte*'` | PASS |
| H1.S2.M4 | La participación cambió de manos: no se cobra a ninguna de las dos personas | idem | PASS |
| H1.S2.M5 | Apagado en medio de la tanda: no aparece ningún pago después | idem | PASS |
| H1.S2.M6 | Cuota en mora: no se intenta | idem | PASS |
| H1.S2.M7 | Se avisa solo el primer fallo y el del último día | idem | PASS |
| H1.S2.M8 | Caída entre el débito y la cuota pagada: no hay otro débito ni mora, y al volver queda pagada una vez | idem | PASS |
| H1.S3.M1 | Derivados al día | `bash scripts/regenerar.sh` (completo) | PASS · no cambió ningún archivo |
| H1.S3.M2 | Regresión de `aportes` y `notificaciones` | `./gradlew :servicios:aportes:check :servicios:notificaciones:check` | PASS, con la cobertura mínima · 1687 pruebas, 0 fallas (abajo) |
| H1.S3.M3 | Los 17 verificadores | `scripts/verificar_*.py` | PASS · `evidencia/verificadores.txt` |
| H2.S1.M1 | La rama tiene dev `4d162bbba` | `git merge-base --is-ancestor` | PASS |
| H2.S1.M2 | `grupos` contesta de quién es hoy la participación y si el período admite el pago, solo a `aportes` | `:servicios:grupos:webTest` e `integrationTest` | PASS · 24 pruebas |
| H2.S1.M3 | La persona recibe un aviso cada vez que lo enciende o lo apaga; repetir lo mismo no avisa | `integrationTest` en `aportes` y `notificaciones` | PASS |
| H2.S1.M4 | ALR-61 (cuota debitada sin figurar pagada) y ALR-62 (cuotas que no se pudieron pedir), con su procedimiento | `ensayo_metricas.py`, `contractTest` | PASS · `evidencia/alertas.txt` |
| H2.S1.M5 | El pago automático contra el proceso real de `grupos`, incluida su caída | `integrationTest --tests '*ContraGruposReal*'` | PASS · 4 pruebas |
| H2.S2.M1 | Derivados y verificadores | `scripts/regenerar.sh`, `scripts/verificar_*.py` | PASS · `evidencia/verificadores-hito2.txt` |
| H2.S2.M2 | Regresión sobre dev unido | `./gradlew` de cada suite y `check` | PASS · 3562 pruebas, 0 fallas (abajo) |
| H3.S1.M1 | Lo que `grupos` no contestó se pide el mismo día, tres horas después, una sola vez. Con cinco 503 y el circuito abierto, las 40 cuotas terminan pedidas | `integrationTest --tests '*PagoAutomatico*'` | PASS |
| H3.S1.M2 | Más de 50 cuotas van por lotes y el candado se renueva antes de cada uno; si ya no es suyo, la corrida se corta | idem | PASS |
| H3.S1.M3 | Cada corrida deja una fila con día, hora y resultado, también la que se corta | idem | PASS · `evidencia/esquema-hito3.txt` |
| H3.S1.M4 | ALR-62 suena si quedó algo sin pedir, si se cortó o si falta la de hoy; un reinicio no la apaga | idem, y `probar_con_el_rol.py` | PASS · `evidencia/alertas-hito3.txt` |
| H3.S1.M5 | Quien ya no participa cuenta como «no corresponde»; una ruta que no existe, como «sin datos» | `'*TitularParaCobroPorHttp*'` y `'*ContraGruposReal*'` | PASS |
| H3.S1.M6 | ALR-61 cuenta desde la base el débito rechazado y el que no tiene pago, hasta que la plata vuelve | `'*PagoAutomaticoAlarmas*'` | PASS |
| H3.S1.M7 | Encender y apagar queda en la bitácora: quién, cuándo y qué, en la misma transacción | `'*PagoAutomaticoBitacora*'` | PASS |
| H3.S1.M8 | El último aviso se decide por el día del rechazo, y va una sola vez | `'*UltimoAviso*'` | PASS |
| H3.S1.M9 | Con la cuenta suspendida se consulta y se apaga; encender es 403 AP-SEG-02 | `webTest --tests '*PagoAutomaticoWeb*'` | PASS |
| H3.S1.M10 | Un grupo cancelado con el período abierto no se cobra solo; a mano sigue igual | `:servicios:grupos:integrationTest --tests '*TitularParaCobro*'` | PASS |
| H3.S1.M11 | `pedidas` no cuenta la que ya pidió otra réplica | `'*PagoAutomaticoRepetido*'` | PASS |
| H3.S1.M12 | Los procedimientos usan el último estado del pago | `psql` de las ocho consultas | PASS, rc 0 |
| H3.S2.M1 | Derivados y verificadores | `scripts/regenerar.sh`, `scripts/verificar_*.py` | PASS · `evidencia/verificadores-hito3.txt` |
| H3.S2.M2 | Regresión de los seis módulos y cobertura mínima | `./gradlew` de cada suite y `check` | PASS · 3587 pruebas, 0 fallas (abajo) |
| H3.S2.M3 | Se quitó cada arreglo, de a uno: las 18 veces falló alguna prueba | `evidencia/cuidados-hito3.txt` | PASS |
| H4.S1.M1 | La primera vez, encender y apagar a la vez deja los dos cambios en la bitácora | `integrationTest --tests '*PagoAutomatico*'` | PASS · 15 rondas |
| H4.S1.M2 | ALR-62 no cuenta la corrida que perdió el candado si otra terminó después de que esa empezó | idem | PASS |
| H4.S1.M3 | Al arrancar apagado se apaga a quien lo tuviera, y ALR-62 deja de contar enseguida | idem | PASS |
| H4.S1.M4 | Cada corrida deja constancia al empezar: no figura como faltante mientras trabaja. Si en una hora no cerró, suena | idem | PASS |
| H4.S1.M5 | Índice parcial para los débitos de cuotas | `EXPLAIN` | PASS · `evidencia/esquema-hito4.txt` |
| H4.S1.M6 | Regresión, derivados y verificadores | `./gradlew` de cada suite y `check`; `scripts/verificar_*.py` | PASS · 1613 pruebas, 0 fallas (abajo) |

## A medias
ninguna

## Pendiente
Ninguna microtarea del plan. Para encender el interruptor falta la decisión del dueño y seguir `docs/operacion/pago-automatico-habilitar.md`. Ninguna pantalla de la app lo ofrece todavía.

## Evidencia
- `evidencia/pruebas.txt`: conteos por suite y el nombre de cada prueba del pago automático.
- `evidencia/cuidados.txt`: se quitó cada cuidado del código, de a uno, para ver qué prueba falla.
- `evidencia/esquema.txt` y `evidencia/verificadores.txt`.
- Del hito 2: `pruebas-hito2.txt`, `cuidados-hito2.txt`, `alertas.txt`, `semillas-hito2.txt` y `verificadores-hito2.txt`.
- Del hito 3: `pruebas-hito3.txt`, `cuidados-hito3.txt`, `esquema-hito3.txt`, `alertas-hito3.txt` y `verificadores-hito3.txt`.
- Del hito 4: `pruebas-hito4.txt`, `cuidados-hito4.txt` y `esquema-hito4.txt`.
- Capturas: ninguna, no hay cambio visual.

```text
aportes contractTest: 8 pruebas, 0 fallas, 0 errores, 0 salteadas
aportes integrationTest: 538 pruebas, 0 fallas, 0 errores, 0 salteadas
aportes test: 145 pruebas, 0 fallas, 0 errores, 0 salteadas
aportes testBarrido: 4 pruebas, 0 fallas, 0 errores, 0 salteadas
aportes webTest: 178 pruebas, 0 fallas, 0 errores, 0 salteadas
auditoria contractTest: 1 pruebas, 0 fallas, 0 errores, 0 salteadas
auditoria integrationTest: 209 pruebas, 0 fallas, 0 errores, 0 salteadas
auditoria test: 140 pruebas, 0 fallas, 0 errores, 0 salteadas
auditoria testBarrido: 2 pruebas, 0 fallas, 0 errores, 0 salteadas
auditoria webTest: 167 pruebas, 0 fallas, 0 errores, 0 salteadas
comun-pruebas contractTest: 78 pruebas, 0 fallas, 0 errores, 0 salteadas
comun-pruebas integrationTest: 23 pruebas, 0 fallas, 0 errores, 0 salteadas
comun-pruebas test: 72 pruebas, 0 fallas, 0 errores, 0 salteadas
comun-pruebas testBarrido: 11 pruebas, 0 fallas, 0 errores, 0 salteadas
grupos contractTest: 13 pruebas, 0 fallas, 0 errores, 0 salteadas
grupos integrationTest: 507 pruebas, 0 fallas, 0 errores, 0 salteadas
grupos test: 160 pruebas, 0 fallas, 0 errores, 0 salteadas
grupos testBarrido: 2 pruebas, 0 fallas, 0 errores, 0 salteadas
grupos webTest: 273 pruebas, 0 fallas, 0 errores, 0 salteadas
notificaciones contractTest: 1 pruebas, 0 fallas, 0 errores, 0 salteadas
notificaciones integrationTest: 403 pruebas, 0 fallas, 0 errores, 0 salteadas
notificaciones test: 217 pruebas, 0 fallas, 0 errores, 0 salteadas
notificaciones testBarrido: 2 pruebas, 0 fallas, 0 errores, 0 salteadas
notificaciones webTest: 109 pruebas, 0 fallas, 0 errores, 0 salteadas
nucleo-financiero integrationTest: 31 pruebas, 0 fallas, 0 errores, 0 salteadas
nucleo-financiero test: 293 pruebas, 0 fallas, 0 errores, 0 salteadas
TOTAL [3587, 0, 0, 0]
```

Son las corridas del hito 3. En los hitos anteriores hubo tres rojos, ya corregidos: la capa web de `grupos` usaba un tipo de infraestructura, dos avisos tenían el mismo título en la pantalla bloqueada y faltaba declarar las dos métricas nuevas en la lista de las alarmas. En el hito 3, la regresión mostró que la prueba de las alarmas no corría en integración por su nombre; se renombró y pasa.

Se quitó cada cuidado nuevo, de a uno, y siempre falló alguna prueba: las 7 veces en el hito 2 (`evidencia/cuidados-hito2.txt`) y las 18 en el hito 3 (`evidencia/cuidados-hito3.txt`).

Hito 4, corridas de los módulos que cambiaron. `grupos` y `notificaciones` no se tocaron desde el hito 3 y no se volvieron a correr:

```text
aportes contractTest: 8 pruebas, 0 fallas, 0 errores, 0 salteadas
aportes integrationTest: 544 pruebas, 0 fallas, 0 errores, 0 salteadas
aportes test: 145 pruebas, 0 fallas, 0 errores, 0 salteadas
aportes testBarrido: 4 pruebas, 0 fallas, 0 errores, 0 salteadas
aportes webTest: 178 pruebas, 0 fallas, 0 errores, 0 salteadas
auditoria contractTest: 1 pruebas, 0 fallas, 0 errores, 0 salteadas
auditoria integrationTest: 209 pruebas, 0 fallas, 0 errores, 0 salteadas
auditoria test: 140 pruebas, 0 fallas, 0 errores, 0 salteadas
auditoria testBarrido: 2 pruebas, 0 fallas, 0 errores, 0 salteadas
auditoria webTest: 167 pruebas, 0 fallas, 0 errores, 0 salteadas
comun-pruebas contractTest: 78 pruebas, 0 fallas, 0 errores, 0 salteadas
comun-pruebas integrationTest: 23 pruebas, 0 fallas, 0 errores, 0 salteadas
comun-pruebas test: 72 pruebas, 0 fallas, 0 errores, 0 salteadas
comun-pruebas testBarrido: 11 pruebas, 0 fallas, 0 errores, 0 salteadas
nucleo-financiero integrationTest: 31 pruebas, 0 fallas, 0 errores, 0 salteadas
TOTAL [1613, 0, 0, 0]
```

Se quitaron sus 8 cuidados, de a uno, y siempre falló alguna prueba (`evidencia/cuidados-hito4.txt`).

### Dinero (regla 91.6)
1. **Asientos.** `aportes` no asienta: pide el débito y `nucleo-financiero` lo hace. No se tocó ese código. Sus pruebas comprueban, para una cuota de BOB 500,00: DEBE saldo de usuarios 500,00 / HABER saldo de grupos 500,00. No se pegó un volcado del asiento.
2. **Idempotencia.** Dos corridas a la vez: un pago y un pedido de débito. El mismo débito avisado dos veces: la segunda da `DUPLICADO` y la cuota se paga una vez. Con la clave cambiada en cada corrida fallan 11 pruebas.
3. **Cuadre.** `CUConsumoDeAportesTest` compara el mayor, las billeteras y el saldo guardado.
4. **Reversa.** La misma clase prueba el contra-asiento y el reverso del libro: todo vuelve al punto de partida.
5. **Redondeo.** No hay divisiones: se pide el saldo pendiente exacto, como `Dinero` con su moneda. En lo que se agregó a `aportes` no hay `float` ni `double`.

### Seguridad (regla 90.6)
| Qué se cuida | Dónde | Prueba | Queda |
|---|---|---|---|
| Cobrarle a quien no lo encendió | `PagoAutomaticoAlVencer`, con `encendido_por` comparado antes y dentro del cobro | "la participación cambió de manos" | — |
| Tocar la participación de otra persona | `PagoAutomaticoDeLaPersona` | 404 en la web, sin escribir | — |
| Cobrar después de apagarlo | La preferencia se toma con `FOR UPDATE` en la transacción del cobro | "apagarlo y cobrar a la vez" | — |
| Averiguar de quién es una participación | La ruta exige `SERVICIO_APORTES` | 403 para otros cinco permisos, 401 sin sesión, sin leer nada | El token de la prueba no lo emite `identidad` |
| Que otra persona lo encienda con la sesión abierta | Aviso a la persona en cada cambio; apagarlo es un solo paso y se puede siempre | "cada cambio se avisa una vez" | El aviso llega después del cambio: no lo impide |
| Cobrarle a alguien con la cuenta suspendida que lo quiere apagar | `RutasDelPagoAutomatico`: apagar se puede, encender no | `sesionRestringida` | — |
| No poder explicar quién autorizó un cobro | Bitácora en la misma transacción | "quién, cuándo y qué" | — |
| Datos de personas en el registro | Se anota solo la clase del error y los conteos | Revisión del código | — |

### Entre servicios (regla 98.8)
- Saltos: `aportes` pregunta a `grupos` (HTTP, antes de la transacción) → `aportes` guarda el pago y su evento juntos → `nucleo-financiero` debita → `aportes` da la cuota por pagada, o compensa → `notificaciones` avisa.
- Pactos: el de `grupos`, el del débito y los de los avisos, probados de los dos lados sobre el mismo archivo.
- Duplicado: probado en los dos servicios. Caída de `grupos`: se apagó su proceso de verdad; no se cobra, y al volver la misma cuota se pide una sola vez.
- Mientras `nucleo-financiero` no contesta, la cuota sigue impaga con un pago en proceso, que impide otro pago y la mora.

## No cubierto
- El token de la cuenta de servicio emitido por `identidad`: en la prueba con `grupos` real lo firma la propia prueba.
- Las dos alarmas en el evaluador desplegado: se probaron sus consultas en una base real, con el rol que las corre.
- Dos réplicas del servicio completo a la vez: el candado se prueba con uno que se pierde, y la segunda réplica, corriendo la tanda dentro de la primera.
- Los servicios corriendo juntos con Kafka: cada uno se probó por separado, con la misma forma de evento. Tampoco se siguió un `correlationId` de punta a punta.
- La caída se prueba cortando entre los dos pasos, no matando el proceso.
- La app: ninguna pantalla usa todavía el pago automático.
- Que los avisos lleguen al teléfono.

## Desvíos del plan
- La prueba nueva de pagar a mano con la tanda empezada mostró que esa cuota se contaba como `fallidas`, sin cobrar dos veces. Se corrigió: antes de pedir se mira si la cuota todavía se debe, y cuenta como `noCorresponde`.
- El hito 2 amplió el alcance a `grupos`, `notificaciones` y las alertas, a pedido de la coordinadora.
- El pacto con `grupos` decía que un período cerrado o liquidado no admite el pago. La regla vigente es que solo no lo admite uno cancelado, porque la cuota se sigue debiendo. Se corrigió el pacto; la ruta usa la misma regla que el pago a mano.
- No se trajo la prueba de la espera de 24 horas de #1061: necesita la confirmación de #1060.
- `noSeHereda` se volvió a escribir sin el segundo factor, por lo mismo. Sigue comprobando que la persona nueva lo ve apagado.

## Riesgos residuales
- Con cero días de gracia hay un solo intento. Si ninguna de las ocho corridas de ese día puede pedirla, la cuota pasa a mora como cualquier otra.
- ALR-62 puede sonar y apagarse sola a las tres horas: es lo que tarda la corrida siguiente.
- Al unir con `claude/f1-g1-banco-20261227` va a haber que resolver a mano `grupos.yaml`, las rutas de servicio de `grupos` y la lectura de avisos: los dos agregan en los mismos lugares. Con `claude/f1-g4-avisos-20261227`, las alertas y sus pruebas.
- Las preferencias guardadas antes de esta columna no dicen quién las encendió: no se cobran hasta que la persona lo encienda de nuevo.

## Cambios de base y de contrato
- Base: `aportes.preferencia_pago_automatico.encendido_por UUID`, admite vacío. Compatible hacia atrás, sin datos que migrar.
- `aportes.yaml` 4.10.0 → 4.13.0: cambian descripciones; ninguna ruta ni campo.
- `grupos.yaml` 3.11.3 → 3.15.0: una ruta nueva, `consultarTitularParaCobro`. Compatible.
- Evento nuevo `aportes.pago_automatico_cambiado`, con su pacto y su esquema.
- Semillas: dos avisos nuevos (`PAGO_AUTOMATICO_ENCENDIDO` y `PAGO_AUTOMATICO_DESACTIVADO`), cada uno con sus tres plantillas. Aplicarlas otra vez no agrega filas.
- Evento `aportes.aporte_compensado`: suma `automatico` y `avisar`, opcionales. `notificaciones` ya los entiende.
- El pacto con `grupos` pasa a vigente.

Del hito 3, todo compatible hacia atrás:
- Base: tabla `aportes.corrida_pago_automatico`, solo de agregar, y las funciones `fn_ops_pago_automatico` y `fn_ops_debitos_sin_cuota`, solo para `rol_alarmas`. La base va antes que las alertas y que `aportes`.
- `aportes.yaml` 4.13.1 (403 al encender con la sesión restringida) y `grupos.yaml` 3.15.1 (grupo cancelado). Ningún campo cambia.
- ALR-61 y ALR-62 pasan de métricas a consultas sobre la base.

Del hito 4, también compatible hacia atrás:
- Base: columna `corrida_pago_automatico.inicio_id`, admite vacío; índice `ix_nucleo_evtdom_aporte_aplicado`; y `fn_ops_pago_automatico` cambia por dentro. Se aplicó sobre el esquema de `c210b37d7` y dos veces seguidas.
- El índice se crea como los demás del archivo, sin `CONCURRENTLY`: mientras se crea, frena las escrituras de esa tabla.
- `aportes` apaga las preferencias al arrancar con el interruptor en `false`, en vez de esperar a la corrida.

## Decisiones y ambigüedades
| Pregunta | Qué se hizo mientras tanto | A quién |
|---|---|---|
| ¿Encenderlo pide un código? En #1061 lo pedía con #1060, que no se trae | No lo pide: alcanza la sesión y ser titular. Queda guardado quién lo encendió y se le avisa | Dueño, por la coordinadora, **antes de habilitarlo** |
| Un intento por día hasta la mora, con dos avisos | Así quedó, indicado por la coordinadora | Dueño |
| Un grupo disuelto antes de tiempo o suspendido, con la cuota todavía pendiente, ¿se cobra solo? | Sí, como estaba. Solo se excluyó el cancelado, que fue lo pedido | Dueño, **antes de habilitarlo** |
| ¿Cuánto puede tardar una corrida antes de darla por muerta? | Una hora | Coordinadora, si quisiera otra cosa |
| ¿Cada cuánto se repite la corrida? | Cada tres horas, de 00:30 a 21:30. Se cambia con una variable | Dueño, si quisiera otra cosa |
| ¿Se cobra una cuota de un período ya cerrado o liquidado, si sigue en gracia? | Sí, con la misma regla del pago a mano | Dueño, si quisiera otra cosa |
