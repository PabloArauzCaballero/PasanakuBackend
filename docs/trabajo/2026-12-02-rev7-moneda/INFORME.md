# VEREDICTO: FAIL — 0 Alta · 1 Media (R7-35) · 1 Baja (R7-36) · 1 Info — REV-7 séptima pasada sobre EJEC-7d `581ca50b..2ee5ba7f`

> **AVANCE de la revisión: 5 / 5 microtareas — 100 %.** Lo ejecutable está en verde: regresión garantía + núcleo +
> tarifas **1223/1223** `--rerun-tasks` (0 skip), `ci_pasos.sh` 15/15 «FALLOS: ninguno», esquema ×2 exit 0.
> La tanda 7d está bien hecha: `garantia.yaml` 1.5.1 es la unión exacta de 1.3.1 (nice-mayer) y 1.5.0 (EJEC-7); el
> pacto del productor y el del consumidor de EJEC-11 son **el mismo archivo** (sha256 `c4b566ee…`, con y sin monto);
> R7-32/33/34 cerradas. **FAIL por R7-35 (Media):** la rama sigue llevando el `grupos` viejo
> (`HechosPorHttp:223` `new BigDecimal(r.montoQueLaLevanta())`) y EJEC-11 —el único lado que lo arregla— pasó a la
> **tanda 2** (nice-mayer `9e1eee72f`), sin que ni el REPORTE de EJEC-7 ni el de integración declaren que EJEC-7 no
> se integra sin EJEC-11. Integrada sola, R7-31 sale en la tanda 1. Se cierra con una línea de orden de integración.

- Fecha: 2026-12-03 · Revisora: REV-7 (nube, sin interlocutor) · Revisado: `origin/claude/mvp-ejec7-importe-con-moneda`
  @ `2ee5ba7ff` (sin modificar; worktree desacoplado, `git status` limpio tras ci_pasos y regresión).
- Peldaño: `TESTED` en garantía, núcleo y tarifas. Productor↔consumidor coherentes por pacto compartido, no E2E.

## Séptima pasada — lo ejecutado

| # | Verificación | Resultado | Evidencia |
|---|---|---|---|
| S7.1 | Diff 7d propio (`c7a8f408a..2ee5ba7ff` sin el merge) y resolución de `garantia.yaml` | 1.5.1 = 1.3.1 (P-12: `resolverDescargo` con `INCUMPLIMIENTO_RESOLVER`, 401/403) + 1.4.0/1.5.0 (`moneda`, `porMoneda`, `montoQueLaLevanta` `[string,null]` deprecated, sigue `required`). Nada perdido de ningún lado; `git diff nice-mayer..2ee5ba7ff -- garantia.yaml` = solo lo de EJEC-7 | `git diff 581ca50ba/8a1a6ba4f/nice-mayer 2ee5ba7ff -- …/garantia.yaml` |
| S7.2 | Pacto productor = pacto consumidor | `diff` vacío; sha256 idéntico en `garantia/src/test/resources/contratos/` y en `grupos/…` de EJEC-11 @`62227bccd`. Ejemplos con monto (`conMontoUnaMoneda`, `sinRestriccion` "0.00", `anterior14`) y sin monto (`nullConVariasMonedas`). El productor (`RestriccionVigenteProductorContratoTest`, Postgres real + caso de uso + controlador + Jackson de Spring) emite exactamente esos y nunca los inválidos (`null` con `vigente=false`, monto ilegible); `null ⇔ porMoneda>1` | `evidencia/S7-regresion.txt` (contractTest 6/6) |
| S7.3 | `ci_pasos.sh` (15 pasos de `ci.yml`) | 15/15 exit 0, «FALLOS: ninguno» | `evidencia/S7-ci-pasos.txt` |
| S7.4 | Regresión `--rerun-tasks` | garantía 41+58+116+6 · núcleo 109+113+533 · tarifas 23+66+158 = **1223/1223**, 0 skip. Docker levantado a mano (`dockerd`), `postgres:16` desde `mirror.gcr.io` | `evidencia/S7-regresion.txt` |
| S7.5 | Esquema ×2 en PG16 descartable :5433 | `aplicar.sql` @581ca50ba exit 0 → @2ee5ba7ff 1.ª exit 0 → 2.ª exit 0; trigger `tg_cargo_comision_moneda_del_devengo` presente; `cargo_comision.devengo_id` NOT NULL (el `IS DISTINCT FROM` no muerde filas sin devengo) | `evidencia/S7-esquema.txt` |
| S7.6 | `git merge-tree` | ×nice-mayer `4108b8530`: **2 CONFLICT** (`scripts/metadata_enriquecida.json`, `CU14ContraAsientoTest.java`). ×EJEC-11 `62227bccd`: **2 CONFLICT** (`planes/00 Plan maestro.md`, `scripts/metadata_enriquecida.json`). `garantia.yaml` y `servicios/grupos` no chocan con nadie | `evidencia/S7-merge-tree.txt` |

