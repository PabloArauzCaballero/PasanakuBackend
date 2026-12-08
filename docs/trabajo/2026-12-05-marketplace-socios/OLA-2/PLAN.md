# Plan — Ola 2 del marketplace: socios (orquestadora, contrato primero)

- Fecha: 2026-12-05 · Repo: PasanakuBackend · Rama: `claude/marketplace-ola2-plan` (base `origin/claude/marketplace-ola1-plan`, PR #613 sin mergear)
- Predecesor: Ola 1 orquestadora (PR #613). Insumos: [../DECISIONES.md](../DECISIONES.md) (D1–D16, A1–A9) ·
  [../INVENTARIO.md](../INVENTARIO.md) (B8–B14) · [../PLAN.md](../PLAN.md) §H2 · [../LOTES-OLA-1.md](../LOTES-OLA-1.md) (archivos que NO se tocan).
- Resultado observable: un operador da de alta a un socio con su expediente KYB/KYP y su catálogo desde el
  backoffice; con la versión inicial lista el backend le manda las credenciales por correo; el socio entra a
  `apps/portal-socios`, edita lo no sensible, gestiona productos, ve ventas, saldo liberado desde el mayor, retira
  a su cuenta verificada (TEST), y ve un tablero de calificaciones y sentimiento por reglas.
- Kill-test de ESTA sesión (orquestadora): `python3 scripts/generar_ddl.py && git diff --exit-code -- sql/` da
  diff, o `aplicar.sql` falla en PostgreSQL 16, o un servicio tocado no compila con los 501 transitorios, o dos
  lotes de `LOTES-OLA-2.md` comparten un archivo.
- Kill-test de la Ola 2 completa: un usuario VENTAS del socio pide `solicitarRetiroDeSocio` y no recibe 404/403;
  o el saldo del portal no coincide con `SUM(movimiento_billetera)` de la cuenta del socio.

## Alcance

- IN (esta sesión): plan, ADR-065, CU-143…CU-150 con gherkin, modelo en los `.puml` (M14 publicidad, M10 billetera,
  M12 cumplimiento), restricciones R-PUB-12…14 · R-BIL-34…35 · R-UIF (cribado), semillas (política de token
  `INVITACION_SOCIO`, permiso `PORTAL_SOCIO`, términos de sentimiento PROPUESTOS), DDL regenerado, contratos OpenAPI
  aditivos (publicidad 1.4.0 con prefijo nuevo `/socios`, nucleo-financiero con `/billeteras-de-socio`, identidad con
  `/usuarios-de-socio`, cumplimiento con `/cribados`), prefijos en Kong regenerado, controladores 501 transitorios
  con su `@Permiso`, clientes y Postman regenerados, `LOTES-OLA-2.md` (4 lotes disjuntos con prompt), reporte, PR.
- OUT: implementación de negocio (la hacen las ejecutoras L1–L4); retiros en producción (bandera apagada hasta
  L-11, D4); IA o proveedor externo de sentimiento (D3); chat (Ola 3, carpeta `OLA-3/` intocable); `entregas`
  (ver ADR-065: el retiro del saldo propio del socio es un retiro de billetera, no un canje); todos los archivos
  de `LOTES-OLA-1.md`; las operaciones existentes de `publicidad.yaml` (solo se agregan al final).
- Fuera de la lista de la Ola 1 pero compartidos con la orquestadora de la Ola 1: `docs/entidades/14_*.puml`,
  `docs/Restricciones.md`, `scripts/modelo.py`, `scripts/generar_ddl.py`, `sql/**` generado. Se editan solo
  AGREGANDO bloques nuevos (riesgo de conflicto declarado abajo).

### Ambigüedades registradas (supuesto tomado → a quién confirmar)

| # | Pregunta | Supuesto | Confirma |
|---|---|---|---|
| A2-1 | Lista KYB exacta (D11) | NIT, matrícula SEPREC, razón social, domicilio legal, poder del representante, CI + selfie del representante por el KYC existente (identidad CU-02), cuenta bancaria del negocio, cribado en listas. Los tipos de documento obligatorios son **configuración** (`aportaya.socios.kyb.documentos-obligatorios`), no constantes | Legal |
| A2-2 | Plazos de retiro (D15) | 72 h de enfriamiento tras registrar o cambiar la cuenta, solo saldo liberado, sin comisión, sin mínimo: todos como configuración del servicio (`aportaya.socios.retiros.*`) | Cumplimiento |
| A2-3 | ¿Qué es «versión inicial lista» para mandar credenciales? | Socio `ACTIVO` (expediente APROBADO) **y** al menos una publicación cargada (cualquier estado). El operador dispara la invitación del primer ADMIN; el servidor exige la precondición (AP-CU145-02) | Pablo |
| A2-4 | ¿Los productos que carga el socio pasan por moderación? | Sí: la pieza nace `EN_REVISION` y la modera Operaciones con CU-112 existente (R-PUB-04/05). Publicar exige pieza APROBADA | Pablo |
| A2-5 | Roles del socio: ¿dónde viven? | Rol global `ANUNCIANTE` existente en identidad (acceso al portal, permiso nuevo `PORTAL_SOCIO`) + rol por socio `ADMIN/VENTAS/ATENCION` en `representante_socio_comercial.rol` (publicidad, dueño del vínculo). No se crea un catálogo de roles paralelo (97.4.6) | Pablo |
| A2-6 | Segundo factor para retirar | El step-up TOTP existente de identidad (`abrirDesafioDeStepUp` / evidencia consumida una vez), igual que CU-11 | — (patrón existente) |
| A2-7 | Términos de sentimiento (D3) | Catálogo **interno PROPUESTO** por Claude (procedencia declarada), administrable; no es un léxico oficial | Pablo |
| A2-8 | ¿Retira solo ADMIN? | Sí (D14). VENTAS ve ventas y billetera sin retirar; ATENCIÓN no ve billetera | — (D14) |
| A2-9 | Numeración: la Ola 3 corre en paralelo | Esta ola reserva **CU-143…CU-150** y **ADR-065**. Si la Ola 3 toma los mismos números, la mergeadora renumera la segunda en entrar | Mergeadora |
| A2-10 | Edición del socio «salvo sensibles» | Protegidos: NIT (`numero_documento`), razón social, matrícula SEPREC, representante legal (y domicilio legal, por ser dato del expediente). Editables: logo, descripción, rubro, correo y teléfono de contacto, categoría principal | Pablo |
| A2-R1-1 | Reverificar a un socio ya ACTIVO (H4) | La base no admite un expediente sin aprobar con el socio ACTIVO: se suspende al socio en la misma transacción y se abre un expediente nuevo | Pablo |
| A2-R1-2 | ¿El operador del KYB también da step-up al registrar la cuenta del negocio? (H7) | No: lo exige solo a un usuario del socio (alcance del veredicto); el registro del operador lo verifica otro operador (AP-CU149-04). La atadura de la evidencia al acto queda con A5 de L4 | Cumplimiento |
| A2-R1-3 | D14 dice ATENCIÓN = «solo chats», pero CU-150 y H2.S7.M3 le dejan responder reseñas (H8.1) | `DECISION_REQUIRED`: no se cambió ni D14 ni CU-150; L1 sigue lo que dice CU-150 hasta que Pablo decida | Pablo |
| A2-R1-4 | Los 24 términos PROPUESTOS se siembran `activo=true` en mínimos (H8.2) | Riesgo aceptado y declarado: el sentimiento de TEST los usa; no se apagan sin el OK de Pablo (A2-7) | Pablo |
| A2-R1-5 | `marcarSugerenciaLeida` sin `Idempotency-Key` (H8.4) | Se mantiene «idempotente por estado», igual que `marcarSugerenciasLeidas` de CU-142 tras R0 #613 | Revisión R1 |

## H2 — Ola 2: socios

**CA:** Dado un operador con `PUBLICIDAD_ANUNCIANTES`, cuando completa el expediente KYB con cribado sin
coincidencias y aprueba, entonces el socio queda ACTIVO; con su catálogo cargado se le envían credenciales; el
socio ADMIN entra al portal, edita lo no sensible (lo sensible → 422), gestiona productos, ve ventas, ve saldo
liberado igual al mayor, retira en TEST (doble envío no duplica) y ve su analítica.
**DoD:** CI verde en dev y test · revisión PASS por PR · evidencia regla 91.6 (asientos, idempotencia, cuadre,
reversa, redondeo) para saldo y retiros · capturas 3 viewports × 2 temas del backoffice y del portal · E2E contra TEST.
**Estado:** A MEDIAS — ver subtareas

### H2.S0 — Orquestadora: contrato primero (esta sesión)
**CA:** Dado el PLAN y las decisiones, cuando la orquestadora termina, entonces existen ADR-065, CU-143…150, el
modelo y el DDL generado sin deriva, los contratos aditivos con sus 501 transitorios compilando, Kong regenerado,
y `LOTES-OLA-2.md` con cuatro lotes disjuntos y su prompt.
**DoD:** `generar_ddl.py` sin diff · `aplicar.sql` EXIT=0 en PG16 real (base vacía y segunda aplicación) ·
2.ª corrida de semillas sin inserts · `verificar_boveda.py` EXIT=0 · `verificar_criterios.py` EXIT=0 ·
`compileJava` de publicidad, nucleo-financiero, identidad y cumplimiento EXIT=0 · `generateOpenApiClients` EXIT=0 ·
`generar_gateway.py --verificar`, `generar_postman.py`, `generar_catalogo_operaciones.py` sin diff · CI del PR sin rojos reales.
**Estado:** HECHO — M1–M12 HECHO (PR #620)

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H2.S0.M1 | Este PLAN en disco | existe con H2 en microtareas con CA y DoD | `test -f OLA-2/PLAN.md` | HECHO |
| H2.S0.M2 | ADR-065 «Socios: saldo por socio en el mayor, roles por socio y portal-socios» | ADR con opciones, decisión y verificación | `verificar_boveda.py` EXIT=0 | HECHO — `evidencia/h2-boveda.txt` (verificar_boveda sin fallas, 63 ADR) |
| H2.S0.M3 | CU-143…CU-150 con gherkin e índice de casos | 8 CU con 13 secciones; errores AP-CU14x en el contrato | `verificar_boveda.py` + `verificar_criterios.py` EXIT=0 | HECHO — `evidencia/h2-boveda.txt` (129 casos; verificar_criterios sin divergencias) |
| H2.S0.M4 | Modelo: M14 (expediente, documentos, importación, filas, términos; columnas de socio y rol), M10 (socio en cuenta, instrumento y retención; tipo SOCIO_COMERCIAL), M12 (cribado de contraparte) | DDL generado con FK e índices con nombre | `generar_ddl.py` → «Sin pendientes» y `generar_boveda.py` sin_resolver vacío | HECHO — `evidencia/h2-esquema-aplicar.txt` (380 tablas, sin pendientes, sin_resolver vacío) |
| H2.S0.M5 | Restricciones R-PUB-12/13/14, R-BIL-34/35, R-UIF cribado en `Restricciones.md` | triggers y CHECK generados en `restricciones.sql` | `psql -f aplicar.sql` EXIT=0 + invariantes en 3 niveles | HECHO — `evidencia/h2-invariantes.txt` (37 PASS / 0 FAIL en 3 niveles) |
| H2.S0.M6 | Semillas: política `INVITACION_SOCIO`, permiso `PORTAL_SOCIO` al rol ANUNCIANTE, términos de sentimiento PROPUESTOS | 2.ª corrida 0 inserts | `psql -f sembrar.sql` dos veces | HECHO — `evidencia/h2-esquema-aplicar.txt` (2.ª corrida: 0 filas) |
| H2.S0.M7 | Contratos: publicidad 1.4.0 (`/socios`), nucleo-financiero (`/billeteras-de-socio` + `socioComercialId` opcional en la retención), identidad (`/usuarios-de-socio`), cumplimiento (`/cribados`) | aditivos: ninguna operación existente cambia | `./gradlew generateOpenApiClients` EXIT=0 | HECHO — `evidencia/h2-clientes-generados.txt` (EXIT=0) |
| H2.S0.M8 | Prefijos nuevos en `modelo.PREFIJOS` y Kong regenerado | `generar_gateway.py --verificar` sin diff | comando EXIT=0 | HECHO — `evidencia/h2-gates-ci-locales.txt` (generar_gateway --verificar EXIT=0) |
| H2.S0.M9 | Controladores 501 transitorios con `@Permiso` (4 servicios) | los 4 servicios compilan | `./gradlew :servicios:{publicidad,nucleo-financiero,identidad,cumplimiento}:compileJava` EXIT=0 | HECHO — `evidencia/h2-gradle-web.txt` (compila y webTest 532/0), `h2-gradle-test.txt`, `h2-integration.txt` |
| H2.S0.M10 | Postman, catálogo de operaciones y de datos regenerados; gates locales de la CI | sin diff tras regenerar | guiones de la CI EXIT=0 | HECHO — `evidencia/h2-gates-ci-locales.txt` (21 guiones EXIT=0) |
| H2.S0.M11 | `LOTES-OLA-2.md`: L1–L4 con archivos exactos, CA, DoD y prompt | ningún archivo en dos lotes ni en LOTES-OLA-1 | script de disjunción → 0 repetidos | HECHO — `evidencia/h2-s0-m11-disjuncion.txt` (0 choques entre lotes ni con la Ola 1) |
| H2.S0.M12 | PR a dev «MKT Ola 2: contratos, modelo y CU (orquestadora)» con CI esperada | CI sin rojos atribuibles | `gh api …/check-runs` pegado | HECHO — PR #620, CI verde completa en `2ba993ae2`, mergeable clean · `evidencia/h2-ci.txt` |

### H2.S8 — Arreglos de la revisión R0 de #620 (veredicto FAIL: `veredictos/R0-620.md` en `claude/mkt-rev-620`)
**CA:** Dado el veredicto R0 (H1–H3 bloqueantes, H4–H7 MEDIA), cuando la ejecutora de arreglos termina, entonces cada
reproducción del veredicto deja de fallar y cada mutante sobreviviente muere, sobre una base vacía y sobre una base que
ya existía (dev → head), con la rama al día con `dev` (merge, nunca rebase).
**DoD:** `r1-deriva-existente.sh` → diff de catálogo vacío · `h2-invariantes.sql` 0 FAIL en las dos bases ·
`r1-mutantes.sql`: MU1/2/3/5/6 mueren · `docker compose config` de production con la bandera en `"false"` · test de
contexto de la guardia en verde y su mutante muere · gates y suites del veredicto con salida pegada.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H2.S8.M1 | Merge de `origin/dev` (Ola 1 #613 y #609 ya en dev); generados regenerados con su generador | `git status` limpio y generadores sin diff | generadores + `verificar_boveda.py` EXIT=0 | HECHO — commit `978ffb386`; `evidencia/r1-gates-locales.txt` |
| H2.S8.M2 | H1: R-BIL-35 rige en base existente (UQ con NULLS NOT DISTINCT se rehace) | invariantes R-BIL-35 PASS en base existente | `r1-deriva-existente.sh` + `h2-invariantes.sql` | HECHO — `dc536176f`; `evidencia/r1-h1-indice-nnd.txt` |
| H2.S8.M3 | H2: CHECK de columna agregada en base existente (`ck_representante_socio_comercial_rol`) | diff de catálogo vacía vs existente = 0 | `r1-deriva-existente.sh` → `diff EXIT=0` | HECHO — `d3fb0f604`; `evidencia/r1-h2-check-agregada.txt` |
| H2.S8.M4 | H3: retiros del socio apagados en production (compose `:-false` + `GuardiaDeRetirosDeSocio`) | `docker compose config` production → `"false"`; prod+on sin dictamen no arranca | `docker compose config` + `GuardiaDeRetirosDeSocioTest` 6/0 + mutantes | HECHO — `e3e93ac5c`; `evidencia/r1-h3-retiros-produccion.txt` |
| H2.S8.M5 | H4: R-PUB-12 no se deshace (expediente terminal; socio en INSERT; socio ACTIVO sin expediente sin aprobar) | MU1 y MU2 mueren | `r1-mutantes.sql` + `h2-invariantes.sql` | HECHO — `ce72af145`; `evidencia/r1-h4-rpub12.txt` |
| H2.S8.M6 | H5: aprobar exige `cribado_id` | MU3 muere | `r1-mutantes.sql` | HECHO — `f99aa279b`; `evidencia/r1-h5-cribado-id.txt` |
| H2.S8.M7 | H6: cribado resuelto no se reescribe; SIN_COINCIDENCIA ⇔ 0 coincidencias | MU5 y MU6 mueren | `r1-mutantes.sql` + `h2-invariantes.sql` (54/0) | HECHO — `ae2861e8b`; `evidencia/r1-h6-cribado.txt` |
| H2.S8.M8 | H7: `evidenciaMfa` al registrar/cambiar la cuenta del negocio (contrato + CU-149 + L2) | contrato y modelo generado la declaran; compila | `generateOpenApiClients` + `compileTestJava` EXIT=0 | HECHO — `3fa43c8b8`; `evidencia/r1-h7-step-up-cuenta.txt` |
| H2.S8.M9 | Suites de Gradle del veredicto (test, webTest, integrationTest de los 4 servicios) sobre el head arreglado | 0 fallas | `./gradlew …:{test,webTest,integrationTest}` | HECHO — `evidencia/r1-gradle.txt` (test 19/118/210/24, webTest 46/142/183/104, integrationTest 81/577/324/367; 0 fallas) |
| H2.S8.M10 | Comentarios a los PR de los lotes afectados (#641 L1, #636 L2, #639 L3, #637 L4) y «LISTO PARA R1» en #620 | comentarios publicados | `gh api …/issues/{n}/comments` | HECHO — #641 (7441973204), #636 (7441973478), #639 (7441974045), #637 (7441974664) y el comentario «LISTO PARA R1» en #620 |

### H2.S1 — Alta KYB/KYP del socio (CU-143) — lotes L1 (publicidad) y L3 (identidad, cumplimiento, backoffice)
**CA:** el operador abre el expediente, sube documentos (tipo real y tamaño validados, MinIO), designa al
representante legal con KYC aprobado, pide el cribado y aprueba; sin cribado limpio, sin KYC o sin documentos
obligatorios la aprobación → 409; el socio queda ACTIVO solo con expediente APROBADO (R-PUB-12 en la base).
**DoD:** webTest con matriz negativa + integrationTest PG real + contrato consumidor de cumplimiento e identidad
contra dobles en 3 niveles · capturas del backoffice.
**Estado:** HECHO — M1–M5 (PR #641) y M6–M7 (PR #639) HECHO

| ID | Microtarea | CA (binario) | DoD | Lote | Estado |
|---|---|---|---|---|---|
| H2.S1.M1 | `abrirExpedienteDeSocio` / `listarExpedientesDeSocio` / `verExpedienteDeSocio` | NIT repetido → 409 AP-CU143-01; misma clave → mismo socio | webTest + integrationTest | L1 | HECHO — PR #641, `L1/evidencia/H2.S1.M1-expediente.txt` |
| H2.S1.M2 | `subirDocumentoDeSocio` y `descargarDocumentoDeSocio` sobre `AlmacenDeArchivos` | PDF con extensión de imagen → 422 AP-CU143-03; > 10 MB → 413 | integrationTest con MinIO de prueba | L1 | HECHO — PR #641, `L1/evidencia/H2.S1.M2-documentos.txt` |
| H2.S1.M3 | `designarRepresentanteLegal` consultando `consultarNivelKyc` (identidad) | KYC no aprobado → 409 AP-CU143-04; identidad caída → 503 (falla cerrado) | webTest + doble en 3 niveles | L1 | HECHO — PR #641, `L1/evidencia/H2.S1.M3-M5-representante-cribado-resolver.txt; contra doble de identidad en 3 niveles` |
| H2.S1.M4 | `solicitarCribadoDeSocio` → `cribarContraparte` (cumplimiento) y consumo de `cumplimiento.cribado_resuelto` | coincidencia potencial deja el expediente OBSERVADO | integrationTest + doble en 3 niveles | L1 | HECHO — PR #641, `L1/evidencia/H2.S1.M3-M5-representante-cribado-resolver.txt; contra doble de cumplimiento en 3 niveles` |
| H2.S1.M5 | `resolverExpedienteDeSocio` con R-PUB-12 y segregación (quien abre no aprueba) | aprobar sin cribado limpio → 409 AP-CU143-05; abridor aprueba → 403 AP-CU143-06 | integrationTest PG real | L1 | HECHO — PR #641, `L1/evidencia/H2.S1.M3-M5-representante-cribado-resolver.txt` |
| H2.S1.M6 | `cribarContraparte` / `consultarCribado` / `resolverCribado` en cumplimiento sobre `lista_restrictiva_externa` | misma clave → mismo cribado; nombre normalizado con coincidencia → COINCIDENCIA_POTENCIAL | integrationTest PG real | L3 | HECHO — PR #639, `L3/evidencia/H2-M1-cotejo.txt`, `L3/evidencia/H2-M2-cu143-cribado.txt`; integrationTest CU143 PASS 15/15 en PG real; listas restrictivas = doble declarado |
| H2.S1.M7 | Backoffice: lista y ficha del expediente, subida de documentos, cribado, decisión | 4 estados, errores por campo, doble envío bloqueado | vitest + capturas 3×2 | L3 | HECHO — PR #639, `L3/evidencia/H3-M1-M3-vitest-socios.txt`, `L3/evidencia/H3-M4-visual-socios.md`; vitest + capturas 3×2 miradas; contra backend simulado |

### H2.S2 — Carga de catálogo (CU-144) — L1 y L3 (pantalla del backoffice); el portal la reusa en L4
**CA:** planilla CSV/XLSX (+ ZIP de imágenes opcional) → vista previa con errores por celda; nada se publica sin
confirmar; confirmar crea publicaciones BORRADOR con pieza EN_REVISION.
**DoD:** unitarios del validador (correcto/límite/inválido), integrationTest de confirmar idempotente.
**Estado:** HECHO — M1–M4 (PR #641) y M5 (PR #639) HECHO

| ID | Microtarea | CA (binario) | DoD | Lote | Estado |
|---|---|---|---|---|---|
| H2.S2.M1 | `descargarPlantillaDeCatalogo` (CSV y XLSX con encabezados del contrato) | encabezados = columnas del contrato | webTest | L1 | HECHO — PR #641, `L1/evidencia/H2.S2.M1-plantilla.txt` |
| H2.S2.M2 | `cargarImportacionDeCatalogo` con validación por celda (precio decimal 2 cifras, categoría existente, imagen presente en el ZIP) | precio `12,5` → error en (fila, columna `precio`) | unitarios + integrationTest | L1 | HECHO — PR #641, `L1/evidencia/H2.S2.M2-M4-catalogo.txt` |
| H2.S2.M3 | `verImportacionDeCatalogo` paginada | filas con su lista de errores | webTest | L1 | HECHO — PR #641, `L1/evidencia/H2.S2.M2-M4-catalogo.txt` |
| H2.S2.M4 | `confirmarImportacionDeCatalogo` / `descartarImportacionDeCatalogo` (R-PUB-14) | con errores → 409 AP-CU144-02; dos confirmaciones → una sola creación | integrationTest PG real | L1 | HECHO — PR #641, `L1/evidencia/H2.S2.M2-M4-catalogo.txt` |
| H2.S2.M5 | Backoffice: importar, vista previa, confirmar | errores por celda visibles y accesibles | vitest + capturas | L3 | HECHO — PR #639, `L3/evidencia/H3-M1-M3-vitest-socios.txt`, `L3/evidencia/H3-M4-visual-socios.md`; vitest + capturas; contra backend simulado |

### H2.S3 — Credenciales y usuarios del socio (CU-145) — L1 (publicidad) y L3 (identidad)
**CA:** con la versión inicial lista el operador invita al ADMIN; el correo lleva un enlace con token de un uso
que vence (política `INVITACION_SOCIO`); el ADMIN invita VENTAS/ATENCIÓN, cambia roles y revoca.
**DoD:** integrationTest del token (vence, un uso, otro propósito → rechazo) + webTest de la matriz de roles.
**Estado:** HECHO — M4–M5 (PR #641) y M1–M3 (PR #639) HECHO

| ID | Microtarea | CA (binario) | DoD | Lote | Estado |
|---|---|---|---|---|---|
| H2.S3.M1 | identidad `invitarUsuarioDeSocio` (solo `SERVICIO_PUBLICIDAD`) reusando `EmisorDeInvitaciones` con propósito `INVITACION_SOCIO` y enlace al portal | misma clave → mismo usuario, un solo correo | integrationTest | L3 | HECHO — PR #639, `L3/evidencia/H1-M1-cu145-invitar.txt`; integrationTest PASS 8/8 |
| H2.S3.M2 | Aceptación: `consultarInvitacion`/`iniciarFactorDeInvitacion`/`completarInvitacion` aceptan `INVITACION_SOCIO` | token vencido → rechazo del contrato existente | integrationTest | L3 | HECHO — PR #639, `L3/evidencia/H1-M2-cu145-aceptacion.txt`; integrationTest PASS 6/6 |
| H2.S3.M3 | identidad `revocarAccesoDeSocio` | el usuario revocado no abre sesión en el portal | integrationTest | L3 | HECHO — PR #639, `L3/evidencia/H1-M3-cu145-revocacion.txt`; integrationTest PASS 4/4 |
| H2.S3.M4 | publicidad `invitarUsuarioDelSocio` (precondición A2-3), `listarUsuariosDelSocio`, `cambiarRolDeUsuarioDelSocio`, `revocarUsuarioDelSocio`, `listarMisSocios` | VENTAS invita → 403 AP-CU145-03; sin catálogo → 409 AP-CU145-02; último ADMIN no se revoca → 409 AP-CU145-04 | webTest + doble de identidad en 3 niveles | L1 | HECHO — PR #641, `L1/evidencia/H2.S3.M4-M5-usuarios.txt` |
| H2.S3.M5 | publicidad `consultarRepresentacion` (interna, para nucleo-financiero) | usuario sin vínculo → 404 | webTest | L1 | HECHO — PR #641, `L1/evidencia/H2.S3.M4-M5-usuarios.txt` |

### H2.S4 — Portal: perfil y productos (CU-146, CU-147) — L1 y L4
**CA:** el socio edita solo la lista blanca (sensible → 422 AP-CU146-01); crea, edita precio, pausa, reanuda y
retira productos; el precio de compras ya hechas no cambia.
**DoD:** webTest de lista blanca campo por campo + integrationTest de transiciones con precondición en la escritura.
**Estado:** A MEDIAS — anda: M1–M4; falta: M5, E2E contra TEST del portal

| ID | Microtarea | CA (binario) | DoD | Lote | Estado |
|---|---|---|---|---|---|
| H2.S4.M1 | `verPerfilDelPortal` / `editarPerfilDelSocio` con lista blanca | `razonSocial` en el cuerpo → 422 AP-CU146-01 | webTest | L1 | HECHO — PR #641, `L1/evidencia/H2.S4.M1-perfil.txt` |
| H2.S4.M2 | `listarProductosDelSocio`, `crearProductoDelSocio`, `subirImagenDeProducto`, `editarProductoDelSocio` | precio `0.00` → 422; ATENCIÓN → 403 AP-CU147-04 | webTest + integrationTest | L1 | HECHO — PR #641, `L1/evidencia/H2.S4.M2-M3-productos.txt` |
| H2.S4.M3 | `cambiarEstadoDeProducto` (PUBLICAR exige pieza APROBADA) | publicar sin aprobar → 409 AP-CU147-02; carrera pausar/retirar → una gana | integrationTest concurrencia | L1 | HECHO — PR #641, `L1/evidencia/H2.S4.M2-M3-productos.txt` |
| H2.S4.M4 | `apps/portal-socios` (Angular, `@aportaya/ui`, menú lateral fijo), login con el flujo de invitación, guardas por rol | 4 estados por vista, claro/oscuro, reduce motion | vitest + capturas 3×2 | L4 | HECHO — PR #637, `L4/evidencia/h1s1m1-ingreso.txt, h1s1m2-invitacion.txt, h1s1m3-shell.txt, h1s6m3-capturas.md` |
| H2.S4.M5 | Portal: perfil y productos (incluye importación reusando el contrato de CU-144) | errores del servidor mapeados al campo | vitest + E2E contra TEST | L4 | A MEDIAS — PR #637: anda el vitest de perfil, productos e importación (`L4/evidencia/h1s2m1-perfil.txt`, `h1s2m2-productos.txt`, `h1s2m3-importacion.txt`) y el E2E contra backend simulado; no anda/falta el E2E contra TEST (el DoD lo exige, solo existe contra doble); falta correrlo cuando el portal se despliegue en TEST · **listo para correr:** `PORTAL_API_TEST=… PORTAL_TEST_CORREO=… PORTAL_TEST_CLAVE=… PORTAL_TEST_TOTP_SEMILLA=… yarn workspace @aportaya/portal-socios test:e2e:test-env` (`e2e-test/perfil-productos-importacion.e2e.ts`; siembra en `docs/trabajo/2026-12-07-portal-socios-e2e-test/REPORTE.md` y `despliegue/TEST.md`, «E2E del portal del socio»; escrito, tipado y listado, NO corrido contra TEST) · Actualizado 2026-12-07: #637 mergeado en `dev` (`f57053c89`) con el job del portal en success ([check-runs](../../../2026-12-07-conciliacion-planes/evidencia/ci-merges-marketplace.txt)); sigue A MEDIAS: falta correr el E2E contra TEST (`test:e2e:test-env`) y las credenciales (`PORTAL_TEST_*`) viven solo en el VPS, no en esta sesión de nube |

### H2.S5 — Ventas y billetera (CU-148) — L2 (nucleo-financiero) y L1 (ventas)
**CA:** el saldo disponible del socio es su `cuenta_billetera` SOCIO_COMERCIAL calculada del mayor; «por
liberar» son las retenciones vigentes de compras de ese socio; `pagarAlAliado` acredita la cuenta del socio.
**DoD:** regla 91.6 completa (asiento, idempotencia, cuadre `SUM(cuentas socio) + OBLIGACION_ALIADOS` = cuenta
contable de la obligación, reversa, redondeo HALF_EVEN).
**Estado:** HECHO — M1–M3 (PR #636), M4–M5 (PR #641) y M6 (PR #637) HECHO

| ID | Microtarea | CA (binario) | DoD | Lote | Estado |
|---|---|---|---|---|---|
| H2.S5.M1 | Retención de compra con `socioComercialId` (opcional, aditivo) | la retención guarda el socio | integrationTest | L2 | HECHO — PR #636, `L2/evidencia/H1.S1.M1-retencion-con-socio.txt`; integrationTest PASS 4/4 |
| H2.S5.M2 | `pagarAlAliado` acredita la cuenta SOCIO_COMERCIAL (la abre si falta, R-BIL-34); sin socio → OBLIGACION_ALIADOS como hoy | asiento cuadra; repetición sin segundo asiento | integrationTest PG real + asiento pegado | L2 | HECHO — PR #636, `L2/evidencia/H1.S1.M2-pago-al-socio.txt`; PASS 7/7 con asiento pegado; contra doble de publicidad |
| H2.S5.M3 | `consultarBilleteraDeSocio` y `listarMovimientosDeSocio` con autorización por `consultarRepresentacion` (falla cerrado) | VENTAS ve, ATENCIÓN → 404; publicidad caída → 503 | webTest + doble 3 niveles | L2 | HECHO — PR #636, `L2/evidencia/H1.S1.M3-billetera-del-socio.txt`; contra doble de publicidad en 3 niveles |
| H2.S5.M4 | publicidad `listarVentasDelSocio` (registros, sin totales) | otro socio → 404 | webTest | L1 | HECHO — PR #641, `L1/evidencia/H2.S5.M4-ventas.txt` |
| H2.S5.M5 | Publicidad manda `socioComercialId` al retener (`BilleteraPorHttp`) | la compra nueva queda atribuida | integrationTest contra doble | L1 | HECHO — PR #641, `L1/evidencia/H2.S5.M5-retencion-con-socio.txt; contra doble de nucleo-financiero` |
| H2.S5.M6 | Portal: ventas y billetera | consistencia eventual mostrada («procesando») | vitest + capturas | L4 | HECHO — PR #637, `L4/evidencia/h1s3m1-ventas.txt, h1s3m2-billetera.txt, h1s6m3-capturas.md` |

### H2.S6 — Retiros (CU-149) — L2 y L4
**CA:** solo ADMIN, con step-up, solo saldo disponible, a la cuenta del negocio verificada y fuera de las 72 h de
enfriamiento, sin comisión; doble envío no duplica; con la bandera apagada → 409 AP-CU149-01.
**DoD:** regla 91.6 completa + concurrencia (dos retiros simultáneos por el total → uno) + bandera on/off.
**Estado:** A MEDIAS — anda: M1–M5 (backend, PR #636 mergeado); falta: M6, E2E contra TEST (el despliegue a TEST todavía no ocurrió)

| ID | Microtarea | CA (binario) | DoD | Lote | Estado |
|---|---|---|---|---|---|
| H2.S6.M1 | `registrarCuentaBancariaDeSocio` / `consultarCuentaBancariaDeSocio` sobre `instrumento_fondeo` (R-BIL-35), enfriamiento configurable 72 h | cambio de cuenta → `bloqueado_hasta = ahora + 72 h` | integrationTest | L2 | HECHO — PR #636, `L2/evidencia/H1.S2.M1-M2-cuenta-del-negocio.txt`; PASS 11/11 |
| H2.S6.M2 | `verificarCuentaBancariaDeSocio` (operador distinto de quien registró) | mismo operador → 403 | integrationTest | L2 | HECHO — PR #636, `L2/evidencia/H1.S2.M1-M2-cuenta-del-negocio.txt`; mismo archivo, casos M2 |
| H2.S6.M3 | `solicitarRetiroDeSocio` reusando `SolicitudDeRetiro` (CU-11) con costo 0 | en enfriamiento → 422 AP-CU11-03; VENTAS → 404; sin step-up → 422 AP-CU11-02 | integrationTest PG real + concurrencia | L2 | HECHO — PR #636, `L2/evidencia/H1.S2.M3-retiro-del-socio.txt`; PASS 8/8, CU-11 86/86; contra dobles de segundo factor y proveedor |
| H2.S6.M4 | Bandera `aportaya.socios.retiros.habilitados` (false por defecto; true en TEST) | apagada → 409 AP-CU149-01 | webTest con la propiedad en los dos valores | L2 | HECHO — PR #636, `L2/evidencia/H1.S2.M4-bandera.txt`; bandera en los dos valores |
| H2.S6.M5 | `listarRetirosDeSocio` | orden estable con desempate por id | webTest | L2 | HECHO — PR #636, `L2/evidencia/H1.S2.M5-listar-retiros.txt`; orden estable con desempate por id |
| H2.S6.M6 | Portal: retirar con segundo factor | botón bloqueado mientras envía; errores accionables | vitest + E2E TEST | L4 | A MEDIAS — PR #637: anda el vitest de retirar (`L4/evidencia/h1s4m1-retirar.txt`) y el E2E del retiro con segundo factor contra backend simulado (`L4/evidencia/h1s6m1-e2e.txt`); falta el E2E contra TEST: el despliegue a TEST todavía no ocurrió (el backend de L2, #636, ya está en dev) · **listo para correr:** `PORTAL_API_TEST=… PORTAL_TEST_CORREO=… PORTAL_TEST_CLAVE=… PORTAL_TEST_TOTP_SEMILLA=… yarn workspace @aportaya/portal-socios test:e2e:test-env` (`e2e-test/retiro-con-segundo-factor.e2e.ts`, con saldo cero: no cubre el botón bloqueado de un retiro real; escrito, tipado y listado, NO corrido contra TEST) · Actualizado 2026-12-07: #637 mergeado en `dev` (`f57053c89`) con el job del portal en success ([check-runs](../../../2026-12-07-conciliacion-planes/evidencia/ci-merges-marketplace.txt)); sigue A MEDIAS: falta correr el E2E contra TEST (`test:e2e:test-env`) y las credenciales (`PORTAL_TEST_*`) viven solo en el VPS, no en esta sesión de nube |

### H2.S7 — Analítica, sentimiento, reseñas y sugerencias (CU-150) — L1 y L4
**CA:** el tablero muestra promedio y distribución de estrellas, tendencia semanal, sentimiento por reglas
(términos internos, D3) y palabras clave, y las métricas cuadran con las reseñas PUBLICADAS; el socio responde
reseñas y marca sugerencias leídas desde el portal.
**DoD:** integrationTest que inserta reseñas y compara agregados · capturas del tablero.
**Estado:** HECHO — M1–M4 HECHO (PR #641 y #637)

| ID | Microtarea | CA (binario) | DoD | Lote | Estado |
|---|---|---|---|---|---|
| H2.S7.M1 | Motor de sentimiento por reglas (normaliza, cuenta términos, negación simple) | «no me gustó» → negativo | unitarios 3 niveles | L1 | HECHO — PR #641, `L1/evidencia/H2.S7.M1-sentimiento.txt` |
| H2.S7.M2 | `verAnaliticaDelSocio` (rango ≤ 366 días) | rango invertido → 400 AP-CU150-01; agregados = reseñas | integrationTest | L1 | HECHO — PR #641, `L1/evidencia/H2.S7.M2-M3-analitica.txt` |
| H2.S7.M3 | `listarResenasDelPortal`, `responderResenaDesdeElPortal` (reusa el organismo de CU-141 de L2 Ola 1), `listarSugerenciasDelPortal`, `marcarSugerenciaLeida` | ATENCIÓN responde; VENTAS → 403 | webTest | L1 | HECHO — PR #641, `L1/evidencia/H2.S7.M2-M3-analitica.txt; respuesta por adaptador TRANSITORIO de CU-141` |
| H2.S7.M4 | Portal: tablero de analítica y bandejas | el mejor UX/UI: estados, a11y, gráficos accesibles sin solo color | capturas 3×2 + axe | L4 | HECHO — PR #637, `L4/evidencia/h1s5m1-analitica.txt, h1s6m2-accesibilidad.txt, h1s6m3-capturas.md` |

## Riesgos y bloqueos previstos

| Riesgo | Impacto | Mitigación |
|---|---|---|
| Conflicto con la orquestadora de la Ola 1 en `14_publicidad_campanas.puml`, `Restricciones.md`, `modelo.py`, `sql/**` | merge con conflictos | solo se AGREGAN bloques al final de cada sección; la mergeadora regenera `sql/` tras el merge (es generado) |
| CU/ADR duplicados con la Ola 3 (A2-9) | verificador de bóveda en rojo al mergear | números reservados y declarados; renumera la segunda en entrar |
| L-11 sin dictamen | retiros en producción | bandera apagada por defecto; solo TEST la prende |
| publicidad caída al consultar la billetera | el socio no ve saldo | falla cerrado con 503 y mensaje accionable (98.2.4); nunca se muestra saldo sin autorización |
| Identidad o cumplimiento no implementados cuando L1 avanza | L1 bloqueado | dobles declarados en 3 niveles (regla 65) |
