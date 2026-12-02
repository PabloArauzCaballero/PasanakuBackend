# Reporte — EJEC-7b · Moneda en el resto de los contratos (B-10) y R7-18

> **AVANCE: 25 / 25 — 100,0 %.** Tanda 7c (nube, 2026-12-02) cerrada: **P-27 aplicada en tarifas** — un mes con BOB y USD se liquida en dos liquidaciones, una por moneda, cada una cuadrada contra el saldo del mayor en su moneda e idempotente por (mes, moneda), sin sumar monedas; **R7-27** cubierto (CU-14 rechaza adoptar un casi-inverso). ci_pasos «FALLOS: ninguno»; tarifas 23 + 66 + 153 y núcleo 109 + 113 + 533 `--rerun-tasks`. Peldaño `TESTED` (sin E2E ni despliegue).

- Fecha: 2026-12-02 · Plan: [PLAN.md](./PLAN.md)
- Rama: `claude/mvp-ejec7-importe-con-moneda`, avanzada por fast-forward a `origin/claude/nice-mayer-29szbv` @ e950b783
  (ver Desvíos).
- Peldaño: `TESTED` por servicio (dirigidos + regresión completa de cada servicio contra Postgres real, con
  `--rerun-tasks`, más mutantes). Sin E2E de UI ni despliegue.

## Tanda 7c (H4, nube, 2026-12-02) — P-27 en tarifas y R7-27

### Completado (H4)
| ID | Qué se logró | Verificación | Evidencia |
|---|---|---|---|
| H4.S1.M1 | `liquidacion_ingresos` única por `(moneda, periodo) NULLS NOT DISTINCT` desde el modelo (`<<UQ+moneda>>`); retirado `uq_liquidacion_ingresos_periodo` por `Restricciones.md` | `generar_ddl.py` ×2 mismo sha; `aplicar.sql` previo + nuevo ×2 exit 0; psql: BOB y USD del mismo mes entran, 2.º BOB y 2.º NULL rechazados | `H4-S1-M1-esquema.txt` |
| H4.S1.M2 | **P-27:** CU-35 cierra **una liquidación por moneda**. `moneda` de la entrada = moneda de la liquidación; totales y costo solo de esa moneda (una sentencia, R7-25 intacto); cuadre contra el saldo del mayor en esa moneda; idempotencia (periodo, moneda); evento `liquidacion_cerrada` por moneda. AP-CU35-06 queda solo para el pedido **sin** `moneda` en un mes con varias. Exclusión nueva `ex_liquidacion_ingresos_mes_vacio`. Contrato 1.2.0 (sin campos nuevos) | rojo 5/16 → verde CU35* 29/29; 2 mutantes muertos | `H4-S1-M2-tarifas-P27.txt` |
| H4.S1.M3 | Regresión de tarifas, derivados y verificadores | 23 + 66 + 153 `--rerun-tasks`; 6 verificadores exit 0 | ídem |
| H4.S2.M1 (= H3.S7.M1) | **R7-27:** CU-14 rechaza adoptar un contra-asiento escrito por fuera que cuadra pero difiere del inverso en moneda, cuenta o una línea de más (AP-CU14-06, nada escrito, solicitud pendiente). Línea de menos: la base la rechaza (R-AUD-05) y el reverso escribe su inverso exacto | CU14ContraAsientoTest 16/16; 2 mutantes muertos | `H4-S2-M1-R7-27-cu14.txt` |
| H4.S3.M1 | Cierre | ci_pasos «FALLOS: ninguno»; núcleo 109 + 113 + 533 y tarifas 23 + 66 + 153 `--rerun-tasks` | `H4-S3-cierre.txt` |

**Liquidaciones de un mes con dos monedas** (test `dosMonedasDosLiquidaciones`, período sintético 2200-04, Postgres real):

