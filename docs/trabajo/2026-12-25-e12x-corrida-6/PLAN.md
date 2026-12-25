# Plan — Sexta corrida del tramo 2 de TEST

- Fecha: 2026-12-25 · Repos afectados: pasanakubackend · Predecesor: `2026-12-25-e4-corrida-5` (#1169)
- Resultado observable: lo aprobado para TEST que faltaba entra a `dev` en un solo CI.
- Kill-test: un control, una suite o el esquema aplicado dos veces dan rojo sobre la unión.

## Alcance
- IN: 185 (#1155), 173, #1144, #1127, #1145, #1142, #1151 y la corrida 5 (#1169); la limpieza de espacio del simulador de iOS si llega aprobada.
- OUT: #1163 (rechazado por R6); cambios de producto que no traiga una de esas ramas.
- Ambigüedades registradas: ninguna.

## H1 — La unión está verde
**CA:** Dado cada cambio ya aprobado por separado, cuando se unen, entonces el conjunto compila, pasa sus pruebas y no cambia lo que hace cada uno.
**DoD:** los comandos de abajo.
**Estado:** EN CURSO

### H1.S1 — Unir
**CA:** Un merge por cambio, sin reescribir historia.
**DoD:** `git log --first-parent`
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Unir los seis cambios sobre el tramo 2B | Un merge por cambio | `git log --first-parent` → seis merges | HECHO |
| H1.S1.M2 | Rehacer la unión sin #1163 y sobre #1169 | `849acba84` no es ancestro; `8c647da7f` sí | `git merge-base --is-ancestor` | HECHO |
| H1.S1.M3 | Regenerar lo generado | La segunda corrida no cambia nada | `bash scripts/regenerar.sh` → 0 | HECHO |

### H1.S2 — Verificar
**CA:** Los mismos pasos del CI, en verde.
**DoD:** salidas en `evidencia/`
**Estado:** EN CURSO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Bóveda y controles | 21 pasos en 0 | `.github/workflows/ci.yml`, trabajo `boveda` | HECHO |
| H1.S2.M2 | Base, semillas y permisos | 5 pasos en 0 | ídem, trabajo `base` | HECHO |
| H1.S2.M3 | Esquema dos veces sobre dev y test | Diferencia 0 con una base nueva | `pg_dump` comparado | HECHO |
| H1.S2.M4 | Java completo | 0 fallos | `./gradlew build integrationTest` | EN CURSO |
| H1.S2.M5 | Web y portal | 0 fallos | `yarn lint`, `typecheck`, `test:front`, `test:a11y`, builds | EN CURSO |
| H1.S2.M6 | App | 0 fallos | `flutter test --exclude-tags capturas` | EN CURSO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| #1169 cambia de punta | Hay que sumarla y repetir lo tocado | Se suma antes de cerrar |
