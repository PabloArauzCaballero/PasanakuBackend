# Reporte — MKT Ola 1 · L2: reseñas, sugerencias y «Mis compras»

> **AVANCE: 36 / 36 — 100,0 %.** (AMB-L2-12 / R2-1 resuelta por Pablo el 2026-12-06 y arreglada en H1.S10: ids repetidos → 400 `AP-VAL-02`.)

- Fecha: 2026-12-05 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mkt-ola1-L2-resenas` · PR #630 a `dev` (sin merge)
- Base: `origin/claude/marketplace-ola1-plan` (PR #613 de la orquestadora, sin mergear), traída de nuevo con la revisión
  R0 de #613: **contrato publicidad 1.4.0** y esquema con `resena_compra.clave_respuesta` y
  `denuncia_resena.clave_idempotencia`. L2 se adaptó a eso (subtarea H1.S7).
- Microtareas del PLAN compartido que cierra este lote: H1.S4.M3, H1.S4.M4, H1.S4.M5, H1.S4.M6 (el PLAN compartido no
  se edita: lo actualiza la orquestadora o la mergeadora).
- Peldaño de evidencia alcanzado: backend publicidad **`TESTED`** tras los arreglos de R0 #630 (dirigidos verdes contra
  PostgreSQL 16 real + capa web + regresión del módulo: test 38, webTest 52, integrationTest 122, 0 fallas; piso de
  cobertura OK; `testBarrido` y los 4 verificadores EXIT=0; los 9 mutantes que sobrevivían a R0 —F1, J22, J15, J17, J24,
  J20, J2, J3, J4— mueren) **+ CI del PR verde** en el head `413fb3d94` (0 rojos). Tras R2-1 (H1.S10, merge con dev
  `9e0ea756d`): test 38, webTest 67, integrationTest 123, testBarrido 2, 0 fallas (`evidencia/r2-1-dod-gradle.txt`). No llega a `VERIFIED`: no se
  ejercitó el proceso arrancado por HTTP ni TEST. «HECHO» acá es por microtarea; el cierre del lote lo da R1.

## Completado

| ID | Qué se logró (observable) | Comando de verificación | Resultado |
|---|---|---|---|
| H1.S1.M1 | `FiltroDeTexto` enmascara correos, teléfonos/documentos (≥7 dígitos o con sigla CI/NIT) y groserías (catálogo interno) y dice si enmascaró y si quedó vacío | `gradlew :servicios:publicidad:test` | PASS 19/19 · `evidencia/h1-s1-m1-filtro-de-texto.txt`, `dod-2-gradle.txt` |
| H1.S2.M1 | Reseña con la elegibilidad EN LA ESCRITURA (`INSERT … SELECT` por id + comprador + estado entregado, `ON CONFLICT DO NOTHING`), respuesta con precondición en el `UPDATE`, agregado contando solo PUBLICADAS (H1.S4.M3/M5) | `gradlew :servicios:publicidad:integrationTest` | PASS (CU141*: 25) · mutante BOLA detectado · `h1-s2-s3-integracion-cu141-cu142.txt`, `h1-s2-m1-mutante-bola.txt` |
| H1.S2.M2 | Sugerencia atada por la escritura a la compra entregada más reciente con ese socio | ídem | PASS (CU142*: 12) |
| H1.S2.M3 | «Mis compras»: solo `comprada_por = actor`, `creada_en DESC, id DESC`, cursor, `puedeCalificar` y `resenaId` (H1.S4.M6) | ídem («cuadre: «Mis compras»…») | PASS |
| H1.S3.M1 | `CU141CalificarCompra`: calificar, responder, denunciar (H1.S4.M4), listar reseñas con resumen | ídem | PASS (6 escenarios gherkin de CU-141 + rechazos y cuadres) |
| H1.S3.M2 | `CU142SugerirAlSocio`: sugerir, listar del socio, marcar leídas, listar mías | ídem | PASS (4 escenarios gherkin de CU-142 + rechazos y cuadres) |
| H1.S3.M3 | `ConsultarMisCompras` | ídem | PASS |
| H1.S3.M4 | Dos `calificarCompra` en paralelo, claves distintas, misma compra → una reseña y un `Conflicto AP-CU141-02` | `CU141Test.dosCalificacionesSimultaneas` | PASS · `evidencia/dod-4-concurrencia.txt` |
| H1.S4.M1 | `RutasDeResenasYSugerencias` sin ningún 501; 404/409/400 de cursor por manejadores locales | `gradlew :servicios:publicidad:webTest --rerun` | PASS 52/52 · `dod-2-gradle.txt` |
| H1.S4.M2 | Matriz negativa por operación (401, 403, 400 sin clave / campo extra / rango, 404, 409, 422) en las diez rutas | ídem | PASS (15 pruebas de L2) |
| H1.S5.M1 | Ejemplos del simulado (primera versión, 1.3.0) | `node validar-ejemplos.mjs …` | PASS · `h1-s5-m1-simulado.txt` (reemplazado por H1.S7.M5) |
| H1.S6.M1 | DoD de L2 de LOTES-OLA-1.md | `generar_ddl.py` + `git diff --exit-code -- sql/`, `aplicar.sql`, gradle (4 tareas + cobertura), 3 verificadores | todos EXIT=0 · `evidencia/dod-1…4` |
| H1.S6.M2 | Reporte de seguridad (regla 90.6): 16 amenazas con control archivo:línea, prueba y residual | — | `evidencia/seguridad.md` |
| H1.S7.M1 | Autor siempre «Comprador verificado» (A10); se quitó el puerto de nombres y su doble | integrationTest + webTest | PASS («cuadre: el autor sale siempre como…») |
| H1.S7.M2 | Denuncia con `clave_idempotencia`, la reseña sigue PUBLICADA y en el promedio (A11); representante ACTIVO → 422 AP-CU141-08; el detalle se guarda filtrado y nunca da 422 | integrationTest | PASS (gherkin 5 y 6 de CU-141) |
| H1.S7.M3 | Responder guarda `clave_respuesta`: misma clave → misma respuesta, otra → 409 AP-CU141-04; el rechazo de la base a editarla → 409 AP-CU141-04 | integrationTest | PASS |
| H1.S7.M4 | `listarSugerenciasDelSocio` es lectura sin efecto; `marcarSugerenciasLeidas` pasa RECIBIDA → LEIDA solo las del socio de la ruta (2, después 0) | integrationTest + webTest | PASS (gherkin 4 de CU-142, «cuadre: marcar leídas solo cambia…», MisComprasWebTest «200 marcarSugerenciasLeidas…») |
| H1.S7.M5 | 10 ejemplos del simulado (se suma `marcarSugerenciasLeidas.json`; autor A10) | `node validar-ejemplos.mjs …` contra 1.4.0 | PASS 39 / FAIL 0 · `h1-s7-m5-simulado-140.txt` |
| H1.S7.M6 | DoD de L2 completo sobre 1.4.0 (base nueva con el esquema nuevo) | los mismos de H1.S6.M1 | todos EXIT=0 · `dod-1…4` (vigentes) |
| H1.S7.M7 | Rojo de CI «Bóveda, seguridad, carriles y despliegue coherentes»: 7 sitios con SQL concatenado (prohibición 2) pasan a sentencias completas y fijas (enum `Ambito` con la sentencia entera; cursor opcional por bind) | `python3 scripts/verificar_seguridad.py` + gradle `--rerun-tasks` | ANTES 1 FALLA · DESPUÉS 0; test 38 · webTest 52 · integrationTest 118 · `h1-s7-m7-sql-concatenado.txt`, `dod-2-gradle.txt` |
| H1.S8.M1 | R0 #630 H1: la rama trae `dev` (#613 y #609) sin conflictos y los tres generadores no dejan diff | `git merge origin/dev` + generadores + `git status --short` | PASS · `evidencia/r0-h1-merge-dev.txt` (commit `685f54b8a`) |
| H1.S8.M2 | R0 #630 H5: siete dígitos sin sigla se enmascaran (prueba de límite) | `test --tests '*FiltroDeTextoTest'` + mutante F1 | PASS; F1 MUERTO · `evidencia/r0-h5-filtro-7-digitos.txt` |
| H1.S8.M3 | R0 #630 H3: B no recupera la denuncia de A con la clave de A (AP-CU141-06) | `integrationTest --tests '*CU141RechazosTest'` + mutante J22 | PASS; J22 MUERTO · `evidencia/r0-h3-clave-denuncia-ajena.txt` |
| H1.S8.M4 | R0 #630 H4: CU-142 rechaza las claves de una denuncia y de una respuesta (AP-CU142-02) | `integrationTest --tests '*CU142RechazosTest'` + mutantes J15, J15b | PASS; ambos MUERTOS · `evidencia/r0-h4-claves-cu142.txt` |
| H1.S8.M5 | R0 #630 H6: reintento de calificar por otra persona y de responder por otro representante ACTIVO → AP-CU141-06 | `integrationTest --tests '*CU141RechazosTest'` + mutantes J17, J24 | PASS; ambos MUERTOS · `evidencia/r0-h6-reintento-otro-actor.txt` |
| H1.S8.M6 | R0 #630 H7: una sugerencia OCULTA no le sale al socio y su autor la sigue viendo | `integrationTest --tests '*CU142Test'` + mutante J20 | PASS; J20 MUERTO · `evidencia/r0-h7-oculta-no-sale.txt` |
| H1.S8.M7 | R0 #630 H8: `insertarSiCalifica` (ajena, RETENIDA) y `responder` (ya respondida) devuelven `false` sin excepción: la precondición vive en la escritura | `integrationTest --tests '*CU141RechazosTest'` + mutantes J2, J3, J4 | PASS; los tres MUERTOS · `evidencia/r0-h8-escritura-filtra.txt` |
| H1.S8.M8 | R0 #630 H9: las referencias `archivo:línea` de `seguridad.md` apuntan al control (revalidadas tras `0c186e006`) | `sed -n` de cada referencia | PASS · `evidencia/r0-h9-referencias.txt` |
| H1.S8.M9 | R0 #630 H2: brecha de contrato registrada (AMB-L2-12) | — | registrada como AMB-L2-12 (ver «Decisiones y ambigüedades») |
| H1.S8.M10 | DoD de L2 completo tras los arreglos | `generar_ddl.py` + `git diff --exit-code sql/`, `aplicar.sql`, gradle (spotless, test, webTest, integrationTest, cobertura, `--rerun`), 4 verificadores | todos EXIT=0 · `evidencia/r0-dod-1…3` (integrationTest 122/0, con `testBarrido`) · 9 mutantes MUERTOS sobre el código integrado: `r0-mutantes-head-final.txt` |
| H1.S10.M1 | R2-1: `marcarSugerenciasLeidas` con un id repetido (también el mismo UUID con otra caja, y 50 ids con un repetido) → 400 `AP-VAL-02` sin llamar al caso de uso; 1 y 50 ids distintos → 200. Mix-in `IdsSinRepetidos` (`@JsonMixin`) sobre el modelo generado; contrato sin tocar | `webTest --tests '*SugerenciasLeidasWebTest' --tests '*MisComprasWebTest'` + mutante sin el mix-in | PASS 6/6 y 8/8; mutante 3 de 6 rojos (MUERTO) · `evidencia/r2-1-ids-repetidos.txt` |
| H1.S10.M2 | Merge de `origin/dev` (`9e0ea756d`) sin conflictos; 7 generadores sin diff; 3 verificadores | generadores + `git status --short` + `verificar_boveda/seguridad/criterios.py` | PASS, todos EXIT=0 · `evidencia/r2-1-merge-y-generadores.txt` |
| H1.S10.M3 | DoD gradle del servicio sobre el head nuevo | `./gradlew :servicios:publicidad:spotlessApply :servicios:publicidad:check :servicios:publicidad:integrationTest` | EXIT=0 · test 38, webTest 67, integrationTest 123, testBarrido 2, 0 fallas · `evidencia/r2-1-dod-gradle.txt` |
| H1.S8.M11 / H1.S6.M3 | PR #630 a `dev` sin conflictos y con la CI verde en el head de los arreglos (sin merge) | `gh api …/commits/413fb3d94/check-runs` | PASS: 11 success, 7 skipped, 0 rojos; `mergeable_state: clean` · `evidencia/r0-ci-head.txt` |

## A medias

ninguna

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| Eventos `publicidad.resena_publicada`, `publicidad.resena_denunciada`, `publicidad.sugerencia_recibida` | PENDIENTE declarado (lo ordena el prompt L2) | La orquestadora agrega sus esquemas en `contratos/esquemas-eventos/` (fuera de la lista L2) y un lote los emite por outbox desde `CU141CalificarCompra` / `CU142SugerirAlSocio` |

## Evidencia

| Archivo | Qué contiene |
|---|---|
| `dod-1-deriva-y-aplicar.txt` | `generar_ddl.py` sin diff en `sql/`; `aplicar.sql` EXIT=0 sobre una base nueva; columnas nuevas presentes |
| `dod-2-gradle.txt` | spotless, test, webTest (`--rerun`), integrationTest, cobertura; totales y pruebas de L2 (vigente, 1.4.0) |
| `dod-3-verificadores.txt` | `verificar_pruebas_web.py`, `verificar_criterios.py --servicio publicidad`, `verificar_boveda.py` |
| `dod-4-concurrencia.txt` | la prueba de concurrencia y qué afirma |
| `h1-s2-s3-integracion-cu141-cu142.txt` | 37 pruebas de integración de CU-141/142 con sus nombres (1.4.0) |
| `h1-s1-m1-filtro-de-texto.txt` | unitarios de `FiltroDeTexto` |
| `h1-s2-m1-mutante-bola.txt` | rojo esperado al quitar el filtro BOLA y restauración (corrida sobre 1.3.0) |
| `h1-s4-webtest.txt` | primer rojo de la capa web y su clasificación (TEST_BUG) |
| `h1-s5-m1-simulado.txt` / `h1-s7-m5-simulado-140.txt` + `validar-ejemplos.mjs` | validación de los ejemplos (1.3.0 y 1.4.0) y el validador |
| `seguridad.md` | reporte de seguridad (regla 90.6) actualizado a 1.4.0; referencias revalidadas por R0 #630 H9 |
| `r0-h1…h9-*.txt` | un archivo por hallazgo de R0 #630: corrida con el código del lote y cada mutante (MUERTO = suite en rojo), con la prueba que falla |
| `r0-dod-1…3-*.txt` | DoD completo de L2 tras los arreglos de R0 #630 (vigente) |
| `r0-mutantes-head-final.txt` / `r0-ci-head.txt` | los 9 mutantes sobre el head integrado; la CI del head `413fb3d94` |

```text
$ ./gradlew :servicios:publicidad:spotlessApply :servicios:publicidad:test :servicios:publicidad:webTest :servicios:publicidad:integrationTest :servicios:publicidad:jacocoTestCoverageVerification --rerun --no-daemon
BUILD SUCCESSFUL in 1m 3s
$ ./gradlew :servicios:publicidad:webTest --rerun --no-daemon
BUILD SUCCESSFUL
test: clases=7 tests=38 skipped=0 failures=0 errors=0
webTest: clases=9 tests=52 skipped=0 failures=0 errors=0
integrationTest: clases=22 tests=118 skipped=0 failures=0 errors=0

