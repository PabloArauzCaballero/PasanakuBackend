# INFORME — REV-12 · revisión de EJEC-12 (notificaciones del ciclo, traza Kafka, cola muerta, patrón de log)

> **VEREDICTO 2.ª PASADA (`f5a42e159`): FAIL por un rojo en la regresión (regla 00.4.5); el producto, PASS CON
> OBSERVACIONES.** Los 13 hallazgos de la 1.ª pasada están **cerrados y reproducidos** con broker real sin auto-create
> (R12-02 con observación de operaciones). Nuevos: **0 Bloqueante · 0 Alta · 3 Media · 1 Baja** —
> R12-17 (`ColaMuertaSinAutoCreateKafkaTest` rojo 3/3 aquí: `@BeforeAll` con tope de 5 s para levantar un broker;
> TEST_BUG, verde con tope propio), R12-14 (al encender el consumidor de avisos con el offset de producción se pierden
> avisos y el aplicado cae en la DLT; la prueba lo tapa con `earliest`), R12-15 (la cadena de respaldo solo cubre
> fallos de puertas, no de entrega), R12-16 (tópicos espurios en `listar_topicos.py`). Ver §11.
>
> _Veredicto de la 1.ª pasada (`250eada37`/`6b9ab449b`): FAIL — 1 Bloqueante · 3 Alta · 6 Media · 3 Baja; conservado abajo._

- Fecha: 2026-12-02 · Revisor: sesión REV-12 (orquestada) · Plan: [PLAN.md](./PLAN.md) · Reporte: [REPORTE.md](./REPORTE.md)
- Rama revisada: `claude/mvp-ejec12-notificaciones` @ `250eada37` (base `dev` @ `da44e755c` + merge de EJEC-9) y,
  a pedido de la orquestadora, **ampliada hasta `6b9ab449b`** (H6: `Traza.normalizar`, `AvisoDeColaMuerta`,
  `ReprocesoDeColaMuerta`). Ver §10. Commits propios de EJEC-12: `21ae3cfe..6b9ab449b`.
- Método: nada se tomó del `REPORTE.md` de EJEC-12 sin reproducirlo. Las pruebas de reproducción del revisor
  (`Rev12*Test`, `CU80Rev12ReproTest`) se escribieron, se corrieron y **se borraron**: no hay código de producto ni
  de prueba tocado en esta rama (solo `docs/`). Su salida literal está en `evidencia/`.
- Datos: todos sintéticos (`ana.perez@example.com`, `+59170000001`, `tok-abc-999`, UUID aleatorios).

## Veredicto por ítem

| # | Ítem del encargo | Veredicto | Evidencia | Hallazgos |
|---|---|---|---|---|
| 1 | `%maskPii` sigue enmascarando tras B-41 | **FAIL** (parcial: el mensaje sí; la excepción no) | [r1-maskpii.txt](./evidencia/r1-maskpii.txt) | R12-07 |
| 2 | DLT en los 14 servicios: traba, clasificación, reproceso, medición | **FAIL** | [r2-dlt-sin-autocreate.txt](./evidencia/r2-dlt-sin-autocreate.txt), [r9-reproceso-6b9ab449b.txt](./evidencia/r9-reproceso-6b9ab449b.txt) | R12-01, R12-02, R12-12, R12-13 |
| 3 | Ningún aviso sale antes de `APLICADO` (91.3.1) | **PASS** con observaciones | regresión (`CU80AvisosDelCicloTest`), lectura de `CU80DespacharNotificacion.java:102-131` | R12-04, R12-05, R12-06 |
| 4 | Idempotencia por `message_id` y re-emisión | **PASS** | regresión (`CU80AvisosDelCicloTest#elMismoEventoDosVecesDejaUnSoloAviso`, `CU80AvisosDelCicloKafkaTest`) | — |
| 5 | Consentimiento y canal respetados | **FAIL** (parcial) | [r3-cu80-aislamiento-y-sin-aviso.txt](./evidencia/r3-cu80-aislamiento-y-sin-aviso.txt), grep | R12-05, R12-08 |
| 6 | Payload mínimo y sin PII | **PASS** con observaciones | lectura de pactos y `DespachoDeAviso.java:139-150` | R12-10 |
| 7 | Traza con id inválido (y R5-12: `Traza.normalizar` valida UUID) | **FAIL** (HTTP resuelto en `6b9ab449b`; Kafka sigue abierto) | [r7-traza-invalida.txt](./evidencia/r7-traza-invalida.txt), [r1-maskpii.txt](./evidencia/r1-maskpii.txt) | R12-03 |
| 8 | Tests con broker real, regresión `--rerun-tasks`, `ci_pasos.sh` | **PASS** (la suite; no cubre R12-01/R12-12) | [r8-regresion.txt](./evidencia/r8-regresion.txt), [r8-ci-pasos.txt](./evidencia/r8-ci-pasos.txt) | — |
| 9 | Palabras del reporte vs evidencia | **FAIL** | §9 | R12-11 |

---

## 1 · `%maskPii` tras B-41 — FAIL (parcial)

Prueba temporal que lee los dos `<pattern>` reales de `plataforma/comun-web/src/main/resources/logback-spring.xml`
y los formatea con un evento con datos sintéticos, con y sin excepción
(`./gradlew :plataforma:comun-web:test --tests "*Rev12MaskPiiTest*" --tests "*PatronDeLogTest*" -i`):

