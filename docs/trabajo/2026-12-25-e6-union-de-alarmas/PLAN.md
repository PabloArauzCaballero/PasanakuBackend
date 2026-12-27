# Plan — La cadena de alarmas, en una sola unión sobre el tramo 2B

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: `docs/trabajo/2026-12-25-vigia-de-alarmas`
- Resultado observable: con una sola rama entran todas las alarmas de E6 ya revisadas, y una restitución que no se pudo hacer se ve como pendiente.
- Kill-test: `esquema_sobre_base_existente.sh` y las suites de los servicios tocados, sobre la unión y no sobre cada rama.

## Alcance
- IN: #979, #1026, #1042, #1092, #1094, #1123, #1141 y #1041 sobre 18581895b (tramo 2B) y su commit de formato f5308c0f2; números de alarma y versiones de contrato dados por F1; lo que la unión rompa.
- OUT: #1032 (PRODUCCIÓN), #1112, #1107, #1119, las alarmas nuevas sin escribir (09 en su guía, 45, 46, 49, 51, 52, 53), encender ALR-33 y ALR-34, cómo se cierra una restitución (lo decide el usuario).
- Ambigüedades registradas: ninguna nueva.

## H1 — Una sola rama con toda la cadena
**CA:** Dado el tramo 2B, cuando se aplica la unión, entonces cada alarma conserva lo que se revisó en su rama y nada del 2B se pierde.
**DoD:** esquema, humo, suites de los servicios tocados, backoffice, evaluador, contratos y guardias en verde.
**Estado:** HECHO

### H1.S1 — Unir
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Unir #1141 y #1041 sobre 18581895b | Sin choques a medio resolver y con las comprobaciones del humo de las dos partes | `scripts/ci/revisar_humo.py` y humo → 176/176 | HECHO |
| H1.S1.M2 | Números de alarma que dio F1 (05–08 → 36–39) | Un número, una alarma | `AlarmasContratoTest` → verde | HECHO |
| H1.S1.M3 | Unir el commit de formato del 2B | `yarn lint` de todos los paquetes en verde | `yarn lint` → 0 | HECHO |
| H1.S1.M4 | Versión 3.25.0 de nucleo-financiero y generados al día | `regenerar.sh` no deja cambios | `bash scripts/regenerar.sh && git status --short` → vacío | HECHO |

### H1.S2 — Probar la unión
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Esquema en base nueva, dos veces, y sobre bases existentes con datos | 0 errores | `scripts/ci/esquema_sobre_base_existente.sh <commit>` → OK | HECHO |
| H1.S2.M2 | Corregir el control diario de saldos con el rol real | `CU24ControlDeSaldosTest` pasa con `svc_nucleo_financiero` | `./gradlew :servicios:nucleo-financiero:integrationTest` → 0 fallas | HECHO |
| H1.S2.M3 | Suites de los siete servicios tocados | 0 fallas | `./gradlew :servicios:<s>:{test,webTest,sagaTest,integrationTest}` | HECHO |
| H1.S2.M4 | Backoffice | tipos, pruebas y lint en verde | `yarn typecheck && yarn test:front && yarn lint` | HECHO |
| H1.S2.M5 | Evaluador de alarmas, y ALR-33 y ALR-34 apagadas | verde, y las dos con `apagada` | `python3 -m unittest` en `despliegue/alertas` | HECHO |
| H1.S2.M6 | Contratos y barrido | 0 fallas | `./gradlew contractTest :plataforma:comun-pruebas:test` | HECHO |
| H1.S2.M7 | Dejar escrito que ALR-12 no vigila hasta #1032 | Dicho en la guía y en el PR | lectura de `ALR-12-libro-contable-apagado.md` | HECHO |
| H1.S2.M8 | Toda consulta de las alarmas anda con el rol con que entra el servicio (P1 de R3) | Las 36 consultas dan lo mismo que con el dueño | `python3 despliegue/alertas/probar_con_el_rol.py --psql …` → 0 fallas | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Creer que ALR-12 vigila en TEST | Un libro apagado sin aviso | Nota en la guía y en el PR; ALR-11 cubre la entrega sin asiento |
| Encender ALR-33/34 antes del conforme de R1 | Un faltante que no existe | Siguen con `apagada` |