## Séptima pasada — hallazgos

**R7-35 · Media · R7-31 sigue viva en la unidad que se integra: falta la condición de orden EJEC-7 ⇒ EJEC-11.**
- Hecho: en `2ee5ba7ff` y en nice-mayer `4108b8530`, `servicios/grupos/.../HechosPorHttp.java:223` sigue con
  `new BigDecimal(r.montoQueLaLevanta())` sin guarda; la corrección vive solo en EJEC-11.
- Hecho: nice-mayer `9e1eee72f` manda la integración 21 (EJEC-11) a la **tanda 2**; la decisión vigente es cerrar la
  tanda 1 (dev+test+TestFlight) «con lo que haya pasado» (`fb87494a8`).
- Hecho: el REPORTE de EJEC-7 (sección «Cambio pendiente del lado consumidor») repite «deuda en dos monedas → NPE en
  grupos (falla cerrado)», la misma lectura que la sexta pasada rechazó, y no pide integrar después de EJEC-11.
- Consecuencia: si la orquestadora integra EJEC-7 en la tanda 1, garantía 1.5.1 publica `null` y `grupos` responde 500
  en CU-68 para quien tenga deuda viva en BOB y USD: exactamente R7-31.
- Corrección (cualquiera, sin tocar código de producción de garantía): (a) declarar en el REPORTE de EJEC-7 y en el de
  integración que EJEC-7 entra **junto con o después de** EJEC-11 (EJEC-7 → tanda 2); o (b) guarda mínima del `null`
  en `grupos` en esta rama con su test (pisa archivo de EJEC-11: no recomendado). (a) basta para PASS.

**R7-36 · Baja · El REPORTE de 7d describe conflictos que ya no son los actuales.** Dice «0 propios con EJEC-11; los 7
de merge-tree son los heredados». Hoy: con EJEC-11 quedan 2 (generado + plan maestro); con nice-mayer aparecen 2 nuevos
porque `3d79c636c` partió `CU14ContraAsientoTest` (595→<300 líneas) después del merge de 7d, y esta rama le agregó los
tests de R7-27. Quien resuelva tiene que **conservar los tests de R7-18/R7-27** dentro de los archivos partidos y
re-correr `testBarrido` de núcleo; `metadata_enriquecida.json` se regenera.

**I-7 · Info.** `CU35CerrarLiquidacion` emite `liquidacion_descuadrada` y lanza AP-CU35-03 en la misma transacción (el
evento se pierde en el rollback). Preexistente, declarado por EJEC-7 en «No cubierto»; queda para su dueño.

## Séptima pasada — estado de lo abierto

| ID | Estado | Prueba |
|---|---|---|
| R7-31 Media | **Cerrada en código** en los dos lados (productor 7d + consumidor EJEC-11, mismo pacto); **abierta en integración** → R7-35 | S7.2, R7-35 |
| R7-32 Baja | **Cerrada**: R-TAR-20 en la base (trigger + prechequeo), test en `CU31CargoEnOtraMonedaTest` | S7.4 tarifas 158/158, S7.5 |
| R7-33 Baja | **Cerrada**: `ON CONFLICT DO NOTHING` (sin objetivo: cubre único y exclusión) y el perdedor devuelve la ganadora como reintento; `CU35CarreraMismaMonedaTest` verde | S7.4 |
| R7-34 Baja | **Cerrada**: agregado `UUID(periodo|moneda)`; sin moneda conserva el del periodo | lectura + S7.4 |
| R7-28 Baja | Sin cambios en 7d | — |

