# Reporte — L14 · Guía de procedimientos

> **AVANCE: 10 / 10 — 100 %.**

- Fecha: 2026-12-12 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/l14-guia-procedimientos-20261212` · PR #952 → `dev`
- Peldaño de evidencia alcanzado: `VERIFIED` en el frontend (specs dirigidos, regresión del front y a11y, E2E
  Playwright contra el backoffice real servido con el mock Prism del config, capturas 3 viewports × 2 temas
  revisadas). No llega a `REGRESSION_VERIFIED` porque las capturas no están publicadas como artifact de CI/PR (ver
  «No cubierto»).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | `guia.ts` arma módulos → vistas sin repetir texto (junta rutas con el mismo texto, omite el texto igual al del módulo) y calcula el ancla de una URL | `ng test --include=src/app/rutas/ayuda/**` | PASS · `evidencia/specs-dirigidos.txt` |
| H1.S1.M2 | Pantalla `/ayuda/procedimientos`: índice por módulo, una sección por módulo, foco en la sección del fragmento | ídem + E2E visual | PASS · `evidencia/e2e.txt` |
| H1.S1.M3 | Ruta `procedimientos` en `ayuda.routes.ts` | spec de la pantalla con router real | PASS |
| H1.S1.M4 | Cada módulo lista como «Paso a paso» los tutoriales del catálogo cuya ruta resuelve a ese módulo (sin mapeo escrito a mano) | spec «cada tutorial aparece una sola vez…» | PASS |
| H1.S1.M5 | Índice sin `sticky` (tapaba la sección enfocada en móvil, visto en la primera captura) | E2E visual + captura móvil revisada | PASS |
| H1.S2.M1 | `nota-de-la-vista` (cabecera del shell, presente en todas las pantallas) pinta «Ver procedimiento» con `href` a `/ayuda/procedimientos#<sección>`; sin explicación para la URL, no pinta enlace | `ng test --include=src/app/layout/**` | PASS |
| H1.S2.M2 | El shell monta la nota siempre; el ⓘ sólo aparece si la pantalla fijó texto | specs del shell | PASS |
| H1.S2.M3 | El shell ya no monta el tour «Cómo funciona esta pantalla»; `intro-plataforma` 1.1.0 señala «Ver procedimiento»; e2e de tutoriales alineado | `playwright test e2e/tutoriales.e2e.ts` | PASS 6/6 |
| H1.S3.M1 | Typecheck, eslint de lo tocado y verificador de frontend | ver `evidencia/estatico.txt` | EXIT 0 |
| H1.S3.M2 | Capturas claro/oscuro en móvil/tablet/escritorio, revisadas | `playwright test e2e/visual-guia-procedimientos.e2e.ts` | PASS 6/6, 18 capturas en `.playwright/backoffice/visual/l14/` |

## A medias
Ninguna.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| Pantalla con guía armada a mano: `rutas/cumplimiento/verificaciones/vista-como-funciona.ts` (pestaña «Cómo funciona» de la ficha de expediente, con `textos-como-funciona.ts`) | TODO (otro carril) | Quien tenga Cumplimiento: mover su contenido a la guía (sección `proc-cumplimiento-verificaciones…`) y reemplazar la pestaña por el enlace. |
| Acceso a la guía desde el centro de tutoriales (`/ayuda`) | TODO (fuera de carril) | `packages/tutoriales/src/centro/pantalla-centro-de-ayuda.ts` es compartido; sumar un enlace «Guía de procedimientos». |
| Publicar las capturas como artifact | TODO | CI del PR o adjunto manual (desde esta sesión no se pueden adjuntar imágenes al PR). |

## Evidencia
```text
$ yarn test:front --watch=false
 Test Files  226 passed (226)
      Tests  1647 passed (1647)
$ yarn test:a11y --watch=false
 Test Files  50 passed (50)
      Tests  105 passed (105)
$ npx playwright test e2e/tutoriales.e2e.ts --workers=1 --retries=0
  6 passed (51.4s)
$ npx playwright test e2e/visual-guia-procedimientos.e2e.ts --workers=1 --retries=0
  6 passed (53.8s)
$ yarn typecheck · npx eslint · python3 scripts/verificar_frontend.py backoffice
EXIT 0 · EXIT 0 · TODO OK
```
- `evidencia/estatico.txt`, `evidencia/specs-dirigidos.txt`, `evidencia/regresion-front.txt`, `evidencia/e2e.txt`.
- Artifact de capturas: ninguno publicado todavía; locales en `.playwright/backoffice/visual/l14/` (gitignored).

## No cubierto
- Capturas no publicadas como artifact de CI/PR (regla 95.7.1).
- El texto de `nucleo/explicaciones/*` se muestra tal cual: no se revalidó su exactitud (ej. Configuración › Tarifario
  habla de «comisión por administración de grupo», que choca con RN-18; es contenido previo, fuera de este carril).
- La guía no filtra los «Paso a paso» por permiso (el centro sí). Es texto explicativo sin datos; el permiso real
  lo exige cada ruta en el servidor.
- `e2e/apoyo/recorrido-del-shell.mjs` se adaptó (bloque «procedimiento») pero no se ejecutó: es un recorrido manual.
- Lector de pantalla real no se usó; sí teclado vía foco programático y a11y automatizada.

## Desvíos del plan
- Se agregó H1.S1.M4, H1.S1.M5 y H1.S2.M3 tras mirar la primera captura: la cabecera también pintaba el tour
  «Cómo funciona esta pantalla» (la guía repetida por pantalla de la que habla la decisión del dueño) y el índice
  fijo tapaba la sección en móvil.
- El catálogo de tutoriales no se importa desde el shell (se mantiene su carga diferida): la guía lo recibe sólo en
  su pantalla; el ancla se calcula sin él.
- `e2e/tutoriales.e2e.ts` «lo dejado a medias se retoma»: retomaba con el lanzador quitado. Ahora vuelve al centro,
  que recarga el avance; como Prism no persiste, el test usa un doble declarado del almacén de progreso
  (`/identidad/tutoriales/progreso`, GET/PUT). La aserción (retoma en el paso 2) no se debilitó.

## Riesgos residuales
- Quien usaba el tour desde la cabecera ahora lo empieza desde Ayuda (menú de usuario). Un paso más.
- Progreso guardado de `intro-plataforma` 1.0.0 queda como de otra versión (se ofrece de nuevo): esperado al cambiar un paso.
- Un fragmento desconocido no rompe la guía (spec), pero una sección renombrada en `nucleo/explicaciones` cambia su ancla.

## Decisiones y ambigüedades
- «Componente compartido que pinta los Cómo funciona»: se tomó `layout/nota-de-la-vista.ts` + el shell (único lugar
  común a todas las pantallas). `nucleo/explicador-de-vista.component.ts` no está montado en `dev`; se dejó intacto.
  Confirmar con Pablo si se puede borrar.
- El lanzador del tour se quitó del shell del backoffice, no del paquete (`apps/web` lo sigue usando). Confirmar con
  Pablo que los tours por pantalla no deben volver.
- Archivos fuera de `rutas/ayuda/**` tocados: `layout/nota-de-la-vista.ts` (+spec), `layout/shell-financiero.ts`,
  `e2e/tutoriales.e2e.ts`, `e2e/apoyo/recorrido-del-shell.mjs`, `e2e/visual-guia-procedimientos.e2e.ts` (nuevo).
