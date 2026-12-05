# Reporte — MKT Ola 1 · L2: reseñas, sugerencias y «Mis compras»

> **AVANCE: 13 / 14 — 92,9 %.**

- Fecha: 2026-12-05 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mkt-ola1-L2-resenas` (base `origin/claude/marketplace-ola1-plan`, PR #613 sin mergear)
- Microtareas del PLAN compartido que cierra este lote: H1.S4.M3, H1.S4.M4, H1.S4.M5, H1.S4.M6 (el PLAN compartido no se edita: lo actualiza la orquestadora o la mergeadora).
- Peldaño de evidencia alcanzado: backend publicidad **`TESTED`** (dirigidos verdes contra PostgreSQL 16 real + capa web + regresión del módulo: test 38, webTest 51, integrationTest 115, 0 fallas; gates del lote EXIT=0). No llega a `VERIFIED`: no se ejercitó el proceso arrancado por HTTP ni el despliegue en TEST (ver «No cubierto»). Lo que falta para 14/14 es la CI del PR (H1.S6.M3).

## Completado

| ID | Qué se logró (observable) | Comando de verificación | Resultado |
|---|---|---|---|
| H1.S1.M1 | `FiltroDeTexto` enmascara correos, teléfonos/documentos (≥7 dígitos o con sigla CI/NIT) y groserías (catálogo interno) y dice si enmascaró y si quedó vacío | `gradlew :servicios:publicidad:test --tests '*FiltroDeTextoTest'` | PASS 19/19 · `evidencia/h1-s1-m1-filtro-de-texto.txt` |
| H1.S2.M1 | Reseña con la elegibilidad EN LA ESCRITURA (`INSERT … SELECT` por id + comprador + estado entregado, `ON CONFLICT DO NOTHING`), respuesta y paso a revisión con precondición en el `UPDATE`, agregado contando solo PUBLICADAS (H1.S4.M3/M5) | `gradlew :servicios:publicidad:integrationTest --tests '*CU141*'` | PASS 23/23 · mutante BOLA detectado · `evidencia/h1-s2-s3-integracion-cu141-cu142.txt`, `h1-s2-m1-mutante-bola.txt` |
| H1.S2.M2 | Sugerencia atada por la escritura a la compra entregada más reciente con ese socio; LEIDA con precondición | `… --tests '*CU142*'` | PASS 11/11 |
| H1.S2.M3 | «Mis compras»: solo `comprada_por = actor`, `creada_en DESC, id DESC`, cursor, `puedeCalificar` y `resenaId` (H1.S4.M6) | `… --tests '*CU141Test'` («cuadre: «Mis compras»…») | PASS |
| H1.S3.M1 | `CU141CalificarCompra`: calificar, responder, denunciar (H1.S4.M4), listar reseñas con resumen | integrationTest CU141* | PASS (5 escenarios gherkin + 18 rechazos/cuadres) |
| H1.S3.M2 | `CU142SugerirAlSocio`: sugerir, listar del socio, listar mías | integrationTest CU142* | PASS (3 escenarios gherkin + 8) |
| H1.S3.M3 | `ConsultarMisCompras` | integrationTest CU141Test | PASS |
| H1.S3.M4 | Dos `calificarCompra` en paralelo, claves distintas, misma compra → una reseña y un `Conflicto AP-CU141-02` | `CU141Test.dosCalificacionesSimultaneas` | PASS · `evidencia/dod-4-concurrencia.txt` |
| H1.S4.M1 | `RutasDeResenasYSugerencias` sin ningún 501; 404/409/400 de cursor por manejadores locales | `gradlew :servicios:publicidad:webTest --rerun` | PASS 51/51 · `evidencia/h1-s4-webtest.txt` |
| H1.S4.M2 | Matriz negativa por operación (401, 403, 400 sin clave / campo extra / rango, 404, 409, 422) | ídem | PASS (14 pruebas de L2) |
| H1.S5.M1 | 9 ejemplos del simulado (ok / límite vacío / adverso / rechazo con el código real) | `node validar-ejemplos.mjs …` (réplica de `ejemplos-contra-esquema.spec.ts`) | PASS 36 / FAIL 0; falla ante un mutante · `evidencia/h1-s5-m1-simulado.txt` |
| H1.S6.M1 | DoD de L2 de LOTES-OLA-1.md | `generar_ddl.py` + `git diff --exit-code -- sql/`, `aplicar.sql`, gradle (4 tareas + cobertura), 3 verificadores | todos EXIT=0 · `evidencia/dod-1…4` |
| H1.S6.M2 | Reporte de seguridad (regla 90.6): 14 amenazas con control archivo:línea, prueba y residual | — | `evidencia/seguridad.md` |

## A medias

### H1.S6.M3 — PR a dev con CI verde
- Qué anda: todo el DoD local en verde (arriba).
- Qué no anda: todavía no hay resultado de CI (se escribe este reporte antes de abrir el PR, como pide la regla 40).
- Qué falta exactamente: push de `claude/mkt-ola1-L2-resenas`, abrir el PR a `dev` «MKT Ola 1 · L2: reseñas, sugerencias y Mis compras», esperar la CI y corregir rojos reales; comentario final en el PR con SHAs, CI y la tabla de microtareas.
- Dónde quedó: rama `claude/mkt-ola1-L2-resenas`; el código compila y las suites del módulo pasan.

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| Eventos `publicidad.resena_publicada`, `publicidad.resena_denunciada`, `publicidad.sugerencia_recibida` | PENDIENTE declarado (lo ordena el prompt L2) | La orquestadora agrega sus esquemas en `contratos/esquemas-eventos/` (fuera de la lista L2) y un lote los emite por outbox desde `CU141CalificarCompra` / `CU142SugerirAlSocio` |
| Autor público real (nombre de pila + inicial) | BLOQUEADO para producción, cerrado contra un doble | Contrato de identidad → publicidad (API o evento con nombre de pila e inicial). Simulado en tres niveles (regla 65): correcto «Ana P.», límite «Luis» (sin apellido) y nombre en blanco, inválido (identidad no responde / no lo sabe → «Comprador verificado»). Prueba: `CU141Test` «cuadre: el autor sale como nombre de pila…». Depende de la orquestadora / Pablo |

## Evidencia

Índice de `evidencia/` (salidas literales):

| Archivo | Qué contiene |
|---|---|
| `h1-s1-m1-filtro-de-texto.txt` | unitarios de `FiltroDeTexto` (tres niveles) |
| `h1-s2-s3-integracion-cu141-cu142.txt` | 34 pruebas de integración de CU-141/142 con sus nombres |
| `h1-s2-m1-mutante-bola.txt` | rojo esperado al quitar el filtro BOLA y restauración |
| `h1-s4-webtest.txt` | webTest del módulo y la clasificación del primer rojo (TEST_BUG) |
| `h1-s5-m1-simulado.txt` + `validar-ejemplos.mjs` | validación de los 9 ejemplos y el validador usado |
| `dod-1-deriva-y-aplicar.txt` | `generar_ddl.py` sin diff en `sql/` y `aplicar.sql` EXIT=0 |
| `dod-2-gradle.txt` | spotless, test, webTest (`--rerun`), integrationTest, cobertura; totales por corredor |
| `dod-3-verificadores.txt` | `verificar_pruebas_web.py`, `verificar_criterios.py --servicio publicidad`, `verificar_boveda.py` |
| `dod-4-concurrencia.txt` | la prueba de concurrencia y qué afirma |
| `seguridad.md` | reporte de seguridad (regla 90.6) |

```text
$ ./gradlew :servicios:publicidad:spotlessApply :servicios:publicidad:test :servicios:publicidad:webTest :servicios:publicidad:integrationTest :servicios:publicidad:jacocoTestCoverageVerification --no-daemon
BUILD SUCCESSFUL in 1m 2s
test: clases=7 tests=38 skipped=0 failures=0 errors=0
webTest: clases=9 tests=51 skipped=0 failures=0 errors=0
integrationTest: clases=22 tests=115 skipped=0 failures=0 errors=0

