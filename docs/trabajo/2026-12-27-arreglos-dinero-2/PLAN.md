# Arreglos de dinero 2 · plan

Base: `290c6a3e5e`, junto con la séptima tanda (`e0a422605a`). Rama: `claude/f1-arreglos-dinero-2-20261227`. Va en la octava tanda.

| N.º | Qué hace | Dónde | Prueba |
| --- | --- | --- | --- |
| 1 | El código del retiro de un negocio dice cuenta, destino, monto, moneda y clave, y el servidor lo exige en todos los entornos. El cambio de la cuenta del negocio, igual | `portal-socios`, `nucleo-financiero`, `identidad`, compose | `codigo-del-retiro.spec.ts`, `CU149CambioDeCuentaConfirmadoTest`, `CU12ConfirmacionCruzadaTest` |
| 2 | Pedir el código de ingreso va de a uno por persona, entre réplicas también | `identidad` | `EnvioDelCodigoALaVezRepositorioTest` |
| 3 | El minuto entre correos se cuenta aparte para entrar y para confirmar; los topes del día no cambian | `identidad` | `CupoDeCorreosRepositorioTest`, `DesafioPorCorreoTest` |
| 4 | El código por correo vale en la sesión que lo pidió | `identidad`, `comun-web`, `comun-dominio` | `CodigoPorSesionRepositorioTest` |
| 5 | Si falta esperar para otro código, el ingreso dice desde cuándo (`AP-CU04-15`, `detalle.desde`) | `identidad`, `backoffice`, `portal-socios` | `CU194SesionDeEnrolamientoTest`, `SesionesControllerWebTest`, `errores.spec.ts` |
| 6 | Qué hacer si `aplicar.sql` encuentra frenos repetidos | `docs/operacion` | corrida en una base aparte |
| 7 | Sin respuesta al pagar la cuota, la app deja comprobar ese mismo pago | `movil` | `cuota_en_duda_test.dart` |
| 8 | Una factura de compra anulada no sale en «Al día» | `backoffice` | `tabla-de-facturas.spec.ts` |

No cambia qué operaciones piden código: pagar la cuota con saldo y comprar entre personas siguen sin pedirlo. Los retiros de negocios
siguen apagados.

## Cierre sobre la séptima (2026-12-29)

## H1 — La rama queda junta con la séptima y comprobada
**CA:** Dado el PR #1214, cuando entra a la octava tanda, entonces contiene la séptima aprobada (`ed537ea0e`) y cada arreglo tiene su prueba.
**DoD:** las microtareas de abajo. **Estado:** HECHO (2026-12-30, plata-hecha)

### H1.S1 — Unión y comprobación
**CA:** sin choques ni versiones repetidas. **DoD:** salidas en `REPORTE.md`. **Estado:** HECHO (2026-12-30, plata-hecha)

| ID | Microtarea | CA (binario) | DoD | Estado |
| --- | --- | --- | --- | --- |
| H1.S1.M1 | Unir `d678046aa` | identidad 2.45.0, nucleo 3.57.0 | `git log`, `grep version` | HECHO |
| H1.S1.M2 | Formato, compilar y probar sin contenedor | `test`, `webTest`, `testBarrido`, `spotlessCheck` en verde | gradlew | HECHO |
| H1.S1.M3 | `verificar_*.py` y `regenerar.sh` | 0 en rojo, sin diferencias | los scripts | HECHO |
| H1.S1.M4 | Prueba de `desdeCuando` | en verde | `ng test` de `packages/ui` | HECHO |
| H1.S1.M5 | Ver en rojo cada arreglo del servidor | 6 de 6 en rojo y restaurados | gradlew + `git status` | HECHO |
| H1.S1.M6 | `contractTest` e integración completos | todo en verde | `pesado-db.sh` o CI | HECHO (2026-12-30, plata-hecha): `contractTest` e `integrationTest` del backend completo en verde; la única falla de la corrida, `RetiroDeConfirmarReclamoTest` (caía en el corredor sin contenedor), ya está corregida en `dev` `c1e707b194` como `RetiroDeConfirmarReclamoRepositorioTest`, corrida hoy: 1/1. `build.gradle.kts:41`. Evidencia: `evidencia/cien-plata-hecha-20261230.txt` |
| H1.S1.M7 | `flutter test` completo y captura de la cuota en duda | en verde | `flutter test` | HECHO (2026-12-30, plata-hecha): `flutter test` completo en verde (ver corrida 6) y la captura de la cuota en duda generada y mirada (13 y 22, claro y oscuro). `apps/movil/test/billetera/operacion_en_duda_test.dart:236`, `apps/movil/test/capturas/e2_dinero_capturas_test.dart:370`. Evidencia: `evidencia/cien-plata-hecha-20261230.txt` |
| H1.S1.M8 | e2e de `portal-socios` | en verde | `playwright test` | HECHO (2026-12-30, plata-hecha): `playwright test` en `apps/portal-socios`: 71/71 (API simulada). `apps/portal-socios/e2e/portal.e2e.ts:11`. Evidencia: `evidencia/cien-plata-hecha-20261230.txt` |
| H1.S1.M9 | Repetir sobre la unión con `ed537ea0e` las mutaciones de web y app, y `test:a11y` del backoffice | cada arreglo quitado deja una prueba en rojo | `ng test`, `flutter test` | HECHO |

Pendientes anotados por la revisión: el candado de la persona tomado durante el envío del correo (`EnvioDelCodigoDeIngreso.java:72-77`)
y el visto del dueño para `docs/operacion/frenos-repetidos.sql` antes de usarlo.
