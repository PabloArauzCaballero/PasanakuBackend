# Entrega simulada — 20261210-044503

- Alcance pedido: `frontend` · commit: `a6a272f13fbc35cc8e53a2a66e2ca1635b6255e8` · cambios sin confirmar: 1 archivos
- node v22.23.5 · yarn 4.18.0 · Python 3.13.18
- Resultado: **9 PASO(S) EN ROJO**

| # | Paso | Estado | Tiempo | Salida literal |
|---|---|---|---|---|
| 01 | preflight | PASS | 0 s | `01-preflight.log` |
| 02 | instalar | PASS | 22 s | `02-instalar.log` |
| 03 | tokens | PASS | 1 s | `03-tokens.log` |
| 04 | contenido-sitio | PASS | 0 s | `04-contenido-sitio.log` |
| 05 | simulado-build | PASS | 2 s | `05-simulado-build.log` |
| 06 | simulado-tipos | PASS | 2 s | `06-simulado-tipos.log` |
| 07 | simulado-lint | PASS | 1 s | `07-simulado-lint.log` |
| 08 | simulado-pruebas | FAIL (rc=1) | 7 s | `08-simulado-pruebas.log` |
| 09 | rutas-vs-contratos | FAIL (rc=1) | 0 s | `09-rutas-vs-contratos.log` |
| 10 | backoffice-tipos | FAIL (rc=2) | 16 s | `10-backoffice-tipos.log` |
| 11 | backoffice-lint | PASS | 10 s | `11-backoffice-lint.log` |
| 12 | backoffice-pruebas | FAIL (rc=1) | 54 s | `12-backoffice-pruebas.log` |
| 13 | backoffice-a11y | FAIL (rc=1) | 13 s | `13-backoffice-a11y.log` |
| 14 | web-tipos | FAIL (rc=2) | 2 s | `14-web-tipos.log` |
| 15 | web-lint | PASS | 3 s | `15-web-lint.log` |
| 16 | web-pruebas | FAIL (rc=1) | 6 s | `16-web-pruebas.log` |
| 17 | web-a11y | FAIL (rc=1) | 4 s | `17-web-a11y.log` |
| 18 | aceptacion-mock | FAIL (rc=71) | 421 s | `18-aceptacion-mock.log` |

## Límites (qué NO prueba esta entrega)

- Toda la parte web corre contra el **doble con estado** y Prism (`VERIFIED_FUNCTIONAL_ONLY`): no es integración con los servicios reales.
- La aceptación en modo `real` no corre: `sembrarReal` (apps/backoffice/e2e/aceptacion/apoyo/siembra-real.ts) no está implementado.
- Flutter (apps/movil) no entra en este recorrido: sus pruebas se corren en una máquina con el SDK.
- No hay lector de pantalla real: la accesibilidad es axe-core + teclado + capturas inspeccionadas.
- Sin proveedor de pagos, banco, SIN ni UIF reales: cualquier parámetro comercial o fiscal es sintético (`apto_produccion=false`).
- Los secretos de este recorrido son sintéticos y se generan en el momento; nada de esto sirve en un entorno real.