```text
PatronDeLogTest   tests="3" failures="0" errors="0"
REV12 ==== patron #0 SIN excepcion
... [app=rev12 traza=sin-traza cu= usr=] - sintetico: correo a***@example.com cuenta ****6789 token="[PROTEGIDO]" tel +****0001 ci 9999999 LP<LF>
REV12 ==== patron #0 CON excepcion (primeras 3 lineas)
REV12 | ... - operacion fallida
REV12 | java.lang.IllegalStateException: fallo con correo ana.perez@example.com y token: tok-abc-999 y cuenta 10000123456789
REV12 excepcion contiene correo en claro: true
REV12 excepcion contiene token en claro: true
REV12 excepcion contiene cuenta en claro: true
REV12 ==== patron #1 SIN excepcion
{..."mensaje":"sintetico: correo a***@example.com cuenta ****6789 token="[PROTEGIDO]" tel +****0001 ci 9999999 LP","excepcion":""}<LF>
REV12 ==== patron #1 CON excepcion
{..."excepcion":"java.lang.IllegalStateException: fallo con correo ana.perez@example.com y token: tok-abc-999 y cuenta 10000123456789t	at bo.aportaya...
```

- **Lo que sí**: B-41 está bien resuelto (cada línea termina en `\n` real, sin `%n` literal) y el **mensaje** sigue
  enmascarado en los dos patrones (correo, cuenta, token, teléfono largo).
- **Lo que no**: la **excepción** no pasa por `%maskPii` en ninguno de los dos patrones (en CONSOLA es el `%ex`
  implícito que logback agrega al final; en ESTRUCTURADO es `%replace(%xEx)` fuera del conversor). Un documento de
  7 dígitos (`ci 9999999`) no se enmascara nunca. En ESTRUCTURADO el JSON queda inválido: comillas sin escapar
  (`token="[PROTEGIDO]"`), `'\t'` de `%replace` produce una `t` literal y deja los tabuladores crudos.
- Es mayormente **preexistente**, pero EJEC-12 lo agrava (cada fallo de consumidor ahora se registra hasta 7 veces con
  su stack, y la DLT lleva `kafka_dlt-exception-message`/`-stacktrace`) y el reporte declara «el enmascarado sigue
  aplicándose» con una sola prueba de `token:` → R12-07.

## 2 · Cola muerta (B-13) — FAIL

### 2.a ¿Se traba algún consumidor? — **Sí, todos, con la configuración real del broker** (R12-01)

El broker de TEST, el de la CI E2E y el ensayo de arranque se levantan con `KAFKA_AUTO_CREATE_TOPICS_ENABLE=false`
(`despliegue/compose/base.yml:188`, `.github/workflows/ci.yml:988`, `despliegue/ensayos/arranque/infra.yml:140`), y
`despliegue/host/crear-topicos.sh:31` crea solo lo que lista `scripts/listar_topicos.py`, que **no incluye ningún
`<tópico>.DLT`** (`grep -i dlt scripts/listar_topicos.py despliegue -r` → vacío). `ColaMuertaKafkaTest` de EJEC-12 corre
contra un Testcontainers con `auto.create` encendido (valor por omisión de Kafka), así que no ve el problema.

Reproducción (prueba temporal, broker `apache/kafka:3.8.1` con `KAFKA_AUTO_CREATE_TOPICS_ENABLE=false`, tópico de
origen creado a mano como hace `crear-topicos.sh`, un mensaje `malo` que lanza `IllegalArgumentException` — el caso
«no reintentable» de B-13 — y un `bueno-1` detrás en la misma partición):

```text
$ ./gradlew :plataforma:comun-mensajeria:test --tests "*Rev12ColaMuertaSinAutoCreateTest*" -i
REV12 SIN topico DLT, tras 60 s: intentos del 'malo' = 20 ; procesados detras en la misma particion = []
REV12 CON topico DLT creado a mano: intentos del 'malo' = 21 ; procesados = [bueno-1]
     20 org.springframework.kafka.KafkaException: Dead-letter publication to rev12.dlt.<uuid>.DLT failed for: rev12.dlt.<uuid>-0@0
     20 org.apache.kafka.common.errors.TimeoutException: Topic rev12.dlt.<uuid>.DLT not present in metadata after 3000 ms.
```

(`max.block.ms` bajado a 3 s solo para acortar; con el valor por omisión, 60 s, es un intento por minuto, para siempre.)

Consecuencia: el primer evento que un consumidor no pueda procesar **detiene la partición indefinidamente**, y como
`crear-topicos.sh` crea todo con `--partitions 1`, detiene **el tópico entero** para ese grupo. Con el manejador viejo
ese evento se perdía tras ~10 s y el resto seguía; con B-13 en TEST el resto **no llega nunca**: un `aporte_cobrado`
envenenado en `nucleo-financiero` frena la aplicación de todos los aportes siguientes. El REPORTE lo menciona como
riesgo «a verificar», pero la respuesta ya estaba en el repositorio.

### 2.b Clasificación reintentable / no reintentable

