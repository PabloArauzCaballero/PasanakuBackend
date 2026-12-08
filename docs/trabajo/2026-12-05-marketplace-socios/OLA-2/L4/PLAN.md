# Plan — MKT Ola 2 · L4: portal del socio (`apps/portal-socios`)

- Fecha: 2026-12-05 · Repos afectados: PasanakuBackend · Predecesor: [OLA-2/PLAN.md](../PLAN.md) (H2.S4.M4–M5, H2.S5.M6,
  H2.S6.M6, H2.S7.M4) y [LOTES-OLA-2.md](../LOTES-OLA-2.md) «Prompt L4».
- Rama: `claude/mkt-ola2-L4-portal-socios` desde `origin/claude/marketplace-ola2-plan` (`dac2ad16b`). PR a `dev`, sin merge.
- Resultado observable: una persona que representa a un socio comercial entra al portal (enlace de invitación → autenticador →
  clave, o ingreso con correo + clave + código), elige el socio si representa a más de uno y, según su rol, ve y opera
  analítica y sentimiento, productos, importación, ventas, billetera, retiro con segundo factor, reseñas, sugerencias,
  perfil y usuarios, con menú lateral fijo, en claro y oscuro, accesible y con los cuatro estados en cada vista.
- Kill-test: `yarn workspace @aportaya/portal-socios build` falla, o una vista sin estado de error/vacío, o el E2E de retiro
  permite un doble envío, o axe reporta una violación seria.

## Skills leídas (checkpoint)

angular-development, angular-signals-state, angular-forms, angular-testing, web-backoffice, frontend-design-system,
frontend-ux-states, frontend-forms-ux, frontend-accessibility, frontend-responsive-layout, frontend-data-tables,
frontend-motion, dashboard-data-ui, dataviz, frontend-security, ux-writing-microcopy, visual-proof, e2e-playwright
(se aplican por sus reglas en el código; ver «Decisiones»).

## Alcance

- IN (lista exacta de «archivos L4»): `apps/portal-socios/` · `yarn.lock` · `.github/workflows/ci.yml` (job del portal) ·
  `scripts/verificar_frontend.py` y `scripts/verificar_rutas_frontend.py` (soporte de `portal-socios`) ·
  `docs/trabajo/2026-12-05-marketplace-socios/OLA-2/L4/`.
- OUT: `packages/ui`, `packages/tokens`, `packages/simulado`, `apps/backoffice`, contratos `*.yaml`, `clientes/`, backend,
  despliegue del portal en TEST (orquestadora).
- Ambigüedades registradas:
  - A1 · «sin 'Inicio'» (pedido de Pablo en el prompt de la sesión) vs «Vistas: Inicio (resumen)» (CA de L4). Supuesto: el
    menú no tiene «Inicio»; el resumen (tarjetas) vive en la cabecera de **Analítica y sentimiento**, que es la vista de
    llegada. Confirmar con Pablo.
  - A2 · Ventas para `ATENCION`: CU-148 3b responde 403 `AP-CU148-01` → no se muestra. Reseñas y sugerencias: los tres roles.
  - A3 · El ingreso del portal usa `POST /sesiones` (CU-04, `plataforma=WEB`, factor TOTP) y el refresco por cookie
    `POST /sesion/refrescar`, igual que el backoffice: el contrato de identidad no tiene un login propio del socio.
  - A4 · El rol del portal sale de `listarMisSocios` (por socio), no de claims del JWT.
  - A5 · El contrato de step-up (`step-up-jwt.md`) no define `acto`/`recurso` para el retiro del SOCIO (solo
    `APROBAR_RETIRO`/`RECHAZAR_RETIRO` de núcleo). Supuesto: el portal abre el desafío con `proposito=RETIRO`,
    `monto` y `moneda` (sin `audiencia`/`acto`/`recurso`). Confirmar con el dueño de identidad y de núcleo-financiero.
  - A6 · Responder reseñas: el contrato responde 403 `AP-CU150-02` a VENTAS. Supuesto: VENTAS lee reseñas y no ve el
    botón de responder (Administración y Atención responden). Confirmar con Pablo.

## H1 — Portal del socio operable contra el contrato (doble declarado)

**CA:** Dado un ADMIN, VENTAS o ATENCIÓN de un socio, cuando entra al portal, entonces ve solo las vistas que su rol permite,
cada una con cargando/datos/vacío/error, y las operaciones con efecto no se envían dos veces.
**DoD:** los comandos de «DoD» de L4 en `LOTES-OLA-2.md` con salida literal en `evidencia/`, E2E «backend simulado»,
axe, teclado y capturas 3×2 inspeccionadas como artifact de CI.
**Estado:** EN CURSO — falta CI verde del PR (H1.S0.M4) y su registro (H1.S6.M4).

