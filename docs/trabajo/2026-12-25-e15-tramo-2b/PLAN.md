# Plan — Unión del tramo 2B

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: cierre de mes (#1075)
- Resultado observable: el cierre de mes, los avisos y la publicidad, y lo de identidad entran a dev en un solo pase.
- Kill-test: una base de dev actualizada no queda igual que una base nueva, o alguna suite da rojo.

## Alcance
- IN: unir #1075, #998, #999, #1114, #1152 y dos arreglos de pruebas; resolver conflictos; probar la unión.
- OUT: cualquier cambio de comportamiento propio.
- Ambigüedades registradas: ninguna.

## H1 — Unión
**CA:** Dado el dev de hoy, cuando se aplica el tramo, entonces compila, el esquema coincide y las suites pasan.
**DoD:** los comandos de abajo. **Estado:** A MEDIAS

### H1.S1 — Unir y probar
**CA:** cada pieza está adentro y ninguna suite da rojo. **DoD:** salidas en `evidencia/`. **Estado:** A MEDIAS

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Unir las piezas | Todas son antecesoras de la punta | `git merge-base --is-ancestor` | HECHO |
| H1.S1.M2 | Compilar todo | Exit 0 | `./gradlew testClasses` | HECHO |
| H1.S1.M3 | Esquema sobre dev y sobre test | 0 diferencias con una base nueva | `pg_dump -s` comparado | HECHO |
| H1.S1.M4 | Controles del CI en Python | Exit 0 | `scripts/verificar_*.py` | HECHO |
| H1.S1.M5 | Clientes, simulado y front | 17 de 17 tareas | `yarn test:front` | HECHO |
| H1.S1.M6 | Integración de los servicios que no toca el 2A | 0 fallas | `integrationTest --rerun` | HECHO |
| H1.S1.M7 | Integración de los ocho servicios que cambian | 0 fallas en la punta final | `integrationTest --rerun` | HECHO (cierre 2026-12-27): `./gradlew integrationTest`, y `nucleo-financiero` repetido tras el arreglo |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Un control del CI en rojo por la unión | Se frena el pase | Correrlos todos antes de subir |
