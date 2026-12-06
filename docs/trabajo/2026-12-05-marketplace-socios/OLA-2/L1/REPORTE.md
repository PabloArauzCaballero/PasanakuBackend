# Reporte — MKT Ola 2 · L1: socios en publicidad (KYB, catálogo, usuarios, perfil, productos, ventas, analítica)

> **AVANCE: 46 / 47 — 97,9 %.** (24 del lote + 17 de los arreglos R0 + 6 de R1/R2 (H4 del PLAN); BLOQUEADO · DECISION_REQUIRED: R0.M15. CI del head `5ed68636e` verde salvo OSV-Scanner, rojo de `dev` ajeno a este PR (`evidencia/R0.M16-ci-head.txt`). Peldaño TESTED, contra dobles.)

## Arreglos de la revisión R0 (veredicto FAIL sobre `4b0f0fc80`, `veredictos/R0-641.md` en #644) — relevo 3

- Merge (no rebase) de `origin/claude/marketplace-ola2-plan` (#620 tras su R0, `8a6e8ab2e`) y de `origin/dev` dos veces (`f6a5b889f`, `ef90f38b7`): **sin conflictos**; `generar_ddl.py`, `generar_semillas.py` y `catalogo_de_datos.py --escribir` sin diff. El PR quedó `mergeable_state: clean`.
- En paralelo otra sesión corrigió la CI de #641 sobre la misma rama (SQL concatenado en tests y `clave_respuesta` de la respuesta transitoria de CU-141, `evidencia/L1-CI641-correccion.txt`); se integró por merge, sin pisar nada.

| Hallazgo R0 | Microtarea | Estado | Test que falla antes y pasa después | Evidencia |
|---|---|---|---|---|
| #1 ALTA representante nuevo sin cribado | R0.M1 | HECHO | `CU143RepresentanteYCribadoTest.cambiarRepresentanteInvalidaElCribado` | `evidencia/R0.M1-M4-M5-expediente.txt` |
| #2 ALTA bomba ZIP | R0.M2 | HECHO | `PlanillaHostilTest.bombaEnElZipDeImagenes`, `bombaEnElXlsx`, `topeDeEntradas` | `evidencia/R0.M2-M7-M11-M14-planilla.txt` |
| #3 socio SUSPENDIDO | R0.M3 | HECHO | `CU147…socioSuspendidoNoPublica`, `CU144…socioSuspendidoNoConfirma`, `CU146…socioSuspendidoNoEdita` | `evidencia/R0.M3-socio-no-operable.txt` |
| #4 observación pisada | R0.M4 | HECHO | `CU143RepresentanteYCribadoTest.cribadoNoPisaLaObservacionDelOperador` | `evidencia/R0.M1-M4-M5-expediente.txt` |
| #5 cuatro ojos incompleto (+ semilla 28) | R0.M5, R0.M0 | HECHO | `CU143ResolverExpedienteTest.elRepresentanteNoSeAprueba`, `unUsuarioDelSocioNoResuelve`; semilla resuelta por un 5.º usuario | `evidencia/R0.M1-M4-M5-expediente.txt`, `evidencia/R0.M0-semilla-28.txt` |
| #6 revocación perdida | R0.M6 | HECHO (503; outbox pendiente) | `CU145UsuariosDelSocioTest.revocarConIdentidadCaida` | `evidencia/R0.M6-revocar.txt` |
| #7 500 con NUL | R0.M7 | HECHO | `PlanillaHostilTest.nulDespuesDelEncabezado`, `noEsUtf8` | `evidencia/R0.M2-M7-M11-M14-planilla.txt` |
| #8 `logoUrl` sin filtro | R0.M8 | HECHO | `PerfilDelSocioWebTest.logoSoloHttps` | `evidencia/R0.M8-M12-perfil.txt` |
| #9 retención sin socio (regla 91) | R0.M9 | HECHO | `BilleteraPorHttpSocioTest.siFallaLeerElSocioNoRetiene` | `evidencia/R0.M9-retencion.txt` |
| #10 MinIO sin timeout | R0.M10 | HECHO | `AlmacenDelSocioPorMinioTest` (3) | `evidencia/R0.M10-almacen.txt` |
| #11 números de Excel | R0.M11 | HECHO | `PlanillaHostilTest.celdasNumericas` | `evidencia/R0.M2-M7-M11-M14-planilla.txt` |
| #12 proceso / CI | R0.M16, L1.M23 | A MEDIAS | — | CI del head en #641 |
| BAJA-1 orden de errores del perfil | R0.M12 | HECHO | `PerfilDelSocioWebTest.protegidoAntesQueDesconocido` | `evidencia/R0.M8-M12-perfil.txt` |
| BAJA-2 descarga | R0.M13 | HECHO (cabeceras; IP detrás de Kong pendiente) | `DocumentoDeSocioWebTest.descargarComoAdjunto` | `evidencia/R0.M13-descarga.txt` |
| BAJA-3 bordes CU-144 | R0.M14 | HECHO (parcial, ver Pendiente) | `PlanillaHostilTest.bordesDelXlsx`, `CU144…categoriaDesactivadaAlConfirmar` | `evidencia/R0.M2-M7-M11-M14-planilla.txt` |
| BAJA-4 invitación a un activo | R0.M15 | BLOQUEADO · DECISION_REQUIRED | — | ver Pendiente |


- Fecha: 2026-12-05 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mkt-ola2-L1-socios` (base `origin/claude/marketplace-ola2-plan`, PR #620 sin mergear; el merge pedido por el relevo 2 dio «Already up to date»: la orquestadora no tenía commits nuevos al arrancar)
- Relevos: la sesión de las 07:23 UTC dejó solo el PLAN; la de las 14:36 UTC dejó L1.M0 y H2.S1.M1. Este relevo hizo H2.S1.M2 en adelante, con commit + push después de cada microtarea.
- Peldaño de evidencia alcanzado: **TESTED** (pruebas dirigidas en verde contra PostgreSQL real, webTest con la matriz negativa, concurrencia real). No es `VERIFIED`: el servicio no se levantó entero contra identidad, cumplimiento, nucleo y MinIO reales (dobles declarados, regla 65), ver «No cubierto».
- CU-150: este lote usa **CU-150 = «Ver la analítica y el sentimiento del socio»** de la Ola 2. La Ola 3 (#619) también numera CU-150: no se renombró nada; lo resuelve la orquestadora.

## Completado

| ID | Qué se logró (observable) | Comando | Resultado |
|---|---|---|---|
| L1.M0 | Rol por socio en un solo lugar (`RolesDelSocio`): sin vínculo → 404; ATENCION no gestiona productos | `test --tests '*RolDelSocioTest'` | PASS 9/9 · `evidencia/L1.M0-RolDelSocioTest.txt` |
| H2.S1.M1 | Abrir / listar / ver el expediente KYB; NIT repetido 409 AP-CU143-01; misma clave → mismo expediente | `integrationTest --tests '*CU143*'` + webTest | PASS · `evidencia/H2.S1.M1-expediente.txt` |
| H2.S1.M2 | Documentos por tipo REAL (ejecutable renombrado → 422 AP-CU143-03 sin fila ni objeto), > 10 MB → 413, R-PUB-13 (uno VIGENTE por tipo), almacén caído → 503 sin fila, lectura auditada en `comun.registro_acceso_datos` | `test --tests '*TipoRealDeArchivoTest'` + `integrationTest --tests '*CU143*'` + webTest | PASS 3+5+4 · `evidencia/H2.S1.M2-documentos.txt` |
| H2.S1.M3 | Representante con `consultarNivelKyc`: BASICO → 409 AP-CU143-04; inexistente → 404; identidad caída/timeout → 503 AP-CU143-08 y nada cambia | `test --tests '*ClientesDelExpedientePorHttpTest'` + CU143 | PASS · `evidencia/H2.S1.M3-M5-representante-cribado-resolver.txt` |
| H2.S1.M4 | Cribado con `cribarContraparte` (COINCIDENCIA_POTENCIAL → OBSERVADO; misma clave → un cribado) y consumidor idempotente de `cumplimiento.cribado_resuelto` (evento repetido → `true / false`) | idem | PASS · idem |
| H2.S1.M5 | Resolver: cuatro ojos 403 AP-CU143-06, faltantes 409 AP-CU143-05, aprobado → socio ACTIVO + anunciante + evento en outbox en la misma transacción; R-PUB-12 exigido por la base | CU143 + webTest | PASS · idem |
| H2.S2.M1 | Plantilla CSV/XLSX con los encabezados del contrato; el lector lee su propia plantilla; XXE y bomba ZIP rechazados | `test --tests '*LectorDePlanillaTest'` + webTest | PASS 5+3 · `evidencia/H2.S2.M1-plantilla.txt` |
| H2.S2.M2–M4 | Carga con validación por celda (`12,5` → fila 2 CON_ERROR en `precio`/FORMATO), vista previa paginada, confirmación (3 publicaciones BORRADOR + pieza PENDIENTE), descarte; dos confirmaciones simultáneas → `[AP-CU144-03, CONFIRMADA]` y 3 publicaciones | `test --tests '*ValidadorDeFilaTest'` + `integrationTest --tests '*CU144*'` + webTest | PASS 4+8+4 · `evidencia/H2.S2.M2-M4-catalogo.txt` |
| H2.S3.M4 | Invitar (misma clave → un vínculo y un correo), listar, cambiar rol, revocar; último ADMIN → 409 AP-CU145-04 con la precondición en la escritura; dos ADMIN que se bajan a la vez → `[VENTAS, AP-CU145-04]` | `integrationTest --tests '*CU145*'` + `test --tests '*AccesosDeIdentidadPorHttpTest'` + webTest | PASS 7+3+5 · `evidencia/H2.S3.M4-M5-usuarios.txt` |
| H2.S3.M5 | `consultarRepresentacion` solo para `SERVICIO_NUCLEO_FINANCIERO`; sin vínculo → 404; `listarMisSocios` | idem | PASS · idem |
| H2.S4.M1 | Perfil con lista blanca; `razonSocial` → 422 AP-CU146-01 con el campo ANTES de la validación genérica; VENTAS → 403 | `integrationTest --tests '*CU146*'` + webTest | PASS 4+3 · `evidencia/H2.S4.M1-perfil.txt` |
| H2.S4.M2–M3 | Productos: alta en BOB con `BigDecimal`, imagen por tipo real, publicar sin pieza aprobada → 409 AP-CU147-02, ATENCION → 403 AP-CU147-04; carrera PAUSAR ‖ RETIRAR con la fila retenida hasta que ambos UPDATE esperan → `[PAUSADA, AP-CU147-01]` | `integrationTest --tests '*CU147*'` + webTest | PASS 7+5 · `evidencia/H2.S4.M2-M3-productos.txt` |
| H2.S5.M4 | Ventas: una fila por compra, sin totales, sin datos del comprador, cursor estable, ATENCION 403 AP-CU150-02, BOLA 404 | `integrationTest --tests '*VentasDelSocioRepositorioTest'` + webTest | PASS 3+2 · `evidencia/H2.S5.M4-ventas.txt` |
| H2.S5.M5 | `BilleteraPorHttp.retener` manda `socioComercialId` (leído de la compra); sin socio sale sin el campo; **si la lectura falla, ya no se retiene (falla cerrado, R0.M9)** | `test --tests '*BilleteraPorHttp*'` + integración | PASS 2 (+7 de `BilleteraPorHttpTest` previo) · `evidencia/H2.S5.M5-retencion-con-socio.txt` |
| H2.S7.M1 | Sentimiento por reglas: «no me gustó, llegó tarde» → NEGATIVA; negación simple dentro de la cláusula; frases antes que palabras | `test --tests '*MotorDeSentimientoTest'` | PASS 3 · `evidencia/H2.S7.M1-sentimiento.txt` |
| H2.S7.M2–M3 | Analítica (5 y 3 PUBLICADAS + 1 EN_REVISION → 4.0 con 2), rango 400 días → 400 AP-CU150-01, reseñas y respuesta (VENTAS 403, dos veces 409 AP-CU141-04, correo en el texto → 422), sugerencias y marcar leída idempotente; R-PUB-10/11 exigidas por la base | `integrationTest --tests '*CU150*'` + webTest | PASS 5+3 · `evidencia/H2.S7.M2-M3-analitica.txt` |
| L1.M20 | Semilla dev 28 sintética (socio ACTIVO con expediente APROBADO, ADMIN/VENTAS/ATENCION, 2 productos), idempotente | `generar_semillas.py` + `psql -f sembrar_dev.sql` ×2 | PASS conteos idénticos · `evidencia/L1.M20-semilla-28.txt` |
| L1.M22 | Gates del DoD de L1: deriva sin cambios, `test` 55 · `webTest` 86 · `integrationTest` 140 · `testBarrido` 2 (0 fallas), verificadores de pruebas web, criterios y bóveda en verde, publicidad sin código de pagos | `./gradlew :servicios:publicidad:spotlessApply test webTest integrationTest testBarrido` + `verificar_*` + grep | PASS · `evidencia/L1.M22-gradle.txt`, `evidencia/L1.M22-gates-python.txt` |
| L1.M21 | 30 ejemplos del simulado de las operaciones `/socios`, válidos contra el esquema | `python3 -I evidencia/generar_ejemplos_L1.py` | PASS 0 fallas · `evidencia/L1.M21-ejemplos-simulado.txt` |

`verificar_criterios.py --servicio publicidad`: 13 CU verificados, «Sin divergencias entre la boveda y el codigo» (CU-143, 144, 145, 146, 147 y 150 incluidos).

## A medias

### L1.M23 — PR #641 y su CI
- Qué anda: el PR existe (no draft), sin conflicto con `dev` (`mergeable_state: clean` tras los merges del relevo 3).
- Qué no anda: la CI del head final de los arreglos R0 todavía no terminó en verde al escribir esto (R0-641 #12 pedía bajarla a A MEDIAS hasta entonces).
- Qué falta exactamente: CI de #641 toda verde sobre el último head y el comentario `## LISTO PARA R1`.
- Dónde quedó: rama `claude/mkt-ola2-L1-socios`, compila y la suite local de publicidad corre (ver R0.M16).

### R0.M16 — gates locales y CI del head
- Qué anda: `verificar_criterios --servicio publicidad` (13 CU, sin divergencias), `verificar_seguridad`, `verificar_pruebas_web`, `verificar_boveda` en EXIT=0; cada microtarea R0 con su test dirigido en verde.
- Qué no anda: nada en rojo conocido; falta la evidencia final.
- Qué falta exactamente: la salida de `spotlessApply test webTest integrationTest testBarrido` completa sobre el head final y la CI del PR toda verde.
- Dónde quedó: rama `claude/mkt-ola2-L1-socios`.

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| R0.M15 (BAJA-4: invitar a alguien ya activo manda la invitación antes del 409) | BLOQUEADO · DECISION_REQUIRED | Publicidad no guarda el correo (B9) y `identidad.invitarUsuarioDeSocio` envía el correo al crear: detectarlo ANTES exige cambiar el contrato de identidad (p. ej. recibir `socioId` y no enviar si ya está vinculado). Decide la orquestadora / Pablo. |
| BAJA-3 restante | TODO (no se tomó) | Filas que empiezan con `#` se descartan sin aviso; comilla en medio de una celda abre comillas; imágenes con el mismo nombre en carpetas distintas se pisan; imágenes huérfanas de una importación descartada. Ninguno pierde dinero ni expone datos; quedan para un relevo. |
| Outbox `publicidad.usuario_del_socio_revocado` (CU-145) | Para la orquestadora | El evento no está declarado en ningún contrato ni tiene consumidor; R0.M6 tomó el mínimo del veredicto (503). |
| IP de origen detrás de Kong (BAJA-2) | Para la orquestadora | Declarar proxies de confianza (`server.forward-headers-strategy`) para todos los servicios. |
| 503/422 nuevos en el contrato | Para la orquestadora | `revocarUsuarioDelSocio` no declara 503 (AP-CU145-05); `cambiarEstadoDeProducto` y `confirmarImportacionDeCatalogo` no declaran 422 AP-CU144-04 (sí existe en el catálogo de códigos). |
| Pedido de R0 a la orquestadora | Para la orquestadora | Guardar `cribado_representante_id` y que R-PUB-12 exija que el cribado del expediente APROBADO sea el del representante vigente y que `resuelto_por` no sea el representante (hoy lo garantiza la escritura de L1, no la base). |

## Evidencia

Índice en `evidencia/` (salida literal recortada de cada corrida; los nombres de las pruebas son los escenarios gherkin de cada CU):

- `L1.M0-RolDelSocioTest.txt`, `H2.S1.M1-expediente.txt` (relevo anterior)
- `H2.S1.M2-documentos.txt` · `H2.S1.M3-M5-representante-cribado-resolver.txt`
- `H2.S2.M1-plantilla.txt` · `H2.S2.M2-M4-catalogo.txt`
- `H2.S3.M4-M5-usuarios.txt` · `H2.S4.M1-perfil.txt` · `H2.S4.M2-M3-productos.txt`
- `H2.S5.M4-ventas.txt` · `H2.S5.M5-retencion-con-socio.txt`
- `H2.S7.M1-sentimiento.txt` · `H2.S7.M2-M3-analitica.txt`
- `L1.M20-semilla-28.txt` · `L1.M21-ejemplos-simulado.txt` (+ `generar_ejemplos_L1.py`) · `L1.M22-gates-python.txt` · `L1.M22-gradle.txt`
- Arreglos R0 (cada uno con la salida ANTES —rojo— y DESPUÉS —verde—): `R0.M0-semilla-28.txt` · `R0.M1-M4-M5-expediente.txt` · `R0.M2-M7-M11-M14-planilla.txt` · `R0.M3-socio-no-operable.txt` · `R0.M6-revocar.txt` · `R0.M8-M12-perfil.txt` · `R0.M9-retencion.txt` · `R0.M10-almacen.txt` · `R0.M13-descarga.txt` · `R0.M16-gates.txt` · `L1-CI641-correccion.txt` (otra sesión)

Concurrencia, idempotencia y duplicados (salida literal):

```text
CONCURRENCIA | confirmarImportacionDeCatalogo x2 en paralelo -> [AP-CU144-03, CONFIRMADA] publicaciones creadas=3
CONCURRENCIA | cambiarRolDeUsuarioDelSocio x2 ADMIN->VENTAS en paralelo -> [VENTAS, AP-CU145-04]
CONCURRENCIA | cambiarEstadoDeProducto PAUSAR || RETIRAR -> [PAUSADA, AP-CU147-01] final=PAUSADA
IDEMPOTENCIA | subirDocumentoDeSocio x2 misma clave -> de054b10-… / de054b10-… objetos=1
IDEMPOTENCIA | cribado_resuelto x2 mismo event_id -> true / false
IDEMPOTENCIA | cargarImportacionDeCatalogo x2 misma clave -> 42fba6bf-… / 42fba6bf-…
IDEMPOTENCIA | invitarUsuarioDelSocio x2 misma clave -> 8d69ac16-… / 8d69ac16-… correos=1
IDEMPOTENCIA | crearProductoDelSocio x2 misma clave -> bf73ed34-… / bf73ed34-…
```

Dinero (regla 91): este lote no genera asientos ni mueve fondos. Los importes que toca (precio de producto, monto de venta) son `NUMERIC(14,2)` ↔ `BigDecimal` con moneda BOB y salen como cadena con dos decimales; las ventas no suman (el saldo es del mayor en nucleo, CU-148 lado L2). El único cambio en un flujo de dinero es el campo `socioComercialId` en la retención de CU-139 (atribución). Tras R0.M9, si no se puede saber si la compra es de un socio, la retención **no se pide** (falla cerrado, NO_DISPONIBLE, CU-139 compensa): nunca queda dinero atribuido a la cuenta equivocada. Precio de planilla numérico (XLSX de Excel): nunca se redondea; más de dos decimales queda como vino y es FORMATO.

## No cubierto

- **Contra dobles, no contra los servicios reales** (regla 65.4): identidad (`consultarNivelKyc`, `invitarUsuarioDeSocio`, `revocarAccesoDeSocio`), cumplimiento (`cribarContraparte`, evento `cribado_resuelto`), nucleo (`consultarCuentaBancariaDeSocio`, `socioComercialId` en `EntradaRetencion`) y el almacén MinIO. Los adaptadores HTTP se probaron contra servidores HTTP reales en el loopback (correcto, límite, inválido y sin respuesta dentro del timeout); falta la integración contra L2/L3 en TEST.
- El organismo de respuesta de CU-141 (Ola 1 L2) no existe en esta rama: la respuesta usa `RespuestaDeResenaTransitoria` (adaptador declarado, L1-B6).
- El contexto completo de Spring arranca en `integrationTest` (`Arranque*Test`, verde en M22), pero no se levantó el servicio contra los demás servicios reales ni se hizo E2E con el portal (L4).
- El consumidor Kafka se probó por su método `procesar` (sin broker).
- La prueba oficial del simulado (`ejemplos-contra-esquema.spec.ts`, Ajv) no corrió aquí: yarn 4/corepack no está disponible en este entorno; se validó con jsonschema 2020-12 y la corre la CI.

## Desvíos del plan

- Rutas del portal repartidas en una base abstracta nueva `socios/web/RutasDelPortalDelSocio` (dentro de `socios/`, en la lista) por el tope de 300 líneas; `RutasDelExpedienteDeSocio` la extiende.
- XLSX sin dependencia nueva (ZIP + StAX sin DTD) en lugar de Apache POI.
- `build.gradle.kts` + `gradle.lockfile` de publicidad: `libs.minio` y `compileOnly(libs.spotbugs.anotaciones)` para el adaptador del almacén; lockfile regenerado con `--write-locks` SOLO de publicidad (declarado, L1-A8).
- `ValidacionDelContratoDeSocios`: validador de `@Size` para `URI` para que el PATCH del perfil no responda 500 (brecha del generador, L1-B12).
- Los gates encontraron dos defectos reales y se corrigieron: un puerto de `dominio` dependía de jOOQ (movido a `aplicacion`) y dos archivos pasaban de 300 líneas (separados `LibroXlsx` y `VistaPreviaDeCatalogo`).
- Dos pruebas se corrigieron por `TEST_BUG` con causa demostrada: la carrera de CU-147 no garantizaba solapamiento (ahora retiene la fila y espera por condición en `pg_stat_activity`), y dos dobles web esperaban `limite=null` cuando el contrato aplica su valor por omisión.

- **Tras la primera CI del PR #641** (head `ffa1e43`, ya con la orquestadora y `dev` integradas por otra sesión): el guardián `verificar_seguridad.py` marcó «SQL concatenado» en concatenaciones de literales SQL (sin entrada externa) del repositorio de documentos y de seis pruebas; se pasaron a bloques de texto. El merge además trajo `resena_compra.clave_respuesta`, que el CHECK exige al responder: el adaptador transitorio de CU-141 ahora guarda la `Idempotency-Key` (misma clave = misma respuesta, otra clave = 409 AP-CU141-04). Suite completa de nuevo en verde: `evidencia/L1-CI641-correccion.txt`.

## Riesgos residuales

- Objetos huérfanos en el almacén si dos subidas con la misma clave compiten o si la transacción falla después de subir (sin fila que los nombre; el barrido de huérfanos es de plataforma).
- Revocar el último vínculo con identidad caída deja la asignación en identidad hasta que se repita la revocación; desde R0.M6 eso ya no responde 200 sino 503 AP-CU145-05, así quien revoca sabe que tiene que repetir.
- La invariante de los cuatro ojos completa (ni quien abrió ni el representante ni un vinculado resuelve) y «el cribado es del representante vigente» viven en la escritura de L1, no en un CHECK de la base (pedido registrado para la orquestadora).
- El 422 de campo protegido ya no depende del orden en que Jackson encuentra los campos (R0.M12: `ProtegidosDelPerfilPrimero` lee el cuerpo entero); los desconocidos siguen dependiendo de `FAIL_ON_UNKNOWN_PROPERTIES`.

## Decisiones y ambigüedades

Relevo 3 (R0), sin confirmación, con el supuesto tomado:
- R0-A1 · Al cambiar el representante con un cribado guardado, el expediente vuelve a `EN_REVISION` (lo que pidió el veredicto), salvo que el operador lo haya OBSERVADO con motivo; sin cribado previo no cambia de estado. Confirma: orquestadora.
- R0-A2 · Socio no operable: PUBLICAR/REANUDAR exigen socio `ACTIVO`; confirmar importación y editar el perfil admiten `POSTULADO` o `ACTIVO` (como `cargar`, CU-144 «SOCIO_NO_OPERABLE»); PAUSAR y RETIRAR se admiten siempre (reducen exposición). Código 422 AP-CU144-04 para las cuatro. Confirma: Pablo / orquestadora.
- R0-A3 · Cuatro ojos: tampoco resuelve quien tiene un vínculo ACTIVO con el socio (cualquier rol). Confirma: cumplimiento.
- R0-A4 · Topes de descompresión: 200 MB / 1000 entradas en el ZIP de imágenes y 20 MB / 1000 entradas en el XLSX (los del veredicto); timeouts del almacén PT3S / PT30S (sintéticos, en `application.yml`).
- R0-A5 · La predicción R0-620 #4 («la semilla 28 va a romper con el trigger en INSERT») no se reproduce (contraprueba en `evidencia/R0.M0-semilla-28.txt`); la semilla se reordenó igual.

Registradas con su supuesto y a quién confirmar en la tabla «Ambigüedades y brechas» del [PLAN.md](./PLAN.md): L1-A1…A22 y L1-B1…B13. Las que piden un cambio en un archivo congelado (contrato, modelo, generador, compose) llevan el cambio exacto para la orquestadora: B1 (`pieza_creativa.texto` 300→1000), B2 (ámbitos de archivo en plataforma), B3/B4 (clave de idempotencia en publicación/pieza/representante), B5 (ruta de imágenes), B6 (organismo CU-141), B7 (`ARCHIVOS_*`/`URL_CUMPLIMIENTO` en compose), B9 (nombre de pila desde identidad), B10 (`categoria_principal_id`), B11 (`url_recurso` NULL en PENDIENTE), B12 (`@Size` sobre `URI` en el generador), B13 (estados de venta).

Sin datos personales: todas las personas, comercios, NIT, correos y teléfonos de pruebas, semillas y ejemplos son sintéticos y declarados.


## Relevo R0 (4ª sesión): CI del head y merge con dev

Ver `evidencia/R0.M16-ci-head.txt`: merge de `origin/dev` (`aa8edf9ef`), clasificación de los rojos, arreglos propios (compose, barrido de salidas y de secretos con `ARCHIVOS_CLAVE` sin default, barril Dart y ejemplos del simulado regenerados) y el rojo ajeno de OSV-Scanner. El simulado generó para `verPerfilDelPortal` (404) el rechazo `AP-CU146-01` por una heurística del generador (comparte ruta con el PATCH): es salida del generador, a revisar por la orquestadora.

## Relevo R2 (arreglos del veredicto R2 · FAIL sobre `ec8f73258`)

Microtareas R1.M1 y R2.M1–M5 en el PLAN (H4-L1); evidencia `evidencia/R2.M1-M5-r2-641.txt`. Peldaño TESTED contra dobles de identidad/cumplimiento (sin integración real). El test de concurrencia usa dos conexiones reales contra PG16 y falla sin el `FOR SHARE` (`expected: 0`).
Gates locales: Gradle de publicidad (spotlessApply check integrationTest testBarrido) BUILD SUCCESSFUL; test 67 · webTest 89 · integrationTest 151 · testBarrido 2, 0 fallas; `verificar_boveda`, `verificar_seguridad`, `verificar_criterios` EXIT=0; generadores sin diff.
No cubierto: CI del head nuevo (aún sin correr al escribir esto); el endpoint HTTP de la carrera de punta a punta; la carrera entre dos `designarRepresentante` concurrentes (fuera del alcance de R1 #1); R0.M15 sigue DECISION_REQUIRED.