## Séptima pasada — Completado

| ID | Qué | Comando | Resultado |
|---|---|---|---|
| R7.M1 | Diff 7d y `garantia.yaml` 1.5.1 | `git diff … -- garantia.yaml` | PASS (unión completa) |
| R7.M2 | Mismo pacto productor/consumidor | `diff`/`sha256sum` de los dos JSON | PASS, idénticos |
| R7.M3 | CI | `bash docs/trabajo/2026-12-01-ejec7-importe-con-moneda/evidencia/ci_pasos.sh` | PASS 15/15 |
| R7.M4 | Regresión + esquema ×2 | `./gradlew … --rerun-tasks`; `psql -f sql/aplicar.sql` ×3 | PASS 1223/1223; exit 0 ×3 |
| R7.M5 | Choques | `git merge-tree --write-tree --name-only 2ee5ba7ff <rama>` | 2 + 2 CONFLICT (R7-36) |

## Séptima pasada — A medias
ninguna.

## Séptima pasada — Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| R7-35 | Abierta (EJEC-7 / orquestadora) | Declarar el orden EJEC-7 ⇒ junto o después de EJEC-11; luego 8.ª pasada solo documental |

## Séptima pasada — No cubierto
- Consumidor real levantado contra el productor real (E2E de CU-68 con deuda BOB+USD): no ejercitado.
- Carrera de R7-33 por HTTP concurrente: solo a nivel de caso de uso (test de EJEC-7, corrido aquí).
- Regresión de grupos, inversiones, organizador y cumplimiento: no corrida en esta pasada (7d no toca sus fuentes de
  producción, salvo grupos que no cambió).
- Restauración de backup: no aplica (base descartable).

## Séptima pasada — Desvíos, riesgos y decisiones
- Desvío: el primer intento de regresión dio `ENVIRONMENT` (`generateJooq`: conexión a 127.0.0.1:5433 rechazada, sin
  base viva); se levantó PG16 en :5433 y se aplicó el esquema antes de re-correr.
- Riesgo: R7-35 es un riesgo de proceso con efecto en dinero de terceros (CU-68 500 en vez de AP-CU68-01).
- Decisión sin confirmar: califiqué R7-35 como Media (igual que R7-31) porque el efecto en la tanda 1 es el mismo. Si la
  orquestadora ya garantiza que EJEC-7 y EJEC-11 van juntas, basta con escribirlo. Confirmar con la orquestadora.
- Acepto 1.5.1 como patch: no agrega cambios de contrato propios (confirmar con la orquestadora, como pide EJEC-7).

---

## Sexta pasada (histórico) — veredicto de entonces: FAIL — 0 Alta · 1 Media (R7-31) · 3 Baja · 3 Info — REV-7 sexta pasada sobre EJEC-7b+7c `16450ae1..581ca50b`

> **AVANCE de la revisión: 6 / 6 microtareas — 100 %.** Lo ejecutable está en verde: regresión de 5 servicios
> **1625/1625** `--rerun-tasks` (0 skip), `ci_pasos.sh` 15/15 «FALLOS: ninguno», esquema ×2 exit 0 con filas legadas.
> P-27 aguanta los ataques pedidos: no suma monedas, cuadra por moneda, es idempotente por (mes, moneda) y la carrera
> del mismo (mes, moneda) deja 1 fila y 1 evento. **FAIL por R7-31 (Media):** garantía 1.5.0 manda
> `montoQueLaLevanta: null` y su consumidor `grupos` hace `new BigDecimal(null)`. Es un contrato roto entre servicios
> (98.1.3), publicado antes que el consumidor y declarado en el REPORTE como «falla cerrado».