```text
P-27 liquidaciones de 2200-04: [BOB cobrado=36.00 costo=0.40 neto=35.60, USD cobrado=18.00 costo=0.25 neto=17.75]
BOB: 2 × 18.00 cobrados − 0.40 costo proveedor = 35.60 BOB; cuadra contra saldo del mayor 36.00 BOB
USD: 1 × 18.00 cobrado  − 0.25 costo proveedor = 17.75 USD; cuadra contra saldo del mayor 18.00 USD
Un evento tarifas.liquidacion_cerrada por moneda (payload.moneda BOB / USD). Ningún total suma BOB con USD.
Cerrar BOB con un saldo de 54.00 (BOB+USD) → AP-CU35-03 (no cuadra): cada moneda cuadra contra su propio saldo.
Reintento de cada (mes, moneda) → la misma liquidación, yaExistia=true, sin otra fila ni otro evento.
```

### A medias (H4)
ninguna.

### Pendiente (H4)
ninguna dentro del lote. Fuera del lote, sin tocar: el consumidor que dispare CU-35 (planificador/orquestadora) debe pedir el cierre **una vez por moneda** del mes; hoy, sin `moneda`, un mes mixto sigue dando 422 AP-CU35-06 (ahora con salida).

### Decisiones y supuestos de H4 (sin confirmar, modo nube)
- **«Asientos cuadrados por moneda»** se interpretó como: cada liquidación cuadra contra el saldo de la cuenta de ingresos **en su moneda** y emite su evento con su moneda. CU-35 **no escribe asientos** (el mayor es de nucleo-financiero, invariante 11; `asiento_contable_id` sigue NULL). Confirmar con Pablo si P-27 esperaba además un asiento de cierre por moneda en núcleo (sería trabajo nuevo en el consumidor del evento).
- **Forma del contrato:** una llamada por moneda (reusa `EntradaLiquidacion.moneda`, sin campos nuevos) en vez de una llamada con `saldosPorMoneda[]`. Motivo: el saldo del mayor llega de a uno y es la forma aditiva mínima. Confirmar con Pablo/orquestadora.
- **Exclusión mes vacío:** un mes cerrado sin movimientos (moneda NULL) no convive con liquidaciones por moneda del mismo período. Lo destapó `CU35Test.concurrencia` (el duplicado NULL pasó a entrar con la clave nueva).

### No cubierto (H4)
- Carrera de dos cierres simultáneos de la **misma** (mes, moneda): la base la rechaza (`uq_…_moneda_periodo`, probado en psql y en `CU35Test.concurrencia`), pero la respuesta HTTP de esa carrera no se ejercitó.
- «Línea de menos» de R7-27 con un original de 3+ líneas (un aporte tiene 2): no se armó ese caso; con 2 líneas el camino de adopción es inalcanzable por las restricciones de la base.
- Sin E2E de UI ni despliegue; llegada tardía de importes a un mes ya cerrado (preexistente, registrado en H3).

