> **AVANCE: 15 / 15 — 100,0 %.** PR #616 a dev con CI verde en `c6250e1ed`; sin merge (mergeadora tras la revisora).

# Reporte — MKT Ola 1 · L1: búsqueda, filtros y página del socio

- Fecha: 2026-12-05 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mkt-ola1-L1-tienda` (base `origin/claude/marketplace-ola1-plan`, PR #613 sin mergear)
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
| L1.S5.M1 | DoD de L1: sin deriva, `aplicar.sql` EXIT=0, gradle test/webTest/integrationTest/testBarrido, 3 verificadores, semillas, disjunción | ver Evidencia | PASS · 33 archivos, 0 fuera de la lista L1 |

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
| `l1-ci-2-salidas-sensibles.txt` | Segundo rojo de CI (barrido de salidas sensibles), arreglado; spotless/testBarrido/erroresCatalogo del monorepo y cobertura del servicio sobre el piso |

```text
$ ./gradlew :servicios:publicidad:spotlessApply :servicios:publicidad:test :servicios:publicidad:webTest :servicios:publicidad:integrationTest --no-daemon
BUILD SUCCESSFUL in 59s
test             tests=39 skipped=0 failures+errors=0
webTest          tests=49 skipped=0 failures+errors=0
integrationTest  tests=97 skipped=0 failures+errors=0
$ ./gradlew :servicios:publicidad:testBarrido --no-daemon
BUILD SUCCESSFUL in 14s
```

## No cubierto

- **HTTP real contra TEST**: los endpoints no se ejercitaron desplegados. La web se probó con MockMvc y el caso de
  uso doblado (los 400 AP-CU140-0x de la web vienen de un doble que lanza `FiltroInvalido`; la validación real la
  prueban CU140RechazosTest contra PostgreSQL real).
- **RLS en las pruebas de integración**: el contenedor de Testcontainers conecta como dueño (superusuario), que no
  ve la política de `compra_a_aliado`. Que el conteo de ventas necesite `Datos.comoSistema` se demostró aparte, a
  mano, con `SET ROLE svc_publicidad` (`l1-s3-m2-rls-ventas-comoSistema.txt`), no con una prueba automática.
- **Semilla en TEST**: el ensayo `catalogo_aliados_test.sh` corrió contra una base desechable local
  (`OMITIR_GUARDA_DE_PERFIL=1`), no contra el servidor de TEST.
- `ix_publicacion_comercial_categoria_catalogo` no aparece en los planes de la evidencia (con 5 ofertas de demo el
  planificador usa `ix_publicacion_comercial_catalogo`); no se midió con volumen de publicaciones.
- La búsqueda por nombre de categoría hace `Seq Scan` sobre `categoria_comercial` (14 filas, sin índice de texto):
  no hay índice para eso en el esquema y con ese tamaño no hace falta.
- La app (L3) no consumió todavía estas rutas.

## Desvíos del plan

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

## Decisiones y ambigüedades

| # | Decisión / supuesto | Confirma |
|---|---|---|
| AMB-L1-1 | El cursor se ata al orden **y** a la huella de los filtros (el contrato lo dice; el CU-140 solo nombra el orden). | Orquestadora / Pablo |
| AMB-L1-2 | `precioMin`/`precioMax` mal formados, `categoria` en minúsculas o `q` > 120 los rechaza la interfaz generada con **AP-VAL-02** (patrones del YAML congelado), no con AP-CU140-02/03/04. Brecha de contrato: si se quiere el código propio, quitar `pattern` de `PrecioMin`/`PrecioMax`/`FiltroCategoria` en `publicidad.yaml` (PR de la orquestadora). L1 igual valida en el caso de uso (doble red). | Orquestadora |
| AMB-L1-3 | Plazo promedio = días entre `compra_a_aliado.creada_en` y la PRIMERA operación `ENTREGA`, sobre compras ENTREGA_CONFIRMADA o PAGADA con esa operación; un decimal HALF_UP. | Pablo |
| AMB-L1-4 | Socio ACTIVO sin nada a la venta → perfil 200 con `publicacionesActivas: 0` (contrato y prompt), no 404 como sugiere CU-140 §5a. | Orquestadora / Pablo |
| AMB-L1-5 | `despuesDeFecha`/`despuesDeId` con un orden distinto de RECIENTES → AP-CU140-05 (el contrato dice que solo valen para RECIENTES). | Orquestadora |
| D-L1-1 | Sin filtros nuevos (y orden por omisión) el pedido sigue por CU-138; con cualquiera, por CU-140. Las dos rutas devuelven la misma fila (probado) y el `proximoCursor` de 1.1.0 sigue por CU-140 (probado). | — |
| D-L1-2 | `listarCatalogoDeAliados` devuelve `proximoFecha`/`proximoId` solo en RECIENTES; `proximoCursor` en todos los órdenes. | — |
| D-L1-3 | Los ejemplos del simulado se escribieron a mano (no hay `node_modules` en la sesión) y se validaron con jsonschema Draft 2020-12; el CI los vuelve a validar con AJV (`ejemplos-contra-esquema.spec.ts`). | — |

Datos: todo lo pegado es sintético (ids `c47a0000-`/`e1000000-`, documentos `DEMO-ALIADO-`/`NIT-VOL-`/`NIT-TIENDA-`,
correos `.invalid`). Ningún dato de personas.
