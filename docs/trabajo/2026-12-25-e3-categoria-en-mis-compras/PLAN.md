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

## H2 — El retiro no se resuelve ni se repite solo (R7 y E1)
**CA:** Dado un retiro en duda, cuando el servidor contesta cualquier `AP-VAL`, entonces la clave se conserva. **DoD:** el comando de la tabla. **Estado:** HECHO

### H2.S1 — Portal
**CA:** ver H2. **DoD:** el comando de la tabla. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H2.S1.M2 | Ante un retiro igual (422 `AP-CU11-25`, de E1) el portal pregunta | no pide otro solo; «es otro» repite con la misma clave y `esOtro`; «es el mismo» no pide nada | `yarn test retiro-en-duda` y captura `retirar-igual` → verde | HECHO |
| H2.S1.M1 | Con duda previa, ningún `AP-VAL` suelta la clave; sin duda, solo `01` y `02` | cinco combinaciones | `yarn test retiro-en-duda` → verde | HECHO |

## H3 — La prueba de dos moderadores no se puede colgar (R6)
**CA:** Dada una falla al preparar un hilo, cuando corre la prueba, entonces falla enseguida. **DoD:** el comando de la tabla. **Estado:** HECHO

### H3.S1 — Prueba
**CA:** ver H3. **DoD:** el comando de la tabla. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Los usuarios se crean antes de los hilos y la largada tiene plazo | mismas comprobaciones | `integrationTest --tests '*ProductoCorregido*'` → verde | HECHO |

## H4 — Lo que encontró la pasada con servicios reales (E9 y propia)
**CA:** Dado un tope, un error fuera de la vista o una respuesta que no llega, cuando pasa, entonces se explica y no se da nada por hecho. **DoD:** los comandos de la tabla. **Estado:** HECHO

### H4.S1 — Servidor
**CA:** ver H4. **DoD:** los comandos de la tabla. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H4.S1.M1 | El tope y la categoría del paquete se contestan con su código al cargar un producto | 409 `AP-CU175-05` y `06`; retirar uno libera el lugar | `integrationTest --tests '*TopeDelPaquete*'` → verde | HECHO |
| H4.S1.M2 | Buscar con el carácter nulo es un filtro inválido | 400 `AP-CU140-04`, sin consultar la base | `integrationTest --tests '*CU140Rechazos*'` → verde | HECHO |
| H4.S1.M3 | Una compra cerrada sin respuesta de núcleo se sigue vigilando (R1) | núcleo mudo 15 días: al contestar, el saldo se devuelve | `integrationTest --tests '*SaldoDeCompraCerrada*'` → verde | HECHO |
| H4.S1.M4 | Confirmar la misma planilla dos veces a la vez devuelve lo mismo (P3 de R2) | las dos reciben `CONFIRMADA` y se crea una vez | `integrationTest --tests '*CU144*'` → verde | HECHO |

### H4.S2 — Portal
**CA:** ver H4. **DoD:** el comando de la tabla. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H4.S2.M1 | El error del formulario de producto se ve y recibe el foco | campo señalado o aviso general; lo escrito se conserva | `yarn test vista-de-productos` → verde | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| La app se publica antes que el servidor | no viene el campo | es opcional: la app usa el ícono genérico |
