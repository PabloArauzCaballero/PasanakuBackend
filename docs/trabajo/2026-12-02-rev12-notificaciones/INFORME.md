# INFORME — REV-12 · 4.ª pasada · EJEC-12 @ `735fa3136`

> **VEREDICTO (4.ª pasada): PASS — 0 Alta · 0 Media · 1 Baja abierta (R12-19, registrada, dueño EJEC-8).** R12-18
> cerrado de raíz: `ColaMuertaSinAutoCreateKafkaTest` **10/10 verde** con `--rerun-tasks` corrido por la revisora, 0
> re-búsquedas sobre el tópico CON DLT; regresión notificaciones + comun-mensajeria **271/0**; `ci_pasos.sh` **15/15
> exit=0, «FALLOS: ninguno»**. R12-20 y R12-21 a/b corregidos (control rojo reproducido). Sin timeouts subidos,
> reintentos agregados ni aserciones debilitadas. Ver [§ 4.ª pasada](#4-ª-pasada--ejec-12--735fa3136).

---

## (histórico) 3.ª pasada · EJEC-12 @ `5c8a01621`

> **VEREDICTO 3.ª pasada (superado por la 4.ª): FAIL — 0 Alta · 1 Media · 3 Baja.** La Media es R12-18: `ColaMuertaSinAutoCreateKafkaTest` sigue
> **intermitente** (rojo en la regresión y en 1 de 2 corridas aisladas; causa demostrada, ver §3). El código de producto
> nuevo (R12-14, R12-15, R12-16, B-58 pacto v2) pasa: el doble y el productor real de EJEC-8 coinciden campo por campo,
> R12-15 anda con el rol real `svc_notificaciones` en el camino de producción, y `ci_pasos.sh` da «FALLOS: ninguno».

- Fecha: 2026-12-02 · Revisora: REV-12 (sesión de nube, sin intervención) · Plan: [PLAN.md](./PLAN.md)
- Rama revisada: `origin/claude/mvp-ejec12-notificaciones` @ `5c8a016213eb` contra `origin/claude/nice-mayer-29szbv`.
  Lo nuevo desde la 2.ª pasada (`f5a42e159`, [informe](../2026-12-01-rev12-notificaciones/INFORME.md)): 9 commits,
  `f5a42e159..5c8a01621`.
- Productor comparado: `origin/claude/mvp-ejec8-apertura-periodo` @ `28b13bad9`.
- Método: nada se tomó del REPORTE de EJEC-12 sin reproducirlo. La prueba temporal de la revisora
  (`CU80Rev12RespaldoRolRealTest`) se corrió en un worktree aparte y **se borró**. Esta rama solo agrega `docs/`.
- Datos: sintéticos (los de las pruebas de la rama; UUID aleatorios normalizados a `<uuid>` en la evidencia).
- Entorno: `dockerd` arrancado a mano; PostgreSQL 16 efímera en `127.0.0.1:5433` con `sql/aplicar.sql` (jOOQ, como la CI).

## Hallazgos

| ID | Sev. | Dónde | Qué | Clase |
|---|---|---|---|---|
| R12-18 | **Media** | `plataforma/comun-mensajeria/src/test/java/bo/aportaya/plataforma/mensajeria/ColaMuertaSinAutoCreateKafkaTest.java:116,167` | Prueba intermitente: rojo en la regresión `--rerun-tasks` y en 1 de 2 corridas aisladas. Asume que el tópico CON DLT avanza aunque el SIN DLT esté trabado, pero los dos están en **el mismo `@KafkaListener`** (un consumidor): cada fallo de publicación en la DLT hace que `DefaultErrorHandler` (`ConfiguracionMensajeria.java:92`) re-busque **todas** las particiones del lote, y si el lote trae primero al tópico SIN DLT, `bueno-1` del tópico CON DLT no se procesa nunca (40 × «Seeking to offset 1 for partition prueba.sinauto.condlt…» en la corrida roja, 0 en la verde). El REPORTE declara R12-17 cerrado y la regresión 269/0; el rojo bloquea el cierre (regla 00.4.5, 80.5.3). | TEST_BUG (con la observación de producto R12-20) |
| R12-19 | Baja | `contratos/pactos/aportes-notificaciones-aporte-cobrado.json` (rama EJEC-12) / `CU21EventoDeAporteTest` (rama EJEC-8) | El pacto aportes→notificaciones v2 no tiene prueba del lado **productor** (regla 98.1.4): `CU21EventoDeAporteTest` valida contra el pacto de núcleo. Hoy los dos ejemplos coinciden salvo `tipo`, así que no hay divergencia, pero nada impide que diverjan. EJEC-12 lo declara («contra el doble»). Se resuelve en EJEC-8 o al integrar. | Contrato |
| R12-20 | Baja | `ConfiguracionMensajeria.java:92`; oyentes por patrón `ConsumidorDeCambiosDeAccesoKafka.java:76`, `ConsumidorDeIndicadoresKafka.java:41` | Mismo mecanismo de R12-18 en producto: si falta la DLT de **un** tópico, se detiene **todo** el oyente (todos sus tópicos), no solo esa partición como dice el REPORTE/R12-01. Mitigado por `crear-topicos.sh` (DLT por tópico, también por patrón) y `VerificadorDeColasMuertas`; corregir la frase y que la prueba lo refleje. | Documentación / riesgo |
| R12-21 | Baja | `servicios/notificaciones/.../aplicacion/RespaldoDeCanales.java:55-59`; `DespachoDeAviso.java:152` | (a) `fallido` marca `FALLIDA` solo si hay respaldos pendientes: un envío muerto sin respaldo deja su notificación en `EN_COLA` para siempre, y `externoEnCurso` la sigue contando como «en curso». (b) El aviso de respaldo que confirma CU-83 emite `notificacion_encolada`/`_suprimida` con la traza del **lote** de CU-83, no con el `correlation_id` del cobro (regla 98.5.1); la fila `notificacion` sí conserva el original. | Consistencia / traza |

Sin hallazgos Altas. Las microtareas `BLOQUEADO (DECISION_REQUIRED, D-5)` no se cuentan: **fallan cerrado** (solo hay 3
`@KafkaListener` en notificaciones —cobrado, aplicado, no aplicado—; grupo iniciado/sorteo/cuota/entrega no tienen
consumidor, así que no sale nada).

## Veredicto por ítem

| # | Ítem | Veredicto | Evidencia |
|---|---|---|---|
| 1 | B-58: doble del pacto v2 vs productor real, campo por campo | **PASS** | [s1-doble-vs-productor.txt](./evidencia/s1-doble-vs-productor.txt) |
| 2 | Regresión notificaciones + comun-mensajeria `--rerun-tasks` | **FAIL** (1 rojo intermitente, R12-18) | [s2-regresion-5c8a01621.txt](./evidencia/s2-regresion-5c8a01621.txt), [s3-r1218-intermitente.txt](./evidencia/s3-r1218-intermitente.txt) |
| 3 | R12-17 (tope del `@BeforeAll`) | **PASS** en lo que corrigió; la prueba sigue roja por otra causa (R12-18) | s3 |
| 4 | R12-16 (tópicos espurios) | **PASS** | §4 |
| 5 | R12-14 (offset al encender) | **PASS** con observación (D-13) | §5 |
| 6 | R12-15 (respaldo al entregar), con rol real | **PASS** en el camino de producción | [s4-r1215-rol-real.txt](./evidencia/s4-r1215-rol-real.txt) |
| 7 | Idempotencia (mensaje duplicado) | **PASS** | regresión (`CU80AvisosDelCicloTest`, `CU80AvisosDelCicloKafkaTest`) |
| 8 | Evento con campos faltantes / rótulo mal formado | **PASS** | regresión (`ConsumidorDeAvisosDelCicloKafkaTest` 26 casos) + lectura §2 |
| 9 | DLT y tope de reproceso | **PASS** (sin cambios desde la 2.ª pasada; integrationTest comun-mensajeria 19/19) | s2 |
| 10 | PII en logs y en el texto del aviso | **PASS** | §6 |
| 11 | correlationId | **PASS** con observación (R12-21 b) | §6 |
| 12 | `ci_pasos.sh` | **PASS** — «FALLOS: ninguno», 15 pasos exit=0 | [s5-ci-pasos-5c8a01621.txt](./evidencia/s5-ci-pasos-5c8a01621.txt) |

## 1 · Doble vs productor (B-58) — PASS

El doble se tomó de EJEC-8 @ `634e18ac0`; `git diff --stat 634e18ac0 28b13bad9` sobre `AvisoDeAporteCobrado.java`, el
pacto de núcleo y `HechosDeGruposPorHttp.java` está **vacío**: el productor no cambió. Tabla campo a campo en s1:
`pagoId`, `usuarioId`, `monto` (`Dinero.toString()` = `toPlainString()`, «25.00»), `moneda`, `tipo`, `grupoNombre`
(no vacío, filtrado en `HechosDeGruposPorHttp.java:65-67`), `periodoNumero` (entero JSON, `CU21EventoDeAporteTest:141`),
y «los dos o ninguno» (`rotulo.ifPresent` pone ambos). La única ruta que arma `EntradaCobro` es `CU21PagarConSaldo:90`,
con rótulo. Falta la prueba de contrato del lado productor → R12-19.

## 2 · Lectura del borde y del caso de uso

- `ConsumidorDeAvisosDelCicloKafka.rotulo` rechaza uno sin el otro, no-texto, no-entero, fuera de `int` y (vía
  `AvisosDelCiclo.Rotulo`) en blanco o `< 1` con `IllegalArgumentException` → DLT sin tocar la base. El mensaje de la
  excepción no lleva valores.
- `AvisosDelCiclo.alCobrarAporte`: la marca `pago visto` se registra **antes** de decidir no avisar (tipo o sin rótulo),
  así que el aplicado de un cobro v1 no se reintenta. Con el aportes de hoy (v1) el consumidor encendido **no manda
  nada**: fallo cerrado.
- `PlantillaRenderizada` neutraliza `{{`/`}}` dentro de `grupoNombre`; las plantillas `APORTE_ACREDITADO_*` son texto
  plano (no hay remitente HTML), así que no hay inyección de marcado. `grupo.nombre` es `VARCHAR(120)` en origen.

## 3 · R12-18 — causa demostrada

Corridas: regresión → FAILED (120.8 s); aislada 1 → PASS (14 s); aislada 2 → FAILED (126.7 s). Conteo de eventos del
contenedor (s3): en la verde, los `Seeking` son solo de la partición SIN DLT; en la roja hay **40 re-búsquedas de la
partición CON DLT a offset 1** (`bueno-1`) emparejadas con los 40 fallos del `malo` sin DLT. Hipótesis falsable y
confirmada por el conteo: el orden de las particiones en el lote decide. Corrección sugerida sin debilitar nada: un
`@KafkaListener` (o un `groupId`) por tópico en la prueba, o afirmar lo que el producto realmente hace (R12-20).
No se subió timeout ni se reintentó.

## 4 · R12-16 — PASS

`listar_topicos.py` de `f5a42e159` vs `5c8a01621` (los dos corridos aquí): la diferencia son exactamente los 4 espurios
(`aportaya.notificaciones.{aporte_aplicado,aporte_cobrado,aporte_no_aplicado,pago_cobrado_visto}`); 328 → 324 líneas,
ningún tópico real perdido. `python3 -I scripts/test_listar_topicos.py` → `@KafkaListener: 19 · consumidos: 48 · DLT: 48 ·
total: 324` / `OK`.

## 5 · R12-14 — PASS con observación

`spring.kafka.consumer.auto-offset-reset: earliest` (`servicios/notificaciones/src/main/resources/application.yml:30`)
y la base de pruebas ya no lo fuerza; `CU80EncendidoSinOffsetsKafkaTest` verde en la regresión. Afecta solo a los 3
grupos de avisos (únicos oyentes del servicio). Observación ya declarada (D-13): al encender con atraso se releen todos
los cobros retenidos y los aplicados se procesan en paralelo en otro grupo; si el backlog de cobrados tarda más que la
ventana de reintentos (~61 s), aplicados caen en la DLT (reprocesables). No ejercitado con backlog grande.

## 6 · PII y traza — PASS

- Logs nuevos: `AvisosDelCiclo` (solo `pagoId`), `RespaldoDeCanales` (solo `envioId` + excepción, que pasa por
  `%maskPii` desde R12-07). Ningún importe ni nombre en logs.
- Texto del aviso: monto con moneda, nombre de grupo, número de periodo y `pagoId` como comprobante: lo que la plantilla
  aprobada pide; nada de documento ni cuenta.
- Traza: el consumidor arma el contexto con el `correlation_id` del evento; el respaldo confirmado desde CU-83 usa la
  traza del lote (R12-21 b).

## 7 · R12-15 con el rol real — PASS en el camino real

`CU80CanalesTest` corre como superusuario. Copia temporal con `SET LOCAL ROLE svc_notificaciones` (s4): con el
contexto de **sistema** (el de `DespachoDeLaCola.java:46`) las 5 pasan. Con un contexto de usuario ajeno al
destinatario, 3 de 5 fallan **sin ningún WARN**: `deEnvio` no ve la fila bajo RLS y el respaldo queda `CREADA`. No es el
camino de producción; se anota en No cubierto.

## No cubierto

- B-58 contra el productor real en ejecución (EJEC-8 no está en la rama): comparado por código y pactos, no por un
  evento real publicado por aportes.
- Stack completo y TEST: nada se ejercitó fuera de Testcontainers/Postgres efímera.
- R12-14 con backlog grande; R12-15 con cadenas de 3+ externos y `PROGRAMADA`.
- Los otros 14 servicios no se re-corrieron (el lote nuevo solo toca notificaciones, una prueba de comun-mensajeria y
  `scripts/listar_topicos.py`).

## Cierre

Para PASS falta: R12-18 (prueba determinista, por ejemplo un oyente por tópico) y una regresión verde repetida. R12-19,
R12-20 y R12-21 son Baja: registrar o corregir, no bloquean.


---

## 4.ª pasada · EJEC-12 @ `735fa3136`

- Fecha: 2026-12-02 · Revisora: REV-12 (sesión de nube, sin intervención; no escribió el código).
- Rama revisada: `origin/claude/mvp-ejec12-notificaciones` @ `735fa3136` (hito H9: 8 commits `5c8a01621..735fa3136`).
- Método: todo se re-ejecutó en un worktree aparte sobre el commit; nada se tomó del REPORTE de EJEC-12 sin reproducirlo.
  La mutación del control rojo se hizo en ese worktree y se revirtió (`git checkout`, `git status` limpio). Esta rama
  solo agrega `docs/`. No se tocó la rama de EJEC-12 ni código de producción.
- Entorno: `dockerd` arrancado a mano; `postgres:16-alpine` (Docker Hub respondió, no hizo falta `mirror.gcr.io`) en
  `127.0.0.1:5433` con `sql/aplicar.sql` (exit 0), como la CI. Kafka: Testcontainers de cada prueba.
- Datos: sintéticos (UUID aleatorios de las pruebas, normalizados a `<uuid>` en la evidencia).

### Hallazgos (estado tras la 4.ª pasada)

| ID | Sev. | Estado | Evidencia |
|---|---|---|---|
| R12-18 | Media | **CERRADO** | §4.1, §4.2 · [p4-s1](./evidencia/p4-s1-r1218-diez-corridas.txt) |
| R12-19 | Baja | **ABIERTO, registrado** (REPORTE EJEC-12, Pendiente, dueño EJEC-8 / integración). Fuera del lote de notificaciones: la prueba productora vive en `servicios/aportes`. No bloquea. | §4.5 |
| R12-20 | Baja | **CERRADO** (texto del producto alineado con el comportamiento real) | §4.3 |
| R12-21 a | Baja | **CERRADO** (control rojo reproducido) | §4.4 · [p4-s3](./evidencia/p4-s3-r1221-control-rojo.txt) |
| R12-21 b | Baja | **CERRADO** (control rojo reproducido) | §4.4 · [p4-s3](./evidencia/p4-s3-r1221-control-rojo.txt) |

Sin hallazgos nuevos Alta/Media/Baja. Una observación sin severidad en §4.4.

### 4.1 · La causa corregida es la demostrada en §3 — PASS

`ColaMuertaSinAutoCreateKafkaTest.java:115-145` (`735fa3136`): el único `@KafkaListener` con los dos tópicos y
`groupId = "sin-auto-create"` pasó a **dos** oyentes, uno por tópico, con `groupId` propio
(`sin-auto-create-con-dlt` / `sin-auto-create-sin-dlt`) y el mismo cuerpo (`procesar`). Es exactamente la causa de §3
(un consumidor para dos tópicos: cada fallo de publicación en la DLT inexistente re-buscaba todas las particiones del
lote) y la corrección propuesta. El javadoc de la prueba y el comentario de la aserción dicen ahora «se detiene el
oyente», no «la partición».

Lo que **no** cambió (diff `git diff 5c8a01621 735fa3136 -- '*Test*.java'` revisado entero; solo toca esta prueba y
agrega dos casos a `CU80CanalesTest`):
- `@Timeout(240 s)` de la clase, `@Timeout(180 s)` del `@BeforeAll` y el tope de `esperarHasta` (120 s): iguales.
- Sin reintentos nuevos (ni `@RetryingTest`, ni `retry` en Gradle, ni bucles de re-ejecución).
- Aserciones: las mismas (`bueno-1` del CON DLT procesado, DLT con `malo-1`, dos fallos de publicación en la métrica,
  `bueno-1` del SIN DLT **no** procesado mientras falta la DLT, y procesado al crearla).
- Producto (`ConfiguracionMensajeria`, `AvisoDeColaMuerta`, `VerificadorDeColasMuertas`): solo javadoc/mensajes de
  log/descripción de métrica; el `DefaultErrorHandler` no se tocó.

### 4.2 · R12-18 — 10/10 verde — PASS

```text
$ for i in 1..10: ./gradlew :plataforma:comun-mensajeria:test --tests "bo.aportaya.plataforma.mensajeria.ColaMuertaSinAutoCreateKafkaTest" --rerun-tasks -q
--- corrida 1   tests="1" skipped="0" failures="0" errors="0" time="19.487"  EXIT=0
--- corrida 2   tests="1" ... failures="0" errors="0" time="15.153"  EXIT=0 seeks_condlt=0 seeks_sindlt=3
--- corridas 3..9: idem (failures="0", EXIT=0, seeks_condlt=0, seeks_sindlt=3)
--- corrida 10  tests="1" ... failures="0" errors="0" time="14.11"   EXIT=0 seeks_condlt=0 seeks_sindlt=3
```

En la corrida roja de la 3.ª pasada había **40** «Seeking to offset 1 for partition prueba.sinauto.condlt…»; acá **0**
en las 9 corridas medidas (la 1 se lanzó con un bucle que no contaba). La prueba corrió además dentro de la regresión
(§4.6): verde, con 1 re-búsqueda en CON DLT (la del registro siguiente a `malo-1`, en su propio contenedor; ya no puede
quedar atrapada por el SIN DLT). Salida completa: [p4-s1](./evidencia/p4-s1-r1218-diez-corridas.txt).

### 4.3 · R12-20 — PASS

`AvisoDeColaMuerta.java:40-50` (comentario y ERROR: «el oyente queda detenido hasta que exista»), descripción de la
métrica `…fallo_publicacion` («el oyente queda detenido»), `ConfiguracionMensajeria.java:128` y
`VerificadorDeColasMuertas.java:21-30,85` («DETIENE al oyente entero (todos sus tópicos)»). Coincide con el mecanismo
demostrado. El riesgo de producto sigue mitigado por `crear-topicos.sh` + verificador al arrancar; no se pidió cambiar
el manejador.

### 4.4 · R12-21 a/b — PASS (con control rojo propio)

- (a) `RespaldoDeCanales.fallido` (`:57-64`) marca `FALLIDA` siempre que halla el hecho y solo confirma el siguiente
  de la cadena si hay pendientes. Prueba nueva `CU80CanalesTest.sinRespaldoElQueVaALaColaMuertaQuedaFallida`.
- (b) `Hecho.contexto(delLote)` (`:96-106`) arma el `ContextoSesion` con el mismo actor del lote y la traza
  `correlation_id` de la fila `notificacion` (traída por `NotificacionRepositorio.deEnvio`, `:204-218`); si falta, cae
  a la del lote. Se usa en `suprimirRespaldosEn` y en `confirmarEn`. Prueba nueva
  `elRespaldoConfirmadoLlevaLaTrazaDelHecho` (el lote corre con `contextoDe(...)`, traza aleatoria distinta de la del
  cobro: la prueba no es vacua).
- **Control rojo de la revisora**: con `fallido` vuelto a la forma de `5c8a01621` (return sin pendientes + `ctx` del
  lote), `CU80CanalesTest` da `tests=7 failures=2` — exactamente las dos nuevas (a: `expected "FALLIDA" but was
  "EN_COLA"`; b: `correlation_id` del lote ≠ el del cobro); revertido, `tests=7 failures=0`.
  [p4-s3](./evidencia/p4-s3-r1221-control-rojo.txt).
- Observación (sin severidad, no bloquea): un envío cuya clave **no** termina en `:<CANAL>` sigue sin marcar su
  notificación al ir a la cola muerta. Hoy el único productor de `EntradaDespacho` en la rama revisada es `AvisosDelCiclo`
  (`claveDelHecho(...) + canal`), así que no hay camino real que lo alcance; el javadoc lo declara. Si aparece otro
  productor de CU-80 con otra forma de clave, revisar.

### 4.5 · R12-19 — registrado, sigue abierto (Baja)

Fila en Pendiente del REPORTE de EJEC-12 (`TODO (fuera del lote: es de aportes)`), con qué lo destraba (prueba
productora contra `contratos/pactos/aportes-notificaciones-aporte-cobrado.json` en EJEC-8, o al integrar) y por qué no
se hizo acá (el lote no toca `servicios/aportes`, regla 00 §3). Es la salida correcta; queda abierto hasta EJEC-8.

### 4.6 · Regresión entera y ci_pasos — PASS

```text
$ ./gradlew {:plataforma:comun-mensajeria,:servicios:notificaciones}:{spotlessCheck,check,test,webTest,integrationTest,contractTest,sagaTest,e2eTest,testBarrido,jacocoTestCoverageVerification} --rerun-tasks --continue
BUILD SUCCESSFUL in 1m 44s
EXIT=0
  plataforma/comun-mensajeria  e2eTest 1 · integrationTest 19 · test 32 · testBarrido 2      (0 fallos, 0 omitidas)
  servicios/notificaciones     integrationTest 108 · test 60 · testBarrido 2 · webTest 47  (0 fallos, 0 omitidas)
  total 271 / 0 fallos

$ COLA=3 bash ci_pasos.sh   (script de origin/claude/mvp-ejec7-importe-con-moneda, árbol commiteado 735fa3136)
15 pasos, 15 × exit=0 … FALLOS: ninguno
```

Todos los XML de resultados son posteriores al inicio de la corrida (0 viejos). Salidas:
[p4-s2](./evidencia/p4-s2-regresion-735fa3136.txt), [p4-s4](./evidencia/p4-s4-ci-pasos-735fa3136.txt).

### 4.7 · BLOQUEADO por D-5

Las 5 microtareas `BLOQUEADO (DECISION_REQUIRED, D-5)` (B-42: grupo completo, sorteo, cuota/recordatorios, entrega)
siguen igual y con su decisión registrada; no son defecto de esta revisión.

### No cubierto (4.ª pasada)

- La prueba con Kafka sin auto-create sigue siendo la única evidencia de la traba por oyente; no se ejercitó contra el
  broker real del ensayo.
- R12-19: sin prueba productora todavía (depende de EJEC-8).
- Solo módulos de notificaciones y comun-mensajeria: no se corrió la regresión de otros servicios que consumen
  `comun-mensajeria` (el cambio de producto ahí es solo de texto/log).
- No se corrió la CI de GitHub; `ci_pasos.sh` reproduce los jobs `boveda` y `contratos`, no el resto.

### Cierre (4.ª pasada)

**PASS.** 0 Alta, 0 Media. R12-18, R12-20, R12-21 a/b cerrados con evidencia propia; R12-19 (Baja) queda abierto y
registrado con dueño.
