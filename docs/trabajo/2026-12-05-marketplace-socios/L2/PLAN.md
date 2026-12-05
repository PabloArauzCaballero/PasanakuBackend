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
  - **AMB-L2-1 Autor público.** El nombre de la persona vive en `identidad`; publicidad no lo tiene y no puede leer
    esa base (regla 98.1.1). Supuesto: puerto `NombreDelAutor` declarado en `CU141CalificarCompra`, con la
    implementación por defecto `SIN_NOMBRE` («Comprador verificado») y un DOBLE de pruebas en tres niveles. El
    formateo «nombre de pila + inicial» es puro y está probado. Brecha registrada para la orquestadora (contrato o
    evento de identidad) · Pablo / orquestadora.
  - **AMB-L2-2 Eventos** `publicidad.resena_publicada` / `resena_denunciada` / `sugerencia_recibida`: exigen su esquema en
    `contratos/esquemas-eventos/` (fuera de la lista). NO se emiten: PENDIENTE declarado (lo pide el prompt L2).
  - **AMB-L2-3 Lista de groserías**: catálogo INTERNO declarado (no oficial), corto, en `FiltroDeTexto`. Se amplía o
    se mueve a semilla administrable en la Ola 2 · Pablo / legal (A7).
  - **AMB-L2-4 Denunciar una reseña ya EN_REVISION por otra persona**: el contrato dice «no existe o no está visible →
    404». Supuesto: solo se denuncian reseñas `PUBLICADA` (la que ya está en revisión no está visible) · Pablo.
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
**Estado:** EN CURSO — falta H1.S6.M3 (PR y CI)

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
| H1.S6.M3 | `REPORTE.md` + PR a dev con CI verde, sin merge | CI sin rojos reales | `gh api …/check-runs` pegado | EN CURSO — falta: push, PR a dev y CI verde |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| L1 cambia `RutasDeLaTienda` (superclase) en paralelo | conflicto de merge | no se toca; L2 solo cambia su archivo |
| Piso de cobertura (trinquete 0.81/0.73) | CI roja | pruebas unitarias y de integración de todo lo nuevo |
| El nombre del autor no existe en publicidad | contrato incompleto | AMB-L2-1: puerto + doble declarado en 3 niveles |
| Manejo de 404/409 sin tocar `ErroresDeCompras` | 500 en vez de código | `@ExceptionHandler` locales en `RutasDeResenasYSugerencias` (Spring los prioriza sobre los advices) |
