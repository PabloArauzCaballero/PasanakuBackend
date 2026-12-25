# Plan — El buscador no cancela el clic en una fila (condición 176)

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: ninguno
- Resultado observable: quien escribe en el buscador y enseguida toca una fila entra a la ficha; al volver atrás, su búsqueda está aplicada.
- Kill-test: escribir y navegar antes de los 350 ms; si la búsqueda se avisa durante la navegación, no está hecho.

## Hechos
- `barra-de-filtros.ts` avisa 350 ms después de la última tecla. La pantalla responde con `router.navigate([])`, que reemplaza la navegación en curso.
- La barra es de `packages/ui`: el arreglo ahí vale para todas las pantallas que la usan.

## Alcance
- IN: la barra de `packages/ui` y sus pruebas; una prueba en la pantalla del catálogo de datos.
- OUT: `apps/backoffice/src/app/nucleo/filtros/barra-de-filtros.ts`, que avisa sin espera; la prueba E2E del catálogo no se toca.
- Ambigüedades registradas: «al volver» se toma como volver atrás en el navegador. Volver con un enlace abre la lista limpia, como hoy pasa con los filtros ya aplicados.

## H1 — El clic no se pierde
**CA:** Dado un texto recién escrito, cuando se toca una fila, entonces abre la ficha; y al volver atrás, la búsqueda está aplicada.
**DoD:** pruebas del componente, de una pantalla real y E2E del archivo completo en verde. **Estado:** HECHO

### H1.S1 — La espera se entera de la navegación
**CA:** como el hito. **DoD:** M1 a M4. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Al salir de la pantalla, la búsqueda pendiente no se avisa | sin el arreglo la prueba falla | `yarn ng test` de `packages/ui`, `barra-de-filtros*.spec.ts` | HECHO |
| H1.S1.M2 | Si la salida no ocurre, se avisa igual | una salida rechazada deja la búsqueda aplicada | mismo comando | HECHO |
| H1.S1.M3 | Al volver atrás, el texto se aplica una vez | volver aplica la búsqueda y una segunda vuelta no la repite | mismo comando | HECHO |
| H1.S1.M4 | La pantalla real abre la ficha | en el catálogo, con la ficha tardando en bajar, el clic llega; el archivo E2E completo pasa tres veces | `yarn test:front` y `npx playwright test e2e/tableros-por-rol.e2e.ts --workers=1` | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Guardar el texto en la entrada equivocada del historial | Una búsqueda aparece en otra pantalla | Solo se guarda cuando la salida es por un enlace, y va con el nombre del buscador |
