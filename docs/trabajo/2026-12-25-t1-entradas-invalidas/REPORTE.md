> **AVANCE: 3 / 3 — 100 %.**

# Reporte — Una entrada inválida se contesta como inválida, en todas las operaciones

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/t1-permisos-reales-20261225-h25`
- Peldaño de evidencia alcanzado: `TESTED` (servicios reales de prueba, con su base, por HTTP). Falta la CI y el paso por la puerta de entrada real.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | La plataforma contesta 400 `AP-VAL-02` a un cuerpo o una fecha que no se pueden leer | `gradlew :plataforma:comun-web:webTest` | PASS |
| H1.S1.M2 | Los lugares puntuales de aportes, conversaciones, cumplimiento, grupos, publicidad y transparencia | `gradlew integrationTest --tests '*ArranqueYRecorrido*'` | PASS |
| H1.S1.M3 | Una prueba por servicio recorre su contrato entero; una operación nueva entra sola | la misma | PASS, 17 de 17 |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
```text
# Sobre 1c25e8e20: gradlew test webTest contractTest testBarrido integrationTest --continue (los 17 servicios y las plataformas)
pruebas 11137 rojas 1
  la roja: cumplimiento no arrancó porque su base se sembró a las 20:01 de Bolivia; las semillas rigen desde la fecha UTC.
  La prueba nueva ahora siembra su base con hora de Bolivia. Repetida a las 20:28: pruebas 1 rojas 0

# Sobre la base final c801b368c
gradlew :servicios:*:integrationTest --tests '*ArranqueYRecorrido*'
BUILD SUCCESSFUL in 5m 43s · pruebas 17 rojas 0
gradlew de aportes, nucleo-financiero (test, webTest, contractTest), comun-pruebas y comun-web, más spotlessCheck
BUILD SUCCESSFUL in 2m 4s · pruebas 986 rojas 0
yarn workspace @aportaya/simulado vitest run
Tests  744 passed (744)
bash scripts/antes_de_subir.sh
al día en generados, formato y reglas; 1 control en rojo que ya viene de la base (ver No cubierto)
```
- Sabotajes: se quitó cada corrección por separado y la prueba que la cubre se puso roja, 11 de 11 (corridos antes de unir la rama de integración).
- Artifact de capturas: ninguno: sin cambio visual.

## No cubierto
- La prueba mira que la respuesta no sea un error del servidor. No comprueba que el mensaje de cada campo sea el mejor.
- Recorre cada operación con los tipos de entrada inválida de `EntradasInvalidas`, no con todas las combinaciones.
- Sobre la base final no se repitió la batería completa de los 17: sólo el recorrido y las suites de lo que cambió esa base.
- `scripts/verificar_rutas_frontend.py` marca dos rutas de anulación de `erp`. Están en el contrato; la pantalla las arma con dos
  variables y el control no las reconoce. Los archivos son idénticos a los de la base: no se tocaron acá.
- No se repitió contra el stack completo con la puerta de entrada después de unir.

## Desvíos del plan
- La pieza propia para archivos adjuntos se retiró: la rama de integración ya trae `ManejadorDeFormatos`. Queda uno solo.
- El límite de largo de las direcciones web se conserva como estaba: la rama de integración ya trae su validador (`LargoDeUri`).

## Riesgos residuales
- Las semillas base siguen rigiendo desde la fecha UTC: una base nueva sembrada entre las 20:00 y las 24:00 de Bolivia no deja
  arrancar a cumplimiento. Se arregla aparte.
- Un cliente que mandara valores fuera del contrato recibe ahora un 4xx. Las pantallas y los servicios propios no los mandan.
- `transparencia` pasa a la versión 1.3.0. El contrato de los errores declara `application/json`, que es lo que ya se contestaba.

## Decisiones y ambigüedades
- Un valor vacío dentro de un filtro de lista cuenta como no enviado, igual que en los filtros de un solo valor.
