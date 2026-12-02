# Reporte — EJEC-7b · Moneda en el resto de los contratos (B-10) y R7-18

> **AVANCE: 14 / 18 — 77,8 %.** **DETENIDO otra vez a pedido** (2026-12-02, tanda 7b: la sesión corría en la Mac de Pablo y se relanza en la nube). R7-23 (inversiones) quedó **A MEDIAS**: rojo → verde en los dirigidos, sin regresión completa. Sin empezar: R7-24 (cumplimiento), R7-27 (tests CU-14) y el cierre (ci_pasos + regresión de núcleo). `ci_pasos.sh` **no se volvió a correr** después de H3.

- Fecha: 2026-12-02 · Plan: [PLAN.md](./PLAN.md)
- Rama: `claude/mvp-ejec7-importe-con-moneda`, avanzada por fast-forward a `origin/claude/nice-mayer-29szbv` @ e950b783
  (ver Desvíos).
- Peldaño: `TESTED` por servicio (dirigidos + regresión completa de cada servicio contra Postgres real, con
  `--rerun-tasks`, más mutantes). Sin E2E de UI ni despliegue.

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

### Pendiente (H3)
| ID | Estado | Qué falta |
|---|---|---|
| H3.S5.M1 R7-23 inversiones | A MEDIAS | ver «A medias» |
| H3.S6.M1 R7-24 cumplimiento | TODO | Descubierto: `CU52AtenderReclamo.ingresar` **no tiene llamador en producción** → `reclamo_cliente.moneda` siempre null. Falta declararlo en el contrato |
| H3.S7.M1 R7-27 CU-14 | TODO | Tests de rechazo de adopción: moneda distinta, cuenta distinta, línea de más/de menos |
| H3.S8.M1 cierre | TODO | `ci_pasos.sh` y regresión de nucleo `--rerun-tasks` sobre el SHA final |
| `ExpedienteRepositorio:272` (garantía) | Propuesta | BOB fijo; `registro_incumplimiento` no tiene columna moneda |

### Para Pablo (DECISION_REQUIRED nuevas)
- R7-22: qué hacer con un mes de tarifas con ingresos/costos en dos monedas (hoy no se liquida nunca, a propósito).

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
### H3.S5.M1 — R7-23 inversiones
- Qué anda: `valor_cuota` se escribe con la moneda del fondo (`producto_inversion.moneda`), ya no `"BOB"` (`CatalogoRepositorio.insertarValor`);
  `ultimoValor` filtra por la moneda de la posición y `ValorGuardado` trae `moneda` de la fila; CU-123 omite la valoración y CU-127 da
  AP-CU127-02 si solo hay precio en otra moneda; CU-125 da AP-CU125-02 si el valor del día está en otra moneda; contrato 1.1.1 (sin
  cambio de forma); criterios gherkin en CU-123/125/127. Rojo 4 FAIL → verde: CU123Test 15, CU125LibroTest 9, CU127Test 11, 0 fallas;
  `verificar_criterios.py` sin divergencias (`evidencia/H3-S5-inversiones.txt`).
- Qué no anda: nada observado en rojo.
- Qué falta exactamente: regresión completa de inversiones `--rerun-tasks` (test + webTest + integrationTest), un mutante (volver a
  `"BOB"` fijo) y regenerar derivados (postman / catálogo de operaciones) por el cambio de descripción del contrato; `valor_cuota.moneda`
  no tiene CHECK de dominio (se lee como texto, no con `valueOf`, así que no da 500).
- Dónde quedó: rama `claude/mvp-ejec7-importe-con-moneda`, commit WIP de esta parada; compila (los dirigidos corrieron).
  `CatalogoRepositorio.asegurar` sigue escribiendo `producto_inversion.moneda = 'BOB'`: el aliado no informa moneda del producto.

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
- HTTP de punta a punta contra los servicios corriendo: se probó por caso de uso contra Postgres real y por web test con
  el caso de uso doblado.
- Inversiones en USD: ningún flujo real crea una posición USD (CU-121 lo rechaza); el caso USD se ejercitó con fixture.
- Eventos con `moneda` nueva (tarifas `liquidacion_*`, cumplimiento `prueba_continuidad_registrada`): sin consumidores.

## Desvíos del plan
- **Rama:** la orquestadora pidió una rama nueva `claude/mvp-ejec7b-moneda-resto`. Esta sesión solo tiene permiso de push
  sobre la suya; se avanzó por fast-forward a la misma base (`nice-mayer` @ e950b783). La rama nueva se puede crear desde el SHA final.
- **Ejecución por subagentes**, uno por servicio y de a uno (un solo build a la vez). La sesión principal revisó cada
  diff (alcance, literales, consulta) antes de commitear.
- **Error de proceso mío:** commiteé inversiones (`86a16e94`) y garantía (`587fecb9`) sin correr `verificar_criterios.py`;
  quedaron 7 pruebas sin gherkin. Lo detectó el lote de tarifas y se corrigió en `237b2136`. Desde entonces, cada lote
  exige los verificadores en exit 0 antes de entregar.

## Riesgos residuales y hallazgos fuera de alcance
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
- Entrada con moneda opcional: si el caso de uso conoce la moneda por otro lado y la que llega difiere, 400 AP-VAL-01 en
  `moneda`. Si no llega, se mantiene el comportamiento de hoy.
- Tarifas: el chequeo de monedas del período incluye los costos de proveedor, porque restan del ingreso neto.
- Cumplimiento CU-43: `MONEDA_DEL_EQUIVALENTE = USD` es una constante justificada por la columna que suma
  (`monto_equivalente_usd`), no un supuesto.

## Cierre
| Verificación | Resultado | Evidencia |
|---|---|---|
| (12) `./gradlew generateOpenApiClients --no-parallel --no-build-cache` + controles | exit 0 · Angular y Dart OK | `evidencia/H2-S6-ci-12-clientes.txt` |
| Regresión nucleo-financiero `--rerun-tasks` (con R7-18) | test 109, webTest 113, integrationTest 529 → **751/751** | `evidencia/H2-S6-regresion-nucleo-rerun.txt` |
| Regresiones de inversiones, garantia, tarifas, cumplimiento y organizador `--rerun-tasks` | ver Completado (todas en verde) | `evidencia/H2-S*-*-regresion.txt` |
| `ci_pasos.sh` (15 pasos de CI) sobre `457515c7`, árbol limpio | **«FALLOS: ninguno»** | `evidencia/H2-S6-ci-pasos.txt` |