- Fecha: 2026-12-02 · Revisora: REV-7 (sesión de nube, sin interlocutor) · Plan: [PLAN.md](./PLAN.md)
- Revisado: `origin/claude/mvp-ejec7-importe-con-moneda` @ `581ca50b` contra `origin/claude/nice-mayer-29szbv`. Lo
  nuevo desde la quinta pasada (`16450ae1`) son 60 archivos fuera de `docs/trabajo`: tanda 7b (R7-19..R7-26,
  inversiones CU-128 y SALDO_INVERTIDO) y tanda 7c (P-27 en tarifas, R7-27 en CU-14).
- Método: ejecuté todo yo en esta sesión, en worktrees separados (la rama de EJEC-7 no se modificó: `git status` limpio
  después de cada paso). Los datos son sintéticos (periodos `2240-*`, UUIDs `00000000-…`), en un PG16 descartable en
  `:5433` y en Testcontainers.
- Peldaño de la revisión: `TESTED` en tarifas, núcleo, inversiones, garantía y organizador. R7-31 se reprodujo en la
  frontera (respuesta del productor + código del consumidor), no E2E con los dos servicios levantados.

## Lo ejecutado

| # | Verificación | Resultado | Evidencia |
|---|---|---|---|
| 1 | Esquema `16450ae1` → `581ca50b`, `aplicar.sql` ×2 con filas legadas (2026-01 moneda NULL, 2026-02 BOB) | exit 0 / exit 0. `uq_liquidacion_ingresos_moneda_periodo (moneda, periodo) NULLS NOT DISTINCT` y `ex_liquidacion_ingresos_mes_vacio` creados sobre los datos legados. Ataque directo: (2026-01,USD) → exclusión; (2026-02,NULL) → exclusión; (2026-03,BOB)+(2026-03,USD) → OK; (2026-03,BOB) repetido → único; (2026-03,NULL) → exclusión | `evidencia/S6-esquema.txt` |
| 2 | Deriva modelo→DDL (`generar_ddl.py` + `git diff sql/`) | diff vacío (paso 5 de ci_pasos) | `evidencia/S6-ci-pasos.txt` |
| 3 | Regresión `--rerun-tasks` | **1625/1625**, 0 skip: núcleo 109+113+533 · tarifas 23+66+153 · inversiones 36+38+157 · garantía 41+52+112 · organizador 15+51+125. El 1.er intento dio `ENVIRONMENT` (sin daemon Docker: `initializationError`); se levantó `dockerd` y `postgres:16` desde `mirror.gcr.io` (Docker Hub respondía 429) | `evidencia/S6-regresion.txt` |
| 4 | `ci_pasos.sh` (15 pasos de `ci.yml`) | 15/15 exit 0, «FALLOS: ninguno», árbol limpio | `evidencia/S6-ci-pasos.txt` |
| 5 | Ataques a P-27 con un test propio contra la base real (`CU35Rev7SextaTest`, copiado, corrido y retirado) | carrera mismo (mes, BOB): **1 fila, 1 evento**, el 2.º muere en `uq_…_moneda_periodo`. Carrera BOB‖USD: 2 liquidaciones. Cargo USD sobre devengo BOB: ver R7-32 | `evidencia/S6-ataques-p27.txt`, `evidencia/CU35Rev7SextaTest.java.txt` |
| 6 | Barrido estático del diff `16450ae1..581ca50b` (main + sql) | 0 `float`/`double`. Único `UPDATE` agregado: `organizador.organizador` (no es mayor, con precondición en la escritura). 0 `UPDATE`/`DELETE` sobre `asiento_contable`/`movimiento_contable`. Ningún importe nuevo sin moneda en contratos | §Barrido |

## Ataques pedidos, uno por uno

