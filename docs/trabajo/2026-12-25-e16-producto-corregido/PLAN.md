# Plan — Un producto aprobado que se corrige vuelve a venderse (condición 118 de TEST)

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: ninguno
- Resultado observable: el negocio corrige título, texto o imagen de un producto aprobado, ve «En revisión», moderación lo revisa y el producto vuelve a la venta, las veces que haga falta.
- Kill-test: corregir un producto aprobado y que moderación reciba 422 AP-CU112-01 al revisarlo.

## Alcance
- IN: `ProductosDelSocioRepositorio.editarContenido`, sus pruebas, y el motivo del botón «Reanudar» en el portal.
- OUT: SQL, contratos, CU-112, lo de #977 (E3). Mantener a la venta la versión aprobada mientras se revisa la nueva: pide una columna y un cambio de contrato.
- Decisión: se hace el mínimo pedido para TEST. El producto queda pausado mientras se revisa.

## H1 — El producto corregido se puede revisar otra vez
**CA:** Dado un producto aprobado, cuando el negocio lo corrige, entonces se puede revisar otra vez y volver a la venta.
**DoD:** pruebas en rojo sin el arreglo y en verde con él, con PostgreSQL real. **Estado:** HECHO
### H1.S1 — Servidor y portal
**CA:** el de H1. **DoD:** los comandos de la tabla. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Lo corregido es otra pieza si la anterior ya se revisó (código de E3) | Moderación la revisa y la anterior queda intacta | `:servicios:publicidad:integrationTest --tests '*CU147ProductoCorregido*'` | HECHO |
| H1.S1.M2 | Dos correcciones, dos moderadores y producto ya trabado | Una sola revisión por pieza | mismo comando | HECHO |
| H1.S1.M3 | Compra en curso mientras cambia | La retenida se entrega y se paga; una nueva se rechaza | `--tests '*CU139CompraDeProductoCorregido*'` | HECHO |
| H1.S1.M4 | El portal dice por qué no se puede reanudar | «Reanudar» bloqueado con su motivo | `yarn ng test` en `apps/portal-socios` | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Choque con #977 | Conflicto en el portal | No comparte archivos con este cambio |
