# Reporte — Ola 3 · L4: bandeja del socio con carpetas (Angular)

> **AVANCE: 23 / 23 — 100 %.** (R1 de `986449b0c` dio FAIL por N1; corregido en H3.S4.M21 y cerrado en M22, ver abajo.) Todo verificado **contra el doble declarado** de L1/L2 (regla 65), no contra TEST: el hito queda en `VERIFIED_FUNCTIONAL` + prueba visual contra el doble, **no** en `REGRESSION_VERIFIED` (falta la integración real; ver «No cubierto»). El rojo previo de OSV-Scanner (`minimatch` 11.0.9) venía de `dev` y lo corrigió #664 (`evidencia/h3-s4-r0-osv-minimatch.txt`).

- Fecha: 2026-12-05 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mkt-ola3-L4-portal` · PR: #633 (a `dev`, no draft; aviso en #619)
- Sesiones: tres. Las dos primeras se cortaron por límite de uso (07:23 y 14:36 UTC) después de empujar M0–M2 y M7; la tercera (relevo 2) hizo M3–M6. Nada se rehízo: todo lo previo estaba empujado.
- Peldaño de evidencia (regla 30), por área:
  - `packages/chat-socios` (dominio, vistas): `TESTED` contra el doble (64 unitarios/componente + 18 de a11y) y prueba visual de 60 capturas inspeccionadas, consola sin errores.
  - Integración con L1 (REST) y L2 (socket) reales: `UNKNOWN` — L1/L2 no están mergeados.
  - Montaje en `apps/portal-socios`: `UNKNOWN` — la app vive en la rama de la Ola 2 y no se toca desde este lote.

## Completado

| ID | Qué se logró (observable) | Comando | Resultado |
|---|---|---|---|
| H3.S4.M0 | Paquete `@aportaya/chat-socios` registrado (workspace, alias, angular.json, eslint, verificador propio) | `yarn workspace @aportaya/chat-socios typecheck && … lint` | PASS — [evidencia](evidencia/h3-s4-m0-esqueleto.txt) |
| H3.S4.M1 | Datos con signals (`httpResource`) y autómata de socket: boleto por POST, `autenticar` primero, backoff con jitter, `reanudar`, dedupe por (conversación, versión), hueco por REST | `… test:front` (specs de `dominio/`) | PASS 35/35 contra el doble — [evidencia](evidencia/h3-s4-m1-dominio.txt) |
| H3.S4.M7 | (antes «M1R») Adaptación a R0: códigos `AP-CU15x` renumerados; cierre 4403 → `SIN_ACCESO` sin reconectar | `… test:front` | PASS 37/37 contra el doble — [evidencia](evidencia/h3-s4-m1r-adaptacion-r0.txt) |
| H3.S4.M2 | Bandeja con carpetas: lista de carpetas con no leídas, lista de conversaciones, crear/renombrar/borrar con confirmación, «Mover a…» con `<select>`, contenedor `BandejaDelSocioComponent`; VENTAS (404) ve «sin permiso» | `… test:front` | PASS 50/50 contra el doble — [evidencia](evidencia/h3-s4-m2-bandeja.txt) |
| H3.S4.M3 | Conversación: burbujas de texto, foto (alt, respaldo ante fallo, dimensiones), audio (duración en palabras), ubicación (enlace a mapa validado), borrado/retirado/purgado; reacciones con `aria-pressed`; barra de composición que preserva lo escrito y reusa `idCliente` en el reintento; bloquear (con confirmación), silenciar, apagar el visto, borrar para mí/para todos; lectura que avanza una vez | `… test:front --reporters=verbose` | PASS 64/64 (14 de `ConversacionAbierta`) contra el doble — [evidencia](evidencia/h3-s4-m3-conversacion.txt) |
| H3.S4.M4 | axe sin violaciones en claro y oscuro (bandeja datos/vacía/sin permiso/error/30 carpetas, conversación, selector, diálogos «Mover a…», borrar y bloquear); foco devuelto a quien abrió «Mover a…»; «Mover a…» sin arrastrar; historial `role="log"` enfocable | `… test:a11y --reporters=verbose` | PASS 18/18 + control negativo de axe — [evidencia](evidencia/h3-s4-m4-a11y.txt) |
| H3.S4.M5 | Página de prueba (`demo/`) y 60 capturas: 3 viewports × 2 temas × 10 estados, **miradas**; 5 defectos visuales encontrados y corregidos | `yarn demo && node pruebas/capturas.mjs <dir>` | PASS: «60 capturas», «consola: 0 errores» — [evidencia](evidencia/h3-s4-m5-capturas.txt) |
| H3.S4.M6 | Este reporte, PLAN al día y PR #633 a `dev` (no draft) | `python3 .claude/hooks/plan_status.py --path …/L4/PLAN.md` + `gh api …/pulls/633` | PASS — [evidencia](evidencia/h3-s4-m6-cierre.txt) |
| H3.S4.M8 | Rojo de CI del PR (job de seguridad): `Math.random` en el jitter del backoff reemplazado por `crypto.getRandomValues` | `python3 scripts/verificar_seguridad.py` | PASS: antes `FALLA … puertos.ts:41 — aleatoriedad no criptográfica`, después `TODO OK` — [evidencia](evidencia/h3-s4-m8-ci-seguridad.txt) |
| H3.S4.M21 | R1 · N1: con un envío guardado y la respuesta perdida, si la persona edita el texto y después llega `MENSAJE_NUEVO` con ese `idCliente`, el campo conserva lo editado y el error desaparece; sin edición el campo se vacía (S6). `darPorEnviado()` compara `borrador().trim()` con el texto del intento | `npx ng test --include=src/bandeja-del-socio/bandeja-del-socio.regresiones.spec.ts` | PASS: S7 rojo antes («expected '' to be 'otra cosa distinta'», 1 failed / 10 passed), 11/11 después — [evidencia](evidencia/h3-s4-m21-n1-borrador-editado.txt) (contra el doble, falla `enviarPersisteYCae`) |
| H3.S4.M22 | Cierre R1: merge de `origin/dev` (`9e0ea756d`) sin conflictos y regresión del paquete | `yarn workspace @aportaya/chat-socios typecheck && lint && test:front && test:a11y` + `verificar_boveda.py` + `verificar_seguridad.py` | PASS: typecheck 0, lint OK, front 80/80, a11y 20/20, bóveda y seguridad OK — [evidencia](evidencia/h3-s4-r1-regresion-local.txt) |

## A medias

Ninguna microtarea. El **hito** H3.S4 queda `EN CURSO` en el PLAN a propósito: su cierre exige integración real (ver «Pendiente» y «No cubierto»).

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| Integración contra L1 (REST `conversaciones.yaml` 0.1.0) real | fuera de este lote | Merge de L1; repetir `test:front` cambiando el interceptor del doble por el gateway de TEST |
| Integración contra L2 (socket `aportaya.chat.v1`) real | fuera de este lote | Merge de L2; abrir la página con el socket real y forzar 4401/1002/4403 |
| Montaje en `apps/portal-socios` | fuera de este lote (archivo de la Ola 2) | Que la Ola 2 agregue la ruta (línea exacta abajo) |
| Blanco `chat-socios` en `scripts/verificar_frontend.py` | `DECISION_REQUIRED` de la orquestadora (archivo fuera de la lista L4) | Agregar el blanco y que el script rechace blancos desconocidos (A5) |

### Montaje en `apps/portal-socios` (hallazgo 8 de R0): las 6 ediciones del PR de montaje, verificadas

La «línea exacta» anterior no alcanzaba. Se verificó en un worktree descartable (L4 + #637 @ `350507186` mergeado,
nada empujado): con estas ediciones el portal **compila** (`typecheck` 0, `build` 0, chunk `bandeja-del-socio`) y sus
**118 tests pasan**. Sin la 6.ª, 3 specs de `shell.spec.ts` fallan. Parche literal: [`evidencia/h3-s4-m18-montaje.patch`](evidencia/h3-s4-m18-montaje.patch);
salidas: [`evidencia/h3-s4-m18-montaje.txt`](evidencia/h3-s4-m18-montaje.txt).

1. `apps/portal-socios/package.json` → `"@aportaya/chat-socios": "workspace:*"` en `dependencies` (y `yarn install`, que actualiza `yarn.lock`).
2. `apps/portal-socios/tsconfig.json` → en `paths`: `"@aportaya/chat-socios/*": ["./../../packages/chat-socios/src/*"]`.
3. `apps/portal-socios/src/app/nucleo/roles.ts` → `Vista` suma `'chats'` y `MATRIZ` suma `chats: ['ADMIN', 'ATENCION']` (comodidad: el servidor decide con 404).
4. `apps/portal-socios/src/app/nucleo/menu.ts` → en el grupo «Clientes»: `{ vista: 'chats', ruta: '/chats', texto: 'Chats con clientes', icono: 'mensaje' }` (`mensaje` existe en `packages/ui/src/icono/icono.ts:78`).
5. `apps/portal-socios/src/app/app.routes.ts` → los imports `inject` (`@angular/core`), `SOCIO_DEL_PORTAL` (`@aportaya/chat-socios/dominio/puertos`) y `SocioActivo` (`./nucleo/socio-activo`), y dentro de `children` del shell:

```ts
{ path: 'chats', title: T('Chats con clientes'), canMatch: [paraRol('chats')], providers: [{ provide: SOCIO_DEL_PORTAL, useFactory: () => inject(SocioActivo).elegidoId() ?? '' }], loadComponent: () => import('@aportaya/chat-socios/bandeja-del-socio/bandeja-del-socio').then((m) => m.BandejaDelSocioComponent) },
```

6. `apps/portal-socios/src/app/layout/shell.spec.ts` → sumar `'Chats con clientes'` después de `'Sugerencias'` en las tres listas esperadas del menú (ADMIN y ATENCIÓN). **Hallazgo nuevo de esta verificación**: R0 listaba 5 ediciones.

`SOCIO_DEL_PORTAL` es un valor fijo al crear el componente: si la Ola 2 permite cambiar de socio sin salir de la ruta, la ruta tiene que recrearse (p. ej. `runGuardsAndResolvers: 'always'` o una clave en la URL `chats/:socioId`). Registrado como riesgo.

## Evidencia

R1: `h3-s4-m21-n1-borrador-editado.txt` (rojo/verde de S7) y `h3-s4-r1-regresion-local.txt` (regresión tras el merge de `dev`).

Índice de `evidencia/`: `h3-s4-m0-esqueleto.txt`, `h3-s4-m1-dominio.txt`, `h3-s4-m1r-adaptacion-r0.txt` (M7), `h3-s4-m2-bandeja.txt`, `h3-s4-m3-conversacion.txt`, `h3-s4-m4-a11y.txt`, `h3-s4-m5-capturas.txt`. Las capturas no se versionan (regla 95.7.1). **Brecha:** la versión vigente de la regla 95.7.1 / 40 §3 exige publicarlas como artifact de CI o adjunto del PR y enlazarlas acá; quedaron solo en el scratchpad de la sesión (efímero) porque subir un artifact exige tocar `.github/workflows/ci.yml` (fuera de la lista L4) y la API no permite adjuntar imágenes a un PR. Se reproducen con `yarn workspace @aportaya/chat-socios capturas` (o `yarn demo && node pruebas/capturas.mjs <dir>`).
- Artifact de capturas: **ninguno** (ver brecha arriba).

Regresión final del paquete (después del último cambio de CSS, salida recortada de `evidencia/h3-s4-m5-capturas.txt`):

```text
$ yarn typecheck && yarn lint && yarn test:front && yarn test:a11y
typecheck exit=0
=== packages/chat-socios (Angular) ===
  OK    · sin red en vista
  OK    · sin literal de diseño
  OK    · sin console
  OK    · ningún archivo de más de 200 líneas