$ python3 scripts/verificar_criterios.py --servicio publicidad
casos de uso implementados y verificados: 9
pendientes de implementar (1): CU-140 (publicidad)
Sin divergencias entre la boveda y el codigo.
```

**Regla 91 (dinero):** L2 no calcula, mueve, deduce ni promete importes. Lo único con importe es «Mis compras», que
muestra `compra_a_aliado.monto` tal cual (`BigDecimal`, escala 2 con `RoundingMode.UNNECESSARY`, moneda al lado, como
`RutasDeComprasAAliados`). Los puntos 91.6 (asientos, cuadre, reversa, redondeo) no aplican: no hay asiento. Las
calificaciones usan `CalificacionAgregada` (suma exacta en enteros, HALF_UP), sin `double`.

**Regla 97 (esquema):** no se tocó el esquema ni las semillas; deriva verificada sin diff (`dod-1`).

## No cubierto

- **La carrera de concurrencia por HTTP contra el proceso arrancado**: se probó a nivel de caso de uso contra
  PostgreSQL real (una reseña, un `Conflicto AP-CU141-02`) y por separado que la web traduce ese `Conflicto` a 409.
  No se arrancó el servicio con dos `curl` simultáneos.
- **Despliegue en TEST y el recorrido E2E desde la app**: fuera de este lote (H1.S5.M6 de la mergeadora/despachadora).
- **`vitest` del paquete simulado**: no se pudo instalar (corepack no llega a `repo.yarnpkg.com`; `npm install` del
  paquete completo falla con `Cannot read properties of null (reading 'edgesOut')`). Se validó con una réplica fiel
  de `ejemplos-contra-esquema.spec.ts` (Ajv 2020 + formatos); la CI corre la spec real.
- **Autor real**: solo contra el doble (ver Pendiente).
- **Rate limiting** de las escrituras y **auditoría de lectura**: ver `seguridad.md` («Fuera de este gate»).
- Los 9 ejemplos del simulado solo se validaron contra el esquema; no se levantó el servidor Scalar.

## Desvíos del plan

- Piezas compartidas **anidadas** y no en archivos propios, porque la lista de L2 es cerrada (regla 70.4.9):
  `Cursor`, `Pagina`, `NoEncontrado`, `Conflicto`, `RechazosDeLaBase` y el texto publicable viven en
  `ConsultarMisCompras`; el puerto `NombreDelAutor`, `NombreDePersona` y `AutoresPublicos` viven en
  `CU142SugerirAlSocio`. Separarlos es una mejora para después del merge de la Ola 1.
- Los tests de listados (reseñas con resumen y sugerencias) viven en `MisComprasWebTest` y no en
  `ResenasYSugerenciasWebTest`, por el tope de 300 líneas del barrido.
- Los 404/409/400 se traducen con `@ExceptionHandler` **locales** en `RutasDeResenasYSugerencias` (no se tocó
  `ErroresDeCompras`, que no es de L2).

## Riesgos residuales

- **Idempotencia de responder y denunciar sin columna de clave** (brecha de esquema): la denuncia deriva su id de la
  clave (`UUID.nameUUIDFromBytes("denuncia:" + clave)`), así que repetir la clave devuelve la misma denuncia; la
  respuesta se reconoce por contenido (mismo representante y mismo texto → 200 igual; distinto → 409 AP-CU141-04). Una
  clave usada para responder no queda registrada: no se detecta su reuso en otra operación. **Cambio exacto que haría
  falta (para la orquestadora):** en `docs/entidades/14_publicidad_campanas.md`, `denuncia_resena.clave_idempotencia
  VARCHAR(100) NOT NULL` con UNIQUE `uq_denuncia_resena_clave_idempotencia`, y `resena_compra.respuesta_clave_idempotencia
  VARCHAR(100) NULL` con UNIQUE parcial; regenerar con `generar_ddl.py`.
- **Filtro heurístico**: un documento de <7 dígitos sin sigla, o un número escrito en palabras, no se enmascara; un
  monto de 7+ dígitos sí (se tapa de más). La denuncia queda como segunda barrera.
- **Índice para «Mis compras»**: la consulta filtra por `compra_a_aliado.comprada_por` y ordena por `creada_en, id`;
  no verifiqué con `EXPLAIN` si hay un índice compuesto (no se puede agregar DDL desde L2). Con volumen podría hacer
  falta `ix_compra_a_aliado_comprada_por_creada_en (comprada_por, creada_en DESC, id DESC)`.
- La superclase `RutasDeLaTienda` la cambia L1 en paralelo: el merge de L1 y L2 no comparte archivos, pero la mergeadora
  tiene que correr el webTest del módulo con los dos juntos.

- **Candado `blocker_gate.py` al cerrar el turno**: marca `H9.S1.M5 [BLOQUEADO]` de
  `docs/trabajo/2026-12-04-corr-b-alta/PLAN.md` (trabajo CORR-B, ajeno a L2 y ya presente en la rama base). Esa fila
  ya declara el contrato simulado en tres niveles (`refresco_sin_respuesta_test.dart`), pero el candado no lo
  reconoce con ese formato. No se edita desde L2 (archivo fuera de la lista, regla 70.4.9 y regla 00 §3): queda para
  quien es dueño de CORR-B o para la orquestadora (reformular la fila o el reconocimiento del candado).

## Decisiones y ambigüedades

| # | Decisión / supuesto | A quién confirmar |
|---|---|---|
| AMB-L2-1 | Autor público por puerto `NombreDelAutor`; en producción «Comprador verificado» hasta tener contrato con identidad | Orquestadora / Pablo |
| AMB-L2-2 | Eventos de reseña/denuncia/sugerencia no se emiten (exigen esquema fuera de la lista) | Orquestadora |
| AMB-L2-3 | Lista de groserías: catálogo INTERNO corto en `FiltroDeTexto`, no oficial | Pablo / legal (A7) |
| AMB-L2-4 | Solo se denuncia una reseña `PUBLICADA`; la que ya está `EN_REVISION` responde 404 («no visible»), salvo que quien pide ya la haya denunciado (409 AP-CU141-05) | Pablo |
| AMB-L2-5 | `listarResenasDeSocio` de socio no ACTIVO → 404; de publicación que no está a la venta → 404 (mismas condiciones que la compra) | Pablo |
| AMB-L2-6 | El cursor inválido de los listados de L2 responde `AP-CU140-05` (lo fija el contrato 1.3.0) | — (contrato) |
| AMB-L2-7 | Texto de reseña en blanco = sin texto (201); texto que solo trae datos personales o groserías = 422 AP-CU141-03 | Pablo (A7) |
| AMB-L2-8 | Responder se permite sobre una reseña en cualquier estado de moderación (es del socio) | Pablo |
| AMB-L2-9 | Las sugerencias `OCULTA` no se muestran al socio; en «mis sugerencias» la persona ve las suyas en cualquier estado | Pablo |
| AMB-L2-10 | Ejemplos del simulado con datos SINTÉTICOS (socio «Café de Caranavi S.R.L.», URL `cdn.ejemplo.bo`), no reales | — |