Revisados los 17 `@KafkaListener` de 7 servicios (`grep -rln @KafkaListener servicios`). Todos convierten lo
ilegible en `IllegalArgumentException` **solo en la lectura del sobre** (`leer(...)`); la lógica de negocio lanza
`ErrorDeNegocio`/`IllegalStateException` (reintentables). Tres `IllegalArgumentException` de negocio son de payload
inválido y deterministas (`CU21AbrirPrimeraCuota.java:100`, `RegistroDeIndicadores.java:101`,
`AplicarTurnosAsignados.java:66,69`): bien clasificados. Ningún consumidor dependía de «descartar y seguir» por diseño;
el que más se acercaba (`ConsumoDeAportes`, sin billetera → «el reproceso lo aplica cuando exista»,
`ConsumoDeAportes.java:167-172`) ahora termina en una DLT que nadie reprocesa → R12-02.

### 2.c ¿La DLT es reprocesable y medible? — **No** (R12-02)

No hay herramienta ni runbook de reinyección, ni métrica, ni alerta sobre `*.DLT` (el propio REPORTE lo declara en
«No cubierto»). Los consumidores sí son idempotentes por `event_id`, así que reinyectar sería seguro: falta el medio.

## 3 · Ningún aviso antes de `APLICADO` — PASS con observaciones

- `prepararEn` (`CU80DespacharNotificacion.java:102-131`) solo inserta `notificacion` en `CREADA`: sin bandeja, sin
  envío, sin outbox. El único lector de `CREADA` es `pendientesDe` (`NotificacionRepositorio.java:139-157`), que solo
  usa `confirmarEn`/`cancelarEn`. CU-83 toma de `cola_envio`, que solo se llena al confirmar.
- La confirmación la dispara `nucleo_financiero.aporte_aplicado`, que `ConsumoDeAportes.java:226-241` emite en la misma
  transacción del asiento (outbox). `aporte_no_aplicado` → `CANCELADA`. Cobrado tras `no_aplicado` → queda `CREADA`
  sin salir (correcto en dinero; deuda en R12-10).
- Carrera `aporte_cobrado → envío antes de aplicado`: **no encontrada**. La carrera inversa (aplicado antes que
  cobrado) se reintenta y, si dura más de ~61 s, el aviso se pierde en la DLT (no promete nada; ver R12-02).
- Observaciones que no rompen 91.3.1 pero sí lo que el aviso dice o si sale: R12-04 (recargo de mora avisado como
  aporte), R12-05 (un canal tumba los demás), R12-06 (cero preparados ⇒ reintento en bucle).

## 4 · Idempotencia por `message_id` y re-emisión — PASS

`evento_consumido` por `(event_id, consumidor)` en la transacción del efecto (`AvisosDelCiclo.java:68,97,113`);
re-emisión con otro `event_id` cae en `uq_notificacion_clave_deduplicacion` (`sql/30_indices/05_notificaciones.sql:46`)
y en `confirmarEn` (ya no hay `CREADA`). Ejercitado en la regresión de §8 (`CU80AvisosDelCicloTest`,
`CU80AvisosDelCicloKafkaTest` con broker y proceso reales).

## 5 · Consentimiento y canal — FAIL (parcial)

- **Bien**: lo no obligatorio de alguien dado de baja ni se prepara (`CU80DespacharNotificacion.java:106-110`); las
  puertas miran supresión por identificador, por `TODAS` y por usuario (`DespachoDeAviso.java:78-83`); canal no
  verificado no sale salvo `IN_APP` (D-3).
- **Mal**: `AvisosDelCiclo` manda por **todos** los canales encendidos a la vez e ignora `canales_permitidos` y
  `cadena_respaldo` del catálogo (`grep -rn "canales_permitidos\|cadena_respaldo" servicios/notificaciones/src/main` →
  0 resultados) → R12-08.
- **Mal**: un canal sin plantilla aprobada aborta la confirmación de **todos** los canales del hecho (regla 96.7.1):

```text
$ ./gradlew :servicios:notificaciones:integrationTest --tests "*CU80Rev12ReproTest*" -i
REV12 A cobrado  -> PREPARADO
REV12 A aplicado intento 1 -> EXCEPCION ErrorDeNegocio: No hay plantilla aprobada y vigente para APORTE_ACREDITADO_PUSH por PUSH.
REV12 A aplicado intento 2 -> EXCEPCION ErrorDeNegocio: No hay plantilla aprobada y vigente para APORTE_ACREDITADO_PUSH por PUSH.
REV12 A aplicado intento 3 -> EXCEPCION ErrorDeNegocio: No hay plantilla aprobada y vigente para APORTE_ACREDITADO_PUSH por PUSH.
REV12 A envios en cola del pago (IN_APP incluido) = 0
```

## 6 · Payload mínimo y sin PII — PASS con observaciones

El consumidor exige solo `pagoId, usuarioId, monto, moneda` (pacto `aportes-notificaciones-aporte-cobrado.json`) y
`pagoId` (pactos de núcleo). Los logs del consumidor llevan `eventoId`/`pagoId`/resultado
(`ConsumidorDeAvisosDelCicloKafka.java:60,69,78`). Los eventos que emite llevan `usuarioId, canal, envioId,
versionPlantillaId` (`DespachoDeAviso.java:139-150`). Observaciones: el importe queda en `notificacion.contexto` de un
aviso que puede no salir nunca (R12-10); la DLT copia el sobre completo (con `usuarioId` e importe) sin retención
definida (parte de R12-02).