### H1.S0 — Andamiaje y gates

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S0.M1 | Workspace `@aportaya/portal-socios` (Angular 22, standalone, zoneless) que compila | build exit 0 | `yarn workspace @aportaya/portal-socios build` → exit 0 | HECHO ([evidencia](evidencia/h1s0m1-build.txt)) |
| H1.S0.M2 | Núcleo: sesión en memoria, gateway por meta, interceptores (traza, errores, sesión+refresco, idempotencia), catálogo de errores, socio activo y matriz de roles | vitest núcleo verde | `yarn workspace @aportaya/portal-socios test` → pasan | HECHO ([evidencia](evidencia/h1s0m2-nucleo-vitest.txt)) |
| H1.S0.M3 | `verificar_frontend.py portal-socios` y `verificar_rutas_frontend.py` cubren el portal | ambos TODO OK | los dos comandos → `TODO OK` | HECHO ([evidencia](evidencia/h1s0m3-verificadores.txt)) |
| H1.S0.M4 | Job del portal en `ci.yml` (lint, test, build, E2E, capturas como artifact) | job verde | `gh api …/actions/runs/<id>/jobs` → `success` con p0–p5 `success` | HECHO ([evidencia](evidencia/cierre-ci-portal-dev.txt)): #637 mergeado en `dev` (`f57053c89`); corrida real con los seis pasos en verde = run 47600014124 (artifact `portal-socios-capturas`); corrida sobre esta rama: run 47758159729, job del portal success (p0–p5), artifact 16032887634 · Reverificado 2026-12-07 (conciliación): #637 mergeado (`f57053c89`, 2026-12-06T14:51Z) y el job «Portal del socio — lint, test, build, E2E y capturas» = success en el merge commit y en los de #636 y #642 ([check-runs](../../../2026-12-07-conciliacion-planes/evidencia/ci-merges-marketplace.txt)) |

### H1.S1 — Acceso y shell (H2.S4.M4)

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Ingreso: correo + clave → código TOTP; errores al campo; botón bloqueado al enviar | spec verde | vitest `ingreso` | HECHO ([evidencia](evidencia/h1s1m1-ingreso.txt)) |
| H1.S1.M2 | Invitación: token del fragmento (fuera de la URL) → autenticador (QR) → clave | spec verde | vitest `invitacion` | HECHO ([evidencia](evidencia/h1s1m2-invitacion.txt)) |
| H1.S1.M3 | Shell: menú lateral fijo en escritorio, cajón en móvil, íconos, sin «Inicio», selector de socio, guardas por rol | spec verde | vitest `shell`, `menu` | HECHO ([evidencia](evidencia/h1s1m3-shell.txt)) |
| H1.S1.M4 | (Descubierta por el E2E, PRODUCT_BUG) La guarda de rol espera la lista de socios en un enlace directo: ATENCIÓN que entra a `/billetera` no la ve ni un instante | spec verde + E2E roles | vitest `guardas` + E2E «roles» | HECHO ([evidencia](evidencia/h1s6m1-guarda-enlace-directo.txt)) |

### H1.S2 — Perfil, productos, importación y usuarios (H2.S4.M5)

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Perfil: protegidos de solo lectura «Lo cambia Operaciones»; `AP-CU146-01` al campo; solo ADMIN edita | spec verde | vitest `perfil` | HECHO ([evidencia](evidencia/h1s2m1-perfil.txt)) |
| H1.S2.M2 | Productos: lista por estado, alta/edición, imagen, publicar/pausar/reanudar/retirar; errores al campo | spec verde | vitest `productos` | HECHO ([evidencia](evidencia/h1s2m2-productos.txt)) |
| H1.S2.M3 | Importar catálogo: carga, vista previa por celda, confirmar/descartar | spec verde | vitest `importacion` | HECHO ([evidencia](evidencia/h1s2m3-importacion.txt)) |
| H1.S2.M4 | Usuarios (ADMIN): invitar, cambiar rol, revocar; `ULTIMO_ADMIN` explicado | spec verde | vitest `usuarios` | HECHO ([evidencia](evidencia/h1s2m4-usuarios.txt)) |

### H1.S3 — Ventas y billetera (H2.S5.M6)

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S3.M1 | Ventas: lista por estado con importes del componente de dinero | spec verde | vitest `ventas` | HECHO ([evidencia](evidencia/h1s3m1-ventas.txt)) |
| H1.S3.M2 | Billetera: Disponible / Por liberar / En retiro, movimientos y retiros; «procesando» | spec verde | vitest `billetera` | HECHO ([evidencia](evidencia/h1s3m2-billetera.txt)) |

