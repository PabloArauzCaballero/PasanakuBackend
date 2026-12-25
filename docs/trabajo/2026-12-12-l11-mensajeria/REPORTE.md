# Reporte — L11 · Mensajería: estados reales, plantillas con aprobación y alta de proveedor

> **AVANCE: 16 / 16 — 100 %.** H3.S4.M1 se cerró el 2026-12-25 contra dobles declarados de la API (regla 65); falta verificar contra `notificaciones` real en TEST (ver No cubierto).

- Fecha: 2026-12-12 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/l11-mensajeria-plantillas-20261212` · PR #954
- **Base:** la rama sale de `claude/l4-config-despliegue-20261212` (PR #947, adaptador de Gmail), que no está en `dev`. El PR arrastra los commits de L4 hasta que #947 se integre.
- Peldaño por área: backend **TESTED** (unitarias + web + integración contra Postgres real + regresión del módulo); frontend **TESTED** y **VERIFIED_FUNCTIONAL_ONLY contra dobles** (no contra `notificaciones` real). El peldaño del trabajo es el más bajo: TESTED.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | `version_plantilla` con `estado_revision` (NULL/PENDIENTE/APROBADA/RECHAZADA), `propuesta_por`, `revisada_por`, `revisada_en`, `motivo_rechazo`, `clave_idempotencia` UNIQUE, desde el modelo | `python3 scripts/generar_ddl.py` + `psql -f sql/aplicar.sql` | PASS · `evidencia/H1.S1.M1-esquema.txt` |
| H1.S2.M1 | Contrato `notificaciones.yaml` 1.2.0 (aditivo): 7 operaciones nuevas + `PlantillaEnLista.estadoRevision` | `generarServidorOpenApi`, `generateOpenApiClients` | PASS (EXIT=0) |
| H1.S2.M2 | CU-80 solo renderiza versiones aprobadas o anteriores al flujo | integrationTest `CU80PlantillasConRevisionTest` | PASS 7/7 · `evidencia/H1-H2-integracion.txt` |
| H1.S2.M3 | Proponer plantilla / versión, idempotente por clave | ídem | PASS |
| H1.S2.M4 | Aprobar/rechazar con cuatro ojos y precondición en el UPDATE; dos aprobaciones simultáneas → una gana | ídem (prueba de concurrencia real con 2 hilos) | PASS |
| H1.S2.M5 | Matriz 401/403, 400 (campo de más, valor de secreto), 409, 404 | webTest | PASS 63/63 · `evidencia/H1.S2.M5-web.txt` |
| H2.S1.M1 | `GET /notificaciones/estado`: despacho + estado por canal SIN_CONFIGURAR/SIMULADO/INACTIVO/ACTIVO | test + integrationTest | PASS · `evidencia/H1-H2-unitarias.txt`, `H1-H2-integracion.txt` |
| H2.S1.M2 | `POST /notificaciones/proveedores`: alta INACTIVA, 409 por código repetido | integrationTest `CU83AltaYEstadoDeProveedoresTest` | PASS 4/4 |
| H3.S1.M1 | Panel de estado en Mensajería (4 estados de red) | ng test | PASS · `evidencia/H3-frontend.txt` |
| H3.S1.M2 | «no disponible» reemplazado en tablas y exportaciones de Mensajería | ng test + grep | PASS |
| H3.S2.M1 | Formularios «Nueva plantilla» / «Nueva versión» con errores al campo y sin doble envío | ng test | PASS |
| H3.S2.M2 | Diálogo «Revisar» (aprobar / rechazar con motivo; 409 legible) | ng test | PASS |
| H3.S3.M1 | «Dar de alta proveedor» en Sistemas → Proveedores | ng test | PASS |
| H4.S1.M1 | Regresión del módulo notificaciones | `./gradlew :servicios:notificaciones:test webTest integrationTest` | PASS: 112 + 63 + 207 tests, 0 fallos |
| H4.S1.M2 | Este reporte y PR listo | — | escrito |

## A medias
Ninguna. H3.S4.M1 pasó a Completado el 2026-12-25 (ver abajo).

### Cierre de H3.S4.M1 (2026-12-25, PR #969)
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H3.S4.M1 | Mensajería (plantillas y envíos), Revisar, Nueva plantilla y Alta de proveedor en 360/768/1280 px × claro/oscuro, con desborde 0, contraste axe sin violaciones y consola limpia; «Activa» entera a 1280 px | `npx playwright test e2e/visual-mensajeria-l11.e2e.ts --retries=0` | PASS 4/4 · `../2026-12-25-backoffice-visuales/evidencia/H2-visual-l11.txt` |

- Arreglo: `tabla-de-plantillas.ts` pone Revisión, Activa y Aprobación justo después del código, y une versión e idioma en una celda. Las exportaciones no cambian.
- Capturas miradas por la sesión. En móvil la tabla pasa a tarjetas con todos los datos y acciones. A 768 px la tabla desplaza en horizontal, que es el patrón compartido con sombra.
- Artifact: `backoffice-capturas-5865b5d…`, run 51695431023 del PR #969: https://github.com/PabloArauzCaballero/PasanakuBackend/actions/runs/51695431023/artifacts/17815198617

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| Activar / desactivar un proveedor desde la UI | fuera de alcance (no pedido) | decisión de Pablo: un proveedor nuevo queda INACTIVO y hoy solo se activa por base/semilla |
| Permiso propio de mensajería (en vez de `ADMIN_PLATAFORMA`) | DECISION_REQUIRED | Pablo (ambigüedad A1) |

## Evidencia
Índice de `evidencia/`: `H1.S1.M1-esquema.txt`, `H1-H2-unitarias.txt`, `H1-H2-integracion.txt`, `H1.S2.M5-web.txt`, `H3-frontend.txt`, `H4-gates-ci-locales.txt`.
```text
$ ./gradlew :servicios:notificaciones:test --no-parallel         → notificaciones:test clases=15 tests=112 failures=0 errors=0
$ ./gradlew :servicios:notificaciones:webTest --no-parallel      → notificaciones:webTest clases=11 tests=63 failures=0 errors=0
$ TESTCONTAINERS_RYUK_DISABLED=true ./gradlew :servicios:notificaciones:integrationTest --no-parallel
BUILD SUCCESSFUL in 1m 30s                                       → clases=39 tests=207 skipped=0 failures=0 errors=0
```
Gates del CI reproducidos localmente: `generar_ddl.py` sin diff, `verificar_boveda`, `verificar_matriz_negativa`, `verificar_carriles`, `verificar_narrativas`, catálogo de datos sin diff (tras commitearlo), `generar_gateway --verificar`, `verificar_pruebas_web`, `validar_flujos`: EXIT=0. `verificar_seguridad.py` y `verificar_criterios.py`: EXIT=1 **solo por archivos de L4** (ver Riesgos).
- Artifact de capturas: https://github.com/PabloArauzCaballero/PasanakuBackend/actions/runs/51695431023/artifacts/17815198617 (2026-12-25).

### Evidencia de seguridad (regla 90.6)
- Amenaza: un operador aprueba su propio texto (cuatro ojos burlado); dos revisores pisan estado; un reintento duplica versiones; un secreto pegado en `referenciaCredenciales`; un rol de lectura escribe.
- Control: `RevisionDePlantillasRepositorio.aprobar/rechazar` (UPDATE con `estado_revision='PENDIENTE' AND propuesta_por IS DISTINCT FROM revisor`); índice UNIQUE `uq_version_plantilla_clave_idempotencia` + filtro de idempotencia de plataforma; patrón `^[A-Z][A-Z0-9_]{2,119}$` en el contrato; `@Permiso("ADMIN_PLATAFORMA")` en escrituras.
- Pruebas: `cuatroOjos`, `dosAprobacionesSimultaneas`, `idempotenteYDuplicado` (integración); `PlantillasConAprobacionWebTest.sinToken/rolInsuficiente/fueraDeContrato`.
- Riesgo residual: `ADMIN_PLATAFORMA` es amplio (A1).

### Datos y esquema (regla 97.7)
- Cambió en la fuente de verdad: `docs/entidades/05_notificaciones.puml` + `COLUMNAS_AGREGADAS` en `scripts/generar_ddl.py`. Columnas opcionales con `ADD COLUMN IF NOT EXISTS` (expandir, compatible hacia atrás); filas sembradas quedan `estado_revision NULL` y siguen rigiendo.
- Aplicación: `sql/aplicar.sql` sobre PostgreSQL 16 vacío → EXIT=0 (`evidencia/H1.S1.M1-esquema.txt` con `\d`). Deriva: `generar_ddl.py` sin diff y jOOQ regenerado desde la base viva compila. Sin seeds tocados.

## No cubierto
- Prueba visual contra `notificaciones` real: las capturas del 2026-12-25 son contra dobles declarados; repetir en TEST.
- Frontend contra el backend real (todo el front se probó contra dobles HTTP); cuatro ojos entre dos sesiones reales del backoffice.
- Lector de pantalla y teclado real en los diálogos (foco atrapado/Escape vienen de `ap-dialogo`, no verificados a mano).
- `ArranqueTest` con las propiedades nuevas en un despliegue real; la lectura del estado en Coolify con `NOTIFICACIONES_CORREO_PROVEEDOR=gmail_api`.
- `src/app/nucleo/entrada-estricta.spec.ts` falla por archivos generados ausentes (`packages/simulado/generado/*.json`), ajeno al carril (ENVIRONMENT).

## Desvíos del plan
- Base en la rama de L4 en vez de `dev` (L4 no integrado).
- Se tocaron, por exigencia de gates del CI: `docs/CasosDeUso/CU-80*.md` y `CU-83*.md` (escenarios gherkin), `docs/catalogo-de-datos.md` y `servicios/auditoria/src/main/resources/catalogo/catalogo-datos.json` (regenerados), las pruebas web existentes de notificaciones (3 `@MockitoBean` nuevos) y `clientes/dart/notificaciones` (regenerado).
- Se agregó el tipo `date` a `VariableDePlantilla` (las semillas lo usan).
- Los tipos `Propuesta`/`Detalle` se movieron al dominio (regla de arquitectura web ↛ infraestructura).

## Riesgos residuales
- **El CI del PR va a fallar en `verificar_seguridad.py` y `verificar_criterios.py` por archivos de L4** (`ArranqueConCorreoTest.java:111`, 4 pruebas de `CU83CorreoPorGmailTest` sin escenario en la bóveda). Los resuelve L4 en #947.
- ~~Columna «Activa» recortada en escritorio~~: corregido el 2026-12-25 (PR #969).
- `nucleo/secciones.ts` exige roles de Configuración que no incluyen a quien solo tiene `AUDITORIA_LEER` (hallazgo del front; anterior a este carril, de otro dueño).

## Decisiones y ambigüedades
- A1 · `ADMIN_PLATAFORMA` para escribir plantillas y dar de alta proveedores — confirmar con Pablo.
- A2 · Plantilla nueva nace `activa=false` y se activa al aprobar su primera versión; `estado_aprobacion` ante el proveedor nace `APROBADA` en CORREO/PUSH/IN_APP y `BORRADOR` en el resto — confirmar con Pablo / dueño de CU-80.
- A3 · Proveedor nuevo: `activo=false`, `costo_por_mensaje=0` (sin moneda en la tabla), `salud_porcentaje=100` — confirmar con Pablo.
- A4 · `referenciaCredenciales` es el nombre del secreto, nunca el valor.
- Aprobar/rechazar no llevan `Idempotency-Key`: un segundo intento responde 409 `AP-CU80-11` sin efecto.