| Ataque | Veredicto | Por qué |
|---|---|---|
| Suma de monedas distintas en algún total | **PASS** en lo nuevo | `consolidar` filtra devengos, cargos y costos por la moneda pedida (`LiquidacionRepositorio.java:85-112`). Sin moneda en un mes con varias, AP-CU35-06 antes de escribir (`CU35CerrarLiquidacion.java:70-77`), y la escritura vuelve a negarse (`LiquidacionRepositorio.java:154`). Garantía e inversiones agrupan por moneda y no publican el total si hay varias (`IndicadoresDeGarantia`, `IndicadoresDeInversion`, `CU128ReporteFiscal.java` `TotalesPorMoneda`) |
| Asientos no cuadrados por moneda | **PASS** (con alcance) | CU-35 no escribe asientos (`asiento_contable_id` NULL; el mayor es de núcleo). «Cuadrar por moneda» es comparar contra el saldo del mayor **en esa moneda** (AP-CU35-03). El REPORTE lo declara como ambigüedad para Pablo. CU-14: R7-27 cubre moneda, cuenta y línea de más (16/16 en la regresión) |
| Re-ejecución del mismo mes | **PASS** | `delPeriodo(periodo, moneda)` devuelve la existente con `yaExistia=true` (`CU35MonedaTest.reEjecucionPorMoneda`, `reintentoDevuelveLaMoneda`); un mes vacío (NULL) cubre cualquier moneda y la exclusión impide mezclarlo |
| Concurrencia de dos cierres del mismo (mes, moneda) | **PASS** con Baja R7-33 | Reproducido con barrera (los dos leen «no existe» antes de insertar): 1 fila, 1 evento `liquidacion_cerrada`, el otro `23505`. Lo decide la base, no un `SELECT` previo (91.2.4) |
| `float` | **PASS** | ninguno en el diff |
| Importe sin moneda | **PASS** en lo nuevo | el evento lleva `moneda` cuando el mes tiene movimientos. Ver Info I-3 sobre lo preexistente |
| `UPDATE` sobre el mayor | **PASS** | ninguno. Ver Info I-1 (preexistente, no es el mayor) |

## Hallazgos

**R7-31 · Media · INTRODUCIDA (tanda 7b, `f9637031`) · Garantía rompe a su consumidor: `montoQueLaLevanta` pasa a nullable y `grupos` explota.**
- Productor: `garantia.yaml:107-110` (1.5.0) cambia `RestriccionVigente.montoQueLaLevanta` de `string` a
  `[string,'null']`: con deudas vivas en BOB y USD viaja `null` (`ConsultarRestriccion.java`, test
  `CU27ConsultarRestriccionTest:117-139` PASS en esta corrida).
- Consumidor: `servicios/grupos/.../HechosPorHttp.java:223` hace `new BigDecimal(r.montoQueLaLevanta())` sin guarda.
- Reproducción (`evidencia/S6-R7-31-npe-grupos.txt`):
  `Restringido(true, null)` → `new BigDecimal(null)` →
  `java.lang.NullPointerException: Cannot invoke "String.toCharArray()" because "val" is null`. La NPE sale del
  `.map` de `restriccion()` sin captura, así que la postulación (CU-68) de esa persona termina en un 500 genérico y no
  en AP-CU68-01.
- Por qué es Media y no «falla cerrado aceptable», como dice el REPORTE (`REPORTE.md:94-96`): cambiarle el tipo a un
  campo consumido es un cambio **incompatible** (98.1.3), y se publicó como menor (1.4.0→1.5.0), sin convivencia, sin
  test de contrato del consumidor y con el consumidor todavía sin adaptar. Dejar a la persona afuera está bien; la
  forma no: devuelve un 500 sin código del contrato (96.2.4/96.4.4) y le dice «error interno» a alguien que en
  realidad tiene una restricción. Solo se alcanza con deuda viva en dos monedas, que hoy es posible si existen grupos USD.
- Corrección mínima (dentro de grupos, EJEC-11, o en esta rama si se amplía el alcance): en `HechosPorHttp:223`, si
  `montoQueLaLevanta` es null, `Restriccion(vigente=true, monto=null)` o leer `porMoneda`, y mapear a AP-CU68-01; más
  un test del consumidor con `null`. Alternativa: no desplegar garantía 1.5.0 antes que ese cambio de grupos
  (declarar el orden de despliegue).