TODO OK
lint exit=0
 Test Files  7 passed (7)
      Tests  64 passed (64)
 Test Files  1 passed (1)
      Tests  18 passed (18)
```

```text
$ node pruebas/capturas.mjs <scratchpad>/capturas
60 capturas en …/scratchpad/capturas
consola: 0 errores
```

```text
$ python3 scripts/verificar_frontend.py chat-socios      ← comando del DoD
TODO OK                                                  ← exit 0 SIN revisar nada (blanco inexistente): NO cuenta como evidencia (A5)
```

## No cubierto

- **Todo lo anterior corrió contra el doble** (`src/doble/`): interceptor HTTP con escenarios `correcto | vacia | tope | ventas | caida` + `fallas` por operación (leer mensajes, enviar, preferencias), y socket doble. Ningún resultado es del servicio real (regla 65.4.1).
- Subir foto o audio, compartir ubicación y la foto de visualización única **desde el socio**: la barra solo envía texto. La lectura de los seis tipos sí está; la subida (`subir()` en el dominio existe) no tiene vista ni prueba.
- Paginación hacia atrás del historial (`hayAnteriores`): se cargan los últimos 50; no hay «cargar anteriores».
- Contraste: jsdom no lo mide; se revisó solo a ojo en las capturas (sin herramienta de contraste sobre las capturas).
- Lector de pantalla real (NVDA/VoiceOver): no se ejercitó. Teclado se probó por spec (foco, `tabIndex`), no con navegación Tab real en el navegador.
- CI del PR #633 sobre `c1bf64783`: **todos los jobs en verde** (los omitidos son de iOS, goldens y «solo en main»). Primer rojo (`Math.random`, prohibición 6) corregido en H3.S4.M8.
- **El PR tiene conflicto con `dev`** (`mergeable_state: dirty`) en 10 archivos ajenos a L4 (README, `docs/catalogo-de-datos.md`, `docs/planes/*`, `scripts/metadata_enriquecida.json`, `catalogo-datos.json` de auditoría). Son **los mismos** que tiene la rama de la orquestadora (#619) contra `dev` (`git merge-tree origin/dev origin/claude/marketplace-ola3-plan`). Lo destraba la orquestadora mergeando `dev` y regenerando con sus generadores; después L4 mergea la orquestadora.

## Desvíos del plan

- R1 (2026-12-06): en las celdas de estado de M9 y M20 del PLAN, «todo verde» y «lint TODO OK» hacían que `plan_status.py` las contara como `TODO` (daba 19/21 cuando el REPORTE decía 21/21). Se reescribieron como «en verde» y «lint OK», sin cambiar los hechos; ahora `plan_status.py` da 23/23.

- La CI del PR encontró `Math.random` (prohibición 6 de `verificar_seguridad.py`) en código de M1; se agregó H3.S4.M8. Ese verificador no estaba en el DoD de L4 y no se había corrido localmente.

- `H3.S4.M1R` se renumeró a `H3.S4.M7`: `plan_status.py` la contaba como duplicado de M1. El commit `e4337e784` la nombra «M1R».
- `repo.yarnpkg.com` está bloqueado por la política de red del entorno (403 del proxy): corepack no pudo bajar yarn. Se usó **yarn 4.18.0** (la versión de `packageManager`) desde el paquete `@yarnpkg/cli-dist` del registro npm. `yarn install` no cambió `yarn.lock`.
- M5 tocó CSS de M2 (`bandeja-del-socio.css`/`.html`) para arreglar lo que la inspección visual mostró; por eso la regresión completa se re-corrió después (regla 30.4).

## Riesgos residuales

- En tableta y móvil el nombre del cliente se trunca con elipsis en la lista («Carl…») porque comparte fila con la hora y «Mover a…»; el nombre completo se ve al abrir la conversación.
- Los botones «Reaccionar» y «Borrar» están siempre visibles bajo cada burbuja (nada depende de hover), lo que hace el historial más largo; se puede compactar con un menú de acciones cuando haya componente de menú en `@aportaya/ui`.
- `SOCIO_DEL_PORTAL` fijo por instancia (ver «Pendiente»).
- El área de texto de `@aportaya/ui` es alta en móvil; reduce el historial visible.

## Decisiones y ambigüedades

| # | Decisión / ambigüedad | Supuesto | Confirmar con |
|---|---|---|---|
| A1 | `socioId` y rol del miembro | Lo inyecta el portal (`SOCIO_DEL_PORTAL`); el rol lo decide el servidor (404 → «sin permiso») | Ola 2 (portal) |
| A2 | `verificar_frontend.py` no tiene el blanco `chat-socios` | `pruebas/verificar.py` con las mismas reglas corre en `lint` | Orquestadora Ola 3 |
| A3 | 404 no distingue «no miembro» de «VENTAS» | Un único estado «sin permiso» que orienta a pedir el rol | Producto (Pablo) |
| A4 | Rama `…-L4-portal` vs `…-L4-bandeja` | Manda el «Prompt L4»: `claude/mkt-ola3-L4-portal` | Orquestadora |
| A5 | `verificar_frontend.py chat-socios` da verde vacío | No se cuenta como evidencia; pedir que rechace blancos desconocidos | Orquestadora Ola 3 |
| D1 | Historial que muestra lo último sin desplazar por código (regla 95.5.2) | `column-reverse` en el contenedor desplazable con la lista en orden cronológico adentro | — |
| D2 | Enlace de ubicación | OpenStreetMap (sin clave ni rastreo), coordenadas validadas como número antes de armar la URL | Producto |
