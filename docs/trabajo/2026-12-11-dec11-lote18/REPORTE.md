# Reporte — dec11 lote18 · accesibilidad WCAG 2.2 AA de los flujos críticos (H12.S1.M4)

> **AVANCE: 1 / 1 — 100,0 %.**

- Fecha: 2026-12-11 · Plan: [PLAN.md](./PLAN.md) (apunta a la fila H12.S1.M4 de `docs/trabajo/2026-10-08-endurecimiento-integral/PLAN.md`; sin filas nuevas) · Rama: `claude/dec11-lote18-20261211`
- Peldaño de evidencia alcanzado: **VERIFIED** para web, portal del socio, backoffice y app Flutter contra dobles declarados (regla 65). No se declara `REGRESSION_VERIFIED` del trabajo completo: la fila se cerró con la regresión de los módulos tocados y los gates de abajo, pero la verificación en teléfono real queda fuera (ver «No cubierto»).

## Completado

| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H12.S1.M4 | Accesibilidad WCAG 2.2 AA de los flujos críticos con evidencia ejecutada: axe en claro y oscuro (0 serious/critical), recorrido solo con teclado con foco visible/orden/trampa de foco, árbol de accesibilidad como doble del lector, y guías de accesibilidad de Flutter. Dos defectos del producto hallados y corregidos. | ver «Evidencia» | PASS · `evidencia/playwright-accesibilidad-final.txt`, `evidencia/flutter-a11y.txt` |

Cobertura por superficie (todas contra backend simulado: Prism + `page.route`, datos sintéticos):

| Superficie | Flujos | Prueba (en el repo y en CI: los jobs `test:e2e`/`test:a11y` ya existen) |
|---|---|---|
| Sitio público `apps/web` (build SSR real) | inicio, descarga/alta, invitación | `apps/web/pruebas/e2e/accesibilidad-teclado.e2e.ts` (+ `accesibilidad.e2e.ts` existente) |
| Portal del socio | ingreso (2 pasos), billetera, retiro, modal de Productos | `apps/portal-socios/e2e/accesibilidad-teclado.e2e.ts` (+ `accesibilidad.e2e.ts` existente) |
| Backoffice | ingreso, KYC (cola y ficha), conciliación de custodia (formulario y diálogo) | `apps/backoffice/e2e/accesibilidad-flujos.e2e.ts` |
| App Flutter | ingreso, alta (bienvenida y registro), inicio/saldo, grupo, aporte, pago con QR, retiro, en claro y oscuro | `apps/movil/test/a11y/flujos_criticos_a11y_test.dart` |

Qué mide cada prueba web: axe-core inyectado (`axe-core` ya estaba en el lockfile; **no se agregó `@axe-core/playwright`**, sin dependencia nueva) con etiquetas `wcag2a/2aa/21a/21aa/22aa/best-practice`; Tab/Shift+Tab/Enter/Escape con aserción de **foco visible** en cada parada, orden esperado, foco que no escapa del `<dialog>` modal y que vuelve al botón que lo abrió; `ariaSnapshot` de Chromium como **doble declarado del lector de pantalla** (nombre y rol de cada control).

Defectos del producto encontrados y arreglados (cada uno con su prueba):

1. **Foco perdido al cambiar de paso (WCAG 2.4.3).** En el ingreso del backoffice y del portal, al pasar de credenciales al código el foco caía a `<body>`. Arreglo: `packages/ui/src/foco/foco.ts` (`enfocarPrimerCampoAlCambiar`), usado en `apps/backoffice/src/app/rutas/ingreso/pantalla-de-ingreso.ts` y `apps/portal-socios/src/app/rutas/acceso/pantalla-de-ingreso.ts`. Pruebas: `packages/ui/src/foco/foco.spec.ts` (correcto, límite, inválido) y los dos recorridos de teclado.
2. **Importes mudos para un lector (WCAG 1.1.1/4.1.2).** `ap-monto` ponía `aria-label` en un elemento sin rol y la cifra visible es `aria-hidden`; el árbol de accesibilidad mostraba el párrafo del saldo vacío. Arreglo: `role="img"` en `packages/ui/src/monto/monto.ts`. Pruebas: `monto.spec.ts` y el árbol de la billetera del portal. **Kill-test**: sin el rol la prueba falla (`evidencia/kill-test-monto-sin-rol.txt`); con el rol pasa.

