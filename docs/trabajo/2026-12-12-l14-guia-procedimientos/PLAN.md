# Plan — L14 · Guía de procedimientos

- Fecha: 2026-12-12 · Repos afectados: PasanakuBackend (`apps/backoffice`) · Predecesor: ninguno
- Rama: `claude/l14-guia-procedimientos-20261212` → PR a `dev`
- Resultado observable: desde cualquier pantalla del backoffice, la persona operadora ve en la cabecera un enlace
  discreto «Ver procedimiento» que la lleva a `/ayuda/procedimientos#<sección>`, una sola guía interna organizada
  por módulo, donde cada módulo y cada vista se explican una sola vez.
- Kill-test: abrir `/operacion/billetera` y no encontrar el enlace, o que el enlace lleve a la guía sin saltar a la
  sección de Operación › Billetera.

## Hallazgos (descubrimiento)

- `apps/backoffice/src/app/layout/nota-de-la-vista.ts`: el único componente compartido que se pinta en **todas** las
  pantallas (lo monta `layout/shell-financiero.ts:67`, en la cabecera fija). Hoy muestra un ⓘ con el texto que la
  pantalla fija con `ExplicadorDeVista.fijar()` (76 llamadas).
- `apps/backoffice/src/app/nucleo/explicador-de-vista.component.ts` (`ap-explicador-de-vista`): el panel grande
  «Explicación de negocio / Cómo funciona (Sistemas)». **No está montado en ninguna plantilla de `dev`** (búsqueda
  `grep -rn "ap-explicador" apps packages` sin resultados fuera de su archivo).
- `apps/backoffice/src/app/nucleo/explicaciones/*`: el contenido por módulo y por vista (negocio + sistemas) que
  resuelve `resolverExplicacion(url)`. Es la fuente natural de la guía: se reusa, no se copia.
- Guía armada a mano dentro de una pantalla: `rutas/cumplimiento/verificaciones/vista-como-funciona.ts` (pestaña
  «Cómo funciona» de la ficha de expediente). No es de este carril → se lista como pendiente en el PR.
- `/ayuda` (`rutas/ayuda/ayuda.routes.ts`) carga el centro de tutoriales desde `packages/tutoriales` (fuera de carril).

## Alcance

- IN: `rutas/ayuda/**` (ruta y pantalla de la guía, modelo de la guía, catálogo de tutoriales), `layout/nota-de-la-vista.ts`
  (+ spec), `layout/shell-financiero.ts` (montar la nota siempre y quitar el lanzador del tour), `e2e/tutoriales.e2e.ts`,
  `e2e/apoyo/recorrido-del-shell.mjs` y `e2e/visual-guia-procedimientos.e2e.ts` (nuevo).
- Descubrimiento a mitad de camino (captura del 2026-12-12): la cabecera también pinta «Cómo funciona esta pantalla»
  (`packages/tutoriales/src/lanzador-de-tutorial.ts`, montado por el shell). Es la guía repetida por pantalla que la
  decisión del dueño reemplaza; se desmonta en el shell sin tocar el paquete (el sitio web lo sigue usando).
- OUT: contenido de `nucleo/explicaciones/*` (se reusa tal cual, no se revalida su exactitud), pantallas de otros
  carriles, `packages/tutoriales` (centro de tutoriales), `vista-como-funciona.ts` de verificaciones.
- Ambigüedades registradas:
  - «Componente compartido que pinta los Cómo funciona»: hay dos candidatos; se toma `nota-de-la-vista` (el que se
    ve en cada pantalla) y la guía se alimenta de `nucleo/explicaciones` (el contenido del explicador dormido).
    Confirmar con Pablo.
  - El centro de tutoriales (`/ayuda`) no enlaza todavía a la guía porque vive en `packages/tutoriales`. Supuesto:
    alcanza con el enlace de cada pantalla; el acceso desde el centro queda como dependencia.

## H1 — Guía única de procedimientos con enlace desde cada pantalla
**CA:** Dado cualquier pantalla con explicación registrada, cuando la persona pulsa «Ver procedimiento», entonces
llega a `/ayuda/procedimientos` con la sección de esa vista enfocada; la guía lista cada módulo una vez y cada
vista una vez, sin repetir textos.
**DoD:** typecheck 0 · specs dirigidos en verde · `verificar_frontend.py backoffice` 0 · capturas claro/oscuro.
**Estado:** HECHO

### H1.S1 — Modelo y pantalla de la guía
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | `guia.ts`: arma módulos→vistas sin repetir y calcula el ancla de una URL | spec: ancla de `/operacion/billetera/x` = la de su vista; URL desconocida → null; sin textos duplicados | `ng test --include=src/app/rutas/ayuda/procedimientos/*.spec.ts` | HECHO |
| H1.S1.M2 | Pantalla `/ayuda/procedimientos` con índice por módulo y secciones | spec: una sección por módulo; el fragmento enfoca la sección | mismo comando | HECHO |
| H1.S1.M3 | Ruta en `ayuda.routes.ts` | navegar a `/ayuda/procedimientos` carga la pantalla | spec de la pantalla con router real | HECHO |
| H1.S1.M4 | La guía suma, por módulo, los pasos de los tutoriales del catálogo (`rutas/ayuda/catalogo`), módulo resuelto por la ruta del tutorial | spec: cada tutorial aparece una sola vez, en el módulo que resuelve su ruta | `ng test --include=src/app/rutas/ayuda/procedimientos/*.spec.ts` | HECHO |
| H1.S1.M5 | Índice de la guía sin `position: sticky` (en móvil tapaba la sección enfocada, visto en captura) | captura móvil con la sección enfocada visible | e2e visual L14 | HECHO |

### H1.S2 — Enlace discreto en cada pantalla
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | `nota-de-la-vista` pinta «Ver procedimiento» con `href` a la sección | spec: el enlace apunta a `/ayuda/procedimientos#…`; sin explicación no se pinta | `ng test --include=src/app/layout/nota-de-la-vista.spec.ts` | HECHO |
| H1.S2.M2 | El shell monta la nota siempre (el ⓘ sólo si hay texto) | spec del shell en verde | `ng test --include=src/app/layout/shell-financiero.spec.ts` | HECHO |
| H1.S2.M3 | El shell deja de montar el lanzador del tour «Cómo funciona esta pantalla» (la otra guía por pantalla, vista en captura); los tours siguen en el centro de Ayuda. El paso de `intro-plataforma` que señalaba el lanzador pasa a señalar «Ver procedimiento» (versión 1.1.0). `e2e/tutoriales.e2e.ts` y `e2e/apoyo/recorrido-del-shell.mjs` se alinean | la cabecera no muestra «Cómo funciona esta pantalla» y sí «Ver procedimiento» | `ng test` shell + catálogo · `playwright test e2e/tutoriales.e2e.ts` | HECHO |

### H1.S3 — Cierre
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S3.M1 | Typecheck + verificador de frontend | salida 0 | `yarn workspace backoffice typecheck` · `python scripts/verificar_frontend.py backoffice` | HECHO |
| H1.S3.M2 | Capturas claro/oscuro de guía y enlace | capturas en `.playwright/backoffice/visual/l14/` revisadas | script Playwright | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| El contenido de `nucleo/explicaciones` tiene afirmaciones no revalidadas | La guía repite errores existentes | Fuera de carril; se declara en el reporte |
| Pantallas con fragmentos sin explicación registrada | Sin enlace en esas pantallas | El enlace no se pinta (no un enlace roto); se lista |
