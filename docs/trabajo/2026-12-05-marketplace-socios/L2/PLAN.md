# Plan — MKT Ola 1 · L2: reseñas, sugerencias y «Mis compras» (backend publicidad)

- Fecha: 2026-12-05 · Repo: PasanakuBackend · Rama: `claude/mkt-ola1-L2-resenas` (desde `origin/claude/marketplace-ola1-plan`, PR #613 sin mergear)
- Predecesor: orquestadora de la Ola 1 (contrato `publicidad.yaml` 1.3.0, esquema, CU-141/142) · Lote definido en [LOTES-OLA-1.md](../LOTES-OLA-1.md) §L2
- Microtareas del PLAN compartido que cierra este lote: **H1.S4.M3, H1.S4.M4, H1.S4.M5, H1.S4.M6** (el PLAN compartido no se edita acá).
- Resultado observable: un participante con una compra entregada (`ENTREGA_CONFIRMADA`/`PAGADA`) la ve en
  `GET /publicidad/compras/mias` con `puedeCalificar`, la califica una vez (producto y socio 1–5, texto filtrado),
  la reseña aparece en la publicación y en el socio con su resumen de estrellas; un representante ACTIVO la responde
  una vez; cualquiera ajena la denuncia y sale de la tienda; el cliente le sugiere al socio y el socio la lee.
- Kill-test: `calificarCompra` sobre una compra `RETENIDA` propia devuelve 201, o sobre una ajena devuelve algo
  distinto de 404; o dos `calificarCompra` concurrentes con claves distintas dejan dos reseñas.

## Alcance
- IN: los 13 archivos Java de «archivos L2», los 9 ejemplos del simulado, `L2/` (plan, reporte, evidencia).
- OUT (congelado o de otro lote): `publicidad.yaml`, `PublicidadController`, `RutasDeLaTienda`, `RutasDeComprasAAliados`,
  `ErroresDeCompras`, `CalificacionAgregada`, catálogo, `BaseDeCompras`/`BaseDePublicidad`, `contratos/esquemas-eventos/**`,
  `sql/**`, `docs/**` fuera de `L2/`, `build.gradle.kts`.
- Ambigüedades registradas (supuesto · a quién confirmar):
  - **AMB-L2-12 Ids repetidos en `marcarSugerenciasLeidas`** (R0 #630, hallazgo 2): el contrato 1.4.0 promete 400 y el
    modelo generado (`uniqueItems: true` → `Set`) los descarta antes de validar → 200. Resolverlo exige cambiar
    `publicidad.yaml` (congelado, dueña #613). **Supuesto:** se mantiene 200 (marcar es idempotente, sin daño de datos);
    brecha registrada · Pablo / dueña del contrato. **RESUELTA por Pablo el 2026-12-06 (R2-1 de #630): se cumple el
    contrato tal como está — repetidos → 400 `AP-VAL-02`, sin tocar `publicidad.yaml`; resultó posible sin cambiar el
    contrato con un mix-in de Jackson en L2 (H1.S10).**
  - **AMB-L2-1 Autor público.** Resuelta por la orquestadora en 1.4.0 (A10): siempre «Comprador verificado»; el
    nombre no se pide ni se lee (no hay consentimiento registrado). El puerto y su doble se quitaron (H1.S7.M1).
  - **AMB-L2-2 Eventos** `publicidad.resena_publicada` / `resena_denunciada` / `sugerencia_recibida`: exigen su esquema en
    `contratos/esquemas-eventos/` (fuera de la lista). NO se emiten: PENDIENTE declarado (lo pide el prompt L2).
  - **AMB-L2-3 Lista de groserías**: catálogo INTERNO declarado (no oficial), corto, en `FiltroDeTexto`. Se amplía o
    se mueve a semilla administrable en la Ola 2 · Pablo / legal (A7).
  - **AMB-L2-4 Denunciar una reseña que moderación sacó de la tienda** (`EN_REVISION`/`OCULTA`): «no está visible →
    404». Desde 1.4.0 la denuncia NO cambia el estado (A11), así que solo pasa por decisión de moderación · Pablo.
  - **AMB-L2-5 `listarResenasDeSocio` de un socio no ACTIVO** → 404 (contrato). De la publicación que no está a la
    venta → 404 igual que `verPublicacionDeAliado`.
  - **AMB-L2-6** Código de cursor inválido en listados de L2: `AP-CU140-05` (lo fija el contrato, aunque el código sea
    de CU-140).

## H1 — L2: reseñas verificadas, sugerencias y «Mis compras»
**CA:** Dado el contrato 1.3.0, cuando se ejercitan las nueve operaciones de CU-141/142, entonces responden según
el contrato (estados, códigos, respuesta mínima), con elegibilidad en la escritura, idempotencia por clave y
agregados que cuadran con las reseñas PUBLICADAS.
**DoD:** comandos de «DoD» de L2 en LOTES-OLA-1.md con salida literal en `evidencia/` · reporte de seguridad
(regla 90.6) · `REPORTE.md` · PR a dev con CI verde, sin merge.
**Estado:** HECHO — CI verde del PR #630 en el head `413fb3d94` (sin merge; R1 la hace otra sesión)

### H1.S1 — Dominio puro: filtro automático (H1.S4.M4, parte filtro)
**CA:** Dado un texto con grosería, teléfono, correo o documento, cuando pasa por el filtro, entonces sale con `***`
en su lugar y la marca de filtrado; si no queda texto legible, se informa vacío.
**DoD:** `./gradlew :servicios:publicidad:test --tests '*FiltroDeTextoTest'` verde.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | `FiltroDeTexto` + `FiltroDeTextoTest` (correcto, límite, inválido) | teléfono/correo/documento/grosería → `***`, `filtrado=true`; texto limpio intacto; solo máscaras → vacío | `gradlew :servicios:publicidad:test --tests '*FiltroDeTextoTest'` → BUILD SUCCESSFUL | HECHO — `evidencia/h1-s1-m1-filtro-de-texto.txt` (19 tests, 0 fallas) |

### H1.S2 — Persistencia con la precondición en la escritura (H1.S4.M3, H1.S4.M5, H1.S4.M6)
**CA:** Dado PostgreSQL real, cuando se inserta una reseña o sugerencia, entonces solo entra si la compra es del
actor y está entregada (INSERT … SELECT + trigger R-PUB-10/11); denuncia y respuesta con precondición en el UPDATE.
**DoD:** integrationTest de CU-141/142 verdes contra Testcontainers.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S2.M1 | `ResenaDeCompraRepositorio` (insertar elegible, por clave, responder, denunciar, listar, agregado) | compra RETENIDA/ajena → 0 filas; agregado = conteo PUBLICADAS | `integrationTest --tests '*CU141*'` verde | HECHO — `evidencia/h1-s2-s3-integracion-cu141-cu142.txt` (CU141*: 23 PASS) · mutante BOLA `evidencia/h1-s2-m1-mutante-bola.txt` |
| H1.S2.M2 | `SugerenciaAlSocioRepositorio` (insertar con la compra entregada más reciente, listar, marcar LEIDA) | sin compra entregada → 0 filas | `integrationTest --tests '*CU142*'` verde | HECHO — `evidencia/h1-s2-s3-integracion-cu141-cu142.txt` (CU142*: 11 PASS) |
| H1.S2.M3 | `MisComprasRepositorio` (solo `comprada_por`, `creada_en DESC, id DESC`, cursor) | ajenas no aparecen; páginas sin repetir | `integrationTest --tests '*CU141Test'` (Mis compras) verde | HECHO — `evidencia/h1-s2-s3-integracion-cu141-cu142.txt` («cuadre: «Mis compras»…» PASS) |

### H1.S3 — Casos de uso (organismos con la transacción)
**CA:** Dado cada flujo alternativo de CU-141/142, cuando ocurre, entonces el caso de uso devuelve el código del
contrato (404/409/422), nunca un 500; misma clave → misma respuesta; clave de otra operación → 422.
**DoD:** `integrationTest --tests '*CU141*' --tests '*CU142*'` verde, incluida la prueba de concurrencia.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S3.M1 | `CU141CalificarCompra` (calificar, responder, denunciar, listar reseñas) | escenarios gherkin de CU-141 + rechazos | `integrationTest --tests '*CU141*'` verde | HECHO — `evidencia/h1-s2-s3-integracion-cu141-cu142.txt` (5 gherkin de CU-141 + rechazos) |
| H1.S3.M2 | `CU142SugerirAlSocio` (sugerir, listar del socio, listar mías) | escenarios gherkin de CU-142 + rechazos | `integrationTest --tests '*CU142*'` verde | HECHO — `evidencia/h1-s2-s3-integracion-cu141-cu142.txt` (3 gherkin de CU-142 + rechazos) |
| H1.S3.M3 | `ConsultarMisCompras` | `puedeCalificar` y `resenaId` correctos | `integrationTest --tests '*CU141Test'` verde | HECHO — `evidencia/h1-s2-s3-integracion-cu141-cu142.txt` |
| H1.S3.M4 | Concurrencia: dos `calificarCompra` en paralelo, claves distintas, misma compra | una 201, otra 409 `AP-CU141-02`, 1 fila | prueba `concurrencia:` verde + salida pegada | HECHO — `evidencia/dod-4-concurrencia.txt` (a nivel de caso de uso; por HTTP: No cubierto) |

### H1.S4 — Capa web (contrato HTTP y matriz negativa)
**CA:** Dadas las nueve rutas, cuando se llaman sin token / con otro rol / sin `Idempotency-Key` / con recurso ajeno,
entonces 401 / 403 / 400 / 404 sin tocar el caso de uso; cada 409/422 sale con su código.
**DoD:** `webTest --tests '*ResenasYSugerenciasWebTest' --tests '*MisComprasWebTest'` verde; `verificar_pruebas_web.py` EXIT=0.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S4.M1 | `RutasDeResenasYSugerencias` sin 501 (traduce y delega; manejadores locales 404/409) | ninguna ruta responde 501 | `webTest` dirigido verde | HECHO — `evidencia/h1-s4-webtest.txt` (51/51 webTest del módulo) |
| H1.S4.M2 | `ResenasYSugerenciasWebTest` + `MisComprasWebTest` con matriz negativa completa | 401/403/400/404/409/422 por operación | `webTest` dirigido verde | HECHO — `evidencia/h1-s4-webtest.txt` (14 pruebas de L2) · `evidencia/dod-3-verificadores.txt` |

### H1.S5 — Simulado
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S5.M1 | 9 ejemplos en `packages/simulado/ejemplos/publicidad/` válidos contra el esquema 1.3.0 | cada ejemplo valida | script de validación jsonschema pegado | HECHO — `evidencia/h1-s5-m1-simulado.txt` (36 PASS / 0 FAIL; el validador falla ante un mutante) |

### H1.S6 — DoD del lote, seguridad y entrega
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S6.M1 | DoD L2 completo (deriva, aplicar, gradle 4 tareas, 3 verificadores) | todos EXIT=0 | comandos de LOTES-OLA-1 §L2 pegados en `evidencia/` | HECHO — `evidencia/dod-1-deriva-y-aplicar.txt`, `dod-2-gradle.txt`, `dod-3-verificadores.txt`, `dod-4-concurrencia.txt` |
| H1.S6.M2 | Reporte de seguridad regla 90.6 | amenaza/control/test/resultado/residual por punto | `evidencia/seguridad.md` | HECHO — `evidencia/seguridad.md` |
| H1.S6.M3 | `REPORTE.md` + PR a dev con CI verde, sin merge | CI sin rojos reales | `gh api …/check-runs` pegado | HECHO — CI verde en el head `413fb3d94` (`evidencia/r0-ci-head.txt`); PR #630 a `dev`, sin merge |

### H1.S7 — Adaptación al contrato 1.4.0 (R0 #613 de la orquestadora, publicada después del primer push)
**CA:** Dado el contrato 1.4.0 y el esquema con `clave_respuesta` y `denuncia_resena.clave_idempotencia`, cuando se
ejercitan las diez operaciones, entonces el autor es «Comprador verificado» (A10), la denuncia no saca la reseña de
la tienda y un representante recibe 422 AP-CU141-08 (A11), responder y denunciar son idempotentes por su clave
guardada, `listarSugerenciasDelSocio` no cambia estado y `marcarSugerenciasLeidas` marca RECIBIDA → LEIDA una vez.
**DoD:** DoD de L2 completo otra vez (deriva, aplicar, gradle 4 tareas + cobertura, 3 verificadores) · CI del PR.
**Estado:** HECHO (local; la CI es H1.S6.M3)

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S7.M1 | Autor fijo «Comprador verificado»: se quita el puerto `NombreDelAutor` y su doble | ninguna respuesta lleva otro autor | `integrationTest --tests '*CU14*'` + `webTest` verdes | HECHO — `evidencia/dod-2-gradle.txt` (CU141Test «cuadre: el autor sale siempre como «Comprador verificado»…») |
| H1.S7.M2 | Denuncia con `clave_idempotencia`, sin cambiar `estado_moderacion`, 422 AP-CU141-08 para representantes | escenarios gherkin nuevos de CU-141 | `integrationTest --tests '*CU141*'` verde | HECHO — `evidencia/h1-s2-s3-integracion-cu141-cu142.txt` (gherkin 5 y 6 de CU-141) |
| H1.S7.M3 | Responder guarda `clave_respuesta`; el rechazo de la base a editarla → 409 AP-CU141-04 | misma clave → misma respuesta; otra → 409 | `integrationTest --tests '*CU141*'` verde | HECHO — `evidencia/h1-s2-s3-integracion-cu141-cu142.txt` («reintento: el representante ACTIVO responde una vez…», «rechaza en la base editar una respuesta…») |
| H1.S7.M4 | `listarSugerenciasDelSocio` sin efecto + `marcarSugerenciasLeidas` (POST, idempotente por estado) | gherkin nuevo de CU-142 (2 y después 0) | `integrationTest --tests '*CU142*'` + `webTest` verdes | HECHO — `evidencia/h1-s2-s3-integracion-cu141-cu142.txt` (gherkin 4 de CU-142) · `evidencia/dod-2-gradle.txt` (MisComprasWebTest «200 marcarSugerenciasLeidas…») |
| H1.S7.M5 | 10 ejemplos del simulado (se suma `marcarSugerenciasLeidas.json`; autor A10) | todos validan contra 1.4.0 | `node validar-ejemplos.mjs …` → fallas=0 | HECHO — `evidencia/h1-s7-m5-simulado-140.txt` (39 PASS / 0 FAIL) |
| H1.S7.M6 | DoD de L2 completo sobre 1.4.0 | todos EXIT=0 | comandos de LOTES-OLA-1 §L2 → `evidencia/dod-*-140.txt` | HECHO — `evidencia/dod-1-deriva-y-aplicar.txt`, `dod-2-gradle.txt`, `dod-3-verificadores.txt`, `dod-4-concurrencia.txt` |
| H1.S7.M7 | CI: «Bóveda, seguridad, carriles y despliegue coherentes» en rojo por SQL concatenado (prohibición 2) en 3 sitios de main y 4 de pruebas → sentencias SQL completas y fijas, sin `+` | `verificar_seguridad.py` sin FALLA | `python3 scripts/verificar_seguridad.py` → 0 FALLAS + suites del módulo verdes | HECHO — `evidencia/h1-s7-m7-sql-concatenado.txt`, `dod-2-gradle.txt` |

### H1.S8 — Arreglos del veredicto R0 #630 (FAIL, head `2eccc0c16`; `veredictos/R0-630.md` en `claude/mkt-rev-630`)
**CA:** Dado cada hallazgo ALTA/MEDIA/BAJA del veredicto, cuando se reproduce su mutante o su caso, entonces la suite
falla con el mutante y pasa con el código del lote; el PR queda sin conflicto con `dev` y la CI corre en el head.
**DoD:** por hallazgo: suite dirigida verde + mutante MUERTO, salida en `evidencia/r0-*.txt` · DoD de L2 completo · CI del head.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S8.M1 | H1 · `git merge origin/dev` (#613 y #609 ya en `dev`); generadores sin diff | merge sin conflictos; `git status` limpio tras los 3 generadores | `git merge origin/dev` + `generar_ddl.py`, `catalogo_de_datos.py --escribir`, `inyectar_metadata.py` + `git status --short` vacío | HECHO — commit `685f54b8a`; gen=0 cat=0 iny=0 y `git status --short` vacío (`evidencia/r0-h1-merge-dev.txt`) |
| H1.S8.M2 | H5 · `FiltroDeTextoTest`: 7 dígitos sin sigla → `***` | verde con `{6,}`; rojo con `{7,}` (F1) | `gradlew :servicios:publicidad:test --tests '*FiltroDeTextoTest'` ×2 | HECHO — `evidencia/r0-h5-filtro-7-digitos.txt` (EXIT=0; mutante F1 EXIT=1, MUERTO) |
| H1.S8.M3 | H3 · `CU141RechazosTest`: la clave de la denuncia de A no le sirve a B (J22) | B → AP-CU141-06, sigue 1 denuncia; mutante J22 rojo | `integrationTest --tests '*CU141RechazosTest'` ×2 | HECHO — `evidencia/r0-h3-clave-denuncia-ajena.txt` (EXIT=0; mutante J22 EXIT=1, MUERTO) |
| H1.S8.M4 | H4 · `CU142RechazosTest`: claves de denuncia y de respuesta → AP-CU142-02 (J15) | verde; mutante J15 rojo | `integrationTest --tests '*CU142RechazosTest'` ×2 | HECHO — `evidencia/r0-h4-claves-cu142.txt` (EXIT=0; mutantes J15 y J15b —clave de respuesta— EXIT=1, MUERTOS) |
| H1.S8.M5 | H6 · `CU141RechazosTest`: reintento de calificar por otra persona y de responder por otro representante → AP-CU141-06 (J17, J24) | verde; J17 y J24 rojos | `integrationTest --tests '*CU141RechazosTest'` ×3 | HECHO — `evidencia/r0-h6-reintento-otro-actor.txt` (EXIT=0; J17 y J24 EXIT=1, MUERTOS) |
| H1.S8.M6 | H7 · `CU142Test`: OCULTA no sale en `delSocio` y sí en `mias` (J20) | verde; J20 rojo | `integrationTest --tests '*CU142Test'` ×2 | HECHO — `evidencia/r0-h7-oculta-no-sale.txt` (EXIT=0; J20 EXIT=1, MUERTO) |
| H1.S8.M7 | H8 · prueba de repositorio: `insertarSiCalifica` ajena/RETENIDA y `responder` ya respondida → `false` sin excepción (J2, J3, J4) | verde; J2, J3, J4 rojos | `integrationTest --tests '*CU141RechazosTest'` ×4 | HECHO — `evidencia/r0-h8-escritura-filtra.txt` (EXIT=0; J2, J3 y J4 EXIT=1, MUERTOS) |
| H1.S8.M8 | H9 · `evidencia/seguridad.md`: referencias de línea vigentes | cada `archivo:línea` citado apunta a la línea del control | `grep -n` de cada control pegado | HECHO — `evidencia/r0-h9-referencias.txt` (las 17 referencias impresas apuntan al control) |
| H1.S8.M9 | H2 · brecha `marcarSugerenciasLeidas` con repetidos (decide la dueña del contrato, #613/Pablo) | registrada como ambigüedad AMB-L2-12 con supuesto | REPORTE.md «Decisiones y ambigüedades» | HECHO — AMB-L2-12 en este PLAN y en REPORTE; **resuelta por Pablo el 2026-12-06 (cumplir el contrato): arreglo en H1.S10** |
| H1.S8.M10 | DoD completo de L2 sobre el head nuevo | todos EXIT=0 | comandos de LOTES-OLA-1 §L2 → `evidencia/r0-dod-*.txt` | HECHO — `r0-dod-1` (gen=0, deriva=0, aplicar=0), `r0-dod-2` (EXIT=0, con `testBarrido`: test 38, webTest 52, integrationTest 122, 0 fallas, cobertura OK) · los 9 mutantes otra vez sobre el código integrado: `r0-mutantes-head-final.txt` (todos MUERTOS), `r0-dod-3` (4 verificadores EXIT=0) |
| H1.S8.M11 | CI del PR #630 en el head nuevo | sin rojos reales | `gh api …/check-runs` pegado | HECHO — `evidencia/r0-ci-head.txt` (head `413fb3d94`: 11 success, 7 skipped, 0 rojos; PR `mergeable_state: clean`) |
| H1.S9.M1 | R1-1 · `denunciarResena`: 404 antes que 409 si la reseña ya no está visible | `CU141RechazosTest.denunciarDeNuevoUnaOcultaYaDenunciadaDa404` verde; con el orden anterior rojo | `integrationTest --tests '*CU141*' --tests '*CU142*'` | HECHO — `evidencia/r1-1-denunciar-404.txt` (verde con el arreglo; mutante: 16 tests, 1 failed) |

### H1.S10 — R2-1 de #630: `marcarSugerenciasLeidas` rechaza ids repetidos (decisión de Pablo 2026-12-06 sobre AMB-L2-12)
**CA:** Dado un representante ACTIVO del socio, cuando manda `sugerenciaIds` con un id repetido (también el mismo UUID
escrito en mayúsculas y minúsculas), entonces recibe 400 `AP-VAL-02` y el caso de uso no se invoca; con ids distintos
(1 o 50) sigue 200. El contrato `publicidad.yaml` no se toca.
**DoD:** `webTest --tests '*MisComprasWebTest'` verde y rojo sin el arreglo (mutante); merge de `dev` + generadores sin
diff + 3 verificadores; `:servicios:publicidad:spotlessApply check integrationTest` EXIT=0.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S10.M1 | Mix-in de Jackson (`@JsonMixin`) sobre `EntradaSugerenciasLeidas`: deserializa `sugerenciaIds` como lista y rechaza repetidos (→ `HttpMessageNotReadableException` → 400 `AP-VAL-02` del manejador común) | `MisComprasWebTest` correcto (2 distintos, 200), límite (1 y 50, 200), inválido (repetido, repetido por mayúsculas, 51, vacío → 400 `AP-VAL-02`, caso de uso sin llamar) verde; sin el mix-in, rojo | `./gradlew :servicios:publicidad:webTest --tests '*MisComprasWebTest'` (con y sin mix-in) | HECHO — `evidencia/r2-1-ids-repetidos.txt` (SugerenciasLeidasWebTest 6/6 y MisComprasWebTest 8/8 verdes; mutante sin el mix-in: 6 tests, 3 failed, MUERTO) |
| H1.S10.M2 | `git merge origin/dev` + generadores sin diff + verificadores | `git status --short` limpio tras generar; 3 verificadores EXIT=0 | generadores + `verificar_boveda/seguridad/criterios.py` | HECHO — `evidencia/r2-1-merge-y-generadores.txt` (merge `e76b1f70b` con dev `9e0ea756d` sin conflictos; 7 generadores EXIT=0 sin diff; 3 verificadores EXIT=0 antes y después del código) |
| H1.S10.M3 | DoD gradle del servicio sobre el head nuevo | EXIT=0, 0 fallas | `./gradlew :servicios:publicidad:spotlessApply :servicios:publicidad:check :servicios:publicidad:integrationTest` | HECHO — `evidencia/r2-1-dod-gradle.txt` (EXIT=0; test 38, webTest 67, integrationTest 123, testBarrido 2; 0 fallas; cobertura OK) |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| L1 cambia `RutasDeLaTienda` (superclase) en paralelo | conflicto de merge | no se toca; L2 solo cambia su archivo |
| Piso de cobertura (trinquete 0.81/0.73) | CI roja | pruebas unitarias y de integración de todo lo nuevo |
| El nombre del autor no existe en publicidad | contrato incompleto | AMB-L2-1: puerto + doble declarado en 3 niveles |
| Manejo de 404/409 sin tocar `ErroresDeCompras` | 500 en vez de código | `@ExceptionHandler` locales en `RutasDeResenasYSugerencias` (Spring los prioriza sobre los advices) |