## 7 · Traza con id inválido — FAIL

```text
$ ./gradlew :plataforma:comun-mensajeria:test --tests "*Rev12TrazaInvalidaTest*" -i
REV12 MDC trazaId == cabecera cruda: true (largo 82)
REV12 metadatos del evento emitido por el consumidor: {"trace_id":"no-es-uuid\"}\nFALSA linea de log AAAA…","tema":"aportaya.prueba.hecho"}
```

y en los appenders reales (r1):

```text
REV12 ==== patron #1 con trazaId hostil en el MDC
{"timestamp":"…","trazaId":"x"}, "inyectado":"si","cu":"",…}
REV12 ==== patron #0 con trazaId con salto de linea
2026-12-02 02:54:43.016 [Test worker] INFO  rev12 [app=rev12 traza=linea1
FALSA 2026-12-02 INFO usuario=admin cu= usr=] - hola
```

- `InterceptorDeTrazaKafka.java:28-35` mete en el MDC cualquier `trace_id` sin validar formato ni largo; B-28 es lo
  que **conectó** ese interceptor, así que esta superficie es nueva de EJEC-12.
- `Outbox.java:34-36` lo persiste en `metadatos.trace_id` y `EnvelopeDeEvento.java:48,61-66` lo reenvía como cabecera
  `trace_id` al siguiente salto: el valor hostil **se propaga a todos los servicios aguas abajo**.
- **R5-12 / R5-19 no está hecho**: `Traza.normalizar` (`plataforma/comun-web/.../traza/Traza.java:43-56`) sigue
  devolviendo cualquier valor que no sea 32 hex; ni `dev` ni esta rama tienen el `map` de NGINX de la rama ejec5. → R12-03.

## 8 · Reproducción con broker real, regresión y CI

Sobre `6b9ab449b`, en un worktree limpio de esa cabeza (pruebas temporales del revisor ya borradas):

```text
$ ./gradlew {:plataforma:comun-mensajeria,:plataforma:comun-web,:servicios:notificaciones}:{check,test,webTest,integrationTest,contractTest,sagaTest,e2eTest,testBarrido,jacocoTestCoverageVerification} :servicios:{garantia,auditoria,nucleo-financiero,aportes,entregas,tarifas,grupos}:{test,integrationTest} --rerun-tasks --continue
BUILD SUCCESSFUL in 9m 10s
120 actionable tasks: 120 executed
EXIT=0
TOTAL tests=2249 (failures=0 errors=0 en todas las filas)   → detalle por módulo y corredor en r8-regresion.txt

$ bash ci_pasos.sh   (de origin/claude/mvp-ejec7-importe-con-moneda)
… 15 pasos, todos exit=0 …
FALLOS: ninguno
```

Incluye las pruebas con broker real `ColaMuertaKafkaTest` (3, con el reproceso de H6), `TrazaKafkaTest`,
`CU80AvisosDelCicloKafkaTest`, `CU80ColaMuertaKafkaTest` y `TrazaWebTest` (webTest de comun-web: 68). Coincide con
lo que declara EJEC-12 (2248 + 1 de diferencia de conteo por corredor). **Que la suite esté verde no contradice los
hallazgos**: ninguna prueba corre con `auto.create=false` (R12-01), ni reprocesa un mensaje que sigue fallando
(R12-12), ni manda un `trace_id` inválido por Kafka (R12-03).

## 9 · Palabras del reporte vs evidencia — FAIL

| Afirmación del REPORTE de EJEC-12 | Evidencia real | Juicio |
|---|---|---|
| «B-13 cola muerta: **TESTED** con broker real» y H3.S1.M1/M2 en COMPLETADO | Solo con un broker con `auto.create` encendido; con el broker de TEST el mismo código traba la partición (§2.a) | Sobre-afirmado: el peldaño de B-13 en la configuración de despliegue es `FAIL` |
| «Regresión y gates → **REGRESSION_VERIFIED** para lo que entra en COMPLETADO» | B-13 está en COMPLETADO y nunca se ejercitó la DLT en el stack (el recorrido no envenenó ningún mensaje) | Sobre-afirmado (regla 30.6) |
| Riesgo: «si en TEST/producción está apagado … Verificar la configuración del broker de TEST» | `base.yml:188` ya dice `false` y `crear-topicos.sh` no crea DLT | Se presentó como incertidumbre algo comprobable en el repo (regla 60, «seguramente») |
| H4.S1.M1 «Las líneas de log terminan en salto de línea real» + «el enmascarado sigue aplicándose» | Cierto para el mensaje; la excepción no se enmascara (§1) | Parcial, no declarado en «No cubierto» |
| «B-42 … **VERIFIED** para `APORTE_ACREDITADO`» | El camino `BILLETERA_MOVIL`/`APORTE_PERIODICO` sí; un `RECARGO_MORA` produce el mismo aviso de «aporte» (R12-04); un canal sin plantilla tumba los demás (R12-05) | Verificado solo el camino feliz del tipo principal |
| «QA en verde: ningún rojo abierto» | Cierto para la suite (ver §8) | Correcto |
| B-28 **VERIFIED** en el stack (misma traza en 3 servicios) | La evidencia `H1-S3-stack-local.txt` §2 lo respalda | Correcto; pero sin el caso inválido (R12-03) |

