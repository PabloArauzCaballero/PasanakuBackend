# Corridas en la Mac (2026-12-30), antes de unir origin/dev

```text
:servicios:erp:integrationTest --tests (dirigidas)            BUILD SUCCESSFUL
:servicios:nucleo-financiero:integrationTest (dirigidas)      BUILD SUCCESSFUL
:servicios:erp:test                                           sin fallos
:servicios:erp:webTest :servicios:nucleo-financiero:webTest
:servicios:nucleo-financiero:test                             BUILD SUCCESSFUL in 56s
backoffice test:front      Test Files 1 failed | 392 passed (393): tareas-por-rol
backoffice lint / typecheck (misma corrida)                   lint=0 typecheck=0
scripts/verificar_*.py                                        sin fallos
```

El fallo de `tareas-por-rol` se corrigió (un servicio de llamadas por pantalla) y no se volvió a correr en la Mac: lo corre la CI.
