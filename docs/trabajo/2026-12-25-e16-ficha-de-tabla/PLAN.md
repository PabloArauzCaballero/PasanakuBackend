# Plan — Catálogo de datos: la ficha de una tabla

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend (solo `apps/backoffice`) · Predecesor: revisión visual 202
- Base: `dev` 9c52b00de · Rama: `claude/e16-ficha-de-tabla-20261225`
- Resultado observable: quien abre la ficha de una tabla que ya no existe entiende qué pasó y vuelve al catálogo con un botón; las cinco cifras de «Columnas» llevan icono; y las partes de la ficha y de «Configurar tabla» no se tocan entre sí.
- Kill-test: abrir `/tablero/catalogo-de-datos/aportes/no_existe` y no encontrar cómo volver.

## Alcance
- IN: `rutas/tablero/catalogo/` (ficha, «Configurar tabla», «Columnas», «Esquemas» si algo está mal) y sus pruebas.
- OUT: `packages/ui`, la barra superior y las migas (E10); contratos y servicios.
- Hecho: `ap-estado-de-pantalla` envuelve lo proyectado en un `<div>` propio, así que el `gap` puesto en el anfitrión no llega. Se arregla en la pantalla, porque el componente es compartido y de E10.
- Ambigüedades: ninguna.

## H1 — La ficha se entiende y se puede salir de ella
**CA:** Dado un enlace a una tabla que no está, cuando se abre, entonces la pantalla la nombra, dice qué hacer y ofrece volver al catálogo; y dada una que sí está, sus partes tienen separación e iconos.
**DoD:** pruebas de portal y e2e en verde, capturas miradas a 360 y 1280 en claro y oscuro.
**Estado:** HECHO

### H1.S1 — Ficha y «Configurar tabla»
**CA:** los tres defectos no se reproducen en ninguna de las dos pantallas.
**DoD:** `yarn test:front --watch=false` y `playwright test e2e/catalogo-ficha.e2e.ts`
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Pruebas que muestran los tres defectos | fallan sobre `dev` | `playwright test e2e/catalogo-ficha.e2e.ts` → en rojo | HECHO |
| H1.S1.M2 | Tabla que no existe: título, porqué y «Volver al catálogo» | el botón lleva al catálogo, desde la ficha y desde «Configurar tabla» | misma prueba → verde | HECHO |
| H1.S1.M3 | Separación entre cabecera, pestañas y contenido | al menos `--s4` entre partes, en las dos pantallas | misma prueba → verde | HECHO |
| H1.S1.M4 | Icono en la primera cifra de «Columnas» | las cinco cifras llevan icono | misma prueba → verde | HECHO |
| H1.S1.M5 | Mirar «Esquemas» y «Configurar tabla» | capturas miradas, sin desborde ni contraste | capturas a 360 y 1280, claro y oscuro | HECHO |
| H1.S1.M7 | Separar la tabla de la paginación en la lista (apareció al mirar) | al menos `--s4` entre las dos | misma prueba → verde | HECHO |
| H1.S1.M6 | Regresión del portal | sin fallas nuevas | `yarn typecheck`, `yarn lint`, `yarn test:front`, e2e del catálogo | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| E10 cambia el componente compartido y suma su propio espacio | separación doble | avisarle dónde quedó puesto |
