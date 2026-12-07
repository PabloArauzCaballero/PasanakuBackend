# Plan — MKT Ola 1 · L1: búsqueda, filtros y página del socio

- Fecha: 2026-12-05 · Repo: PasanakuBackend · Rama: `claude/mkt-ola1-L1-tienda` (base `origin/claude/marketplace-ola1-plan`, PR #613 sin mergear)
- Predecesor: orquestadora de la Ola 1 (contrato `publicidad.yaml` 1.3.0, CU-140, esquema y semilla de categorías)
- Resultado observable: un participante con sesión pide `GET /publicidad/catalogo?q=cafe&orden=PRECIO_ASC…`,
  `GET /publicidad/categorias`, `GET /publicidad/socios/{id}` y `GET /publicidad/socios/{id}/catalogo` y recibe
  datos filtrados, ordenados por lista blanca, paginados sin repetir ni perder filas, con la calificación agregada
  de reseñas PUBLICADAS, y nunca un dato de contacto o documento del socio.
- Kill-test: `q=cafe` no encuentra «Café de Caranavi», u `orden=PRECIO` no da 400 `AP-CU140-01`, o 45 filas con el
  mismo precio repiten una fila entre páginas.

## Alcance
- IN: exactamente la lista «archivos L1» de `LOTES-OLA-1.md` (rutas web de la tienda, CU-140, CU-138 extendido,
  `OrdenDelCatalogo`, `CursorDelCatalogo`, los tres repositorios, sus pruebas, la semilla de demo 21, el ensayo
  `catalogo_aliados_test.sh` y los cuatro ejemplos del simulado) y esta carpeta `L1/`.
- OUT: `publicidad.yaml`, `clientes/`, `docs/entidades/**`, `docs/CasosDeUso/**`, `scripts/**`, `sql/**` salvo
  `sql/61_dev/21-catalogo-aliados-demo.sql`, `CalificacionAgregada`, `RutasDeComprasAAliados`, reseñas/sugerencias
  (L2), app (L3), íconos (L4), el `PLAN.md` compartido.
- Ambigüedades registradas:
  - AMB-L1-1: el contrato dice que el cursor queda «atado al orden **y a los filtros**»; el CU-140 dice «al orden».
    Supuesto: se ata a los dos (orden + huella de filtros), porque es lo más estricto y cumple ambos textos.
    Confirma: orquestadora / Pablo.
  - AMB-L1-2: `precioMin`, `categoria`, `q` y `limite` tienen `pattern`/`maxLength` en el contrato; si la interfaz
    generada los valida antes del caso de uso, un precio mal formado sale `AP-VAL-02` y no `AP-CU140-02`.
    Supuesto: se respeta lo que valida el contrato generado (no se toca el YAML congelado) y se registra la brecha.
    Confirma: orquestadora.
  - AMB-L1-3: «plazo de entrega promedio» = promedio de días entre `compra_a_aliado.creada_en` y la primera
    operación `ENTREGA` de `compra_a_aliado_operacion`, sobre compras ENTREGA_CONFIRMADA o PAGADA (prompt L1).

## H1 — L1: la tienda filtra, busca y muestra al socio
**CA:** Dado el catálogo sembrado, cuando un participante busca, filtra, ordena y abre la página de un socio,
entonces recibe exactamente lo que el contrato 1.3.0 y el CU-140 prometen, y los rechazos con su código.
**DoD:** los comandos de «DoD» de L1 en `LOTES-OLA-1.md` con salida literal en `L1/evidencia/` + PR a dev con CI verde.
**Estado:** HECHO (lote) — arreglos R0 en H1.S6, PR #616 con CI verde y MERGEABLE; espera R1, sin merge

### H1.S1 — Átomos de dominio (orden y cursor)
**CA:** el orden se elige de una lista blanca y el cursor es opaco y atado al orden/filtros.
**DoD:** `./gradlew :servicios:publicidad:test --tests '*OrdenDelCatalogoTest' --tests '*CursorDelCatalogoTest'` verde.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| L1.S1.M1 | `OrdenDelCatalogo` (lista blanca, null→RECIENTES, otro→AP-CU140-01) | `PRECIO` → error 01; `PRECIO_ASC` → orden | `gradle test --tests '*OrdenDelCatalogoTest'` → PASS | HECHO — `evidencia/l1-s5-m1-gradle.txt` (OrdenDelCatalogoTest 9/0) |
| L1.S1.M2 | `CursorDelCatalogo` (base64url, versión, orden, huella, claves) | otro orden / mal formado / >200 → AP-CU140-05 | `gradle test --tests '*CursorDelCatalogoTest'` → PASS | HECHO — `evidencia/l1-s5-m1-gradle.txt` (CursorDelCatalogoTest 11/0) |

### H1.S2 — Búsqueda y filtros (= H1.S2.M2 y H1.S2.M3 del PLAN compartido)
**CA:** `q` normalizado con la expresión del índice, filtros, orden y paginación estable; códigos AP-CU140-01..05.
**DoD:** webTest + integrationTest dirigidos verdes; EXPLAIN con los índices de búsqueda.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| L1.S2.M1 | `CatalogoDeAliadosRepositorio.buscar` con filtros, `q` (subconsultas sobre la expresión indexada, `%`/`_` escapados), keyset por orden, categoría y agregado | `q=cafe` y `q=CAFÉ` encuentran «Café de Caranavi» | `gradle integrationTest --tests '*CU140TiendaTest'` → PASS | HECHO — `evidencia/l1-s5-m1-gradle.txt` (CU140TiendaTest 5/0, CU140RechazosTest 9/0, mutantes muertos) |
| L1.S2.M2 | `CU140ExplorarLaTienda.pagina`: valida orden, precios, `q`, categoría y cursor antes de consultar | cada AP-CU140-0x con su caso | `gradle integrationTest --tests '*CU140RechazosTest'` → PASS | HECHO — `evidencia/l1-s5-m1-gradle.txt` (CU140RechazosTest 9/0, repositorio vigilado: 0 consultas) |
| L1.S2.M3 | `RutasDeLaTienda.listarCatalogoDeAliados` sin la rama 501, 400 con su código, compatibilidad 1.1.0 | sin filtros responde como 1.1.0 | `gradle webTest --tests '*CatalogoDeAliadosWebTest' --tests '*TiendaWebTest'` + `--tests '*CU138CatalogoDeAliadosTest'` → PASS | HECHO — `evidencia/l1-s5-m1-gradle.txt` (CatalogoDeAliadosWebTest 10/0, TiendaWebTest 9/0, CU138 7/0) |
| L1.S2.M4 | Paginación de 45 filas con el mismo precio en los 4 órdenes | 3 páginas sin repetir ni perder | `gradle integrationTest --tests '*CU140TiendaTest'` → PASS | HECHO — `evidencia/l1-s5-m1-gradle.txt` (cuadre: 45 ofertas … 20/20/5 en los 4 órdenes) |
| L1.S2.M5 | EXPLAIN de la consulta con `q` usando `ix_pieza_creativa_busqueda` / `ix_socio_comercial_busqueda` | el plan nombra los índices | `psql … EXPLAIN` pegado en `evidencia/` | HECHO — `evidencia/l1-s2-m5-explain-busqueda.txt` (ix_pieza_creativa_busqueda e ix_socio_comercial_busqueda) |

### H1.S3 — Categorías y página del socio (= H1.S3.M2 y H1.S3.M3)
**CA:** categorías activas por orden; perfil mínimo con estadísticas; catálogo del socio; 404 igual para suspendido o inexistente.
**DoD:** webTest + integrationTest verdes.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| L1.S3.M1 | `CategoriasDeLaTiendaRepositorio` + `listarCategoriasDeLaTienda` | solo activas, por `orden` | `gradle integrationTest --tests '*CU140TiendaTest'` + webTest → PASS | HECHO — `evidencia/l1-s5-m1-gradle.txt` (rechaza R-PUB-09 … categoría inactiva; TiendaWebTest) |
| L1.S3.M2 | `PerfilDeSocioRepositorio` + `verPerfilDeSocio` (ventas, plazo, calificación del socio, categoría principal, activas) | 2 ventas + 1 reseña de 4 → ventas 2, promedio 4.0, sin contacto | `gradle integrationTest --tests '*CU140TiendaTest'` → PASS | HECHO — `evidencia/l1-s5-m1-gradle.txt` + `evidencia/l1-s3-m2-rls-ventas-comoSistema.txt` |
| L1.S3.M3 | `listarCatalogoDelSocio` = catálogo con socio fijado; 404 si no ACTIVO | suspendido → 404 | `gradle webTest --tests '*TiendaWebTest'` → PASS | HECHO — `evidencia/l1-s5-m1-gradle.txt` (TiendaWebTest 404 igual; gherkin «socio SUSPENDIDO») |

### H1.S4 — Semilla de demo, simulado y ensayo
**CA:** las publicaciones de demo tienen categoría (datos SINTÉTICOS), el SQL de dev se regenera solo en los archivos 21, los ejemplos del simulado son válidos.
**DoD:** `python3 scripts/generar_semillas.py && git status --short -- sql/ despliegue/` → solo archivos 21; ejemplos validados contra el esquema.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| L1.S4.M1 | `21-catalogo-aliados-demo.json`: `categoria` por código en cada publicación | el SQL generado asigna `categoria_id` | `generar_semillas.py` + aplicar en PG real EXIT=0 | HECHO — `evidencia/l1-s4-semilla-demo-dos-corridas.txt` (corrida 2: «cambios: 0») |
| L1.S4.M2 | Ejemplos del simulado de las 4 operaciones | validan contra el esquema 1.3.0 | script de validación jsonschema → OK | HECHO — `evidencia/l1-s4-m2-simulado-contra-esquema.txt` (15 OK, control negativo FALLA) |
| L1.S4.M3 | `despliegue/ensayos/catalogo_aliados_test.sh` cubre `q` y categorías | `bash -n` OK y casos nuevos | `bash -n` EXIT=0 | HECHO — `evidencia/l1-s4-semilla-demo-dos-corridas.txt` (`bash -n` EXIT=0 y dos corridas reales) |

### H1.S5 — Gates y entrega
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| L1.S5.M1 | DoD completo de L1 (deriva, aplicar, gradle test/webTest/integrationTest, verificadores) | todo EXIT=0 | comandos de LOTES-OLA-1 → salidas en `evidencia/` | HECHO — `evidencia/l1-s5-m1-*.txt` + `evidencia/l1-disjuncion-archivos.txt` (superada en R1 por `r1-disjuncion-archivos.txt`: 2 fuera, declaradas) |
| L1.S5.M2 | PR a dev con CI verde, sin merge | CI sin rojos reales | `gh api …/check-runs` pegado | HECHO — PR #616, CI verde en `c6250e1ed` · `evidencia/l1-s5-m2-ci.txt` |

### H1.S6 — Arreglos del veredicto R0 (FAIL) del PR #616
**CA:** cada promesa del contrato que R0 encontró sin protección tiene una prueba que se pone roja ante su mutante;
la semilla de demo no depende de la semilla 27 (#622, draft); el PR integra #613 (LISTO PARA R1) y `dev` sin conflictos.
**DoD:** por microtarea, la prueba nueva verde con el código real y ROJA con su mutante (salida literal en
`evidencia/r0-*.txt`); al final `:servicios:publicidad:test webTest integrationTest` verdes, `verificar_boveda`,
`verificar_criterios --servicio publicidad`, `verificar_pruebas_web` EXIT=0, PR #616 MERGEABLE y CI verde sobre el head nuevo.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| L1.S6.M1 | R0-2: el cursor reusado con otro `q`, `categoria`, `entregaMaxDias`, `calificacionMin` o `precioMax` → AP-CU140-05; `huellaDe` cambia con cada una de las 7 posiciones | M3 y M6 mueren | `gradle test --tests '*CursorDelCatalogoTest'` + `integrationTest --tests '*CU140RechazosTest'` verde; con M3/M6 rojo | HECHO — `evidencia/r0-mutantes.txt` (M3, M6 y M11 mueren) + `r0-pruebas-nuevas-real.txt` |
| L1.S6.M2 | R0-3: MEJOR_CALIFICADOS desempata por cantidad de reseñas, también a través del corte de página | M2 muere | `integrationTest --tests '*CU140DesempatesTest'` verde; con M2 rojo | HECHO — `evidencia/r0-mutantes.txt` (M2 muere en `CU140DesempatesTest`) |
| L1.S6.M3 | R0-4: `publicacionesActivas` y la categoría principal ignoran ofertas vencidas, futuras y con pieza PENDIENTE | M5 muere | `integrationTest --tests '*CU140PerfilDelSocioTest'` verde; con M5 rojo | HECHO — `evidencia/r0-mutantes.txt` (M5 muere en `CU140PerfilDelSocioTest`) |
| L1.S6.M4 | R0-5: con el rol real (`SET LOCAL ROLE svc_publicidad`) el perfil cuenta las ventas de OTRO comprador | M4 muere | `integrationTest --tests '*CU140PerfilDelSocioTest'` verde; con M4 rojo | HECHO — `evidencia/r0-mutantes.txt` (M4 muere en la prueba `rls:`) |
| L1.S6.M5 | R0-6: categoría principal empatada en cantidad → la de menor `orden` del carrusel | M8 muere | `integrationTest --tests '*CU140DesempatesTest'` verde; con M8 rojo | HECHO — `evidencia/r0-mutantes.txt` (M8 muere) |
| L1.S6.M6 | R0-7: el plazo promedio usa la PRIMERA operación ENTREGA (AMB-L1-3) | M9 muere | `integrationTest --tests '*CU140PerfilDelSocioTest'` verde; con M9 rojo | HECHO — `evidencia/r0-mutantes.txt` (M9 muere) |
| L1.S6.M7 | R0-8: la demo NO exige la semilla 27 (sin ella, ofertas sin categoría DECLARADO y el ensayo avisa); con los 3 códigos presentes, el ensayo FALLA si una oferta demo queda sin categoría | sin la 27: AVISO y EXIT=0; con la 27: 5/5; mutante → EXIT≠0 | `generar_semillas.py` + `sembrar.sql`/`sembrar_dev.sql` dos veces en PG16 + consulta `categoria_id IS NULL` = 0 | HECHO — `evidencia/r0-semilla-demo-sin-27.txt` (sin la 27: AVISO y 5 sin categoría, 2.ª corrida «cambios: 0»; con la 27: 5/5; mutante HOGAR_X → EXIT=6) |
| L1.S6.M8 | R0-1: `git merge origin/claude/marketplace-ola1-plan` (#613 @ LISTO PARA R1) y `git merge origin/dev`; generados regenerados con sus generadores; L1 adaptado a `publicidad.yaml` 1.4.0 | sin marcadores de conflicto; `generar_ddl`/`generar_boveda`/clientes sin diff | `git diff --check` + generadores + `git status --porcelain` vacío | HECHO — merge `8e6a6dced` (#613) y `f0948577a` (dev); `evidencia/r0-dod-esquema-y-deriva.txt`, `r0-simulado-contra-1.4.0.txt` |
| L1.S6.M9 | DoD completo sobre el head integrado | todo EXIT=0 | 3 suites gradle + 3 verificadores, salida en `evidencia/r0-dod-*.txt` | HECHO — `evidencia/r0-dod-gradle.txt`, `r0-dod-verificadores.txt`, `r0-dod-semillas.txt`, `r0-mutantes-head-integrado.txt` |
| L1.S6.M10 | PR #616 MERGEABLE y CI de GitHub verde sobre el head nuevo; comentario hallazgo→commit→evidencia | `mergeable: true`, check-runs sin rojos | `gh api …/pulls/616` + `…/check-runs` pegados | HECHO — CI sobre `f903f930e`: 18 check-runs, 12 success, 6 skipped, 0 failure (tras re-ejecutar el job fallido); PR MERGEABLE/clean · `evidencia/r0-ci.txt`, `r0-ci-1-cinco-corredores.txt` |

### H1.S7 — Arreglos del veredicto R1 (FAIL) del PR #616
**CA:** la vigencia, el inicio de vigencia y la moderación de la consulta de la categoría principal tienen cada una
una prueba que se pone roja ante su mutante; la evidencia de disjunción de archivos dice la verdad sobre el head.
**DoD:** `CU140PerfilDelSocioTest` verde con el código real y ROJA con M5b (y con los mutantes hermanos M5c/M5d);
tres suites de publicidad verdes sobre el head con `dev` mergeado; disjunción re-corrida; CI verde; comentario en #616.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| L1.S7.M1 | R1-1: `soloLoVigente` con DOS ofertas de cada clase excluida (vencida, futura, pieza PENDIENTE) en TECNOLOGIA, para que cualquiera que se cuele le gane a ALMACEN (1) | M5b, M5c (sin `vigente_desde`) y M5d (sin `APROBADA`) en `CATEGORIA_PRINCIPAL` mueren | `gradlew :servicios:publicidad:integrationTest --tests '*CU140PerfilDelSocioTest'` verde; con cada mutante EXIT≠0 → `evidencia/r1-mutantes.txt` | HECHO — `evidencia/r1-mutantes.txt`: base 3/0; M5b, M5c y M5d MUEREN en `CU140PerfilDelSocioTest.soloLoVigente` |
| L1.S7.M2 | R1-2: disjunción de archivos re-corrida sobre el head (2 clases fuera de la lista, declaradas) y REPORTE/evidencia corregidos | la evidencia nueva lista los archivos fuera y coincide con el REPORTE | `git log --no-merges --name-only HEAD ^origin/dev` contra `archivos L1` → `evidencia/r1-disjuncion-archivos.txt` | HECHO — 53 archivos, 2 fuera (las dos clases del desvío R0, solo existen en esta rama); `l1-disjuncion-archivos.txt` marcado como superado; agregar las rutas a `LOTES-OLA-1.md` es de la orquestadora (fuera del lote) |
| L1.S7.M3 | Merge de `origin/dev` (#609, #613) y DoD de las tres suites sobre el head integrado | todo EXIT=0, `git status` limpio | 3 suites gradle + generadores sin diff → `evidencia/r1-dod-*.txt` | HECHO — merge `aea1e6a41` (dev @ `8a2643b8b`, sin conflictos); test 40/0 · webTest 49/0 · integrationTest 102/0, EXIT=0; generadores sin diff, `git status` limpio; 4 verificadores EXIT=0; testBarrido EXIT=0 · `evidencia/r1-dod-gradle.txt`, `r1-dod-generadores-y-verificadores.txt` |
| L1.S7.M4 | CI verde sobre el head nuevo y comentario «LISTO PARA R2» en #616 | check-runs sin rojos | `gh api …/check-runs` → `evidencia/r1-ci.txt` | HECHO — CI sobre `cbfbe091c`: 18 check-runs, 12 success, 6 skipped, 0 failure; PR base `dev`, MERGEABLE/clean · `evidencia/r1-ci.txt` |

## Desvíos registrados durante la ejecución
- `testBarrido` (tope de 300 líneas) falló con `CU140ExplorarLaTienda` (328) y `CU140TiendaTest` (464): PRODUCT_BUG
  propio. Se repartió dentro de la lista L1 (claves del cursor y huella a `CursorDelCatalogo`, plazo promedio a
  `PerfilDeSocioRepositorio.Ventas`, categoría a `Filtros`; pruebas de rechazo a `CU140RechazosTest` y de
  compatibilidad 1.1.0 a `CU138CatalogoDeAliadosTest`). Re-verificado después del reparto.
- Arreglos R0 (H1.S6): las pruebas nuevas van en dos clases NUEVAS (`CU140PerfilDelSocioTest`, `CU140DesempatesTest`)
  fuera de la lista «archivos L1» porque `CU140TiendaTest` (295) y `FixturaDeLaTienda` (291) están en el tope de 300
  líneas del barrido; son exclusivas de L1 (prefijo CU140, paquete de publicidad) y no las toca ningún otro lote.
  El merge de #613/dev (R0-1) trae archivos fuera de la lista: no se editan a mano, se regeneran.
- L1.S6.M7: el plan decía «la demo trae sus 3 categorías sintéticas». `generar_semillas.py` lo rechaza («colisión:
  'categoria_comercial' la escriben mínimos y dev. Un catálogo tiene un solo dueño») y la regla 97.4.6 prohíbe el
  catálogo paralelo: se descartó y se hizo la variante del veredicto (el ensayo detecta el NULL silencioso).
- AMB-L1-4 (nueva): el CU-140 §5a dice 404 también si el socio «no tiene nada a la venta»; el contrato 1.3.0 y el
  prompt L1 dicen 404 solo si no existe o no está ACTIVO. Se siguió el contrato: socio ACTIVO sin ofertas → perfil
  con `publicacionesActivas: 0` y página vacía. Confirma: orquestadora / Pablo.

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| L2 toca `RutasDeResenasYSugerencias` (padre de `RutasDeComprasAAliados`) | conflicto en el merge | L1 no lo toca; las rutas de la tienda viven en su archivo |
| La interfaz generada valida patrones antes del CU (AMB-L1-2) | código distinto del CU | brecha registrada, no se toca el YAML |
| Volumen chico → el planificador no usa los índices | EXPLAIN sin índice | EXPLAIN con `enable_seqscan=off` para demostrar que la expresión es la indexada, declarado |