---

## Hallazgos

| ID | Sev. | Hallazgo | Archivo:línea | Reproducción | Corrección |
|---|---|---|---|---|---|
| R12-01 | **Bloqueante** | Con el broker de despliegue (`auto.create=false`) y sin `<tópico>.DLT` creados, el `DeadLetterPublishingRecoverer` falla, el registro se re-busca y re-ejecuta sin fin: **la partición (y el tópico, de 1 partición) queda detenida** para ese consumidor. Afecta a los 17 `@KafkaListener` de 7 servicios. Antes de B-13 el evento se perdía; ahora se pierden todos los que vienen detrás hasta que alguien cree el tópico a mano | `plataforma/comun-mensajeria/.../ConfiguracionMensajeria.java:76-93`; `despliegue/compose/base.yml:188`; `despliegue/host/crear-topicos.sh:31`; `scripts/listar_topicos.py` | [r2](./evidencia/r2-dlt-sin-autocreate.txt): 20 intentos en 60 s, `bueno-1` nunca procesado; al crear la DLT a mano se destraba | (1) `listar_topicos.py`/`crear-topicos.sh` (y el ensayo) crean `<tópico>.DLT` para cada tópico consumido; (2) `ColaMuertaKafkaTest` con `KAFKA_AUTO_CREATE_TOPICS_ENABLE=false` como en TEST, con un mensaje detrás que debe procesarse; (3) chequeo al arrancar (o indicador de salud) que falle si falta la DLT de un tópico escuchado |
| R12-02 | Media | **Parcial en `6b9ab449b`**: hay WARN + contador `aportaya.kafka.cola_muerta{topico}` y un bean `ReprocesoDeColaMuerta`, pero (a) nada en `src/main` lo invoca (ni endpoint, ni trabajo, ni comando) y no hay runbook en `docs/operacion/`: operaciones no puede usarlo en un contenedor desplegado; (b) el contador se suma DESPUES de publicar, así que el caso de R12-01 (publicar falla) queda en 0 y la traba es invisible; (c) sin alerta ni retención (declarado DECISION_REQUIRED). En la DLT terminan eventos de dinero (p. ej. `aportes.aporte_cobrado` en `nucleo-financiero` sin billetera) | `AvisoDeColaMuerta.java:35-51`; `ConfiguracionMensajeria.java:98-108`; `ReprocesoDeColaMuerta.java:45-75`; `ConsumoDeAportes.java:167-172` | [r9](./evidencia/r9-reproceso-6b9ab449b.txt) caso T: `contador cola_muerta=0.0` con la partición trabada; `git grep ReprocesoDeColaMuerta` → sin llamadores en `src/main` | Punto de invocación operable (comando/endpoint de backoffice con permiso y auditoría) + runbook; contar también el fallo de publicación en la DLT (y alertar por él); alerta y retención |
| R12-03 | **Alta** | `trace_id` de Kafka entra al MDC sin validar, se persiste en el outbox y se reenvía aguas abajo; rompe el JSON del appender ESTRUCTURADO y permite forjar líneas en CONSOLA. En `6b9ab449b` R5-12 quedó resuelto **solo en HTTP** (`Traza.normalizar` exige UUID canónico); `InterceptorDeTrazaKafka` no cambió y sigue aceptando cualquier `trace_id` | `InterceptorDeTrazaKafka.java:28-35`; `Outbox.java:34-36`; `EnvelopeDeEvento.java:61-66`; `plataforma/comun-web/.../Traza.java:43-56` | [r7](./evidencia/r7-traza-invalida.txt), [r1](./evidencia/r1-maskpii.txt) | Validar `trace_id` (UUID canónico o 32 hex, largo fijo) en el interceptor y en `Traza.normalizar`; si no cumple, usar `correlation_id`/uno nuevo y registrar el descarte sin el valor; prueba con cabecera inválida |
| R12-04 | **Alta** | Un cobro de `RECARGO_MORA` (que el mayor aplica al **fondo de garantía**) genera el aviso «Registramos tu aporte de X al grupo…»: notificaciones ignora el `tipo` que el evento ya trae. Mensaje de dinero falso para el cliente | `AvisosDelCiclo.java:135` (`AporteCobrado` sin `tipo`); `ConsumidorDeAvisosDelCicloKafka.java:80-99`; `nucleofinanciero/.../DestinoDelCobro.java:43`; `ConsumoDeAportes.java:226-241` | Por código (el record no tiene el campo; el pacto de ejemplo trae `"tipo":"APORTE_PERIODICO"` y no lo exige). No ejecutado en runtime | Leer `tipo`; para `RECARGO_MORA` usar su evento notificable (o no avisar) — decisión del dueño de CU-80; prueba con los dos tipos |
| R12-05 | Media | Un canal sin plantilla aprobada (o con variable faltante) lanza `ErrorDeNegocio` dentro de `confirmarEn` y revierte la confirmación de **todos** los canales del hecho, incluido `IN_APP`; luego reintentos y DLT (y con R12-01, traba). Viola 96.7.1 | `DespachoDeAviso.java:89-101`; `CU80DespacharNotificacion.java:135-157` | [r3](./evidencia/r3-cu80-aislamiento-y-sin-aviso.txt) caso A | Tratar plantilla/variable faltante como «no sale» por canal (`SUPRIMIDA` con motivo + alerta), no como excepción de la transacción |
| R12-06 | Media | «Cero avisos preparados» es indistinguible de «el cobro no llegó»: si el cobrado no prepara nada (no obligatorio + baja), cada `aporte_aplicado` lanza `AvisoTodaviaSinPreparar` para siempre → 61 s de bloqueo y DLT por pago. Hoy latente (la semilla marca `APORTE_ACREDITADO` obligatorio), pero el catálogo es dato | `AvisosDelCiclo.java:77-90,95-108` | [r3](./evidencia/r3-cu80-aislamiento-y-sin-aviso.txt) caso B | Decidir por «¿se consumió el cobrado de este pago?» (marca por `pagoId`), no por el conteo de notificaciones |
| R12-07 | Media | `%maskPii` no cubre la excepción en ninguno de los dos patrones; documento de 7 dígitos sin enmascarar; JSON del appender ESTRUCTURADO inválido. Preexistente, agravado por B-13 (más stacks en el log y en cabeceras DLT) y sobre-declarado por B-41 | `logback-spring.xml:12,20`; `EnmascaradorPii.java:20-27` | [r1](./evidencia/r1-maskpii.txt) | Envolver la excepción (`%maskPii(%msg%n%ex)` / conversor de throwable propio), escapar JSON (encoder JSON real), patrón de documento; pruebas por cada tipo de dato |
| R12-08 | Media | Los avisos salen por todos los canales encendidos a la vez; se ignoran `canales_permitidos` y `cadena_respaldo` (`PUSH>CORREO`) del catálogo. Con PUSH y CORREO activos, la persona recibe dos mensajes del mismo hecho | `AvisosDelCiclo.java:45-48,89-100` | `grep` → 0 usos de esas columnas en `src/main` | Respetar el catálogo: canales permitidos ∩ encendidos, y la cascada como respaldo (decisión del dueño de CU-80) |
| R12-09 | Media | El aviso visible para el cliente sale con huecos: «…al grupo (sin dato), período (sin dato)…», encendido por omisión (`matchIfMissing = true`) antes de resolver D-1 | `ConsumidorDeAvisosDelCicloKafka.java:40-44`; `VariablesDelAviso.java:21-31` | `CU80AvisosDelCicloTest#unAporteAplicadoDejaUnAvisoEnLaCola` (aserta ese texto) | Apagado por omisión hasta D-1, o plantilla sin esas variables aprobada por el dueño |
| R12-10 | Baja | Avisos preparados que nunca se confirman quedan en `CREADA` para siempre con el importe en `contexto`; sin barrido ni retención | `CU80DespacharNotificacion.java:115-130` | Lectura (el REPORTE lo admite) | Barrido que los pase a `CANCELADA` tras un plazo y limpie `contexto` |
| R12-11 | Baja | Palabras del REPORTE más fuertes que la evidencia en B-13 (`TESTED`/`REGRESSION_VERIFIED`), riesgo «a verificar» que ya estaba resuelto en el repo, «sigue enmascarando» sin la excepción | `docs/trabajo/2026-12-01-ejec12-notificaciones/REPORTE.md:10,15,24-25,133-135` | §9 | Bajar B-13 a `FAIL` en despliegue hasta R12-01; mover la excepción a «No cubierto» |
| R12-12 | **Alta** | `ReprocesoDeColaMuerta.reprocesar` relee la DLT en el mismo bucle donde caen los mensajes que vuelve a publicar: si la causa NO está corregida (o el mensaje es ilegible, `IllegalArgumentException`, que vuelve a la DLT al instante), republica sin parar hasta el `tope`. Un solo mensaje → **13 175 republicaciones en 30 s**, 13 176 WARN y el contador en 13 176: inunda el tópico de negocio, la DLT, los logs y la métrica, y vuelve inútil la alerta | `ReprocesoDeColaMuerta.java:56-70` | [r9](./evidencia/r9-reproceso-6b9ab449b.txt) caso R | Fijar al empezar el offset final de la DLT (`endOffsets`) y no pasar de él; no republicar lo que ya se reprocesó (cabecera `reprocesado-desde=<offset>` y descartar/contar si vuelve); prueba con un mensaje que sigue fallando |
| R12-13 | Baja | El WARN nuevo copia la cabecera `event_id` tal cual: un `event_id` con salto de línea forja líneas en el log (regla 90.2 / 98.5). No filtra datos personales: solo tópico, partición, offset, `event_id` y la clase de la causa | `AvisoDeColaMuerta.java:38-45` | [r9](./evidencia/r9-reproceso-6b9ab449b.txt): `event_id=id-hostil` + línea `FALSA 2026-12-02 INFO linea forjada` | Validar como UUID (o escapar) antes de registrar |

