# Plan — MKT Ola 2 · L1: socios en publicidad (KYB, catálogo, usuarios, perfil, productos, ventas, analítica)

- Fecha: 2026-12-05 (relevo 1 tras el corte de las 07:23 UTC; relevo 2 tras el de las 14:36 UTC: M0 y H2.S1.M1 estaban empujados, se sigue desde H2.S1.M2) · Repo: PasanakuBackend · Rama: `claude/mkt-ola2-L1-socios` (base `origin/claude/marketplace-ola2-plan`, PR #620 sin mergear)
- Predecesor: orquestadora de la Ola 2 ([../PLAN.md](../PLAN.md), [../LOTES-OLA-2.md](../LOTES-OLA-2.md) §L1).
- Resultado observable: las 37 operaciones `/socios/**` de `publicidad.yaml` 1.4.0 dejan de responder 501: el operador
  abre, documenta, criba y resuelve el expediente KYB (cuatro ojos); se importa el catálogo con vista previa por celda;
  el ADMIN del socio administra usuarios, perfil y productos; el portal ve ventas, analítica y sentimiento por reglas;
  nucleo-financiero pregunta `consultarRepresentacion`; y `BilleteraPorHttp` manda `socioComercialId` al retener.
- Kill-test: `./gradlew :servicios:publicidad:webTest` con alguna ruta `/socios` respondiendo 501, o
  `verificar_criterios.py --servicio publicidad` con un criterio de CU-143…147/150 sin prueba, o dos
  `confirmarImportacionDeCatalogo` simultáneas creando dos veces.

## Alcance

- IN: exactamente los archivos de «archivos L1» en `../LOTES-OLA-2.md`. Código nuevo en `bo.aportaya.publicidad.socios`
  (`dominio/`, `infraestructura/`, `aplicacion/`, `web/`), `SociosController`, `RutasDelExpedienteDeSocio`,
  `BilleteraPorHttp`, `application.yml`, `build.gradle.kts`, semilla dev 28, ejemplos del simulado, este PLAN/REPORTE.
- OUT (congelado o de otro lote): contratos `*.yaml`, `docs/entidades/**`, `docs/CasosDeUso/**`, `docs/Restricciones.md`,
  `sql/**` salvo dev 28, `plataforma/**`, `PublicidadController`, `RutasDeLaTienda`, `RutasDeResenasYSugerencias`,
  `RutasDeComprasAAliados`, `BilleteraDeCompras`, `CU139ComprarAAliado`, identidad, cumplimiento, nucleo, backoffice, portal.
- Dependencias simuladas (regla 65, dobles declarados en 3 niveles): identidad (`consultarNivelKyc`,
  `invitarUsuarioDeSocio`, `revocarAccesoDeSocio`), cumplimiento (`cribarContraparte`, evento `cribado_resuelto`),
  nucleo (`consultarCuentaBancariaDeSocio`), el organismo de respuesta de CU-141 (Ola 1 L2, sin rama todavía) y el
  almacén de objetos (MinIO).

### Ambigüedades y brechas registradas (supuesto → a quién confirmar)

| # | Tema | Supuesto tomado | Confirma |
|---|---|---|---|
| L1-A1 | ¿Qué `nivel_kyc` es «KYC aprobado» del representante? (`NivelKyc` = NINGUNO/BASICO/INTERMEDIO/COMPLETO) | Configuración `aportaya.socios.kyb.nivel-kyc-minimo`, por omisión `INTERMEDIO` (CI + selfie de CU-02) | Legal / cumplimiento |
| L1-A2 | `pieza_creativa.estado_moderacion` es `PENDIENTE` pero el contrato dice `EN_REVISION` | Se mapea `PENDIENTE` ↔ `EN_REVISION` en el borde; la base no cambia | Orquestadora (brecha B1) |
| L1-B1 | `pieza_creativa.texto` es `VARCHAR(300)` y el contrato admite 1000 | > 300 → 400 `AP-VAL-01` en `texto`; el cambio exacto: `texto VARCHAR(1000)` en `14_publicidad_campanas.puml` | Orquestadora |
| L1-B2 | `AlmacenDeArchivos` no tiene ámbito para documentos de socio (10 MB), planillas CSV/XLSX, ZIP ni WebP | Puerto propio `AlmacenDelSocio` con adaptador MinIO sobre la MISMA configuración `aportaya.archivos.*`; sin URL → 503 (falla cerrado). Cambio exacto en plataforma: `AmbitoArchivo.SOCIO_DOCUMENTO(10 MB, pdf/jpeg/png)`, `CATALOGO(50 MB, csv/xlsx/zip)`, `PRODUCTO(5 MB, jpeg/png/webp)` y `TipoPorContenido` con WebP/ZIP | Orquestadora |
| L1-B3 | `publicacion_comercial` y `pieza_creativa` no tienen `clave_idempotencia` | Identificador DERIVADO de la clave (`UUID.nameUUIDFromBytes`) + `ON CONFLICT (id) DO NOTHING`: la PK es la unicidad real | Orquestadora |
| L1-B4 | `representante_socio_comercial` sin clave | Id derivado de la clave (como B3) + `uq_representante_socio_usuario` | — |
| L1-B5 | No hay ruta para servir la imagen del producto | `url_recurso` guarda la clave del objeto; `imagenUrl` se arma con `aportaya.socios.productos.url-imagenes` (vacío → null) | Orquestadora |
| L1-B6 | El organismo de respuesta de CU-141 (Ola 1 L2) no existe en ninguna rama | Puerto `RespuestaDeResena` + adaptador TRANSITORIO declarado (UPDATE con precondición `respuesta_socio IS NULL`, rechaza correo/teléfono con 422 AP-CU141-03); se reemplaza por `CU141CalificarCompra` al mergear | Orquestadora |
| L1-B7 | `compose`/Coolify no pasan `ARCHIVOS_*` ni `URL_CUMPLIMIENTO` a publicidad | Valores con omisión segura en `application.yml`; sin almacén → 503 | Orquestadora / despachadora |
| L1-A3 | CU-150 «tendencia por semana (lunes, America/La_Paz)» | `date_trunc('week', creada_en AT TIME ZONE 'America/La_Paz')` | — |
| L1-A6 | Rastro de lectura de un documento del socio: `registro_acceso_datos.usuario_afectado_id` es un usuario y el socio no lo es | Afectado = representante legal; sin representante, quien subió el documento | Cumplimiento |
| L1-A7 | Código del 413 (el CU dice solo «413») | `AP-VAL-02` con `detalle.campo = archivo` | Orquestadora |
| L1-A8 | `build.gradle.kts`/`gradle.lockfile` de publicidad: `libs.minio` + `compileOnly(spotbugs)` para el adaptador del almacén | Lockfile regenerado con `--write-locks` SOLO de publicidad | — |
| L1-A9 | `designarRepresentanteLegal` con un usuario que identidad no conoce | 404 (el contrato: «el socio o el usuario no existen»), no 409-04 | — |
| L1-A10 | `solicitarCribadoDeSocio` sin representante | 409 AP-CU143-05 con `faltantes=[REPRESENTANTE_LEGAL]` (contrato) | — |
| L1-A11 | R-UIF-14 lo cumple cumplimiento (L3); en publicidad solo se prueba que el consumidor rechaza un resultado fuera de CONFIRMADA/DESCARTADA | — | Orquestadora |
| L1-A12 | 503 de CU-144 si el almacén no responde (el contrato no lo lista) | 503 AP-CU143-08 (DEPENDENCIA_NO_DISPONIBLE compartido) | Orquestadora |
| L1-A13 | `imagen` obligatoria en la planilla (`pieza_creativa.url_recurso` es NOT NULL) | vacía → OBLIGATORIO | Orquestadora |
| L1-A14 | `vigenteHasta` AAAA-MM-DD | vigente hasta el inicio del día siguiente en America/La_Paz; hoy o pasado → FUERA_DE_RANGO | — |
| L1-A15 | Rutas del portal repartidas en `socios/web/RutasDelPortalDelSocio` (base abstracta) por el tope de 300 líneas | patrón `RutasDeLaTienda` | — |
| L1-A16 | `UsuarioDelSocio.nombre` en la lista: publicidad no guarda el nombre (brecha L1-B9) | lista con «Nombre no disponible»; la invitación devuelve el nombre de pila e inicial que dio quien invitó; `correoEnmascarado` null | Orquestadora |
| L1-A17 | Revocar el último vínculo con identidad caída | el vínculo queda REVOCADO (el portal ya da 404); repetir la revocación reintenta `revocarAccesoDeSocio` | Orquestadora |
| L1-B10 | `categoriaPrincipal` del perfil no tiene columna | se muestra derivada (la categoría más frecuente de sus productos no retirados); editarla → 400 AP-VAL-01 con el campo. Cambio exacto: `socio_comercial.categoria_principal_id UUID NULL` FK `categoria_comercial` | Orquestadora |
| L1-B12 | El generador pone `@Size` sobre `URI` (`EntradaPerfilDelSocio.logoUrl`): todo PATCH del perfil daba 500 | validador `@Size` para `URI` registrado en `socios/web/ValidacionDelContratoDeSocios` (sin tocar contrato ni generados) | Orquestadora (generador) |
| L1-A18 | PATCH del perfil sin `JsonNullable` | null = sin cambio (no se puede vaciar un campo por PATCH) | Orquestadora |
| L1-B11 | `pieza_creativa.url_recurso` NOT NULL y el alta uno a uno llega sin imagen | se guarda el marcador `socios/sin-imagen` (imagenUrl null) hasta `subirImagenDeProducto`. Cambio exacto: `url_recurso` NULL mientras `estado_moderacion = PENDIENTE` | Orquestadora |
| L1-A19 | Editar título/texto/imagen de un producto PUBLICADA | la pieza vuelve a PENDIENTE y el producto pasa a PAUSADA en la misma transacción (R-PUB-04); REANUDAR exige la pieza APROBADA | Producto (Pablo) |
| L1-A20 | Transición de producto concurrente | precondición = el estado LEÍDO (`UPDATE … WHERE estado = <leído>`): de dos simultáneas gana una | — |
| L1-B13 | Estados de `compra_a_aliado` ≠ enumerado de `VentaDelSocio` | LIBERADA+motivo CANCELADA → CANCELADA; LIBERADA por otro motivo → VENCIDA; PENDIENTE_RETENCION/RECHAZADA no se listan; `entregadaEn` null (no hay columna); `comprador` = «Cliente de AportaYa» (B9) | Orquestadora |
| L1-A21 | Sentimiento de una reseña sin texto | decide `estrellas_socio`: 4–5 positiva, 3 neutra, 1–2 negativa; con texto sin términos → neutra | Producto (Pablo) |
| L1-A22 | Autor de reseñas y sugerencias en el portal | «Cliente de AportaYa» (B9: publicidad no tiene nombres) | Orquestadora |
| L1-A4 | Numeración CU-150 compartida con la Ola 3 (#619) | Se usa CU-150 de esta ola sin renombrar; constancia en el REPORTE | Orquestadora |

## H2-L1 — Socios en publicidad

**CA:** Dado un operador y un socio con su expediente, cuando se completan documentos, KYC, cribado y cuenta y otro
operador aprueba, entonces el socio queda ACTIVO; el ADMIN gestiona usuarios, perfil y productos; las rutas del portal
devuelven 404 a quien no representa al socio y 403 al rol insuficiente.
**DoD:** los comandos de «DoD» de L1 en `../LOTES-OLA-2.md` con salida literal en `evidencia/`.
**Estado:** HECHO (24/24 microtareas; la CI del PR #641 se sigue en el PR)

### H2.S0L1 — Base común del lote
**CA:** el rol por socio se resuelve en un solo lugar y los errores del lote salen con su estado HTTP.
**DoD:** `./gradlew :servicios:publicidad:test --tests '*socios*'` verde.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| L1.M0 | `RolDelSocio`, `RolesDelSocio` (helper (socio, actor) → rol o 404), `ErrorDeSocio` + advice de errores, configuración | ATENCION no gestiona productos; sin vínculo → 404 | `test --tests '*RolDelSocioTest'` | HECHO (9/9, `evidencia/L1.M0-RolDelSocioTest.txt`) |

### H2.S1 — CU-143 expediente KYB
**CA:** ver `../LOTES-OLA-2.md` §L1 (NIT repetido 409-01, clave 422-02, tipo real 422-03, > 10 MB 413, KYC 409-04, caída 503-08, faltantes 409-05, cuatro ojos 403-06).
**DoD:** unitarios `TipoRealDeArchivo` + `CU143*Test` (PG real) + webTest.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H2.S1.M1 | abrir / listar / ver expediente | NIT repetido → 409 AP-CU143-01; misma clave → mismo expediente | `integrationTest --tests '*CU143*'` | HECHO (8 integración + 8 web, `evidencia/H2.S1.M1-expediente.txt`) |
| H2.S1.M2 | subir / descargar documento (tipo real, ≤ 10 MB, R-PUB-13, lectura auditada) | PDF renombrado → 422 AP-CU143-03; > 10 MB → 413 | `test --tests '*TipoRealDeArchivoTest'` + CU143 | HECHO (3 unit + 5 integración + 4 web, `evidencia/H2.S1.M2-documentos.txt`) |
| H2.S1.M3 | designar representante con `consultarNivelKyc` (doble 3 niveles) | sin KYC → 409 AP-CU143-04; caído/timeout → 503 AP-CU143-08 | `test --tests '*ClientesDelExpedientePorHttpTest'` + CU143 | HECHO (`evidencia/H2.S1.M3-M5-representante-cribado-resolver.txt`) |
| H2.S1.M4 | cribado con `cribarContraparte` + consumidor idempotente de `cribado_resuelto` | COINCIDENCIA_POTENCIAL → OBSERVADO; evento repetido no duplica | `test --tests '*ClientesDelExpedientePorHttpTest'` + CU143 | HECHO (`evidencia/H2.S1.M3-M5-representante-cribado-resolver.txt`; consumidor `ConsumidorDeCribadosKafka`) |
| H2.S1.M5 | resolver con faltantes, cuatro ojos y R-PUB-12 | sin cribado limpio → 409-05 con faltantes; abridor → 403-06; aprobado → socio ACTIVO | CU143 + webTest | HECHO (`evidencia/H2.S1.M3-M5-representante-cribado-resolver.txt`) |

### H2.S2 — CU-144 carga de catálogo
**CA:** precio `12,5` → error (fila, `precio`, `FORMATO`); confirmar con errores → 409-02; dos confirmaciones → una creación.
**DoD:** unitarios `LectorDePlanilla`/`ValidadorDeFila` + `CU144*Test` con concurrencia.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H2.S2.M1 | plantilla CSV y XLSX | encabezados = columnas del contrato | webTest + `LectorDePlanillaTest` (lee su propia plantilla) | HECHO (5 unit + 3 web, `evidencia/H2.S2.M1-plantilla.txt`; XLSX sin dependencia nueva: ZIP + StAX sin DTD) |
| H2.S2.M2 | cargar con validación por celda | `12,5` → CON_ERROR en `precio` | `test --tests '*ValidadorDeFilaTest'` + CU144 | HECHO (`evidencia/H2.S2.M2-M4-catalogo.txt`) |
| H2.S2.M3 | ver importación paginada | filas por número con sus errores | CU144 | HECHO (`evidencia/H2.S2.M2-M4-catalogo.txt`) |
| H2.S2.M4 | confirmar / descartar (R-PUB-14, precondición en la escritura) | 409-02; carrera → una sola creación | CU144 concurrencia | HECHO (`evidencia/H2.S2.M2-M4-catalogo.txt`: `[AP-CU144-03, CONFIRMADA]`, 3 publicaciones) |

### H2.S3 — CU-145 usuarios del socio (lado publicidad)
**CA:** primer ADMIN solo con socio ACTIVO y ≥ 1 publicación (409-02); VENTAS → 403-03; último ADMIN → 409-04; identidad caída → 503-05 sin vínculo.
**DoD:** `CU145*Test` + `AccesosDeIdentidadPorHttpTest` (3 niveles) + webTest.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H2.S3.M4 | invitar, listar, cambiar rol, revocar, listarMisSocios | misma clave → un vínculo; último ADMIN → 409-04 (en la escritura) | CU145 | HECHO (`evidencia/H2.S3.M4-M5-usuarios.txt`) |
| H2.S3.M5 | `consultarRepresentacion` (solo `SERVICIO_NUCLEO_FINANCIERO`) | sin vínculo → 404 | webTest + CU145 | HECHO (`evidencia/H2.S3.M4-M5-usuarios.txt`) |

### H2.S4 — CU-146 perfil y CU-147 productos
**CA:** protegido → 422-01 con el campo; desconocido → 400; publicar sin pieza aprobada → 409-02; carrera → una gana; ATENCION → 403-04.
**DoD:** `CU146*Test`, `CU147*Test` (concurrencia real), webTest.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H2.S4.M1 | ver / editar perfil con lista blanca | `razonSocial` → 422 AP-CU146-01 | CU146 + webTest | HECHO (`evidencia/H2.S4.M1-perfil.txt`) |
| H2.S4.M2 | listar / crear / editar / imagen de producto | ATENCION → 403-04; precio `BigDecimal` | CU147 | HECHO (`evidencia/H2.S4.M2-M3-productos.txt`) |
| H2.S4.M3 | cambiar estado con `UPDATE … WHERE estado` | sin aprobar → 409-02; carrera → una 409-01 | CU147 concurrencia | HECHO (`evidencia/H2.S4.M2-M3-productos.txt`: `[PAUSADA, AP-CU147-01]` con la fila retenida hasta que ambos UPDATE esperan) |

### H2.S5 — ventas (CU-148, lado publicidad) y atribución de la retención
**CA:** una fila por compra sin totales, comprador como nombre de pila e inicial; la retención lleva `socioComercialId`.
**DoD:** `VentasDelSocioRepositorioTest` (PG real) + `BilleteraPorHttpSocioTest`.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H2.S5.M4 | `listarVentasDelSocio` | otro socio → 404; ATENCION → 403 | integration + webTest | HECHO (`evidencia/H2.S5.M4-ventas.txt`) |
| H2.S5.M5 | `BilleteraPorHttp` manda `socioComercialId` | el cuerpo de retener lo trae | `test --tests '*BilleteraPorHttpSocioTest'` | HECHO (`evidencia/H2.S5.M5-retencion-con-socio.txt`; `BilleteraPorHttpTest` previo sigue verde) |

### H2.S7 — CU-150 analítica, sentimiento, reseñas y sugerencias
**CA:** promedio de PUBLICADAS; «no me gustó, llegó tarde» → negativa; > 366 días → 400-01; VENTAS responde → 403-02.
**DoD:** `MotorDeSentimientoTest` + `CU150*Test` + webTest.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H2.S7.M1 | `MotorDeSentimiento` (normaliza, pesos, negación simple, estrellas sin texto) | «no me gustó» → negativa | `test --tests '*MotorDeSentimientoTest'` | HECHO (`evidencia/H2.S7.M1-sentimiento.txt`) |
| H2.S7.M2 | `verAnaliticaDelSocio` | agregados = reseñas PUBLICADAS; rango > 366 → 400 | CU150 | HECHO (`evidencia/H2.S7.M2-M3-analitica.txt`) |
| H2.S7.M3 | reseñas, respuesta (puerto CU-141), sugerencias, marcar leída | VENTAS → 403-02; ATENCION responde | CU150 + webTest | HECHO (`evidencia/H2.S7.M2-M3-analitica.txt`; respuesta por el adaptador TRANSITORIO de CU-141, L1-B6) |

### H2.S8L1 — Semilla, simulado, gates y entrega
**CA:** semilla dev sintética idempotente; ejemplos válidos; gates del DoD de L1 en verde; PR abierto.
**DoD:** comandos del DoD de L1 pegados en `evidencia/`.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| L1.M20 | semilla `28-socios-demo` (socio APROBADO, ADMIN/VENTAS/ATENCION, productos) | 2.ª corrida 0 inserts | `generar_semillas.py` + `psql -f sembrar_dev.sql` ×2 | HECHO (`evidencia/L1.M20-semilla-28.txt`: conteos idénticos entre corridas) |
| L1.M21 | ejemplos del simulado de las 37 operaciones | válidos contra el esquema | script de validación | HECHO (30 ejemplos, 0 fallas jsonschema; `evidencia/L1.M21-ejemplos-simulado.txt`) |
| L1.M22 | gates: deriva, webTest/test/integration/barrido, verificar_* , grep sin pagos | todos EXIT=0 | DoD de L1 | HECHO (`evidencia/L1.M22-gates-python.txt`, `evidencia/L1.M22-gradle.txt`: 293 pruebas, 0 fallas) |
| L1.M23 | REPORTE + PR a dev | PR abierto, no draft | `gh api` | HECHO (PR #641 → dev, aviso en #620) |

## Riesgos y bloqueos previstos

| Riesgo | Impacto | Mitigación |
|---|---|---|
| Tope de 300 líneas del barrido | `testBarrido` rojo | controladores delgados; mapeo en `socios/web` |
| `BilleteraDeCompras.retener` no trae el socio (no es de L1) | no se puede pasar por parámetro | `BilleteraPorHttp` lo lee de la compra por su id (dato propio de publicidad) |
| Dependencias de otros lotes sin implementar | L1 bloqueado | dobles declarados en 3 niveles (regla 65) |

## H3-L1 — Arreglos de la revisión R0 (veredicto FAIL sobre `4b0f0fc80`, `veredictos/R0-641.md` en #644)

- Relevo 3 (ARREGLADORA R0, 2026-12-05): merge (no rebase) de `origin/claude/marketplace-ola2-plan` (#620 tras su R0,
  `8a6e8ab2e`) y de `origin/dev` (`f6a5b889f`): ambos **sin conflictos**; `generar_ddl`, `generar_semillas` y
  `catalogo_de_datos --escribir` sin diff. Commit `ffa1e43b0`.
- Regla: cada hallazgo con un test que falla antes y pasa después; nada de debilitar tests ni tocar `scripts/ci/*`.

**CA:** Dado el veredicto R0-641, cuando se aplican los arreglos, entonces cada hallazgo ALTA/MEDIA tiene su test
dirigido en verde, la CI del head está toda verde y el PR no tiene conflicto con `dev`.
**DoD:** tests dirigidos + `:servicios:publicidad:test webTest integrationTest testBarrido` + `spotlessApply` +
`verificar_criterios --servicio publicidad` + CI de #641 verde; comentario `## LISTO PARA R1`.
**Estado:** EN CURSO

| ID | Hallazgo | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| R0.M0 | Merge #620 + dev; semilla 28 adaptada al trigger R-PUB-12 en INSERT (socio POSTULADO → expediente APROBADO → UPDATE a ACTIVO) y resuelta por un operador que no es el representante (hallazgo 5) | `aplicar.sql` + `sembrar_dev.sql` ×2 en PG16 EXIT=0 e idempotente | `generar_semillas.py` + psql PG16 ×2 | HECHO (`evidencia/R0.M0-semilla-28.txt`: 2 corridas `1|ACTIVO|1|3|3|2`) |
| R0.M1 | #1 ALTA: cambiar el representante invalida el cribado (`cribado_id/resultado_cribado = NULL`, estado `EN_REVISION`) en el mismo UPDATE | aprobar tras cambiar el representante → 409 AP-CU143-05 con `CRIBADO` | `integrationTest --tests '*CU143RepresentanteYCribadoTest'` | HECHO (`evidencia/R0.M1-M4-M5-expediente.txt`) |
| R0.M2 | #2 ALTA: bomba ZIP: contador global de bytes inflados (incluye entradas descartadas) + tope de entradas, en `VistaPreviaDeCatalogo` y `LibroXlsx` | entrada de alta compresión > tope → `PlanillaInvalida` (422) sin inflar todo | `test --tests '*LectorDePlanillaTest'` | HECHO (`evidencia/R0.M2-M7-M11-M14-planilla.txt`) |
| R0.M3 | #3: socio no ACTIVO no publica/reanuda productos, no confirma importación ni edita perfil (precondición en la escritura) | SUSPENDIDO → 422 AP-CU144-04 en las tres acciones | `integrationTest --tests '*CU147*' --tests '*CU144*' --tests '*CU146*'` | HECHO (`evidencia/R0.M3-socio-no-operable.txt`) |
| R0.M4 | #4: un cribado limpio no pisa la observación del operador (`motivo_decision IS NOT NULL` conserva OBSERVADO) | OBSERVADO por operador + cribado nuevo → sigue OBSERVADO | `integrationTest --tests '*CU143RepresentanteYCribadoTest'` | HECHO (`evidencia/R0.M1-M4-M5-expediente.txt`) |
| R0.M5 | #5: el representante legal no resuelve su propio expediente (403 AP-CU143-06, condición en el UPDATE) | representante aprueba → 403 | `integrationTest --tests '*CU143ResolverExpedienteTest'` | HECHO (`evidencia/R0.M1-M4-M5-expediente.txt`) |
| R0.M6 | #6: revocar con identidad caída → 503 AP-CU145-05 (el vínculo queda REVOCADO; el reintento vuelve a llamar) | `identidad.revocar=false` → 503; reintento con identidad sana → 200 | `integrationTest --tests '*CU145*'` | HECHO (`evidencia/R0.M6-revocar.txt`; outbox `_revocado` y el 503 en el contrato quedan para la orquestadora) |
| R0.M7 | #7: CSV con caracteres de control o UTF-8 inválido → `PlanillaInvalida` 422 (no 500) | NUL tras el byte 4096 → 422; Windows-1252 → 422 | `test --tests '*LectorDePlanillaTest'` | HECHO (`evidencia/R0.M2-M7-M11-M14-planilla.txt`) |
| R0.M8 | #8: `logoUrl` solo `https` con host; si no, 400 AP-VAL-01 `campo=logoUrl` | `javascript:`, `data:`, `http:` → 400 | `webTest --tests '*PerfilDelSocioWebTest'` | HECHO (`evidencia/R0.M8-M12-perfil.txt`) |
| R0.M9 | #9 (regla 91): si no se puede leer el socio de la compra, la retención NO se pide (falla cerrado; CU-139 compensa) | `SocioDeLaCompra` que lanza → no hay POST a nucleo y la retención falla | `test --tests '*BilleteraPorHttpSocioTest'` | HECHO (`evidencia/R0.M9-retencion.txt`) |
| R0.M10 | #10 (98.2): MinIO con timeouts explícitos configurables + circuito | servidor que no responde → corta en el timeout y el almacén responde «no disponible» | `test --tests '*AlmacenDelSocioPorMinioTest'` | HECHO (`evidencia/R0.M10-almacen.txt`) |
| R0.M11 | #11: celdas numéricas del XLSX (precio `<v>45</v>`, fecha serial) se aceptan | precio 45 → `45.00`; serial 46418 → fecha | `test --tests '*LectorDePlanillaTest'` | HECHO (`evidencia/R0.M2-M7-M11-M14-planilla.txt`) |
| R0.M12 | BAJA-1: un campo protegido junto a uno desconocido → 422 AP-CU146-01 (protegidos primero) | `{"otro":1,"razonSocial":"x"}` → 422 | `webTest --tests '*PerfilDelSocioWebTest'` | HECHO (`evidencia/R0.M8-M12-perfil.txt`) |
| R0.M13 | BAJA-2: descarga del documento con `Content-Disposition: attachment` y `nosniff` | cabeceras presentes | `webTest --tests '*DocumentoDeSocioWebTest'` | HECHO (`evidencia/R0.M13-descarga.txt`; la IP detrás de Kong queda para la orquestadora) |
| R0.M14 | BAJA-3: bordes CU-144 (desborde de referencia de celda, índice de sharedStrings fuera de rango → error, tope de entradas del ZIP, categoría desactivada al confirmar) | cada borde con su test | `test --tests '*LectorDePlanillaTest'` + CU144 | HECHO (desborde, sharedStrings, tope de entradas y categoría; el resto de BAJA-3 queda en el REPORTE; `evidencia/R0.M2-M7-M11-M14-planilla.txt`) |
| R0.M15 | BAJA-4: invitar a un usuario ya vinculado ACTIVO no manda la invitación de identidad | 409 AP-CU145-01 sin llamada a identidad | `integrationTest --tests '*CU145*'` | BLOQUEADO · DECISION_REQUIRED (orquestadora): publicidad no guarda el correo (brecha B9) e `invitarUsuarioDeSocio` de identidad manda el correo al crear; no hay forma de saber ANTES que el correo ya es de un usuario activo del socio sin cambiar el contrato de identidad (p. ej. que reciba `socioId` y no envíe si ya está vinculado). No es un bloqueo de ejecución que se pueda simular: es qué contrato se quiere |
| R0.M16 | #12: gates locales (spotless, testBarrido, verificar_criterios, suite de publicidad) y CI del head verde; comentario `## LISTO PARA R1` | CI toda verde, sin conflicto | `gh pr checks 641` | HECHO (head `5ed68636e`: todos los checks verdes salvo «Dependencias vulnerables (OSV-Scanner)», rojo de `dev` por minimatch 11.0.9, demostrado en `evidencia/R0.M16-ci-head.txt`; sin conflicto con dev) |

## H4-L1 — Arreglos de las revisiones R1 y R2 (#641)

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| R1.M1 | R1 #1: el cribado solo se guarda si el representante sigue siendo el cribado (EXISTS en el UPDATE, commits `782e453db`/`ec8f73258`) | representante cambia durante la llamada remota → 409 AP-CU143-05 `CRIBADO` | `integrationTest --tests '*CU143RepresentanteYCribadoTest'` | HECHO (orden secuencial; la carrera en vuelo se cerró en R2.M1, `evidencia/R2.M1-M5-r2-641.txt`) |
| R2.M1 | R2 #1 ALTA: `FOR SHARE` en el EXISTS de `guardarCribado` + test de concurrencia real con dos conexiones | `designarRepresentante(B)` en vuelo → `guardarCribado(A)` da 0 filas; sin el arreglo el test falla | test falla sin el arreglo (`expected: 0`) y pasa con él | HECHO (`evidencia/R2.M1-M5-r2-641.txt`) |
| R2.M2 | R2 #2: el test nuevo se admite en el gate de criterios (prefijo «concurrencia»), script intacto | `verificar_criterios --servicio publicidad` EXIT=0 | `python3 scripts/verificar_criterios.py --servicio publicidad` | HECHO |
| R2.M3 | R2 #3: `git merge origin/dev` y los 30 add/add de ejemplos regenerados con el generador, sin perder los de ninguna rama | merge sin conflictos; generadores sin diff | `yarn workspace @aportaya/simulado build` + generadores | HECHO (generado == dev en los 30) |
| R2.M4 | R2 #4 BAJA: el contrato dice que tras el 409 el reintento exige `Idempotency-Key` nueva (sin cambiar comportamiento) | texto en `publicidad.yaml` y en el mensaje | `verificar_criterios` + `check` | HECHO |
| R2.M5 | R2 #5 BAJA: estas microtareas con su evidencia en PLAN/REPORTE | PLAN y REPORTE actualizados | este archivo | HECHO |