### H1.S4 — Retirar con segundo factor (H2.S6.M6)

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S4.M1 | Retirar: solo ADMIN, oculto si `retirosHabilitados=false`, desafío step-up → evidencia → retiro con la misma clave; bloqueado al enviar | spec verde | vitest `retirar` | HECHO ([evidencia](evidencia/h1s4m1-retirar.txt)) |

### H1.S5 — Analítica, reseñas y sugerencias (H2.S7.M4)

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S5.M1 | Analítica y sentimiento: tarjetas, distribución, tendencia, términos; tabla alternativa; sin solo color | spec verde | vitest `analitica` | HECHO ([evidencia](evidencia/h1s5m1-analitica.txt)) |
| H1.S5.M2 | Reseñas: filtro sin responder, responder con errores al campo | spec verde | vitest `resenas` | HECHO ([evidencia](evidencia/h1s5m2-resenas.txt)) |
| H1.S5.M3 | Sugerencias: filtro por estado, marcar leída | spec verde | vitest `sugerencias` | HECHO ([evidencia](evidencia/h1s5m3-sugerencias.txt)) |

### H1.S6 — Verificación de punta a punta

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S6.M1 | E2E «backend simulado» (un worker): invitación, productos, importación, billetera, retiro con 2º factor, analítica | pasan | `yarn workspace @aportaya/portal-socios test:e2e` | HECHO ([evidencia](evidencia/h1s6m1-e2e.txt)) |
| H1.S6.M2 | axe por vista (0 serias) + teclado en Productos y Retirar | pasan | `… test:e2e -g "accesibilidad"` | HECHO ([evidencia](evidencia/h1s6m2-accesibilidad.txt)) |
| H1.S6.M3 | Capturas 3 viewports × 2 temas × (datos, vacío, error), MIRADAS | revisadas | `… test:e2e -g "capturas"` + inspección | HECHO ([evidencia](evidencia/h1s6m3-capturas.md)) |
| H1.S6.M4 | REPORTE.md + PR a `dev` | PR abierto, CI verde | `gh api` del PR | HECHO — PR #706 a `dev`; CI de `70dec1bf5`: 0 rojos (portal, bóveda, esquema, detección = success; el resto `skipped` por impacto) · Reverificado 2026-12-07 (conciliación): #637 mergeado (`f57053c89`, 2026-12-06T14:51Z) y el job «Portal del socio — lint, test, build, E2E y capturas» = success en el merge commit y en los de #636 y #642 ([check-runs](../../../2026-12-07-conciliacion-planes/evidencia/ci-merges-marketplace.txt)) |

## H2 — Arreglos de la revisión R0 (#637, veredicto en #645 `veredictos/R0-637.md`)

**CA:** Dado el veredicto R0 FAIL sobre `2b63f55e6`, cuando la arregladora termina, entonces cada hallazgo 1–10 tiene su
arreglo de raíz (o su registro como coordinación/decisión) con un test que falla antes y pasa después, la rama no tiene
conflicto con `dev`, y la CI del head está toda en verde.
**DoD:** `yarn workspace @aportaya/portal-socios lint|test|build` + E2E (doble declarado) + capturas 3×2 miradas +
`gh api …/commits/<head>/check-runs` todo `success` + comentario «## LISTO PARA R1» en #637.
**Estado:** EN CURSO