## 10 · Ampliación a `6b9ab449b` (pedido de la orquestadora)

`git diff --stat 250eada37 6b9ab449b` toca `Traza.java`, `AvisoDeColaMuerta.java` (nuevo), `ReprocesoDeColaMuerta.java`
(nuevo), `ConfiguracionMensajeria.java` y pruebas. **No toca** `despliegue/`, `scripts/`, `InterceptorDeTrazaKafka.java`
ni `servicios/notificaciones/src/main` (salida vacía de `git diff --stat 250eada37 6b9ab449b -- despliegue scripts
…InterceptorDeTrazaKafka.java servicios/notificaciones/src/main`): R12-01 y R12-04…R12-10 siguen igual.

- **R5-12 en `Traza.normalizar`**: resuelto para HTTP (regex de UUID canónico; otro valor → UUID nuevo). El camino
  Kafka sigue abierto (R12-03).
- **¿El reproceso duplica efectos si se invoca dos veces?** Invocado dos veces **seguidas** con la causa corregida, no:
  el grupo `reproceso-<tópico>` confirma el offset y la segunda vuelta devuelve 0 (lo cubre
  `ColaMuertaKafkaTest#fallaPorPermisoYSeRecuperaReprocesando`, verde en §8). Dos efectos de negocio tampoco, porque
  los consumidores deduplican por `event_id`. Pero **invocado con la causa sin corregir entra en bucle** (R12-12): no
  duplica el efecto de negocio (nunca se aplica), sí multiplica mensajes, WARN y métrica por miles. Si un `send` falla
  a mitad de un lote, el `commitSync` no ocurre y la próxima invocación republica el lote otra vez: inocuo solo
  mientras todo consumidor sea idempotente.
