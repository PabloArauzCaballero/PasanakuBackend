# Plan — Portal del socio: auditoría de permisos de ruta (familia #727)

- Fecha: 2026-12-07 · Repos afectados: PasanakuBackend · Predecesor: PR #727 (chat lado socio, `claude/chat-lado-socio-permiso`)
- Resultado observable: un usuario de socio (rol global ANUNCIANTE + PORTAL_SOCIO, sin PARTICIPANTE) puede usar todo lo que el portal llama; hoy `GET /publicidad/categorias` da 403 `AP-SEG-01` y el formulario «Nuevo producto» queda sin categorías.
- Kill-test: `GET /publicidad/categorias` con `Sesiones.como("ANUNCIANTE","PORTAL_SOCIO")` responde 403 (test web en rojo antes del arreglo).

## Alcance
- IN: inventario completo de las llamadas HTTP de `apps/portal-socios` (y `packages/chat-socios`, solo para citar que su servicio lo arregla #727); arreglo mínimo con `@PermisoAlternativo("PORTAL_SOCIO")` en las operaciones del portal que hoy dan 403 y cuyo objeto ya está protegido; matriz negativa; catálogo de operaciones regenerado.
- OUT: `servicios/conversaciones` (lo arregla #727, no se toca); rutas del lado participante de publicidad (`responderResena`, `listarSugerenciasDelSocio`, `marcarSugerenciasLeidas`: el portal NO las llama, usa `responderResenaDesdeElPortal`, `listarSugerenciasDelPortal`, `marcarSugerenciaLeida`); frontend.
- Ambigüedades registradas: (1) los desafíos de step-up admiten propósito `CAMBIO_CUENTA` además de `RETIRO`; se asume que abrirlos a PORTAL_SOCIO es inocuo porque el desafío es del propio usuario y la evidencia solo vale donde un endpoint la exija. Confirmar con identidad/seguridad. (2) `categorias` se abre sin objeto: es catálogo interno codificado (R-PUB-09) que el contrato ya usa para la plantilla de importación del portal.

## H1 — El usuario de socio pasa la guardia en todo lo que el portal llama
**CA:** Dado ANUNCIANTE con PORTAL_SOCIO y sin PARTICIPANTE, cuando llama cada operación del portal, entonces ninguna responde 403 por guardia de ruta; y los demás actores (sin token, rol sin permisos) siguen rechazados.
**DoD:** tabla de inventario en `evidencia/`, tests web en verde, `python3 scripts/generar_catalogo_operaciones.py` sin diff, `gradlew check` de publicidad e identidad en verde.
**Estado:** A MEDIAS

### H1.S1 — Inventario
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Tabla portal→servicio→operationId→guardia→¿ANUNCIANTE pasa? | 34 llamadas cruzadas contra OpenAPI y Java | `evidencia/01-inventario.md` | HECHO |

### H1.S2 — Reproducir y arreglar
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Test web rojo: `listarCategoriasDeLaTienda` con ANUNCIANTE+PORTAL_SOCIO | 403 hoy | `gradlew :servicios:publicidad:webTest --tests '*PortalCategoriasPermisoWebTest*'` rojo | HECHO |
| H1.S2.M2 | `@PermisoAlternativo("PORTAL_SOCIO")` en `listarCategoriasDeLaTienda` + descripción del 403 en `publicidad.yaml` | 200; matriz negativa verde | mismo comando verde | HECHO |
| H1.S2.M3 | Test web rojo + arreglo en identidad: `cerrarSesion`, `abrirDesafioDeStepUp`, `verificarDesafioDeStepUp` | 200/201 con ANUNCIANTE+PORTAL_SOCIO; 401 sin token; 403 sin permisos | `gradlew :servicios:identidad:webTest --tests '*PortalSocioPermisoWebTest*'` | HECHO |
| H1.S2.M4 | Regenerar catálogo de operaciones | sin diff al re-correr | `python3 scripts/generar_catalogo_operaciones.py && git status --porcelain` vacío tras commit | HECHO |

### H1.S3 — Gates y cierre
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S3.M1 | `check` de publicidad e identidad | verde | salida en `evidencia/` | A MEDIAS (jacoco de identidad exige integrationTest, sin Docker) |
| H1.S3.M2 | Anotar si el e2e simulado del portal ocultaba el 403 | hallazgo citado con ruta | en REPORTE | HECHO |
| H1.S3.M3 | REPORTE.md, PR a `dev`, comentario «LISTO PARA R1» | PR abierto sin merge | `gh api` | HECHO (PR #729) |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Gradle sin red / sin PG en el contenedor | no se corre el check | declarar BLOQUEADO con salida; no maquillar |
