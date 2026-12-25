# Plan — Se modera lo que se leyó, y «Mis compras» muestra lo que se compró

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: `2026-12-25-e16-producto-corregido` (PR #1101, esta rama sale de ahí)
- Resultado observable: quien modera no puede aprobar un contenido distinto del que tuvo en pantalla, y quien compró ve siempre el título y la imagen del producto que compró.
- Kill-test: editar una pieza sin revisar después de que el moderador la cargó, y aprobarla.

## Alcance
- IN: `publicidad` (CU-112, CU-139, CU-147, «Mis compras», ventas del socio), su contrato, la columna `compra_a_aliado.pieza_creativa_id`, la cola de moderación del backoffice.
- OUT: mantener a la venta la versión aprobada mientras se revisa la nueva; la app y el portal, que no cambian.
- Hechos: los anuncios usan el mismo camino (`moderarPiezaCreativa`). Las reseñas entre participantes (`resena_participante`) y las denuncias del chat no: ninguna consulta cambia su texto después de escrito, así que ahí no hay versión que comparar.
- Ambigüedades registradas: de las compras anteriores a este cambio no quedó guardado qué se compró. Supuesto: al aplicar el esquema se les fija la pieza que tenga el producto en ese momento. A confirmar con la orquestadora.

## H1 — Moderar lo leído y mostrar lo comprado
**CA:** Dado un contenido que cambia, cuando alguien decide o consulta sobre él, entonces decide sobre lo que leyó y ve lo que compró.
**DoD:** suites de `publicidad` y backoffice, deriva del esquema y verificadores en verde.
**Estado:** HECHO

### H1.S1 — Moderación con la versión leída
**CA:** Dado un contenido editado después de cargarlo, cuando el moderador decide, entonces recibe 409 y la pantalla trae lo nuevo.
**DoD:** pruebas de M1 a M3.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | La lista entrega la versión y la decisión la exige | con otra versión, 409 `AP-CU112-06` y nada escrito; sin versión, 400 | `:servicios:publicidad:webTest integrationTest` → 0 fallas | HECHO |
| H1.S1.M2 | Edición y aprobación simultáneas | nunca queda aprobado un contenido que no se leyó, en 20 carreras | `integrationTest --tests '*CU112VersionLeida*'` → 0 fallas | HECHO |
| H1.S1.M3 | La cola del backoffice recarga ante el 409 | muestra el aviso y el contenido nuevo; la decisión no se reenvía sola | pruebas de `cola-de-moderacion` → 0 fallas | HECHO |

### H1.S2 — Lo comprado queda como estaba
**CA:** Dada una compra, cuando el negocio corrige el producto, entonces «Mis compras» y las ventas del socio siguen mostrando el título y la imagen de la compra.
**DoD:** pruebas de M4 y M5.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S2.M4 | La compra guarda su pieza | columna opcional con clave foránea; esquema aplicado dos veces sobre el de `dev` sin errores | `psql` + `verificar_boveda.py` → sin deriva | HECHO |
| H1.S2.M5 | «Mis compras» y ventas leen esa pieza, también en compras de antes | tras dos correcciones aprobadas se ve lo comprado | `integrationTest --tests '*CU139CompraDeProductoCorregido*'` → 0 fallas | HECHO |

### H1.S3 — Los dos hallazgos de R5 sobre #1101
**CA:** Dado un producto que se corrige, cuando se guardan título e imagen a la vez o quedó una pieza vieja trabada, entonces no se pierde nada ni se ofrece decidir algo que no se puede.
**DoD:** pruebas de M6 y M7.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S3.M6 | La cola no muestra una pendiente que ya tiene revisión | no aparece en ninguna página | `integrationTest --tests '*CU112VersionLeida*'` → 0 fallas | HECHO |
| H1.S3.M7 | Título e imagen a la vez | los dos cambios quedan en una pieza, 20 de 20 | `integrationTest --tests '*CU112VersionLeida*'` → 0 fallas | HECHO |
| H1.S3.M8 | Corregir un producto no toma sus compras (P2 de R5 sobre esta rama) | con una compra bloqueada por otra transacción, la corrección termina | `integrationTest --tests '*CU139CompraRolReal*'` → 0 fallas | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Servidor nuevo con backoffice anterior | moderar da 400 hasta recargar la página | desplegar juntos; falla cerrado |
| Depende de #1101 | no se puede fusionar antes | avisar a F1 |
