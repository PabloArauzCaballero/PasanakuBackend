# Plan — Triple factor exigido por el servidor en todos los caminos de emisión de sesión de operador

- Fecha: 2026-12-25 · Repos: PasanakuBackend (servicios/identidad, contrato de identidad) · Rama: `claude/s2-triple-factor-20261225` desde `dev`
- Predecesor: fila H2.S1.M1 de `docs/trabajo/2026-12-13-cierre-backoffice/PLAN.md` (no se edita aquí) y PR #960.
- Resultado observable: ningún token de acceso con el rol SUPER_ADMIN sale del servicio de identidad si la sesión que lo respalda no se abrió con contraseña + código de correo + TOTP siendo ya SUPER_ADMIN.
- Kill-test: abrir sesión como operador sin SUPER_ADMIN, otorgarle SUPER_ADMIN y llamar a `/sesion/refrescar`: si devuelve token, no está hecho.

## Descubrimiento (hechos con ruta)
- Caminos que emiten token: `POST /sesiones` (`SesionesController.autenticar` → `CU04Autenticar` → `EmitirAcceso`) y `POST /sesion/refrescar` (`SesionController.renovarSesion` → `RenovarSesion.renovar` → `EmitirAcceso`). `EmitirAcceso` es el único que llama a `EmisorDeAcceso.emitir`; `AccesoRepositorio.abrirSesion` es el único INSERT en `identidad.sesion` (grep en `servicios/identidad/src/main`).
- `/sesiones` ya exige los tres factores para SUPER_ADMIN (`TripleFactorSuperAdmin`, #960; `CU04TripleFactorTest`).
- **Brecha:** `RenovarSesion.renovar` no consulta SUPER_ADMIN y `EmitirAcceso` calcula los permisos al emitir (ADR-024). Una sesión abierta con dos factores (o uno) por un operador que DESPUÉS recibe SUPER_ADMIN se renueva cada 15 min hasta 8 h (`vigencia-sesion: PT8H`) con token de SUPER_ADMIN sin triple factor.
- `asignacion_rol.otorgada_en` y `sesion.iniciada_en` existen (sql/10_tablas/01_identidad_usuarios). `motivo_revocacion` es VARCHAR(80) libre.
- Kong: `/sesion/refrescar` ya está en ruta pública con la misma tasa que el ingreso (#960); no requiere cambio para este punto (se verifica con el generador).

## Alcance
- IN: `servicios/identidad/**` (aplicación, infraestructura, tests), descripción del 401 de `/sesion/refrescar` en el contrato de identidad, y la bóveda `docs/CasosDeUso/CU-04 …md` (agregado durante la ejecución: `verificar_criterios.py` exige el gherkin de cada prueba nueva).
- OUT: `sql/**` (fuera de los archivos autorizados; un disparador de base queda como recomendación), `apps/backoffice/**`, el PLAN de cierre-backoffice, recorridos reales en TEST.
- Ambigüedades: (A1) sesiones de SUPER_ADMIN abiertas antes del despliegue de #960 sin triple factor no se distinguen sin una columna nueva; supuesto: riesgo residual acotado a 8 h tras el despliegue — confirmar con Pablo si se quiere revocación masiva al desplegar. (A2) Criterio «otorgada_en > iniciada_en»: un SUPER_ADMIN revocado y reotorgado durante la sesión también pierde la sesión (falla cerrado). Confirmar con Pablo.

## H1 — Triple factor en todos los caminos
**CA:** Dado un operador cuya sesión empezó antes de su asignación SUPER_ADMIN vigente, cuando refresca, entonces recibe 401, la sesión queda revocada con motivo `TRIPLE_FACTOR_REQUERIDO` y no se emite token; un SUPER_ADMIN que entró con tres factores sigue refrescando.
**DoD:** tests dirigidos + regresión del módulo identidad (test, webTest, integrationTest) en verde, sin omisiones.
**Estado:** HECHO (peldaño TESTED; sin recorrido real en TEST)

### H1.S1 — Servidor
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Consulta `superAdminOtorgadoTrasIniciar(usuario, sesion)` en `UsuarioRepositorio` | true solo con asignación SUPER_ADMIN vigente otorgada después de `sesion.iniciada_en` de ESA sesión del titular | `CU04TripleFactorRenovacionTest` (5 casos, PG real) → PASS | HECHO |
| H1.S1.M2 | `RenovarSesion` revoca y rechaza la sesión anterior a la elevación | refresh rechazado + `motivo_revocacion='TRIPLE_FACTOR_REQUERIDO'`; refresh de SUPER_ADMIN previo sigue | `CU04TripleFactorRenovacionTest` → PASS; kill-test → FAIL sin el cambio | HECHO |
| H1.S1.M3 | `EmitirAcceso` no firma token SUPER_ADMIN sobre sesión anterior a la elevación (defensa en profundidad) | lanza `SinContextoDeSesion` (401) | mismo test, caso emisión → PASS (también con rol `svc_identidad`) | HECHO |
| H1.S1.M4 | Matriz negativa web de `/sesion/refrescar` | refresco rechazado → 401 sin token y cookie borrada | `SesionControllerWebTest` (existente, `rechazado`/`sinCookie`; el controlador no cambió) dentro de webTest 227/227 → PASS | HECHO |
| H1.S1.M5 | Contrato y bóveda: 401 de `/sesion/refrescar` | OpenAPI (comentario, sin cambio de forma) y CU-04 (gherkin + sección) describen la revocación | `verificar_criterios`, `verificar_boveda`, derivados sin diff → PASS | HECHO |

### H1.S2 — Regresión
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Regresión de identidad | 0 fallos, 0 omitidas | test 260 · webTest 227 · contractTest 22 · testBarrido 3 · integrationTest 457 → 0 fallos, 0 omitidas | HECHO |

## Riesgos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Sesiones previas al despliegue (A1) | SUPER_ADMIN sin triple factor hasta 8 h | Registrar; proponer disparador/revocación en sql en otro trabajo |
| jOOQ requiere base viva en 5433 | build local | PostgreSQL 16 efímero en /var/tmp/pgtf, se detiene al cerrar |

## Desvíos registrados durante la ejecución
- Se agregó la bóveda CU-04 al alcance (gate de criterios).
- La descripción OpenAPI se cambió por comentario YAML: la descripción se propaga a `apps/backoffice/.../operaciones.json` y `servicios/auditoria/.../catalogo-operaciones.json` (fuera de alcance).
