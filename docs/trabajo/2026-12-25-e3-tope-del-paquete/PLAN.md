# Plan — E3 · El tope del paquete se explica

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend (publicidad, portal, ui) · Predecesor: la pasada de E9
- Resultado observable: quien carga un producto de más ve el tope, cuántos tiene y qué hacer.
- Kill-test: cargar el sexto producto con un paquete de cinco y leer «Algo salió mal».

## Alcance
- IN: alta y edición de un producto; el foco en el error de ese formulario; el corte de un texto largo en el aviso.
- OUT: importación por planilla, contratación de paquetes, versión del contrato (6.0.0, la pone la unión).
- Ambigüedades registradas: ninguna.

## H1 — Se entiende y se ve
**CA:** Dado un paquete lleno, cuando el negocio carga otro producto, entonces lee el tope sin buscarlo y no pierde lo escrito. **DoD:** los comandos de la tabla. **Estado:** HECHO

### H1.S1 — Servidor y portal
**CA:** ver H1. **DoD:** los comandos de la tabla. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Tope y categoría se contestan con su código | 409 `AP-CU175-05` y `06`; retirar uno libera el lugar; repetir la clave no cuenta dos veces | `integrationTest --tests '*TopeDelPaquete*'` → verde | HECHO |
| H1.S1.M2 | El portal dice los números y lleva el foco al error | aviso enfocado y entero en la vista | `yarn test` y `test:e2e tope-del-paquete` → verde | HECHO |
| H1.S1.M3 | Un título de 120 letras sin espacios no ensancha la página | sin desplazamiento horizontal en tres anchos y dos temas | `test:e2e tope-del-paquete` → verde | HECHO |
| H1.S1.M4 | Un alta y un cambio de paquete a la vez no se traban (P2 de R2) | 25 vueltas, 75 operaciones, ningún bloqueo cruzado | `integrationTest --tests '*AltasALaVez*'` → verde | HECHO |
| H1.S1.M5 | La misma clave dos veces a la vez en el último lugar (P3 de R2) | las dos reciben el mismo producto | la misma prueba → verde | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Dos altas a la vez en el último lugar | una de más | se bloquea la asignación antes de contar, y la base lo sigue exigiendo (R-PUB-32) |
