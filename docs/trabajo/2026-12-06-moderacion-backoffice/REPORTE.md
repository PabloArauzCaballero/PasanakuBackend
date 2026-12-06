> **AVANCE: 11 / 11 — 100,0 %.**

# Reporte — Pantalla de moderación del chat en el backoffice (MKT Ola 3 · H3.S5.M2)

- Fecha: 2026-12-06 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mkt-ola3-moderacion-backoffice` · PR: #691 (a `dev`, sin mergear)
- Peldaño de evidencia alcanzado (por área): **frontend `VERIFIED` solo contra un backend simulado declarado** (E2E + prueba visual 3×2); **contrato real**: tipado contra el cliente generado de `conversaciones.yaml`, sin ejercitar contra el servicio desplegado. El trabajo en conjunto **no se declara «listo» en el peldaño 6**: falta la integración real (ver «No cubierto»).
- Hash de cierre de la verificación: `b12670dcb`.

## Completado
Las 11 microtareas del plan cumplen su CA y su DoD tal como se definió (el DoD pedía E2E contra backend simulado declarado).

| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | `CONVERSACIONES_MODERAR` abre la sección Publicidad; entrada fija «Denuncias del chat» (ícono `mensaje`) y ruta `/publicidad/chat` con `requierePermiso` | `yarn ng test --include=…menu.spec… --include=…publicidad.routes.spec… --include=…matriz-de-roles*` | PASS · [specs-pantalla.txt](evidencia/specs-pantalla.txt) |
| H1.S2.M1 | Datos sobre el cliente generado (`DefaultService`): lista por cursor, filtro de estado, resolver con contexto idempotente, errores traducidos | spec `cu158-denuncias-chat.spec.ts` + los de la pantalla | PASS · mismo archivo |
| H1.S3.M1 | Lista con cargando, datos, vacío que orienta, error con reintento, «Cargar más» | `pantalla-de-denuncias-del-chat.spec.ts` (9) | PASS |
| H1.S3.M2 | Ficha: mensaje denunciado resaltado (borde y etiqueta de texto) entre su contexto, en orden; retirado/borrado se muestra como estado | ídem | PASS |
| H1.S3.M3 | Diálogo de resolución: motivo obligatorio, un solo envío con doble clic, 409 y 403 dentro del diálogo con lo escrito conservado, la fila sale tras el 2xx | `resolucion-de-denuncias.spec.ts` (6) | PASS |
| H1.S3.M4 | axe sin violaciones en lista, vacío, error, ficha y diálogo; nombres accesibles y etiqueta del motivo | `yarn test:a11y` | PASS · [regresion-test-a11y.txt](evidencia/regresion-test-a11y.txt) |
| H1.S4.M1 | E2E: menú → lista → ficha por teclado (Enter/Escape, foco devuelto) → resolver procedente/improcedente → 409 → 500 con reintento + cursor → sin permiso redirige a `/tablero` → 403 | `yarn playwright test e2e/chat/moderacion-del-chat.e2e.ts --trace off --retries=0` | 7 passed · [e2e-moderacion.txt](evidencia/e2e-moderacion.txt) |
| H1.S4.M2 | Capturas móvil 360×800 / tablet 768×1024 / escritorio 1280×800 × claro/oscuro (lista, ficha, diálogo, vacío, error), **miradas**, sin desborde, consola y red limpias | `yarn playwright test e2e/chat/visual-moderacion-del-chat.e2e.ts …` | 18 passed · [e2e-visual.txt](evidencia/e2e-visual.txt) |
| H1.S5.M1 | Instalación, lint (incluye `verificar_frontend.py backoffice`: «TODO OK»), typecheck, regresión en serie | ver evidencia | exit 0 · 225 archivos / 1642 tests · 50 archivos / 109 tests a11y · 29 E2E vecinos · [install](evidencia/install.txt) · [lint-typecheck](evidencia/lint-typecheck.txt) · [test-front](evidencia/regresion-test-front.txt) · [e2e](evidencia/regresion-e2e.txt) |
| H1.S5.M2 | Este reporte y el PR a `dev` | `gh api repos/…/pulls` | PR #691 |

**Lo visto en las capturas:** el mensaje denunciado se distingue por borde y por la etiqueta «Mensaje denunciado» (no solo color); en móvil la tabla pasa a tarjetas y conserva «Revisar»; el diálogo se apila sobre el panel con el motivo enfocado; el vacío dice por qué y qué hacer; el error trae «Volver a intentar» y código de seguimiento, sin el cuerpo crudo del backend.

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| Integración con `conversaciones` real en TEST | TODO | L1 (#638) desplegado en TEST y el E2E apuntado a él en lugar del doble |
| Ruta de apelación del moderado (regla 91.4.3) | `DECISION_REQUIRED` | decisión de Pablo; el contrato de L1 no la expone y el motivo de la resolución no se persiste |

## Evidencia
Todo en `evidencia/`: `install.txt`, `lint-typecheck.txt`, `specs-pantalla.txt`, `e2e-moderacion.txt`, `e2e-visual.txt`, `regresion-test-front.txt`, `regresion-test-a11y.txt`, `regresion-e2e.txt`. Los PNG se generan en `.playwright/backoffice/visual/chat/` y en `evidencia/capturas/`, pero `.gitignore` excluye `**/evidencia/**/*.png`: no viajan en el PR; se regeneran con el E2E visual. Los fallos que aparecieron en el camino y su clasificación están en «Desvíos».

```text
$ yarn test:front        → Test Files 225 passed (225) · Tests 1642 passed (1642) · exit=0
$ yarn test:a11y         → Test Files 50 passed (50)  · Tests 109 passed (109)  · exit=0
$ yarn playwright test e2e/chat/moderacion-del-chat.e2e.ts   → 7 passed
$ yarn playwright test e2e/chat/visual-moderacion-del-chat.e2e.ts → 18 passed
$ yarn playwright test (5 archivos vecinos) → 29 passed
```

**Seguridad (regla 90.6).** Amenaza: usar la UI como barrera de autorización o ver más datos de los necesarios. Control: la ruta exige `CONVERSACIONES_MODERAR` (`publicidad.routes.ts`, `canMatch`) pero **el servidor decide**: un 403 se muestra traducido y nada sale de la cola; la vista solo muestra lado (cliente/socio), hora y contenido, sin identificadores ni contacto. Tests: sin permiso la ruta redirige a `/tablero` (E2E), 403 al resolver (spec y E2E), ficha sin acciones sin permiso (spec). Riesgo residual: la autorización real y el rastro de lectura son de L1 y no se ejercitaron aquí. No hay importes: las reglas 91.6 no aplican.

## No cubierto
- **El servicio real.** Todo corre contra el doble `e2e/chat/doble-de-denuncias.ts` (forma de `conversaciones.yaml`, datos sintéticos) o `HttpTestingController`. No prueba autorización real, el 409 real ni el rastro de lectura.
- El token de la sesión E2E es sintético (patrón `iniciarSesionDePrueba`); la correspondencia rol → permiso se apoya en la matriz del catálogo (`matriz-de-roles.spec.ts`: `MODERADOR_CONTENIDO` ya tenía `CONVERSACIONES_MODERAR`).
- Lector de pantalla, Firefox y WebKit; contraste solo inspeccionado a ojo y por axe en jsdom (que no calcula contraste real).
- Ningún E2E «de regresión» completo del backoffice (≈40 archivos): se corrieron los 5 vecinos a Publicidad, menú, roles y tablero.
- Rendimiento con colas largas (no se probó más de 2 páginas).

## Desvíos del plan
- El plan suponía «ocultar/restaurar mensaje»: el contrato real solo tiene listar y resolver; eso **es** ocultar (procedente → RETIRADO) y restaurar (improcedente → VISIBLE). No se inventó ninguna otra operación.
- Se generaron localmente los clientes Angular de todos los servicios y los tokens (artefactos ignorados por `.gitignore`; CI los regenera) para poder compilar.
- Se usó un `git worktree` aparte (`/home/user/wt-moderacion`) porque la checkout original tenía `gradlew.bat` con cambio de fin de línea del entorno y no se tocó.
- Mal diagnóstico propio corregido: el E2E «estados» falló y lo clasifiqué primero como `PRODUCT_BUG` (supuse un `computed` no reactivo). Leí la captura de contexto y el kit: con un filtro activo el listado usa su propio vacío («Ningún registro coincide con la búsqueda o los filtros» + «Quitar filtros»), que ya orienta; era una expectativa errónea mía (`TEST_BUG`). Se quitó el `computed vacio` y el texto muerto, y las aserciones de spec y E2E se alinearon con el comportamiento real (no se debilitó ninguna). `estado` quedó como señal, que es más correcto y no cambia el comportamiento.
- Otras fallas del E2E, ambas `TEST_BUG`: selector `getByLabel` ambiguo (se pasó a `exact: true`) y falta de espera por condición tras el redirect (`waitForURL`). Un spec de 241 líneas rompía el gate «≤200 líneas» de `verificar_frontend.py`: se partió en dos.

## Riesgos residuales
- Dos diálogos modales apilados (panel y confirmación): se comprobó foco y Escape en Chromium; en otros navegadores y lectores no.
- «Cada decisión queda con tu nombre» (descripción de la pantalla) depende de que L1 registre al moderador; L1 lo reporta («moderador con rastro»), pero aquí no se verificó.
- Aviso de compilación preexistente `NG8113` (`rutas/cumplimiento/alertas/abrir-caso.ts`, import `Campo` sin uso): fuera de alcance, solo anotado.

## Decisiones y ambigüedades
- Ubicación del menú: colgada de «Publicidad» (junto a Socios y la moderación de piezas) y `CONVERSACIONES_MODERAR` abre esa sección. Supuesto tomado; si Pablo prefiere una sección propia es mover una entrada.
- Apelación: no existe en el contrato → a Pablo (`DECISION_REQUIRED`); la pantalla no la promete.
- Se envía clave de idempotencia por contenido en la resolución (patrón del backoffice) aunque `conversaciones.yaml` no la declare; la idempotencia efectiva la da la precondición `ABIERTA` del servidor (409 `AP-CU158-03`).
