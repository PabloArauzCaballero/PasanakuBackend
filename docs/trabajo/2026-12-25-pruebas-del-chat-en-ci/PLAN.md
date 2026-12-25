# Plan — Las pruebas del chat de la app corren en el CI

- Fecha: 2026-12-25 · Repos afectados: pasanakubackend · Rama: `claude/e5-soporte-20261225-h7` · Predecesor: ninguno
- Resultado observable: `test:front` corre todas las carpetas de comportamiento de la app, y falla si alguien agrega una sin decidir dónde corre.
- Kill-test: crear `apps/movil/test/nueva/` y correr `test:front`. Si no falla, esto NO está hecho.

## Alcance
- IN: `apps/movil/package.json`, `apps/movil/scripts/test_front.sh`.
- OUT: lo que prueban esas carpetas; correr en el CI `test/web`, `test/rendimiento` y `test/e2e_local`.
- Ambigüedades registradas: ninguna.

## Hechos
`test:front` listaba las carpetas a mano y faltaban `conversaciones` (275 pruebas), `notificaciones` y `dominio`. El CI llama a `test:front` y a `test:a11y`; ningún otro trabajo corre esas tres.

## H1 — Ninguna carpeta queda afuera sin que se note
**CA:** Dada una carpeta de pruebas nueva, cuando corre el CI, entonces o la corre o falla diciendo qué hacer. **DoD:** los comandos de abajo. **Estado:** HECHO
### H1.S1 — Guion
**CA:** ídem. **DoD:** ídem. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Sumar las tres carpetas | corren y pasan | `yarn workspace @aportaya/movil test:front` | HECHO |
| H1.S1.M2 | Fallar ante una carpeta sin listar o una listada que ya no existe | sale con 1 y nombra la carpeta | crear y renombrar una carpeta | HECHO |
