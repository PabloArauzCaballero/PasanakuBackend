# Reporte — Portal del socio: auditoría de permisos de ruta (familia #727)

> **AVANCE: 7 / 8 — 87,5 %.**

- Fecha: 2026-12-07 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/portal-socio-permisos-auditoria` · PR #729 a `dev` (sin merge)
- Peldaño de evidencia alcanzado: **TESTED** (tests web dirigidos + `check` sin integración). No `VERIFIED`: no se ejercitó el portal con sesión real contra un backend desplegado.

## Causa (reproducida)
`GuardiaDePermiso` solo deja pasar si el rol o los permisos del token traen el código de `@Permiso` o de `@PermisoAlternativo`. Un usuario de socio (rol ANUNCIANTE, permisos `PORTAL_SOCIO` y `PUBLICIDAD_CAMPANA_GESTIONAR`; `sql/60_semillas/10-roles-y-permisos.sql:193,313`) no tiene `PARTICIPANTE`. De las 34 llamadas HTTP del portal, 4 exigían solo `PARTICIPANTE` → 403 `AP-SEG-01`.

## Completado
| ID | Qué se logró | Comando de verificación | Resultado |
|---|---|---|---|
| H1.S1.M1 | Tabla de las 34 llamadas del portal (servicio, operationId, guardia, ¿pasa ANUNCIANTE?) | script + lectura de `@Permiso`/`@Publico` | [01-inventario.md](./evidencia/01-inventario.md): 30 pasan, 4 dan 403 |
| H1.S2.M1 | Tests rojos que reproducen el 403 | `gradlew :servicios:identidad:webTest --tests '*PortalSocioPermisoWebTest*'` y `:servicios:publicidad:webTest --tests '*PortalCategoriasPermisoWebTest*'` | FAIL esperado: 3 de 7 y 1 de 4 — [02](./evidencia/02-identidad-antes-del-arreglo.txt), [04](./evidencia/04-publicidad-antes-del-arreglo.txt) |
| H1.S2.M2 | `@PermisoAlternativo("PORTAL_SOCIO")` en `listarCategoriasDeLaTienda` (+ 403 del contrato) | mismo comando de publicidad (+ `TiendaWebTest`) | PASS 4/4 y 9/9 — [05](./evidencia/05-publicidad-despues-del-arreglo.txt) |
| H1.S2.M3 | Ídem en `cerrarSesion`, `abrirDesafioDeStepUp`, `verificarDesafioDeStepUp` (+ descripciones del contrato) | mismo comando de identidad | PASS 7/7 — [03](./evidencia/03-identidad-despues-del-arreglo.txt) |
| H1.S2.M4 | Catálogo de operaciones regenerado | `python3 scripts/generar_catalogo_operaciones.py` dos veces | segunda corrida sin diff — [06](./evidencia/06-catalogo-diff.txt) |
| H1.S3.M2 | Anotado el e2e simulado (ver abajo) | lectura de `apps/portal-socios/e2e/apoyo/doble.ts` | hallazgo registrado |
| H1.S3.M3 | Reporte y PR | `gh api` | PR #729 abierto, sin merge |

## A medias
### H1.S3.M1 — Gates `check` de publicidad e identidad
- Qué anda: `check -x integrationTest -x jacocoTestCoverageVerification` en verde en ambos servicios (publicidad: test 107, webTest 126, barrido 2; identidad: test 217, webTest 204, barrido 3; 0 fallos) y `spotlessCheck` en verde tras `spotlessApply` — [07](./evidencia/07-gates-check.txt).
- Qué no anda: `:servicios:identidad:jacocoTestCoverageVerification` falla (líneas 0,27 < 0,79) porque se excluyó `integrationTest` (sin Docker en el contenedor). Clasificación ENVIRONMENT; no se contrastó contra la base de `dev`.
- Qué falta exactamente: que CI corra `check` completo de identidad y publicidad (con Testcontainers).
- Dónde quedó: rama pusheada, compila.

## Pendiente
Ninguno.

## Evidencia
`evidencia/01..07`. BD descartable PG16 local en 5433 (fuera del repo) solo para que jOOQ generara clases. Verificación de deriva de esquema: no aplica (sin cambio de esquema).

## No cubierto
- Portal real con sesión TOTP contra un backend desplegado (`apps/portal-socios/e2e-test/*` existe y requiere `PORTAL_API_TEST`; no se corrió).
- `integrationTest` y cobertura jacoco de identidad.
- Con base real: `listarCategoriasDeLaTienda` bajo el rol ANUNCIANTE (la tabla `publicidad.categoria_comercial` no tiene RLS ni política, `sql/10_tablas/14_publicidad_campanas/categoria_comercial.sql`; no se ejecutó la consulta como ese rol).
- Matriz «otro socio → 404» y «sin membresía»: no aplica a las 4 operaciones abiertas (ninguna recibe `socioId`); las 30 que sí lo reciben ya pasaban la guardia y no se tocaron.

## Seguridad (regla 90.6)
- Amenaza: abrir por permiso de ruta una operación sin control de objeto.
- Control por operación: `cerrarSesion` solo revoca la sesión del propio token (`sesion_id`, sin id del cliente; `identidad.yaml`); `abrirDesafioDeStepUp` abre el desafío del `ctx.usuarioId()` y el propósito `ADMIN` sigue exigiendo rol BACKOFFICE (`SesionesController.java:136-139`); `verificarDesafioDeStepUp` solo lo consume su dueño (`CU04StepUp.verificar`, REV-13 B3; `StepUpTest`); `categorias` es catálogo interno codificado sin dato de personas.
- Tests negativos: sin token 401 y sin permiso / OPERADOR_PUBLICIDAD 403 en las 4 operaciones; ADMIN con ANUNCIANTE 403 sin tocar el caso de uso; desafío ajeno rechazado por el dominio.
- Riesgo residual: ver ambigüedad 1.

## Hallazgos fuera de alcance (no tocados)
- **e2e simulado del portal ocultaba el 403**: `apps/portal-socios/e2e/apoyo/doble.ts` intercepta `**/api/v1/**` y responde `/publicidad/categorias` siempre con datos (aun en `nivel: 'error'`, línea 78) y deja el resto al simulado de contratos, que no aplica `GuardiaDePermiso`. Ninguna prueba con backend simulado puede detectar un 403 de guardia. Solo `e2e-test/` (gateway real) podría.
- Las 3 rutas de publicidad que #727 anotó (`responderResena`, `listarSugerenciasDelSocio`, `marcarSugerenciasLeidas`, `PARTICIPANTE`) **no las llama el portal**: usa `responderResenaDesdeElPortal`, `listarSugerenciasDelPortal`, `marcarSugerenciaLeida` (PORTAL_SOCIO). No son bloqueantes del portal; siguen siendo de participante.
- Hallazgos BLOQUEANTES (operación del portal sin chequeo por objeto): **ninguno**; no hubo que dejar nada sin abrir.
- `packages/chat-socios` → `servicios/conversaciones`: excluido, lo cubre #727.

- Postman: CI («Contratos y clientes generados») falló en `git diff --exit-code -- postman/` con 0bf2bbe33; faltaba correr `python3 scripts/generar_postman.py` (identidad y publicidad). Corregido; segunda corrida sin diff.

## Desvíos del plan
- El primer test ADMIN usaba un cuerpo inválido (400 por enum de `audiencia`) y pasaba antes del arreglo por la guardia, no por el control real; se corrigió y ahora prueba el 403 del controlador.

## Riesgos residuales y deuda
- El desafío de step-up admite también `CAMBIO_CUENTA`; un usuario de socio puede abrirlo y verificarlo con su propio TOTP. La evidencia solo vale donde un endpoint la exija; hoy el portal no lo usa.

## Decisiones y ambigüedades
1. Supuesto: abrir los desafíos de step-up a PORTAL_SOCIO es inocuo (son del propio usuario). Confirmar con el dueño de identidad/seguridad si `CAMBIO_CUENTA` debe quedar restringido a participantes.
2. Supuesto: `categorias` se abre sin objeto porque el contrato ya la usa para la plantilla de importación del portal (`publicidad.yaml`, `descargarPlantillaDeCatalogo`). Confirmar con el dueño de publicidad.