- **¿El WARN filtra datos personales?** No: tópico, partición, offset, `event_id` y la clase simple de la causa
  (`AvisoDeColaMuerta.java:38-45`). Sí permite forjar líneas con un `event_id` hostil (R12-13).
- **Métrica**: no ve el caso Bloqueante (R12-01) — `contador cola_muerta=0.0` con la partición trabada (r9, caso T).

## 11 · Segunda pasada sobre `f5a42e159` (pedido de la orquestadora)

Reproducido en un worktree limpio de `f5a42e159`, con broker real **`KAFKA_AUTO_CREATE_TOPICS_ENABLE=false`**, Postgres
real y el rol `svc_notificaciones`. Pruebas temporales del revisor borradas al terminar.

| Hallazgo | Estado en `f5a42e159` | Evidencia (salida literal) |
|---|---|---|
| R12-01 | **Cerrado.** `listar_topicos.py` agrega 48 DLT (una por tópico consumido; `test_listar_topicos.py` → `OK`). Escenario original con la DLT creada: `procesados detras=[bueno-1] cola_muerta=1.0`. Sin la DLT sigue trabado (por diseño) pero **visible**: `fallo_publicacion=10.0`, `ERROR faltan 1 cola(s) muerta(s)` | [s2](./evidencia/s2-plataforma-f5a42e159.txt) |
| Verificador al arrancar | **No tumba el servicio**: contexto con un tópico escuchado sin DLT → `hasFailed=false`; solo `ERROR` + gauge `cola_muerta.faltante`, en hilo virtual tras `ApplicationReadyEvent`; sin broker, `WARN` y sigue | [s2](./evidencia/s2-plataforma-f5a42e159.txt); `VerificadorDeColasMuertas.java` |
| R12-12 | **Cerrado.** Veneno permanente, 5 corridas: `republicados=1,1,1,0,0`, `estacionados=0,0,0,1,0`, intentos totales 12 (antes 13 176 en 30 s) | [s2](./evidencia/s2-plataforma-f5a42e159.txt) |
| R12-03 / R12-13 | **Cerrados.** `trace_id` inválido por Kafka → MDC = `correlation_id`; outbox con MDC hostil → persiste el `correlation_id`; WARN con `event_id=invalido` | [s2](./evidencia/s2-plataforma-f5a42e159.txt) |
| R12-07 | **Cerrado.** Excepción enmascarada en ambos patrones (correo, token, cuenta, CI), una sola vez; JSON válido; MDC hostil escapado | [s3](./evidencia/s3-logs-f5a42e159.txt) |
| R12-05 | **Cerrado.** PUSH sin plantilla → `PUSH,SUPRIMIDA`; `IN_APP,EN_COLA,1` | [s4](./evidencia/s4-notificaciones-f5a42e159.txt) caso A |
| R12-06 | **Cerrado.** Cero preparados → `aplicado -> CONFIRMADO` (sin reintento) | s4 caso B |
| R12-04 | **Cerrado.** `RECARGO_MORA` → `SIN_AVISO_POR_TIPO`, ninguna notificación; evento viejo sin `tipo` → se avisa como aporte (compatibilidad declarada) | s4 caso C |
| R12-08 | **Cerrado** para puertas: con PUSH y CORREO válidos sale PUSH y CORREO queda `SUPRIMIDA` «Respaldo no necesario». Ver R12-15 | s4 caso D |
| R12-09 | **Cerrado** (apagado por omisión, `matchIfMissing = false`). La regresión de notificaciones corre con el valor por omisión y queda verde: apagado no rompe el resto. Ver R12-14 para el encendido | §11 regresión |
| R12-02 | **Cerrado con observación:** runbook `docs/operacion/reproceso-cola-muerta.md` + `ReprocesoPorArranque` (proceso de una vez por propiedad). Alerta y retención siguen como DECISION_REQUIRED de operaciones | lectura |
| R12-10 / R12-11 | Sin cambio de fondo (R12-10, Baja, declarado) / REPORTE ajustado | lectura |

### Hallazgos nuevos de la 2.ª pasada