**R7-32 · Baja · INTRODUCIDA (7c) · Un cargo en otra moneda que su devengo queda fuera de las dos liquidaciones.**
La base acepta `cargo_comision.moneda` ≠ `devengo_comision.moneda` (no hay CHECK ni trigger: «la base ACEPTA cargo USD
sobre devengo BOB»). Con P-27, el filtro del devengo (`LiquidacionRepositorio.java:107`) y el del cargo (`:100`)
dejan ese cobro afuera de BOB **y** de USD, aunque la lista de monedas del mes incluye USD (`:76-80`). Reproducido: con
saldos 7.00 USD / 18.00 BOB los dos cierres descuadran (AP-CU35-03, bien). Con saldos 0.00, los dos cierran:
`BOB devengado=18.00 cobrado=0.00` y `USD devengado=0 cobrado=0 ops=0`, con el cobro de 7.00 USD en ningún lado.
Antes de 7c el mes mezclado fallaba cerrado. Es Baja porque el único escritor de producción (`CU31DevengarComision`
→ `DevengoRepositorio.registrarCargo`) usa siempre la moneda del devengo y el cuadre contra el mayor lo frena. Pero
la invariante vive en la app y no en la base (91.2). Corrección: un CHECK/trigger que exija `cargo.moneda =
devengo.moneda`, o que la lista de monedas se arme con la misma regla de filtro que los totales.

**R7-33 · Baja · El 2.º cierre concurrente del mismo (mes, moneda) responde 409 AP-BD-01, que el contrato no declara.**
No hay duplicado (1 fila, 1 evento). Pero `23505` → `FallaDeLaBase.DUPLICADO` (`FallaDeLaBase.java:24,81`) → 409
AP-BD-01, y la operación de cierre de `tarifas.yaml` (≈l.356-361) solo declara 400/422. El planificador que reintenta
en paralelo recibe un error no documentado en lugar del 200 `yaExistia` de AP-CU35-04. El REPORTE lo declara como no
ejercitado («la respuesta HTTP de esa carrera no se ejercitó»). Corrección: documentar el 409, o capturar la violación
y devolver la existente.

**R7-34 · Baja · `tarifas.liquidacion_descuadrada` usa el mismo `agregado_id` para BOB y USD del mismo mes.**
`CU35CerrarLiquidacion.java:131-132`: `UUID.nameUUIDFromBytes(periodo)`. Desde P-27 hay dos liquidaciones por mes, y
quien agrupe por `agregado_id` no las distingue (el payload sí trae `moneda`). Hoy no hay consumidores
(`grep` en `servicios/` y `plataforma/`). Corrección: derivarlo de `periodo + moneda`.

**I-1 · Info · preexistente · `svc_tarifas` tiene `UPDATE` sobre `tarifas.liquidacion_ingresos`** (consulta de
grants en `S6-esquema.txt`). No es el mayor, y la tabla tiene estados `ABIERTA/REABIERTA`, pero un cierre «inmutable»
editable por la app conviene revisarlo.

**I-2 · Info · preexistente, declarado · R7-21 parcial:** `ExpedienteRepositorio.java:272` sigue con `Moneda.BOB` fijo
(`registro_incumplimiento` no tiene columna moneda). Figura como «Propuesta» en el REPORTE, sin dueño ni fecha.

**I-3 · Info · preexistente, declarado · literales BOB en inversiones** (`InversionesController.java:212`,
`MapeoDeInversiones.java:38`, `ExportacionFiscal.java:63` en período vacío, `AnalisisDeLaInversion.java:106`). Hoy
coinciden con la realidad porque `CU121OrdenarInversion.java:101` rechaza toda orden que no sea BOB: si se habilita
USD, violan 91.1.2.

## Estado de lo abierto en la quinta pasada

