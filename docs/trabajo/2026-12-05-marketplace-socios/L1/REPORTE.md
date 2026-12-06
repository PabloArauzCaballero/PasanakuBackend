> **AVANCE: 29 / 29 — 100,0 %.** Arreglos del R1 (FAIL) de #616: hallazgo 1 (la categoría principal sin protección de vigencia) arreglado con M5b, M5c y M5d muertos en las tres suites; hallazgo 2 (disjunción vieja) re-corrida y corregida; `dev` (con #613 y #609) mergeada sin conflictos; CI verde sobre `cbfbe091c` (12 success, 6 skipped, 0 failure). Sin merge.

# Reporte — MKT Ola 1 · L1: búsqueda, filtros y página del socio

- Fecha: 2026-12-05 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mkt-ola1-L1-tienda` (con `origin/claude/marketplace-ola1-plan` @ `e3a663707` y `origin/dev` @ `deb486156` mergeadas; PR #613 sin mergear)
- Microtareas del PLAN compartido que cierra este lote: H1.S2.M2, H1.S2.M3, H1.S3.M2, H1.S3.M3 (+ `listarCategoriasDeLaTienda`).
- Peldaño de evidencia alcanzado: **TESTED** en backend (unitarios, webTest con el caso de uso doblado, integración
  contra PostgreSQL 16 real, mutantes muertos, EXPLAIN y RLS observados en una base real). No es `VERIFIED`: no se
  ejercitó el servicio desplegado en TEST por HTTP real (ver «No cubierto»).

## Completado

| ID | Qué se logró (observable) | Comando | Resultado |
|---|---|---|---|
| L1.S1.M1 | `OrdenDelCatalogo`: lista blanca de 4 órdenes; `PRECIO`, minúsculas, espacios o inyección → AP-CU140-01 | `./gradlew :servicios:publicidad:test` | PASS 9/0 · `evidencia/l1-s5-m1-gradle.txt` |
| L1.S1.M2 | `CursorDelCatalogo`: base64url (versión, orden, huella de filtros, claves tipadas); otro orden/filtros/ilegible/manipulado/>200 → AP-CU140-05 | ídem | PASS 11/0 |
| L1.S2.M1 | `q` normalizado con la MISMA expresión de los índices (subconsulta por tabla), `%`/`_` escapados, filtros y agregado de estrellas solo PUBLICADAS | `./gradlew :servicios:publicidad:integrationTest` | PASS · CU140TiendaTest 5/0, CU140RechazosTest 9/0 |
| L1.S2.M2 | `CU140ExplorarLaTienda`: valida orden (01), precios (02), `q` (04) y cursor (05) antes de consultar; categoría (03) contra el catálogo | ídem | PASS · repositorio vigilado: 0 consultas en cada rechazo |
| L1.S2.M3 | `listarCatalogoDeAliados` sin la rama 501; 400 con su código; sin filtros nuevos responde como 1.1.0 por CU-138 | `./gradlew :servicios:publicidad:webTest` | PASS · CatalogoDeAliadosWebTest 10/0, TiendaWebTest 9/0, CU138 7/0 |
| L1.S2.M4 | 45 ofertas con el mismo precio y fecha: 3 páginas (20/20/5) sin repetir ni perder, en los 4 órdenes | integrationTest | PASS · mutante «sin desempate por id» MUERE |
| L1.S2.M5 | EXPLAIN: `Bitmap Index Scan on ix_pieza_creativa_busqueda` e `ix_socio_comercial_busqueda` | `psql -f explain_run*.sql` | PASS · `evidencia/l1-s2-m5-explain-busqueda.txt` |
| L1.S3.M1 | `listarCategoriasDeLaTienda`: solo activas, por `orden` | integrationTest + webTest | PASS |
| L1.S3.M2 | `verPerfilDeSocio`: respuesta mínima + ventas (ENTREGA_CONFIRMADA/PAGADA), plazo promedio, calificación del socio, categoría principal, activas | integrationTest + webTest | PASS · gherkin «ventasConfirmadas 2, promedio 4.0» |
| L1.S3.M3 | `listarCatalogoDelSocio`: catálogo con socio fijado; 404 igual para suspendido, postulado e inexistente | integrationTest + webTest | PASS |
| L1.S4.M1 | Semilla de demo 21: `categoria_id` por código + descripción SINTÉTICA, con `actualizar` (bases ya sembradas) | `bash despliegue/ensayos/catalogo_aliados_test.sh` ×2 | PASS · corrida 2 «cambios: 0» · `evidencia/l1-s4-semilla-demo-dos-corridas.txt` |
| L1.S4.M2 | 4 ejemplos del simulado (ok, vacío, adverso/límite, rechazo) válidos contra 1.3.0 | `python3 -I validar_ejemplos.py …` | PASS 15/15; control negativo FALLA · `evidencia/l1-s4-m2-simulado-contra-esquema.txt` |
| L1.S4.M3 | Ensayo de TEST: reporta `con_categoria_demo` y `socios_con_descripcion_demo` | `bash -n` + 2 corridas | PASS |
| L1.S5.M2 | PR #616 a dev con CI verde (12 success, 6 skipped condicionales, 0 failure) | `gh api …/commits/c6250e1ed/check-runs` | PASS · `evidencia/l1-s5-m2-ci.txt` |
| L1.S5.M1 | DoD de L1: sin deriva, `aplicar.sql` EXIT=0, gradle test/webTest/integrationTest/testBarrido, 3 verificadores, semillas, disjunción | ver Evidencia | PASS en su momento (33 archivos, 0 fuera). **Superado por R1-2:** sobre el head actual son 53 archivos y 2 fuera de la lista (`CU140DesempatesTest`, `CU140PerfilDelSocioTest`, desvío R0 declarado) · `evidencia/r1-disjuncion-archivos.txt` |

| L1.S6.M1 | R0-2: el cursor reusado con otro `q`, `categoria`, `precioMax`, `entregaMaxDias` o `calificacionMin` → AP-CU140-05; `huellaDe` distingue sus 7 posiciones | `integrationTest --tests '*CU140*'` + `test --tests '*CursorDelCatalogoTest'` | PASS · M3, M6 y M11 MUEREN · `evidencia/r0-mutantes.txt`, `r0-mutantes-head-integrado.txt` |
| L1.S6.M2 | R0-3: MEJOR_CALIFICADOS desempata por cantidad de reseñas a través del corte de página (`CU140DesempatesTest`) | ídem | PASS · M2 MUERE |
| L1.S6.M3 | R0-4: `publicacionesActivas` y la categoría principal ignoran vencida, futura y pieza PENDIENTE (`CU140PerfilDelSocioTest`) | ídem | PASS · M5 MUERE |
| L1.S6.M4 | R0-5: con `SET LOCAL ROLE svc_publicidad` y otra persona mirando, el perfil cuenta 2 ventas ajenas (prueba `rls:`) | ídem | PASS · M4 MUERE |
| L1.S6.M5 | R0-6: categoría principal empatada → menor `orden` del carrusel | ídem | PASS · M8 MUERE |
| L1.S6.M6 | R0-7: el plazo usa la PRIMERA `ENTREGA` (dos operaciones a 1 y 3 días → «1.0») | ídem | PASS · M9 MUERE |
| L1.S6.M7 | R0-8: la demo no exige la semilla 27 (#622): sin ella AVISO y 5 ofertas sin categoría declaradas; con ella 5/5; si los códigos existen y una queda sin categoría, el ensayo sale con EXIT=6 | `catalogo_aliados_test.sh` ×6 en PG16 | PASS · `evidencia/r0-semilla-demo-sin-27.txt` |
| L1.S6.M8 | R0-1: merge de #613 (limpio) y de `dev` (10 conflictos, todos derivados: catálogo y metadata regenerados con sus generadores; cifra de tablas 374→375 según `verificar_boveda`) | `generar_ddl`/`generar_semillas`/`catalogo_de_datos --escribir`/`generar_catalogo_operaciones`/`generar_postman`/`generar_compose`/`generar_gateway --verificar` | PASS · sin diff tras regenerar; ejemplos del simulado válidos contra 1.4.0 (`r0-simulado-contra-1.4.0.txt`) |
| L1.S6.M10 | PR #616 MERGEABLE (clean) y CI de GitHub verde sobre `f903f930e`: 12 success, 6 skipped, 0 failure | `gh api …/pulls/616` + `…/check-runs` | PASS tras re-ejecutar «Los cinco corredores» · `evidencia/r0-ci.txt`, `r0-ci-1-cinco-corredores.txt` |
| L1.S6.M9 | DoD sobre el head integrado `f0948577a` | gradle 3 suites + testBarrido + 4 verificadores + aplicar + semillas ×2 | PASS · test 40/0, webTest 49/0, integrationTest 102/0 · `r0-dod-*.txt` |
| L1.S7.M1 | R1-1: `soloLoVigente` carga DOS ofertas de cada clase excluida (vencida, futura, pieza PENDIENTE) en TECNOLOGIA; si `CATEGORIA_PRINCIPAL` pierde cualquiera de sus tres condiciones, TECNOLOGIA (2) le gana a ALMACEN (1) | `python3 -I evidencia/r1-mutantes.py . suite` y `. completo` | PASS · base 191/0; **M5b, M5c y M5d MUEREN** en `CU140PerfilDelSocioTest.soloLoVigente` · `evidencia/r1-mutantes.txt` |
| L1.S7.M2 | R1-2: disjunción re-corrida sobre el head: 53 archivos, 2 fuera de la lista (`CU140DesempatesTest`, `CU140PerfilDelSocioTest`, desvío R0 declarado; solo existen en esta rama) | `git log --no-merges --name-only HEAD ^origin/dev` contra `archivos L1` | PASS · `evidencia/r1-disjuncion-archivos.txt`; la de R0 quedó marcada como superada |
| L1.S7.M3 | `git merge origin/dev` (@ `8a2643b8b`, ya con #613 y #609) sin conflictos; DoD sobre el head integrado | 3 suites gradle + generadores + 4 verificadores + testBarrido | PASS · test 40/0 · webTest 49/0 · integrationTest 102/0; generadores sin diff, `git status` limpio · `evidencia/r1-dod-gradle.txt`, `r1-dod-generadores-y-verificadores.txt` |
| L1.S7.M4 | PR #616 (base `dev`) MERGEABLE/clean y CI de GitHub verde sobre `cbfbe091c`: 12 success, 6 skipped, 0 failure | `gh api …/check-runs` + `…/pulls/616` | PASS · `evidencia/r1-ci.txt` |

## A medias

ninguna

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| — | ninguna | El merge no es de este lote: lo hace la mergeadora tras la revisora ultra estricta. |

## Evidencia

Índice de `evidencia/` (salidas literales):

| Archivo | Qué demuestra |
|---|---|
| `r1-mutantes.py` / `r1-mutantes.txt` | R1-1: M5b (sin `vigente_hasta`), M5c (sin `vigente_desde`) y M5d (sin `APROBADA`) en `CATEGORIA_PRINCIPAL`, cada uno contra la prueba dirigida y contra las tres suites completas (191 tests): los tres MUEREN; el fuente queda restaurado |
| `r1-disjuncion-archivos.txt` | R1-2: 53 archivos tocados por L1, 2 fuera de la lista, declarados |
| `r1-ci.txt` | CI de GitHub del head `cbfbe091c` en verde y PR MERGEABLE/clean contra `dev` |
| `r1-dod-gradle.txt` | spotlessCheck + test 40/0 + webTest 49/0 + integrationTest 102/0 sobre el head con `dev` mergeada |
| `r1-dod-generadores-y-verificadores.txt` | `generar_ddl`, `catalogo_de_datos --escribir`, `inyectar_metadata` sin diff; 4 verificadores EXIT=0; testBarrido EXIT=0 (1.ª corrida en rojo por ENVIRONMENT: faltó exportar `BD_URL_ADMIN`, clasificado y re-corrido) |
| `l1-s5-m1-deriva-y-aplicar.txt` | `generar_ddl.py` sin diff en `sql/` (salvo el dev 21 de la lista) y `aplicar.sql` EXIT=0 en PostgreSQL 16 |
| `l1-s5-m1-gradle.txt` | spotless + test 39/0 + webTest 49/0 + integrationTest 97/0 + testBarrido 2/0, clases dirigidas y los dos mutantes muertos |
| `l1-s5-m1-verificadores.txt` | `verificar_pruebas_web` (23 divergencias antes y después: L1 no agrega), `verificar_criterios` (CU-140 verificado), `verificar_boveda` TODO OK, semillas solo dev 21 |
| `l1-s2-m5-explain-busqueda.txt` | Plan con los dos índices trigram (volumen sintético declarado) |
| `l1-s3-m2-rls-ventas-comoSistema.txt` | Con el rol `svc_publicidad`: ventas visibles 0 como PARTICIPANTE, 2 con `Datos.comoSistema` |
| `l1-s4-semilla-demo-dos-corridas.txt` | Semilla 21 sobre base vieja → asigna 5 categorías y 3 descripciones; 2.ª corrida «cambios: 0» |
| `l1-s4-m2-simulado-contra-esquema.txt` | Ejemplos válidos contra `publicidad.yaml` 1.3.0 y el control negativo |
| `l1-disjuncion-archivos.txt` | Todo archivo tocado está en «archivos L1» |
| `l1-ci-1-seguridad-sql-concatenado.txt` | Rojo de CI reproducido, arreglado, y los 7 verificadores + gradle en verde después |
| `l1-s5-m2-ci.txt` | Check-runs del PR sobre `c6250e1ed`: 0 failure |
| `r0-pruebas-nuevas-real.txt` | Las pruebas nuevas de R0 en verde contra el código real, antes de los mutantes |
| `r0-mutantes.txt` / `r0-mutantes.py` | M2, M3, M4, M5, M6, M8, M9 y M11 aplicados de a uno: los 8 MUEREN (antes del merge) |
| `r0-mutantes-head-integrado.txt` | La misma corrida sobre el head con #613 y `dev`: los 8 MUEREN |
| `r0-semilla-demo-sin-27.txt` | Ensayo de la demo sin la 27 (AVISO, idempotente), con la 27 (5/5, idempotente) y con un mutante (EXIT=6) |
| `r0-simulado-contra-1.4.0.txt` | Los 4 ejemplos de L1 válidos contra `publicidad.yaml` 1.4.0 |
| `r0-dod-esquema-y-deriva.txt` · `r0-dod-semillas.txt` | Sin deriva, `aplicar.sql` EXIT=0, semillas base+dev dos veces EXIT=0 sobre el head integrado |
| `r0-dod-gradle.txt` · `r0-dod-verificadores.txt` | 3 suites + testBarrido y `verificar_boveda`/`criterios`/`pruebas_web`/`seguridad` EXIT=0 sobre el head integrado |
| `r0-ci.txt` · `r0-ci-1-cinco-corredores.txt` | CI verde sobre `f903f930e`; el rojo intermitente de `nucleo-financiero`, su clasificación y las 6 corridas locales en verde |
| `l1-ci-2-salidas-sensibles.txt` | Segundo rojo de CI (barrido de salidas sensibles), arreglado; spotless/testBarrido/erroresCatalogo del monorepo y cobertura del servicio sobre el piso |

```text
# R0, head integrado f0948577a (L1 + #613 @ e3a663707 + dev @ deb486156)
$ ./gradlew :servicios:publicidad:spotlessApply :servicios:publicidad:test :servicios:publicidad:webTest :servicios:publicidad:integrationTest --continue --no-daemon
BUILD SUCCESSFUL in 1m 10s
EXIT=0
test: tests 40 · fallas 0 · errores 0 · omitidas 0
webTest: tests 49 · fallas 0 · errores 0 · omitidas 0
integrationTest: tests 102 · fallas 0 · errores 0 · omitidas 0
$ ./gradlew testBarrido --no-daemon
BUILD SUCCESSFUL in 1m 36s
$ python3 -I scripts/verificar_boveda.py          → TODO OK, EXIT=0 (375 tablas · 349 entidades · 211 restricciones)
$ python3 scripts/verificar_criterios.py --servicio publicidad → Sin divergencias, EXIT=0
$ python3 scripts/verificar_pruebas_web.py         → 47/47 con matriz, fuera de contrato 23, EXIT=0
$ python3 scripts/verificar_seguridad.py           → TODO OK · 12 aviso(s), EXIT=0
```

```text
# Antes del R0 (head c6250e1ed)
$ ./gradlew :servicios:publicidad:spotlessApply :servicios:publicidad:test :servicios:publicidad:webTest :servicios:publicidad:integrationTest --no-daemon
BUILD SUCCESSFUL in 59s
test             tests=39 skipped=0 failures+errors=0
webTest          tests=49 skipped=0 failures+errors=0
integrationTest  tests=97 skipped=0 failures+errors=0
$ ./gradlew :servicios:publicidad:testBarrido --no-daemon
BUILD SUCCESSFUL in 14s
```

## No cubierto

- **R1**: sobre el head nuevo solo se re-corrieron los mutantes de `CATEGORIA_PRINCIPAL` (M5b, M5c, M5d); los otros 15
  de la tabla de R1-616 no se volvieron a correr (la única línea de código cambiada en R1 es la prueba `soloLoVigente`).
- **R1**: agregar las dos clases nuevas al bloque «archivos L1» de `LOTES-OLA-1.md` es de la orquestadora (archivo
  fuera del lote); L1 lo deja declarado como desvío.
- **HTTP real contra TEST**: los endpoints no se ejercitaron desplegados. La web se probó con MockMvc y el caso de
  uso doblado (los 400 AP-CU140-0x de la web vienen de un doble que lanza `FiltroInvalido`; la validación real la
  prueban CU140RechazosTest contra PostgreSQL real).
- **RLS en las pruebas de integración**: desde R0 la cubre `CU140PerfilDelSocioTest` (prueba `rls:`, `SET LOCAL ROLE
  svc_publicidad`) solo para `perfil`; el resto de las pruebas de CU-140 sigue conectando como dueño.
- **Mutantes**: se corrieron contra las pruebas `*CU140*` (y `CursorDelCatalogoTest`), no contra las tres suites
  completas; muerto en la dirigida implica muerto en la completa, al revés no se afirma nada.
- **La demo con la semilla 27 en TEST**: hasta que #622 entre, las 5 ofertas demo se ven sin categoría en dev/TEST.
- **Semilla en TEST**: el ensayo `catalogo_aliados_test.sh` corrió contra una base desechable local
  (`OMITIR_GUARDA_DE_PERFIL=1`), no contra el servidor de TEST.
- `ix_publicacion_comercial_categoria_catalogo` no aparece en los planes de la evidencia (con 5 ofertas de demo el
  planificador usa `ix_publicacion_comercial_catalogo`); no se midió con volumen de publicaciones.
- La búsqueda por nombre de categoría hace `Seq Scan` sobre `categoria_comercial` (14 filas, sin índice de texto):
  no hay índice para eso en el esquema y con ese tamaño no hace falta.
- La app (L3) no consumió todavía estas rutas.
- **CI del último commit** (solo `docs/`: PLAN, REPORTE y `r1-ci.txt`): no se esperó; la CI verde citada es la de `cbfbe091c`, el último commit con código.

## Desvíos del plan

- R1-1: el veredicto proponía duplicar solo la oferta vencida. Se duplicaron las tres clases excluidas: con una sola
  futura o una sola PENDIENTE, los mutantes hermanos M5c y M5d también empataban 1 a 1 y sobrevivían por el desempate.
- `testBarrido` (300 líneas) falló tras la primera corrida verde: `CU140ExplorarLaTienda` 328 y `CU140TiendaTest`
  464 líneas. Clase: PRODUCT_BUG propio. Se repartió dentro de la lista L1 y se re-ejecutó todo el DoD (los números de
  arriba son de después del reparto; integrationTest bajó de 98 a 97 porque el escenario gherkin «orden=PRECIO» se
  fusionó con la prueba vigilada de CU140RechazosTest).
- CI del PR sobre `8e197df80`: «Bóveda, seguridad, carriles y despliegue coherentes» falló por `verificar_seguridad.py`
  (prohibición 2, SQL concatenado) en `PerfilDeSocioRepositorio` y `FixturaDeLaTienda`. Concatenaba solo constantes,
  pero el gate es por patrón: PRODUCT_BUG propio, se reescribió con SQL completo en constantes y se re-verificó
  (`evidencia/l1-ci-1-seguridad-sql-concatenado.txt`). No se corrió `verificar_seguridad.py` antes del primer push:
  no está en la lista del DoD de L1 y debió agregarse.
- Mismo CI: `:plataforma:comun-pruebas:testBarrido` (SalidasSensiblesBarridoTest) marcó «claves» en el mensaje de
  una excepción de `CursorDelCatalogo` (son las columnas del cursor, no credenciales; el barrido es por palabra).
  Se reescribió el mensaje y se corrieron local los pasos del job (`spotlessCheck`, `testBarrido`, `erroresCatalogo`
  del monorepo) y la cobertura del servicio (`evidencia/l1-ci-2-salidas-sensibles.txt`).
- R0: dos clases de prueba NUEVAS fuera de la lista «archivos L1» (`CU140PerfilDelSocioTest`, `CU140DesempatesTest`),
  porque `CU140TiendaTest` (295) y `FixturaDeLaTienda` (291) están en el tope de 300 líneas; son exclusivas de L1.
- R0, hallazgo 8: el plan decía «la demo trae sus 3 categorías sintéticas». `generar_semillas.py` lo rechaza
  (`colisión: 'categoria_comercial' la escriben mínimos y dev`) y la regla 97.4.6 prohíbe el catálogo paralelo: se hizo
  la otra variante del veredicto (el ensayo detecta el NULL silencioso y avisa sin la 27).
- R0, hallazgo 1: `generar_boveda.py` sobre el merge (y sobre `origin/dev` limpio) reescribe 105 archivos de
  `docs/Modelos` y deja `verificar_boveda` con 3 FALLAS; `dev` tal cual da TODO OK. Ningún archivo de la bóveda
  generada estaba en conflicto, así que esa salida se descartó y no se commiteó. Las cifras de tablas de `README.md`
  y 7 planes no tienen generador: se pusieron en la que calcula `verificar_boveda.py` (375).
- R0: la CI se re-ejecutó una vez (solo el job fallido), con el fallo clasificado y registrado antes; no se tocó ninguna prueba.
- R0: `dev` avanzó a `208e8bea8` (#626, Kong) después del merge; el PR sigue MERGEABLE/clean y no se volvió a mergear.
- R0: #613 ya tenía «LISTO PARA R1» (`e3a663707`, 07:19 UTC) al arrancar; no hubo espera.
- `PublicidadController` (en la lista) no se tocó: no hizo falta.
- Se usaron, además, `CU138CatalogoDeAliadosTest` (en la lista) para las dos pruebas de compatibilidad 1.1.0 ↔ CU-140.

## Riesgos residuales

- **`Datos.comoSistema` en el perfil** (`CU140ExplorarLaTienda.perfil`): levanta el rol de sistema solo alrededor
  de `PerfilDeSocioRepositorio.ventas`, una consulta que devuelve tres números (conteo, conteo con entrega, segundos).
  Si alguien agrega columnas por fila a esa consulta, filtraría compras ajenas: el javadoc lo advierte.
- **Base sembrada con `app.dev_sembrado = 'si'`**: el orquestador de dev saltea los bloques de la semilla; una base de
  dev ya sembrada por `sembrar_dev.sql` no recibe `categoria_id` hasta que se resiembre o se corra el ensayo (que no
  usa esa marca). Es el comportamiento del generador, no de L1.
- **`categoria_id` sigue NULL** en las ofertas reales que no son de demo (expandir, regla 97.3.5): se muestran con
  `categoria: null` y no salen al filtrar por categoría hasta que la Ola 2 la exija.
- `promedio_orden` lo calcula PostgreSQL (`round(numeric, 1)`) y el promedio que se muestra `CalificacionAgregada`
  (HALF_UP): coinciden para positivos (probado 4.25 → 4.3 en las dos), pero son dos implementaciones.

- **`generar_boveda.py` no es idempotente contra `dev`** (deuda de `dev`, no de L1): quien lo corra sobre `dev`
  ve 105 archivos cambiados y `verificar_boveda` en rojo. Dueño: quien mantiene la bóveda en `dev` (kong/kyc, #605).
- **Fallo intermitente de `CU11ServidorRealTest`** (`nucleo-financiero`, fuera de L1): rojo en la CI de `f903f930e`
  (`HTTP/1.1 header parser received no bytes` / `Broken pipe` tras reiniciar el proveedor Python), verde al
  re-ejecutar, verde en `dev` y en 6 corridas locales. No reproducido; hipótesis sin demostrar: el `HttpClient` de la
  prueba reusa una conexión keep-alive al proceso muerto. Dueño: `nucleo-financiero`. No se tocó la prueba.
- **Deuda R0 6–8 cerrada**: no queda deuda registrada de este veredicto.

## Decisiones y ambigüedades

| # | Decisión / supuesto | Confirma |
|---|---|---|
| AMB-L1-1 | El cursor se ata al orden **y** a la huella de los filtros (el contrato lo dice; el CU-140 solo nombra el orden). | Orquestadora / Pablo |
| AMB-L1-2 | `precioMin`/`precioMax` mal formados, `categoria` en minúsculas o `q` > 120 los rechaza la interfaz generada con **AP-VAL-02** (patrones del YAML congelado), no con AP-CU140-02/03/04. Brecha de contrato: si se quiere el código propio, quitar `pattern` de `PrecioMin`/`PrecioMax`/`FiltroCategoria` en `publicidad.yaml` (PR de la orquestadora). L1 igual valida en el caso de uso (doble red). | Orquestadora |
| AMB-L1-3 | Plazo promedio = días entre `compra_a_aliado.creada_en` y la PRIMERA operación `ENTREGA`, sobre compras ENTREGA_CONFIRMADA o PAGADA con esa operación; un decimal HALF_UP. | Pablo |
| AMB-L1-4 | Socio ACTIVO sin nada a la venta → perfil 200 con `publicacionesActivas: 0` (contrato y prompt), no 404 como sugiere CU-140 §5a. | Orquestadora / Pablo |
| AMB-L1-5 | `despuesDeFecha`/`despuesDeId` con un orden distinto de RECIENTES → AP-CU140-05 (el contrato dice que solo valen para RECIENTES). | Orquestadora |
| AMB-L1-6 | Sin la semilla 27 (#622 en borrador) la demo publica sus 5 ofertas **sin categoría** en vez de crear un catálogo propio o fallar; el ensayo lo avisa. Cuando #622 entre, la resiembra las asigna. | Pablo (D7, junto con #622) |
| D-L1-1 | Sin filtros nuevos (y orden por omisión) el pedido sigue por CU-138; con cualquiera, por CU-140. Las dos rutas devuelven la misma fila (probado) y el `proximoCursor` de 1.1.0 sigue por CU-140 (probado). | — |
| D-L1-2 | `listarCatalogoDeAliados` devuelve `proximoFecha`/`proximoId` solo en RECIENTES; `proximoCursor` en todos los órdenes. | — |
| D-L1-3 | Los ejemplos del simulado se escribieron a mano y se validaron con jsonschema Draft 2020-12; el CI los vuelve a validar con AJV (`ejemplos-contra-esquema.spec.ts`). | — |

Datos: todo lo pegado es sintético (ids `c47a0000-`/`e1000000-`, documentos `DEMO-ALIADO-`/`NIT-VOL-`/`NIT-TIENDA-`,
correos `.invalid`). Ningún dato de personas.

## R2 (#616) — hallazgo 1: conflicto con dev

- Merge `origin/dev` (4a2d3daeb), nunca rebase. Los 4 ejemplos de `packages/simulado/ejemplos/publicidad/` se tomaron de dev (generados por 53544d013) y se re-corrió el generador (`contratos-a-json` + `generar-ejemplos` + `inyectar-ejemplos`): 0 creados, 0 reescritos, 440 conservados, sin diff residual.
- Sobre el merge, contra PostgreSQL 16 real con `sql/aplicar.sql` (EXIT=0): `:servicios:publicidad:spotlessCheck test webTest integrationTest` EXIT=0; test 40/0/0/0, webTest 49/0/0/0, integrationTest 102/0/0/0.
- CI del head 4a2d3daeb: todos los jobs no omitidos en success (incluido «Los cinco corredores»).
- No cubierto: HTTP real y Kong contra TEST.

## R3 (#616) — hallazgo 1: ejemplos del simulado de L1 descartados

- **Por qué R2 no alcanzaba:** el veredicto R2 pedía «tomar la versión de dev» para resolver el conflicto textual; eso borró los 4 ejemplos escritos por L1 y dejó el relleno genérico (promedio 3.4 con cantidad 0, página vacía con cursor, 401 con `AP-CU140-01`). El comentario de INTEGRACIÓN ANTICIPADA pedía lo contrario: se toman los de L1.
- **Arreglo:** `git checkout 4938b1a02 -- packages/simulado/ejemplos/publicidad/{listarCatalogoDeAliados,listarCatalogoDelSocio,listarCategoriasDeLaTienda,verPerfilDeSocio}.json`, luego `git merge origin/dev` (limpio; dev no volvió a tocar esos 4 archivos).
- **Causa raíz adicional:** `generar-ejemplos.mjs` (`alinearRechazo`, venido de dev) reescribía el 404 sin cuerpo de `verPerfilDeSocio` con `AP-CU140-01 «Orden no admitido»` en cada corrida. Ahora no toca un rechazo `null` cuyo estado el contrato declara sin contenido, y `catalogo-de-errores.spec.ts` solo admite rechazos sin cuerpo bajo esa misma condición (y 4xx); un rechazo con cuerpo sigue exigiendo código del catálogo. No se debilita la exigencia: se acota a lo que el contrato declara.
- **Evidencia:** `validar_ejemplos` (contrato 1.5.0) 15/15 OK, fallas 0; `yarn workspace @aportaya/simulado build` → «0 creados · 0 borrados · 0 reescritos por retiro · 484 conservados · 0 rechazos alineados», `git status` sin diff en ejemplos; vitest simulado 525/525.
- **Gradle** sobre PG16 real con `sql/aplicar.sql` EXIT=0: `:servicios:publicidad:spotlessCheck test webTest integrationTest` EXIT=0; test 40/0/0/0, webTest 58/0/0/0 (incluye los de `SociosController` traídos de dev), integrationTest 102/0/0/0.
- **Nota:** `generar_boveda.py` sobre este árbol regenera ~110 notas de `docs/Modelos` que ya difieren en `origin/dev` (deriva previa de dev, no de este PR; la rama no toca `docs/Modelos`); no se incluyó. `verificar_boveda.py` y `verificar_seguridad.py`: TODO OK.
- **No cubierto:** HTTP real y Kong contra TEST; consumo del simulado desde `apps/movil` (no tocada).