| ID | Sev. | Hallazgo | Archivo:línea | Reproducción | Corrección |
|---|---|---|---|---|---|
| R12-14 | Media | `notificaciones` no fija `auto-offset-reset` (sí lo fijan aportes, grupos, núcleo y tarifas): en producción vale el `latest` de Kafka. Al **encender** el consumidor (grupo sin offsets) se pierde todo lo publicado mientras estuvo apagado **y la ventana de arranque**: un `aporte_cobrado` publicado tras `Started` pero antes de `partitions assigned` se salta; su `aporte_aplicado` llega, no hay marca del pago y cae en la DLT a los 5 s; reprocesarlo no sirve (el cobro nunca se vio) y termina ESTACIONADO. Lo mismo tras vencer los offsets del grupo (`offsets.retention.minutes`). `BaseDeAvisosPorKafka` fuerza `earliest` y **tapa** el comportamiento real | `servicios/notificaciones/src/main/resources/application.yml:22-23`; `BaseDeAvisosPorKafka.java:42` | [s4](./evidencia/s4-notificaciones-f5a42e159.txt) caso E: `consumidor real=latest`, `pago publicado DESPUES de encender: notificaciones=0`, `cola muerta: topico=…aporte_aplicado` a los 5 s | `auto-offset-reset: earliest` + un corte por antigüedad del cobro (no avisar cobros de más de N horas: decisión del dueño de CU-80) para no inundar al encender tras un apagado largo; prueba con el offset de producción |
| R12-15 | Media | La cadena de respaldo `PUSH>CORREO` se decide al **encolar**, no al **entregar**: si PUSH pasa las puertas, CORREO queda `SUPRIMIDA` «Respaldo no necesario» aunque luego CU-83 no logre entregar el PUSH. Un aviso transaccional puede perderse para quien no tiene la app abierta | `CU80DespacharNotificacion.java` (`externoQueSalio` tras `materializar`) | s4 caso D | Respaldo al fallar la entrega en CU-83 (o confirmar con el dueño de CU-83 que solo aplica a puertas y documentarlo) |
| R12-17 | Media | `ColaMuertaSinAutoCreateKafkaTest` (la prueba nueva de R12-01) levanta su propio `KafkaContainer` en `@BeforeAll`, pero corre en el corredor `test`, que fija `junit.jupiter.execution.timeout.default=5s` y no extiende `beforeall` (solo lo hacen los corredores de integración, 600 s). El `@Timeout(240s)` de clase no cubre `@BeforeAll`. Si el broker tarda más de 5 s en arrancar (máquina fría, CI cargada), la prueba queda roja: verde en la evidencia de EJEC-12, roja 3 de 3 aquí. TEST_BUG que bloquea el cierre | `plataforma/comun-mensajeria/src/test/.../ColaMuertaSinAutoCreateKafkaTest.java:62-65`; `buildSrc/src/main/kotlin/aportaya.base.gradle.kts:147,194` | [s6](./evidencia/s6-regresion-f5a42e159.txt): `arrancar() timed out after 5 seconds` (regresión + 2 aisladas); con `@Timeout(180s)` en el `@BeforeAll` → `tests=1 failures=0` | `@Timeout` propio en el `@BeforeAll` (o moverla al corredor de integración, que ya da 600 s), sin tocar el tope del corredor |
| R12-16 | Baja | `listar_topicos.py` sigue sacando tópicos de cualquier literal `"<esquema>.<palabra>"`: crea `aportaya.notificaciones.aporte_cobrado`, `…aporte_aplicado`, `…aporte_no_aplicado` (preexistentes) y ahora `…pago_cobrado_visto` (nombres de consumidor y de marca, no eventos) | `scripts/listar_topicos.py`; `AvisosDelCiclo.java:40-44` | `python3 scripts/listar_topicos.py \| grep '^aportaya.notificaciones.'` | Limitar a `EventoDominio("…")`/pactos |

### Regresión y CI sobre `f5a42e159`

```text
$ ./gradlew {plataforma: comun-mensajeria, comun-web, notificaciones}:{check,test,webTest,integrationTest,contractTest,sagaTest,e2eTest,testBarrido,jacocoTestCoverageVerification} + 15 servicios:{test,integrationTest} --rerun-tasks --continue
ColaMuertaSinAutoCreateKafkaTest > initializationError FAILED
    java.util.concurrent.TimeoutException: arrancar() timed out after 5 seconds
BUILD FAILED in 14m 1s
178 actionable tasks: 178 executed
TOTAL tests=3777 failures=1 errors=0      → detalle por módulo y corredor en s6-regresion-f5a42e159.txt

$ bash ci_pasos.sh
… 15 pasos, todos exit=0 …
FALLOS: ninguno
```

Único rojo: R12-17 (TEST_BUG, clasificado con reproducción aislada 2/2 y control verde). Todo lo demás verde.

## No cubierto por esta revisión

- R12-04 se juzgó **por código** (tipos y pactos), no se ejercitó un `RECARGO_MORA` de punta a punta.
- No se levantó el stack completo de 15 servicios: R12-01 se reprodujo con el manejador real y un broker real con la
  misma bandera que TEST, no en el host de TEST.
- No se probó concurrencia real de dos réplicas confirmando el mismo pago (el REPORTE de EJEC-12 tampoco).
- No se revisaron los cambios heredados del merge de EJEC-9 (fuera del encargo).
