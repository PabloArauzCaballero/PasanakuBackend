> **AVANCE: 4 / 5 — 80,0 %** (microtareas de este plan: 3 cierres de Flutter + el inventario). En los planes de origen se cerraron **3 filas** de las ~35 pedidas (H17.S9.M4, M5 y M7 de `2026-10-08-endurecimiento-integral`; ese plan pasa a 102/118). Las demás siguen como estaban. `A MEDIAS` cuenta como no hecha.

- Fecha: 2026-12-09 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec3-endurecimiento-2-20261209`
- Peldaño de evidencia: Flutter (3 filas) `VERIFIED` en Linux con Flutter 3.44.8 (pruebas corridas, captura mirada); stack local `RUNS` (8 servicios UP) con `tableros.real.ts` 2/2. No `REGRESSION_VERIFIED`.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 (= H17.S9.M4) | `flutter pub get` no cambia `packages/diseno_flutter/pubspec.lock` | `flutter pub get` + `git diff --stat` | PASS · `evidencia/H1.S1.M1-lock.txt` |
| H1.S1.M2 (= H17.S9.M5) | Goldens en Linux: diseno_flutter 56/56, movil 364/364 | `yarn workspace … test:goldens` | PASS · `evidencia/H1.S1.M2-goldens-*.txt` (el job de CI sale `skipped` por filtro de rutas; no hay corrida de CI) |
| H1.S1.M3 (= H17.S9.M7) | Billetera a 360 px: 6/6, captura 1.3x mirada, «Aportar/Recargar/Retirar» completos | `flutter test test/capturas/h17_billetera_acciones_test.dart --update-goldens` | PASS · `evidencia/H1.S1.M3-billetera.txt`, `m7-despues-movil-texto1.3x-claro.png` |
| H2.S1.M1 | Inventario de 30 lecturas sensibles sin rastro (lectura de código, no auditoría ejecutada) | — | `evidencia/H7.S5.M2-inventario-sin-rastro.md` |

## A medias
### Filas pedidas que NO se cerraron (todas siguen como estaban en su plan)
- Qué anda: stack local con Postgres 5433, Kafka y 8 servicios (identidad, aportes, cumplimiento, organizador, grupos, nucleo-financiero, auditoría, entregas); operadores sintéticos con TOTP; `tableros.real.ts` 2/2 (financiero: pantalla=API=tabla=consulta al origen; comercial: matriz negativa).
- Qué no anda: `mesa-de-entrega.real.ts` y `roles-y-cuentas.real.ts` fallan (ENVIRONMENT: faltan las cuentas de servicio y la configuración del ensayo; `SyntaxError: Unexpected end of JSON input`, timeout de 240 s). No hay gateway Kong, kyc, MinIO, Prometheus ni Collector locales; sin eso no se ejercitan H3.S1.M4 (móvil, gateway), H12.S1.M2/M4, H14.S1.M1/M4/M5, H16.S1.M2, H6.S1.M3, H6.S2.M3, H6.S3.M4. H5.S2.M2 sigue sin operador COMERCIAL (AP-CU08-10).
- Qué falta exactamente: levantar el compose de despliegue completo (imágenes `aportaya/*:test`, Kong, kyc, MinIO, Prometheus/Collector) con `despliegue/ensayos/arranque_completo.sh` o equivalente; sembrar en el generador un operador sintético COMERCIAL con TOTP; fijar cuentas de servicio de entregas/nucleo. H17.S7.M3, H1.S1.M2/M3/M4 y H7.S1.M3 (TEST real con credencial del operador) y H4.S1.M4/M5 (decisión de diseño sobre progreso de tutoriales y `extraccion`; D1–D32 no las resuelven) siguen sin cerrar. H5.S1.M1 (8 roles sin permisos) no se tocó.
- Dónde quedó: solo documentación y evidencia en la rama; sin cambios de código.
### H7.S5.M2 — rastro de lectura exhaustivo
- Qué anda: inventario de 30 endpoints sin rastro con el helper a reutilizar por servicio.
- Qué no anda: ninguno de los 30 tiene rastro todavía.
- Qué falta: implementarlo con test por endpoint (empezar por `consultarSaldo` y `listarMovimientosBilletera` ajenos); decidir si grupos/cumplimiento/garantia escriben su rastro o se centraliza (DECISION_REQUIRED de diseño).
- Dónde quedó: `evidencia/H7.S5.M2-inventario-sin-rastro.md`; nota en el plan de origen.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| Filas listadas en «A medias» | A MEDIAS / BLOQUEADO | stack completo + decisiones de diseño, ver arriba |
| H15.S1.M1–M5, H16.S1.M3, H16.S1.M4 | de Pablo | no se tocaron |

## Evidencia
`docs/trabajo/2026-12-09-dec3-endurecimiento-2/evidencia/`: lock, goldens (2), billetera + captura, inventario.

## No cubierto
Regresión completa de Flutter (solo goldens y la prueba de la billetera); CI real de goldens; todo lo marcado arriba.

## Desvíos del plan
El encargo pedía cerrar todas las filas; se cerraron 3. No se simularon los tres niveles de la regla 65 fila por fila: se intentó el recorrido real y la causa fue de entorno, no de contrato.

## Riesgos residuales y deuda
Los 30 endpoints sin rastro de lectura (regla 90.2.7). `gradlew.bat` local con fin de línea distinto: no se versionó (respaldo en el scratchpad de la sesión).

## Decisiones y ambigüedades
Ninguna nueva. Procesos al cerrar: sin servicios, Kafka ni Postgres corriendo; Docker daemon activo.