Hallazgo de arnés (no del producto): el contraste de axe medía una transición a mitad de camino en el primer render del tema oscuro; el helper espera `document.getAnimations()` antes de medir.

## A medias

Ninguna.

## Pendiente

Ninguna.

## Evidencia

Todo en `docs/trabajo/2026-12-11-dec11-lote18/evidencia/`:

```text
playwright-accesibilidad-final.txt   backoffice 12 passed · portal 9 passed · web 20 passed (código final)
playwright-backoffice-completo.txt   suite completa del backoffice con el código final
playwright-portal-completo.txt       51 passed (suite completa del portal; ver «Desvíos»)
flutter-a11y.txt                     flutter test test/a11y → 32 passed, All tests passed!
kill-test-monto-sin-rol.txt          sin role=img la prueba de la billetera falla (1 failed)
vitest-final.txt                     ui 248 · portal 127 · backoffice 1632 passed
typecheck.txt                        typecheck y lint de ui, backoffice, portal-socios, web: exit=0
gates.txt                            verificar_criterios / matriz_negativa / boveda / catálogo / postman / gateway: exit=0
spotless.txt · testBarrido.txt       spotlessApply BUILD SUCCESSFUL · testBarrido BUILD SUCCESSFUL (Postgres 16 en 5433 con sql/aplicar.sql)
```

## No cubierto

- **TalkBack y VoiceOver reales en un teléfono**: no se ejercitaron. El árbol de accesibilidad de Chromium y el árbol de semántica de Flutter son dobles del lector, no el lector.
- Zoom/reflujo al 400 %, tamaño de texto del sistema grande en la app, navegador distinto de Chromium y dispositivo físico.
- Teclado en Flutter (traversal con Tab/foco en escritorio/web de la app): solo se midieron guías y semántica.
- Las pantallas de la app que pintan datos de servidores reales (se usó el doble `dioSimulado`); el login real con MFA contra `identidad`.
- Las guías de tamaño de Flutter ignoran los controles pegados al borde de la vista (comportamiento del framework).
- Iconos/flujos del backoffice fuera de ingreso, KYC y conciliación (el resto lo cubre el barrido axe existente `accesibilidad.e2e.ts` y las 547 pruebas de la suite).

## Desvíos del plan

- No se creó `@axe-core/playwright`: se reutilizó `axe-core` inyectado (el patrón ya presente en `apps/backoffice/e2e/accesibilidad.e2e.ts`).
- La suite completa del portal (51 passed) y 547 del backoffice se corrieron **antes** de extraer el foco a `packages/ui/src/foco/foco.ts`; tras la extracción se re-ejecutaron las pruebas de accesibilidad de las tres webs, vitest de ui/portal/backoffice, typecheck y lint, y la suite completa del backoffice (ver `playwright-backoffice-completo.txt`).
- `docs/trabajo/2026-12-11-dec11-lote18/PLAN.md` es una línea que apunta a la fila (lo pide el candado), sin tabla de microtareas.

## Riesgos residuales y deuda

- Los dobles de red (Prism y `page.route`) no prueban integración real; el flujo de ingreso con segundo factor real no se ejercitó aquí.
- Las pruebas de teclado dependen del orden actual de la cabecera (`Cómo funciona esta pantalla` entra al orden del sitio público); un cambio de menú exige actualizar la expectativa, que es lo que se busca.

## Decisiones y ambigüedades

- Supuesto: «flujos críticos de web» = sitio público + portal del socio (login, billetera, retiro), porque el alta, el aporte/pago QR y el grupo del participante viven en la app Flutter, no en la web. A confirmar con Pablo si se espera un recorrido web adicional.
- Decisión técnica: `role="img"` sobre `ap-monto` (en vez de texto oculto) para no romper los `textContent` que usan decenas de pruebas; patrón de `aria-label` ya presente.
