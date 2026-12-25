# Plan — E3 · La categoría del producto en «Mis compras»

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend (publicidad) · Predecesor: `2026-12-25-e3-reverso-de-compra`
- Resultado observable: la app puede mostrar el ícono de la categoría en cada compra de la persona.
- Kill-test: comprar un producto con categoría y ver que «Mis compras» no la trae.

## Alcance
- IN: `categoriaCodigo`, opcional, en `MiCompra`; contrato 5.2.0 (número de F1).
- OUT: el ícono en la app (V1).
- Ambigüedades registradas: ninguna. Se manda el código estable, no el nombre.

## H1 — La compra dice de qué categoría es
**CA:** Dada una compra de un producto con categoría, cuando la persona ve «Mis compras», entonces viene su código; sin categoría, viene nulo. **DoD:** los comandos de la tabla. **Estado:** HECHO

### H1.S1 — Lectura y contrato
**CA:** ver H1. **DoD:** los comandos de la tabla. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | La lectura trae el código | con categoría, su código; sin ella, vacío; con el rol real | `integrationTest --tests '*CU139CompraRolReal*'` → verde | HECHO |
| H1.S1.M2 | El contrato solo agrega | campo opcional y anulable, no obligatorio | `webTest --tests '*MisCompras*'` → verde | HECHO |

## H2 — Un error de validación no resuelve un retiro en duda (P3 de R7)
**CA:** Dado un retiro en duda, cuando el servidor contesta cualquier `AP-VAL`, entonces la clave se conserva. **DoD:** el comando de la tabla. **Estado:** HECHO

### H2.S1 — Portal
**CA:** ver H2. **DoD:** el comando de la tabla. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Con duda previa, ningún `AP-VAL` suelta la clave; sin duda, solo `01` y `02` | cinco combinaciones | `yarn test retiro-en-duda` → verde | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| La app se publica antes que el servidor | no viene el campo | es opcional: la app usa el ícono genérico |