| Ítem | Estado ahora | Base |
|---|---|---|
| R7-19 Alta organizador | **Cerrado** | `CU92EvaluarDesempeno` rechaza un límite sin moneda si la ficha la tiene; `UPDATE` con precondición en la escritura; organizador 15+51+125 verde |
| R7-20 Alta garantía | **Cerrado del lado productor**; abre **R7-31** del lado consumidor | ver arriba |
| R7-21 Alta garantía | **Cerrado** en indicadores (agrupan por moneda); queda I-2 | `IndicadoresDeGarantiaRepositorio` `GROUP BY moneda` |
| R7-22 Alta decisión | **Cerrado por P-27** (Pablo) | ataques §Ataques |
| R7-23 Media inversiones | **Cerrado** | `ultimoValor` filtra por moneda; `valor_cuota.moneda` = la del fondo |
| R7-24 Media cumplimiento | **Cerrado por declaración** (contrato 1.1.1; el ingreso de reclamos es una decisión de producto) | REPORTE H3.S6 |
| R7-25 Media carrera | **Cerrado** | una sola sentencia; `CU35CarreraDeMonedaTest` verde |
| R7-26 Media CHECK | **Cerrado** | 5 CHECK con prechequeo aplicados ×2 |
| R7-27 Baja CU-14 | **Cerrado** | `CU14ContraAsientoTest` (moneda, cuenta, línea de más) verde; la línea de menos con 3+ líneas queda declarada como no cubierta |
| R7-28 Baja versión núcleo | **Sigue abierto** | `nucleo-financiero.yaml:37` sigue en `1.6.0` |
| R7-29 Baja | Parcial: la rama del cargo en otra moneda ahora la ejercita esta revisión (R7-32) | — |

## Barrido estático

```text
$ git diff 16450ae1..581ca50b -- 'servicios/*/src/main/**' sql/ | grep '^+' | grep -E '\b(double|float|Double|Float)\b|doubleValue|::float'
(sin salida)
$ … | grep -iE '\bupdate\b|\.update\(|deleteFrom|delete from' | grep -v 'ON UPDATE'
+        return dsl.update(DSL.table(DSL.name("organizador", "organizador")))      ← único; no es el mayor
```

## Cuenta

| Bloqueante | Alta | Media | Baja | Info |
|---|---|---|---|---|
| 0 | 0 | 1 (R7-31) | 3 (R7-32, R7-33, R7-34) + R7-28 sigue | 3 |

## Completado
| ID | Qué | Comando | Resultado |
|---|---|---|---|
| R6.M1 | Esquema ×2 con legado | `psql -f sql/aplicar.sql` ×2 | PASS, `S6-esquema.txt` |
| R6.M2 | Regresión 5 servicios | `./gradlew … --rerun-tasks --continue` | PASS 1625/1625, `S6-regresion.txt` |
| R6.M3 | CI | `bash …/ci_pasos.sh` | PASS 15/15, `S6-ci-pasos.txt` |
| R6.M4 | Ataques P-27 | `./gradlew :servicios:tarifas:integrationTest --tests '*CU35Rev7SextaTest'` | ejecutado; hallazgos R7-32/33 |
| R6.M5 | Barrido estático | `git diff … \| grep` | ejecutado |
| R6.M6 | Informe y push | `git push -u origin claude/mvp-rev7-moneda` | este archivo |

## A medias
ninguna

## Pendiente
ninguna dentro del alcance de la revisión.

## No cubierto
- R7-31 no se ejercitó E2E con garantía y grupos levantados: se reprodujo en la frontera. La suite de `grupos` no se
  corrió (no está entre lo pedido, y grupos no cambió en el diff).
- La respuesta HTTP real de la carrera (409) se deduce de `FallaDeLaBase`, no de un pedido HTTP concurrente.
- Cumplimiento no se corrió en esta pasada (su cambio de 7b es solo de contrato y descripción).
- Flutter/Angular consumidores de estos contratos; E2E y despliegue.
- Mutantes propios no se repitieron: confié en los del REPORTE solo para lo que mi regresión no contradice.

## Desvíos del plan
- Se agregaron garantía y organizador a la regresión (tocados por 7b).
- Se agregó la verificación del consumidor de garantía (grupos), que es donde apareció R7-31.

## Riesgos residuales
- Docker Hub con 429: la próxima sesión necesita `mirror.gcr.io` o credenciales.

## Decisiones y ambigüedades
- Clasifiqué R7-31 como Media y no como Alta: no mueve dinero y deja afuera a la persona (falla del lado seguro). Lo
  que se rompió es el contrato y la respuesta. Confirmar con la orquestadora si se exige el arreglo del consumidor en
  esta rama o el orden de despliegue declarado.
- Clasifiqué R7-32 como Baja porque el estado no se alcanza por ningún camino de producción. Si se habilita otro
  escritor de `cargo_comision`, pasa a Alta.