| ID | Hallazgo R0 | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|---|
| H2.S0.M1 | 4 (conflicto) | Merge `origin/dev` y `origin/claude/marketplace-ola2-plan` (#620 tras su R0), generados regenerados con su generador | `git merge-tree` sin conflicto con `dev`; build del portal exit 0 | `git merge` + `yarn workspace @aportaya/portal-socios build` | HECHO ([evidencia](evidencia/h2s0m1-merge.txt)): sin conflictos; el doble de reseñas se adaptó al cliente de publicidad 1.5.0 |
| H2.S1.M1 | 1 (ALTA) | Tendencia: `x` sobre todas las semanas, línea y área cortadas en cada hueco, rótulo «sin reseñas»; nivel límite en el doble | spec `grafico-de-tendencia` (un segmento por tramo, puntos equidistantes por semana) rojo antes, verde después | vitest `grafico-de-tendencia` | HECHO ([evidencia](evidencia/h2s1m1-tendencia-huecos.txt)) |
| H2.S1.M2 | 2 (ALTA) | Billetera: «Ver más» con `cursor` en movimientos y retiros; carga y error propios de la 2ª página sin perder la 1ª | spec 50+cursor → Ver más → página agregada; error 2ª página conserva la 1ª | vitest `billetera` | HECHO ([evidencia](evidencia/h2s1m2-billetera-cursor.txt)) |
| H2.S1.M3 | 2 (ALTA) | Ventas, Productos, Reseñas y Sugerencias: «Ver más» con `cursor` | spec por lista: aparece con `proximoCursor`, agrega, error sin perder | vitest `ventas productos resenas sugerencias` | HECHO ([evidencia](evidencia/h2s1m3-listas-cursor.txt)) |
| H2.S1.M4 | 3 (MEDIA) | Celda de texto que se ajusta (`overflow-wrap: anywhere`) en Ventas y Productos; caso de 120 caracteres sin espacios en el chequeo de desborde | capturas: desborde 0 px en 360/768/1280 × 2 temas con el título largo | `playwright test e2e/capturas.e2e.ts` | HECHO ([evidencia](evidencia/h2s1m4-desborde-titulo.txt)) |
| H2.S1.M5 | 6 (BAJA) | KPI «Opiniones positivas» con 0 reseñas con texto → «—» y pista | spec analítica | vitest `analitica` | HECHO ([evidencia](evidencia/h2s1m5-m6-analitica-numeros.txt)) |
| H2.S1.M6 | 7 (BAJA) | Pluralizar «sugerencia(s)», «Sin calificaciones», `Intl.NumberFormat('es-BO')` en ventas confirmadas | spec analítica | vitest `analitica` | HECHO ([evidencia](evidencia/h2s1m5-m6-analitica-numeros.txt)) |
| H2.S1.M7 | 8 (BAJA) | Sin «Volver a intentar» en 403/404/501, con acción alternativa; un único estado de error en Billetera cuando todo es 501 | spec errores + billetera | vitest `errores billetera` | HECHO ([evidencia](evidencia/h2s1m7-errores-accionables.txt)) |
| H2.S1.M8 | 9 (BAJA) | Literales de diseño a propiedades con nombre/tokens; `verificar_frontend.py` detecta `rem`/`px` en `minmax(` y `stroke-width` | verificador rojo antes, verde después | `python3 scripts/verificar_frontend.py portal-socios` | HECHO ([evidencia](evidencia/h2s1m8-literales.txt)); deuda: ALTO y márgenes del SVG en TS |
| H2.S1.M9 | 10 (COORD.) | Coordinación con #633: registrar en REPORTE lo que falta (ruta `chats/:socioId`, `Vista`, `MATRIZ`, menú) y el riesgo de socio fijo; comentario en #633 | registro escrito | `git apply --check --exclude=yarn.lock` del parche de #633 | HECHO ([evidencia](evidencia/h2s1m9-coordinacion-633.txt)); registro en REPORTE y en el comentario de #637 (no se comenta en #633: fuera del encargo) |
| H2.S2.M1 | 4 (gate) | CI del head toda en verde | 0 checks en rojo | `gh api …/commits/<head>/check-runs` | HECHO ([evidencia](evidencia/h2s2m1-check-runs-8db5cd9.txt)): 0 rojos propios; OSV = rojo de dev (minimatch 11.0.9, también en `origin/dev`), documentado |
| H2.S2.M2 | 5 (gate) | REPORTE enlaza el artifact real de capturas con su run id | URL presente y el artifact existe | `gh api …/actions/runs/<id>/artifacts` | HECHO (run 47600014124, artifact 15966687818) |
| H2.S2.M3 | — | Comentario «## LISTO PARA R1» en #637 con head SHA y tabla hallazgo → commit → evidencia | comentario publicado | `gh api …/issues/637/comments` | HECHO ([evidencia](evidencia/cierre-ci-portal-dev.txt)): comentario 7450768540 (head `a187b440d`), R1 PASS en 7450916454, #637 mergeado · Reverificado 2026-12-07 (conciliación): #637 mergeado (`f57053c89`, 2026-12-06T14:51Z) y el job «Portal del socio — lint, test, build, E2E y capturas» = success en el merge commit y en los de #636 y #642 ([check-runs](../../../2026-12-07-conciliacion-planes/evidencia/ci-merges-marketplace.txt)) |

## Riesgos y bloqueos previstos

| Riesgo | Impacto | Mitigación |
|---|---|---|
| Backend de la Ola 2 no mergeado (501) | sin integración real | doble declarado en tres niveles (regla 65): `src/app/nucleo/doble/` y `e2e/apoyo/`; verificación real pendiente en TEST |
| El simulado no trae ejemplos de `/socios` (`packages/simulado` no es de L4) | datos del mock al azar | el E2E fija los tres niveles con `page.route` sobre el simulado; brecha registrada |
| Componentes que faltan en `@aportaya/ui` (gráfico de barras, tabla de distribución) | duplicación futura | se componen dentro del portal desde átomos; brecha registrada para extraer |
