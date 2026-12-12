# Entrega simulada — 20261210-152212

- Alcance pedido: `frontend` · commit: `50eafdd691187b8c3cd47305717f15122ddc8fc0` · cambios sin confirmar: 2 archivos
- node v22.23.5 · yarn 4.18.0 · Python 3.13.18
- Resultado: **TODOS LOS PASOS EN VERDE**

| # | Paso | Estado | Tiempo | Salida literal |
|---|---|---|---|---|
| 01 | preflight | PASS | 1 s | `01-preflight.log` |
| 02 | tokens | PASS | 0 s | `02-tokens.log` |
| 03 | contenido-sitio | PASS | 0 s | `03-contenido-sitio.log` |
| 04 | simulado-build | PASS | 2 s | `04-simulado-build.log` |
| 05 | simulado-tipos | PASS | 1 s | `05-simulado-tipos.log` |
| 06 | simulado-lint | PASS | 1 s | `06-simulado-lint.log` |
| 07 | simulado-pruebas | PASS | 5 s | `07-simulado-pruebas.log` |
| 08 | rutas-vs-contratos | PASS | 0 s | `08-rutas-vs-contratos.log` |
| 09 | backoffice-tipos | PASS | 35 s | `09-backoffice-tipos.log` |
| 10 | backoffice-lint | PASS | 8 s | `10-backoffice-lint.log` |
| 11 | backoffice-pruebas | PASS | 95 s | `11-backoffice-pruebas.log` |
| 12 | backoffice-a11y | PASS | 51 s | `12-backoffice-a11y.log` |
| 13 | web-tipos | PASS | 7 s | `13-web-tipos.log` |
| 14 | web-lint | PASS | 2 s | `14-web-lint.log` |
| 15 | web-pruebas | PASS | 9 s | `15-web-pruebas.log` |
| 16 | web-a11y | PASS | 6 s | `16-web-a11y.log` |
| 17 | aceptacion-mock | PASS | 113 s | `17-aceptacion-mock.log` |

## Límites (qué NO prueba esta entrega)

- Toda la parte web corre contra el **doble con estado** y Prism (`VERIFIED_FUNCTIONAL_ONLY`): no es integración con los servicios reales.
- La aceptación en modo `real` no corre: `sembrarReal` (apps/backoffice/e2e/aceptacion/apoyo/siembra-real.ts) no está implementado.
- Flutter (apps/movil) no entra en este recorrido: sus pruebas se corren en una máquina con el SDK.
- No hay lector de pantalla real: la accesibilidad es axe-core + teclado + capturas inspeccionadas.
- Sin proveedor de pagos, banco, SIN ni UIF reales: cualquier parámetro comercial o fiscal es sintético (`apto_produccion=false`).
- Los secretos de este recorrido son sintéticos y se generan en el momento; nada de esto sirve en un entorno real.