# tras los arreglos de R0 #630 (r0-dod-2-gradle.txt):
BUILD SUCCESSFUL in 2m 55s
EXIT=0
test: clases=7 tests=38 skipped=0 failures=0 errors=0
webTest: clases=9 tests=52 skipped=0 failures=0 errors=0
integrationTest: clases=22 tests=122 skipped=0 failures=0 errors=0

$ python3 scripts/verificar_criterios.py --servicio publicidad
Sin divergencias entre la boveda y el codigo.
```

- Artifact de capturas: ninguno (sin cambio visual).

**Regla 91 (dinero):** L2 no calcula, mueve, deduce ni promete importes. Lo único con importe es «Mis compras», que
muestra `compra_a_aliado.monto` tal cual (`BigDecimal`, escala 2 con `RoundingMode.UNNECESSARY`, moneda al lado). Los
puntos 91.6 no aplican: no hay asiento. Las calificaciones usan `CalificacionAgregada` (suma exacta, HALF_UP).

**Regla 97 (esquema):** L2 no tocó el esquema ni las semillas; el esquema nuevo vino de la base #613 y la deriva se
verificó sin diff (`dod-1`).

## No cubierto

- **Mutantes S3, S7 y S9** (invariantes del esquema de #613): no son de L2; los cubre el guion de invariantes de la
  orquestadora, que no corre en CI (riesgo residual de #613, según R0 #630).
- **Código de los 400 por tamaño en `marcarSugerenciasLeidas`** (lista vacía, 51 ids): la prueba exige 400 sin llamar al
  caso de uso, pero no fija el código. Hipótesis sin verificar: sale `AP-VAL-01` (Bean Validation `@Size` del modelo
  generado → `MethodArgumentNotValidException`), mientras el texto del contrato dice `AP-VAL-02`. No es R2-1; queda para
  la revisora / dueña del contrato.
- **CI del PR sobre el head de R2-1**: no se miró en este reporte (se pega en el comentario del PR cuando corra).
- **La carrera de concurrencia por HTTP contra el proceso arrancado**: se probó a nivel de caso de uso contra
  PostgreSQL real y por separado que la web traduce el `Conflicto` a 409.
- **Despliegue en TEST y E2E desde la app**: fuera de este lote (H1.S5.M6 de la mergeadora/despachadora).
- **`vitest` del paquete simulado**: no se pudo instalar (corepack no llega a `repo.yarnpkg.com`; `npm install` del
  paquete completo falla con `Cannot read properties of null (reading 'edgesOut')`). Se validó con una réplica fiel
  de `ejemplos-contra-esquema.spec.ts` (Ajv 2020 + formatos); la CI corre la spec real.
- **El mutante BOLA** se corrió sobre la versión 1.3.0; el filtro que mata no cambió en 1.4.0, pero no se repitió.
- **Rate limiting** de las escrituras y **auditoría de lectura**: ver `seguridad.md` («Fuera de este gate»).

## Desvíos del plan

- **R2-1 (H1.S10)**: el supuesto anterior decía que arreglarlo exigía tocar el contrato o el generador; no hizo falta:
  un `@JsonMixin` en el paquete web de publicidad cambia solo cómo se lee `sugerenciaIds`. Las pruebas nuevas van en
  `SugerenciasLeidasWebTest` y no en `MisComprasWebTest` para no pasar el tope de 300 líneas de `testBarrido`.
- **Arreglos de R0 #630 en paralelo con otra sesión** sobre la misma rama (`0c186e006`, `cbcaf041a`, `d28db4d59`: SQL
  sin concatenar, nombre de una prueba para `verificar_criterios`, y `CU141RechazosTest` partido bajo el tope de 300
  líneas). Se integró siempre con merge (nunca rebase ni force) y, como cambió código ya verificado, se re-corrieron el
  DoD completo y los 9 mutantes sobre el head integrado (`r0-dod-*`, `r0-mutantes-head-final.txt`).
- El candado `blocker_gate.py` señala `H9.S1.M5` (BLOQUEADO) de `docs/trabajo/2026-12-04-corr-b-alta/PLAN.md`: es de
  otro trabajo, fuera del alcance de L2 (regla 00 §3); no se tocó.

- **Adaptación a 1.4.0 (H1.S7)**: la orquestadora publicó la revisión R0 de #613 después del primer push de L2. Se
  trajo la base y se rehízo: autor fijo (se borró el puerto y el doble de nombres), denuncia sin efecto sobre la
  reseña y con 422 AP-CU141-08, claves guardadas para responder y denunciar (se borró la clave derivada y el
  reconocimiento por contenido), listado del socio sin efecto y la operación nueva `marcarSugerenciasLeidas`.
- Piezas compartidas **anidadas** y no en archivos propios, porque la lista de L2 es cerrada (regla 70.4.9):
  `Cursor`, `Pagina`, `NoEncontrado`, `Conflicto`, `RechazosDeLaBase` y el texto publicable viven en
  `ConsultarMisCompras`; `AutoresPublicos` vive en `CU142SugerirAlSocio`.
- Los tests de listados y de `marcarSugerenciasLeidas` viven en `MisComprasWebTest`, por el tope de 300 líneas del
  barrido en `ResenasYSugerenciasWebTest`.
- Los 404/409/400 se traducen con `@ExceptionHandler` **locales** en `RutasDeResenasYSugerencias` (no se tocó
  `ErroresDeCompras`, que no es de L2).
- **Rojo de CI corregido (H1.S7.M7)**: el verificador de seguridad prohíbe armar SQL con `"…" + …` aunque los
  fragmentos sean constantes; se reescribieron las sentencias completas en vez de esquivar el patrón.
- **Defecto corregido en la adaptación**: un `detalle` de denuncia que solo traía datos personales hacía saltar 422
  AP-CU141-03 (código que el contrato no declara para `denunciarResena`); ahora se guarda vacío. Prueba:
  «reintento: la misma clave de denuncia…» (el detalle con teléfono se guarda filtrado).

## Riesgos residuales

- **Ids repetidos en `marcarSugerenciasLeidas`** (AMB-L2-12, R2-1): **arreglado** en H1.S10 con un mix-in de Jackson
  local a publicidad (`IdsSinRepetidos`). Riesgo residual: si el generador cambia el nombre o el tipo del setter
  (`setSugerenciaIds(Set<UUID>)`), el mix-in deja de aplicar en silencio; lo detecta `SugerenciasLeidasWebTest`
  (el mutante sin el mix-in deja 3 pruebas en rojo).
- **400 de `marcarSugerenciasLeidas` y el esquema `Error`**: el contrato declara `AP-VAL-02` con el esquema `Error`,
  cuyo `codigo` exige `^AP-CU\d+-\d{2}$`; `AP-VAL-02` no cumple ese patrón (le pasa a todos los 400 de validación del
  servicio). Por eso el ejemplo de rechazo del simulado es el 404. Brecha de contrato para la orquestadora.
- **Filtro heurístico**: un documento de <7 dígitos sin sigla, o un número escrito en palabras, no se enmascara; un
  monto de 7+ dígitos sí (se tapa de más). La denuncia queda como segunda barrera.
- **Índice para «Mis compras»**: no verifiqué con `EXPLAIN` si hay índice compuesto para `comprada_por, creada_en, id`.
  Con volumen podría hacer falta `ix_compra_a_aliado_comprada_por_creada_en`.
- La superclase `RutasDeLaTienda` la cambia L1 en paralelo: no comparten archivos, pero la mergeadora tiene que correr
  el webTest del módulo con los dos juntos.
- **Candado `blocker_gate.py`**: al cerrar el turno marca `H9.S1.M5 [BLOQUEADO]` de
  `docs/trabajo/2026-12-04-corr-b-alta/PLAN.md` (trabajo CORR-B, ajeno a L2). Esa fila ya declara el contrato
  simulado en tres niveles, pero no con las palabras que busca el candado (`SIMULACION-65` o «aceptado / límite /
  inválido»). No se edita desde L2 (fuera de la lista): queda para quien es dueño de CORR-B o para la orquestadora.

## Decisiones y ambigüedades

| # | Decisión / supuesto | A quién confirmar |
|---|---|---|
| AMB-L2-1 | Autor público: resuelta por la orquestadora en 1.4.0 (A10, «Comprador verificado») | — |
| AMB-L2-2 | Eventos de reseña/denuncia/sugerencia no se emiten (exigen esquema fuera de la lista) | Orquestadora |
| AMB-L2-3 | Lista de groserías: catálogo INTERNO corto en `FiltroDeTexto`, no oficial | Pablo / legal (A7) |
| AMB-L2-4 | Una reseña que moderación sacó (`EN_REVISION`/`OCULTA`) responde 404 al denunciarla, salvo que quien pide ya la haya denunciado (409 AP-CU141-05) | Pablo |
| AMB-L2-5 | `listarResenasDeSocio` de socio no ACTIVO → 404; de publicación que no está a la venta → 404 | Pablo |
| AMB-L2-6 | El cursor inválido de los listados de L2 responde `AP-CU140-05` (lo fija el contrato) | — (contrato) |
| AMB-L2-7 | Texto de reseña en blanco = sin texto (201); texto que solo trae datos personales o groserías = 422 AP-CU141-03 | Pablo (A7) |
| AMB-L2-8 | Responder se permite sobre una reseña en cualquier estado de moderación (es del socio) | Pablo |
| AMB-L2-9 | Las sugerencias `OCULTA` no se muestran al socio; en «mis sugerencias» la persona ve las suyas en cualquier estado | Pablo |
| AMB-L2-10 | Ejemplos del simulado con datos SINTÉTICOS (socio «Café de Caranavi S.R.L.», URL `cdn.ejemplo.bo`), no reales | — |
| AMB-L2-11 | El detalle de una denuncia que queda vacío tras el filtro se guarda vacío (no es error: el contrato no declara 422-03 ahí) | Pablo |
| AMB-L2-12 | Ids repetidos en `marcarSugerenciasLeidas` (R0 #630, hallazgo 2): el contrato 1.4.0 promete 400, el modelo generado (`Set<UUID>` por `uniqueItems`) los deduplica → 200. Arreglarlo exige cambiar `publicidad.yaml` (congelado, dueña #613): o documentar «los repetidos cuentan una vez», o generar `List` y rechazar en L2 con 400 `AP-VAL-02`. **Supuesto:** se mantiene el 200 (idempotente, sin daño de datos) hasta que decida la dueña del contrato; L2 no agrega una prueba que fije un comportamiento contrario al contrato. **RESUELTA 2026-12-06 por Pablo: cumplir el contrato tal como está (400 `AP-VAL-02`), sin tocar `publicidad.yaml`; hecho en H1.S10 sin cambiar el contrato ni el generador (mix-in local).** | Pablo (decidido) |
