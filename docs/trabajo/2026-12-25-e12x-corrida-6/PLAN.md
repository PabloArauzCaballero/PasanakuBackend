# Plan — Sexta corrida del tramo 2 de TEST

- Fecha: 2026-12-25 · Repos afectados: pasanakubackend · Predecesor: `2026-12-25-e4-corrida-5` (#1169)
- Resultado observable: lo aprobado para TEST que faltaba entra a `dev` en un solo CI.
- Kill-test: un control, una suite o el esquema aplicado dos veces dan rojo sobre la unión.

## Alcance
- IN: 185 (#1155), 173, #1144, #1127, #1145, #1142, #1151 y la corrida 5 (#1169); la limpieza de espacio del simulador de iOS si llega aprobada.
- OUT: cambios de producto que no traiga una de esas ramas.
- Cambio de plan: #1163 salió cuando R6 lo rechazó y volvió con su corrección aprobada (`99d306f56`), junto con la condición 198 (`934cf308f`).
- Ambigüedades registradas: ninguna.

## H1 — La unión está verde
**CA:** Dado cada cambio ya aprobado por separado, cuando se unen, entonces el conjunto compila, pasa sus pruebas y no cambia lo que hace cada uno.
**DoD:** los comandos de abajo.
**Estado:** HECHO (2026-12-30, plata-hecha)

### H1.S1 — Unir
**CA:** Un merge por cambio, sin reescribir historia.
**DoD:** `git log --first-parent`
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Unir los seis cambios sobre el tramo 2B | Un merge por cambio | `git log --first-parent` → seis merges | HECHO |
| H1.S1.M2 | Rehacer la unión sobre #1169, con #1163 corregido y la 198 | `3d06cb021`, `99d306f56`, `934cf308f` y `feb5f2f3d` son ancestros | `git merge-base --is-ancestor` | HECHO |
| H1.S1.M3 | Regenerar lo generado | La segunda corrida no cambia nada | `bash scripts/regenerar.sh` → 0 | HECHO |

### H1.S2 — Verificar
**CA:** Los mismos pasos del CI, en verde.
**DoD:** salidas en `evidencia/`
**Estado:** HECHO (2026-12-30, plata-hecha)

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Bóveda y controles | 21 pasos en 0 | `.github/workflows/ci.yml`, trabajo `boveda` | HECHO |
| H1.S2.M2 | Base, semillas y permisos | 5 pasos en 0 | ídem, trabajo `base` | HECHO |
| H1.S2.M3 | Esquema dos veces sobre dev y test | Diferencia 0 con una base nueva | `pg_dump` comparado | HECHO |
| H1.S2.M4 | Java: identidad, grupos, notificaciones y plataforma | 0 fallos | `./gradlew build integrationTest` de cada uno; el resto lo cubre el CI | HECHO (2026-12-30, plata-hecha): `identidad`, `grupos`, `notificaciones` y plataforma: 0 fallas, salvo que la única falla de la corrida, `RetiroDeConfirmarReclamoTest` (caía en el corredor sin contenedor), ya está corregida en `dev` `c1e707b194` como `RetiroDeConfirmarReclamoRepositorioTest`, corrida hoy: 1/1. `build.gradle.kts:41`. Evidencia: `evidencia/cien-plata-hecha-20261230.txt` |
| H1.S2.M7 | Corregir lo que la unión dejó en rojo | Contrato de alarmas e imágenes en verde | `:plataforma:comun-pruebas:contractTest`, `flutter test` | HECHO |
| H1.S2.M5 | Web y portal | 0 fallos | `yarn lint`, `typecheck`, `test:front`, `test:a11y`, builds | HECHO |
| H1.S2.M6 | App | 0 fallos | `flutter test --exclude-tags capturas` | HECHO (2026-12-30, plata-hecha): `flutter test --exclude-tags capturas`: 3456 pasan, 4 salteadas por necesitar un servidor, 1 falló (faltaba `/identidad/perfil/nivel-completo` en el inventario de capturas); agregada la ruta, la prueba pasa. `apps/movil/test/capturas/rediseno/inventario_test.dart:11`. Evidencia: `evidencia/cien-plata-hecha-20261230.txt` |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| #1169 cambia de punta | Hay que sumarla y repetir lo tocado | Se suma antes de cerrar |
