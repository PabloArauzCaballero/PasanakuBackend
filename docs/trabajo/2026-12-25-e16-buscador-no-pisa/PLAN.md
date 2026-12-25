# Plan — El buscador no cancela el clic en una fila (condición 176)

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: ninguno
- Resultado observable: quien escribe en el buscador y enseguida toca una fila entra a la ficha; al volver atrás, su búsqueda está aplicada en el catálogo de datos. En los buscadores de personas se descarta (H2).
- Kill-test: escribir y navegar antes de los 350 ms; si la búsqueda se avisa durante la navegación, no está hecho.

## Hechos
- `barra-de-filtros.ts` avisa 350 ms después de la última tecla. La pantalla responde con `router.navigate([])`, que reemplaza la navegación en curso.
- La barra es de `packages/ui`: el arreglo ahí vale para todas las pantallas que la usan.

## Alcance
- IN: la barra de `packages/ui` y sus pruebas; una prueba en la pantalla del catálogo de datos.
- IN (H2, después del rechazo de R6): todos los buscadores del backoffice.
- OUT: la prueba E2E original del catálogo; los contratos de `identidad` que reciben texto en la dirección.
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

## H2 — Lo que se busca no deja rastro en el navegador
R6 rechazó `79510d0b5`: el texto pendiente quedaba en el historial, también después de «Salir». La orquestadora fijó la regla: lo que se escribe en un buscador de personas no va a la dirección, al historial, al almacenamiento ni al título; vive en memoria y se borra al salir, aunque se pierda la búsqueda al volver atrás.

**CA:** Dado un correo escrito en un buscador, cuando se abre una ficha, se sale y se vuelve atrás, entonces el navegador no lo tiene en ningún lado.
**DoD:** `buscadores-sin-rastro.e2e.ts` en verde, y en rojo con el código anterior. **Estado:** HECHO

### H2.S1 — Todos los buscadores
**CA:** como el hito. **DoD:** M1 a M5. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H2.S1.M1 | La barra descarta lo pendiente al salir; solo el catálogo de datos lo recupera, desde memoria | el historial lleva una clave al azar, nunca el texto; cerrar la sesión borra la memoria | `yarn ng test` en `packages/ui` | HECHO |
| H2.S1.M2 | Admisiones y Grupos buscan en memoria | la dirección no cambia al buscar | `yarn test:front` | HECHO |
| H2.S1.M3 | El buscador de la cabecera no usa `sessionStorage` | almacenamiento vacío después de abrir un resultado | `yarn test:front` | HECHO |
| H2.S1.M4 | La barra de chips compartida ya no ofrece un buscador que escribe en la dirección | no hay campo de búsqueda; ninguna pantalla la usaba | `yarn test:front` | HECHO |
| H2.S1.M5 | Recorrido con navegador de los 45 buscadores de listado, y el de R6 | ninguno deja el texto; con el código anterior falla | `npx playwright test e2e/buscadores-sin-rastro.e2e.ts --workers=1` | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Anotar la clave en la entrada equivocada del historial | Una búsqueda del catálogo aparece en otra pantalla | Solo se guarda cuando la salida es por un enlace, y va con el nombre del buscador |