### Desvíos (H4)
- Trabajo en un worktree (`/home/user/ejec7`) en vez del checkout principal: en éste `gradlew.bat` aparece modificado por normalización de fin de línea (no es un cambio real); se guardó en `git stash` («gradlew.bat CRLF ruido») sin descartarlo.
- `generateJooq` exige una base viva en `127.0.0.1:5433`: se levantó `postgres:16` con docker local y se aplicó `aplicar.sql`.
- Derivados regenerados por los generadores (no a mano): `catalogo-operaciones.json` también en `apps/backoffice/…/operaciones.json` (solo descripciones del contrato 1.2.0). El lote dice «no toques apps/*»; omitirlo deja rojo el paso «Catálogo de operaciones sin divergencia» de CI. Mismo precedente que la tanda 7b (`1fbc8251`).

## Completado
| ID | Qué se logró | Verificación | Evidencia / commit |
|---|---|---|---|
| H1 (R7-18) | CU-14 adopta un contra-asiento previo solo si es el inverso exacto: misma cuenta y moneda, debe ↔ haber. Si no, `AP-CU14-06`, nada se escribe y la solicitud sigue pendiente | rojo «Expecting code to raise a throwable» → verde; CU14* 40/40 | `H1-S1-M1-rojo.txt`, `H1-S1-M2-verde.txt` · `405952c0` |
| H2.S1 inversiones | `Valoracion.moneda` y `SalidaComision.moneda`, requeridas, desde `posicion_inversion.moneda`. Contrato 1.1.0 | regresión 36 + 37 + 152; mutante BOB fijo → 2 FAIL | `H2-S1-inversiones-regresion.txt` · `86a16e94` |
| H2.S2 garantia | `RestriccionVigente.moneda` (nullable) + `porMoneda[]` (Dinero). La deuda viva se agrupa por `deuda_participante.moneda` **solo en los campos nuevos**; `montoQueLaLevanta` y los indicadores seguían mezclando monedas (REV-7 R7-20/R7-21, corregido después en H3.S2). Contrato 1.4.0 | regresión 41 + 52 + 109; consumidor grupos HechosPorHttpTest 10/10 y CU68* 65/65; 2 mutantes muertos | `H2-S2-garantia-regresion.txt` · `587fecb9` |
| H2.S3 tarifas | Simulación con `moneda` (`tarifario.moneda_base`); `moneda` opcional en publicación y liquidación (si difiere, 400 AP-VAL-01). `consolidar` ya no suma monedas: un período mezclado da `AP-CU35-06` sin escribir (falla cerrado; qué hacer con ese mes es DECISION_REQUIRED, R7-22); columna nueva `liquidacion_ingresos.moneda`. Contrato 1.1.0 | regresión 23 + 63 + 144; 3 mutantes muertos | `H2-S3-tarifas-*.txt` · `237b2136` |
| H2.S3.M2 | Criterios gherkin de los tests de inversiones y garantía, que faltaban (ver Desvíos) | `verificar_criterios.py` «Sin divergencias» | `237b2136` |
| H2.S4 cumplimiento | Límites de diligencia con `moneda` (catálogo); columnas nuevas `entorno_prueba_regulado.moneda` (NULL hasta cargar el dato regulatorio), `reclamo_cliente.moneda` (la declara la entrada de CU-52, A-7) y `reporte_regulatorio.moneda` (USD por definición del equivalente que suma); `moneda` opcional en la prueba de continuidad. Contrato 1.1.0 | regresión 16 + 99 + 366; 5 mutantes muertos; 6 verificadores exit 0 | `H2-S4-cumplimiento-*.txt` · `2899a669` |
| H2.S5 organizador | `Habilitacion.moneda` (nullable) y `moneda` opcional en la evaluación; columna nueva `organizador.moneda`; CU-90 la deja NULL (decisión pendiente). Contrato 1.1.0 | regresión 15 + 51 + 124; 3 mutantes muertos; verificadores exit 0 | `H2-S5-organizador-*.txt` · `8c794857` |
| H2.S6 | Derivados regenerados (postman, catálogos de operaciones y de datos); barrido: 0 importes sin moneda en cumplimiento y tarifas; los restantes son falsos positivos ya clasificados (tasas, puntajes, cantidades de cuotas, conteos) | ver Cierre | `H2-S6-barrido-despues.txt` · `78b76f02` |

Las columnas nuevas (5) siguen el mismo patrón: `COLUMNAS_AGREGADAS` (NULL, `ADD COLUMN IF NOT EXISTS`) + `CHECK` de dominio
dentro de R-BIL-29. Las dos corridas de `generar_ddl.py` dan el mismo resultado y `aplicar.sql` da exit 0 (ver evidencias de esquema).

## Quinta pasada de REV-7 (H3) — estado al detener

### Completado (H3)
| ID | Qué se logró | Verificación | Evidencia / commit |
|---|---|---|---|
| H3.S1.M1 R7-26 | CHECK de dominio ISO-4217 (con prechequeo) en las 5 columnas leídas con `Moneda.valueOf` | `aplicar.sql` exit 0, dos corridas del generador iguales | `H3-S1-M1-R7-26-checks.txt` · `c80fe8b7` |
| H3.S2.M1 R7-20/21 garantía | `montoQueLaLevanta` null con varias monedas (deprecated, contrato 1.5.0); indicadores sumados por moneda de la fila de origen | rojo → verde; regresión 41 + 52 + 112; 3 mutantes | `H3-S2-garantia.txt` · `f9637031` |
| H3.S3.M1 R7-19 organizador | Límite sin moneda con moneda guardada → 400 AP-VAL-01 sin escribir; precondición en el `WHERE`; contrato 1.2.0 | rojo 2 FAIL → verde; regresión 15 + 51 + 125; mutante | `H3-S3-organizador.txt` · `a55f50be` |
| H3.S4.M1 R7-25 tarifas | Carrera **reproducida** con prueba concurrente real (un costo USD entraba en una liquidación BOB: 0.65 vs 0.40); `consolidar` pasa a una sola sentencia | rojo → verde; regresión 23 + 63 + 146; 4 mutantes | `H3-S4-tarifas.txt` · (commit de este cierre) |
| H3.S4.M1 R7-22 tarifas | Mes con dos monedas: sigue fallando cerrado, sin escribir, reintentable, con detalle `{periodo, monedas}` y línea de bitácora con traza. **DECISION_REQUIRED** | `CU35MonedaTest.rechazoQueNoCierraElMes`, `TarifasMonedaWebTest` | ídem |
| H3.S5.M1 R7-23 inversiones | `valor_cuota` se escribe con la moneda del fondo; `ultimoValor` filtra por la moneda de la posición; CU-123 omite valoración, CU-127 AP-CU127-02 y CU-125 AP-CU125-02 si el precio está en otra moneda. Contrato 1.1.1 | rojo 4 FAIL → verde; regresión 36 + 37 + 155 `--rerun-tasks`; 2 mutantes muertos (BOB fijo: 3 FAIL; sin filtro de moneda: 2 FAIL) | `H3-S5-inversiones.txt` · `a918964e` + commit de cierre |
| H3.S6.M1 R7-24 cumplimiento | Declarado: `CU52AtenderReclamo.ingresar` no tiene llamador HTTP ni consumidor en `src/main`, así que `reclamo_cliente.moneda` (y el reclamo entero) hoy solo lo escriben las pruebas. Contrato 1.1.1, solo descripción. No se agregó un ingreso (sería un endpoint nuevo: decisión de producto) | grep de llamadores; verificadores OK; regresión 16 + 99 + 366 `--rerun-tasks` | `H3-S6-cumplimiento.txt` |
| H3.S9.M1 lote 1 inversiones | `IndicadoresDeInversion` fijaba `Moneda.BOB` y las posiciones USD desaparecían del saldo sin aviso. Ahora agrupa por moneda (patrón de garantía R7-21): una moneda → se publica en ella; varias → sin valor `NO_IMPLEMENTADO`; ninguna → `SIN_DATOS` | rojo (600.00 BOB publicado) → verde 4/4; mutante muerto; regresión 36 + 37 + 156 `--rerun-tasks` | `H3-S9-inversiones-indicador.txt` |
| H3.S10.M1 lote 1 inversiones CU-128 | El reporte fiscal sumaba comprobantes de todas las monedas del titular en un solo total etiquetado BOB (JSON y fila TOTAL del CSV). Ahora `totalesPorMoneda[]`; `totales` y los 4 montos de `conciliacion` null con más de una moneda (deprecated); CSV con una fila TOTAL por moneda; contrato 1.2.0 (aditivo + nullable). Un período sin comprobantes sigue informando ceros en BOB | rojo → verde; 2 mutantes muertos; regresión 36 + 38 + 157 `--rerun-tasks`; derivados y verificadores OK | `H3-S10-inversiones-cu128.txt` |
| H3.S8.M1 cierre | `ci_pasos.sh` sobre el árbol commiteado; regresión de núcleo; esquema aplicado ×2 (esta tanda no tocó `sql/`) | «FALLOS: ninguno»; núcleo 109 + 113 + 529 `--rerun-tasks`; `aplicar.sql` ×2 exit 0, 0 `ERROR:` | `H3-S8-ci-pasos.txt`, `H3-S8-cierre.txt` |

### Pendiente (H3)
| ID | Estado | Qué falta |
|---|---|---|
| H3.S7.M1 R7-27 CU-14 | HECHO en la tanda 7c | Ver H4.S2.M1 |
| `ExpedienteRepositorio:272` (garantía) | Propuesta | BOB fijo; `registro_incumplimiento` no tiene columna moneda |

### Para Pablo (DECISION_REQUIRED nuevas)
- R7-22: **resuelta por P-27** (Pablo, 2026-12-02): una liquidación por moneda. Aplicada en H4.S1.M2.

### Cambio pendiente del lado consumidor (grupos, EJEC-11; no se tocó)
`HechosPorHttp.java:223,296` (Restringido con `moneda` y `porMoneda`, tolerar `montoQueLaLevanta` null), `HechosDeOtrosServicios.java:163`,
`MapeoDePostulacion.java:52`, `PrecondicionesDePostulacion.java:40` (AP-CU68-01 con desglose). Hasta entonces, deuda en dos monedas → NPE en grupos (falla cerrado).

### Hallazgos de H3 fuera de alcance
- garantía: un comentario entre `@Permiso` y otra anotación hacía que `generar_postman.py` no viera el permiso (corregido en `a55f50be`; el permiso en runtime no cambió).
- `spotlessJavaCheck` falla por archivos ajenos preexistentes (garantía: CU29DevolverFondo, FondoRepositorio y 3 tests; tarifas: CU33DevolverComision).
- tarifas: el evento `liquidacion_descuadrada` (AP-CU35-03) se emite y luego se lanza el error en la misma transacción → posible pérdida (leído, no ejecutado); `Traza.marcarCasoDeUso` pone el período en la clave `usuarioId`; llegada tardía de ingresos tras cerrar el período.
- `generar_catalogo_operaciones.generar_ejemplo` no da ejemplo para `type` lista (`[string,'null']`).
- organizador: posible NPE en `OrganizadoresController.java:205` con puntaje null.

## A medias
ninguna (R7-23 pasó a Completado; ver H3).

Nota que sigue vigente de R7-23: `CatalogoRepositorio.asegurar` escribe `producto_inversion.moneda = 'BOB'` porque el aliado no informa la moneda del producto; `valor_cuota.moneda` no tiene CHECK de dominio (se lee como texto, no con `valueOf`).

## Pendiente
| Ítem | Estado | Qué lo destraba |
|---|---|---|
| aportes `EntradaProveedor.comisionFija` | Fuera de alcance | Rama abierta de EJEC-8 |
| grupos `SalidaGrupo.fondoPorPeriodo` | Fuera de alcance | Rama abierta de EJEC-11 |
| Moneda del límite inicial del organizador | DECISION_REQUIRED (Pablo) | Es un parámetro financiero; hoy queda NULL |
| Moneda del límite del sandbox regulatorio (`entorno_prueba_regulado`) | DECISION_REQUIRED (cumplimiento/Pablo) | Cargar el dato con su procedencia regulatoria |
| Reclamos sin moneda (A-7) | DECISION_REQUIRED | Los nuevos la declaran; los viejos salen null |
| `grupos` debería leer `porMoneda` de garantía | Propuesta | Cuando EJEC-11 cierre; después deprecar `montoQueLaLevanta` |

## No cubierto
- Tanda 7b: el caso USD de `SALDO_INVERTIDO` y de CU-128 se ejercitó con fixture (UPDATE de `posicion_inversion.moneda`);
  en CU-128 la suscripción de esa posición quedó en BOB porque el comprobante se emite antes de la fixture. No hay prueba
  de un indicador con UNA sola moneda distinta de BOB (la base de prueba es compartida y siempre tiene posiciones BOB).
- Tanda 7b: tarifas, garantía y organizador no se volvieron a correr (no se tocaron); su última regresión es la de H3.S2-S4.
- Tanda 7b: sin consumidores del reporte fiscal fuera del servicio (grep en apps/ y packages/: 0); `totales` null no se
  probó contra un cliente generado.
- HTTP de punta a punta contra los servicios corriendo: se probó por caso de uso contra Postgres real y por web test con
  el caso de uso doblado.
- Inversiones en USD: ningún flujo real crea una posición USD (CU-121 lo rechaza); el caso USD se ejercitó con fixture.
- Eventos con `moneda` nueva (tarifas `liquidacion_*`, cumplimiento `prueba_continuidad_registrada`): sin consumidores.

## Desvíos del plan
- **Tanda 7b en la nube:** el clon principal tenía `gradlew.bat` modificado por normalización CRLF (no era trabajo); se
  trabajó en un worktree aparte (`../ejec7`) sin tocar ese archivo. Docker Hub respondió `429 Too Many Requests` a
  `postgres:16`; se trajo `mirror.gcr.io/library/postgres:16` y se re-etiquetó (misma imagen oficial), con
  `TESTCONTAINERS_RYUK_DISABLED=true`.
- **Tanda 7b, alcance agregado al plan:** H3.S9.M1 y H3.S10.M1 salieron del barrido del lote 1 («nunca sumar monedas
  distintas» en inversiones y cumplimiento) y se registraron como microtareas nuevas antes de tocar código.
- **Tanda 7b:** `generar_boveda.py` regenera ~70 archivos de `docs/Modelos` con deriva ajena preexistente; se deshizo esa
  salida (solo se dejó el cambio manual de CU-128). `verificar_boveda.py` sigue «TODO OK».
- **Rama:** la orquestadora pidió una rama nueva `claude/mvp-ejec7b-moneda-resto`. Esta sesión solo tiene permiso de push
  sobre la suya; se avanzó por fast-forward a la misma base (`nice-mayer` @ e950b783). La rama nueva se puede crear desde el SHA final.
- **Ejecución por subagentes**, uno por servicio y de a uno (un solo build a la vez). La sesión principal revisó cada
  diff (alcance, literales, consulta) antes de commitear.
- **Error de proceso mío:** commiteé inversiones (`86a16e94`) y garantía (`587fecb9`) sin correr `verificar_criterios.py`;
  quedaron 7 pruebas sin gherkin. Lo detectó el lote de tarifas y se corrigió en `237b2136`. Desde entonces, cada lote
  exige los verificadores en exit 0 antes de entregar.

## Riesgos residuales y hallazgos fuera de alcance
- Tanda 7b: `docs/Modelos` está desfasado de lo que genera `generar_boveda.py` (preexistente, ajeno a este trabajo).
- Tanda 7b: CU-128 con período vacío sigue informando ceros etiquetados BOB (no hay comprobante del que tomar moneda);
  CU-129 (simulación) etiqueta BOB porque rechaza toda entrada que no sea BOB (`CU129SimularCaja:90`): coherente hoy.
- Tanda 7b: `SALDO_INVERTIDO` y los indicadores de garantía quedan sin valor (`NO_IMPLEMENTADO`) en cuanto exista una
  segunda moneda: el evento `indicador_calculado` no tiene dimensión de moneda (pacto con auditoría).
- Inversiones tenía literales `"BOB"` previos: `CatalogoRepositorio.java:73,175` (escribe `valor_cuota.moneda` siempre en
  BOB), `MapeoDeInversiones.java:38`, `InversionesController.java:212`, `AliadoSimuladoHttp.java:141`. Son coherentes con
  que hoy solo se admite BOB, pero violan 91.1.2 si se habilita USD.
- RLS de `garantia.deuda_participante`: solo la ven BACKOFFICE, CUMPLIMIENTO, AUDITOR y sistema. Un participante que
  consulta lo suyo con el rol real podría recibir vacío. Es preexistente y la suite no lo detecta.
- **Prueba dependiente del orden (preexistente):** `FixturaDeUif.limpiar()` intenta borrar `cumplimiento.acta_comite`, que es
  append-only (R-AUD-01). Si antes corrió una clase que creó un acta (CU56*, CU94ColaTest), `CU52BandejaTest` falla. Se
  reprodujo (evidencia de cumplimiento). Debe corregirse en el test, sin reintentos.
- `catalogo.limite_operativo_billetera.moneda` sin CHECK de dominio: un valor fuera de BOB/USD daría 500 al mapear.
- `entorno_prueba_regulado.garantia_constituida` también es un importe sin moneda (no estaba en el barrido).
- PRODUCT_BUG leído, no reproducido: reintentar `evaluarDesempeno` del mismo período puede dar NPE
  (`OrganizadoresController`: `salida.puntaje()` null).
- `HabilitacionBasica.limiteDeMonto` (CU-90, vía básica) sigue sin moneda y su texto dice «Bs».

## Decisiones y ambigüedades
- Tanda 7b (supuesto, a confirmar con Pablo): un indicador o total con filas en más de una moneda se publica SIN valor
  (`NO_IMPLEMENTADO` / `null`) en vez de elegir una moneda o convertir; sigue el precedente de garantía (R7-20/R7-21).
  Convertir exigiría tipo de cambio con fecha y procedencia (regla 91.1.2), que no existe.
- Tanda 7b: R7-24 se resolvió declarando, no agregando el ingreso de reclamos: crear ese endpoint es una decisión de
  producto (canal, autenticación de quien reclama), no un arreglo de moneda.
- Entrada con moneda opcional: si el caso de uso conoce la moneda por otro lado y la que llega difiere, 400 AP-VAL-01 en
  `moneda`. Si no llega, se mantiene el comportamiento de hoy.
- Tarifas: el chequeo de monedas del período incluye los costos de proveedor, porque restan del ingreso neto.
- Cumplimiento CU-43: `MONEDA_DEL_EQUIVALENTE = USD` es una constante justificada por la columna que suma
  (`monto_equivalente_usd`), no un supuesto.

## Cierre
| Verificación | Resultado | Evidencia |
|---|---|---|
| Tanda 7b · `ci_pasos.sh` sobre `0a736207` | **«FALLOS: ninguno»** | `evidencia/H3-S8-ci-pasos.txt` |
| Tanda 7b · regresión nucleo-financiero `--rerun-tasks` | 109 + 113 + 529 → **751/751** | `evidencia/H3-S8-cierre.txt` |
| Tanda 7b · inversiones `--rerun-tasks` | 36 + 38 + 157, 0 fallas | `evidencia/H3-S10-inversiones-cu128.txt` |
| Tanda 7b · cumplimiento `--rerun-tasks` | 16 + 99 + 366, 0 fallas | `evidencia/H3-S6-cumplimiento.txt` |
| (12) `./gradlew generateOpenApiClients --no-parallel --no-build-cache` + controles | exit 0 · Angular y Dart OK | `evidencia/H2-S6-ci-12-clientes.txt` |
| Regresión nucleo-financiero `--rerun-tasks` (con R7-18) | test 109, webTest 113, integrationTest 529 → **751/751** | `evidencia/H2-S6-regresion-nucleo-rerun.txt` |
| Regresiones de inversiones, garantia, tarifas, cumplimiento y organizador `--rerun-tasks` | ver Completado (todas en verde) | `evidencia/H2-S*-*-regresion.txt` |
| `ci_pasos.sh` (15 pasos de CI) sobre `457515c7`, árbol limpio | **«FALLOS: ninguno»** | `evidencia/H2-S6-ci-pasos.txt` |
