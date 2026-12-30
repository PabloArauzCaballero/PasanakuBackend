# Plan — Última unión para TEST (#1196)

- Fecha: 2026-12-26 · Repos afectados: PasanakuBackend · Predecesor: #1189
- Resultado observable: una sola rama trae todo lo revisado para TEST, compila y pasa su CI.
- Kill-test: `./gradlew testClasses` o el build del backoffice fallan sobre la punta.

## Alcance
- IN: #1189, #1200, la segunda tanda (258, 261, 269, 276, contabilidad, peso del backoffice), la corrida chica de E5, 281, 302, 303 y las pantallas corregidas.
- OUT: la cuota con segundo factor, la 286 y lo que es solo de producción.
- Ambigüedades registradas: ninguna.

## H1 — La unión está lista para TEST
**CA:** Dada la punta, cuando corre el CI completo, entonces termina en verde.
**DoD:** CI de #1196 en verde.
**Estado:** HECHO (2026-12-30, plata-hecha)

### H1.S1 — Unir y comprobar
**CA:** nada de lo revisado se pierde. **DoD:** los comandos de abajo. **Estado:** HECHO (2026-12-30, plata-hecha)

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Unir la segunda tanda, #1189 y #1200 | Contiene cada commit revisado | `git merge-base --is-ancestor` | HECHO |
| H1.S1.M2 | Sumar la corrida chica, 281, 302 y 303 | Contiene cada commit revisado | `git merge-base --is-ancestor` | HECHO |
| H1.S1.M3 | Compilar y regenerar | Sin errores ni generados viejos | `scripts/regenerar.sh`, `gradlew testClasses` | HECHO |
| H1.S1.M4 | Backoffice | Tipos, lint, unitarias y build de producción | `yarn workspace @aportaya/backoffice …` | HECHO |
| H1.S1.M5 | Las pantallas que dieron rojo entran con la fuente del CI | 0 fallas sin la fuente Inter | `playwright test` con `FONTCONFIG_FILE` | HECHO |
| H1.S1.M6 | CI completo | En verde | CI de #1196 | HECHO (2026-12-30, plata-hecha): PR #1196 fusionado, `2dbb9fbc11` en `dev` (ancestro de `origin/dev`, comprobado con git). CI del PR: 23 en verde y 2 salteados (consultado hoy por la API). |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Valores distintos para un mismo impuesto en TEST | El esquema se detiene | Consulta de solo lectura antes de desplegar |
