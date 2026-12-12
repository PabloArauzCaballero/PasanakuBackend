# Plan — dec6-movil: cierre de las filas abiertas de móvil, recarga, campaña, producción-beta y recorridos

- Fecha: 2026-12-10 · Repos afectados: PasanakuBackend · Predecesor: `2026-12-09-dec4-cierres`, `2026-12-10-dec5-*`
- Rama: `claude/dec6-movil-20261210` (desde `origin/dev`; worktree `/home/user/wt-movil`). Las ramas `dec5-*` que tocan estos planes se revisaron contra `dev` (ver Desvíos en el REPORTE).
- Resultado observable: cada fila abierta de seis planes (`2026-09-28-testflight-ios`, `2026-12-09-face-id-ios`, `2026-10-24-recarga-simulada-hexagonal`, `2026-10-03-campania-cu-principales`, `2026-12-09-dec2-produccion-beta`, `2026-12-09-dec2-recorridos`) queda en el estado que su evidencia respalda, y las que dependen de una decisión o de un servicio ajeno se cierran con la decisión recomendada o contra un doble declarado.
- Kill-test: una fila marcada `HECHO` sin salida literal pegada, o una decisión tomada sin quedar escrita como supuesto «a confirmar con Pablo».

## Alcance
- IN: filas abiertas de los seis planes; pruebas locales (Docker local, datos sintéticos); doc de plan/reporte.
- OUT: lo que exige el iPhone de Pablo (TestFlight H1.S3.M1, H1.S6.M3, H1.S8.M4; Face ID H1.S1.M4); parámetros financieros sin fuente (recarga H4.S3.M3, «saldo máximo», regla 97.5.4); recorridos contra TEST; acciones destructivas.
- Ambigüedades registradas:
  1. ¿La pausa del piloto (D31) frena también CU-69 (aceptar invitación / iniciar grupo)? Supuesto tomado: **no**; D31 limita altas de persona y de grupo, y CU-69 opera sobre personas y grupos ya admitidos. → a confirmar con Pablo.

## H1 — Cierre de filas abiertas con decisión recomendada o doble declarado
**CA:** Dado el backlog abierto de los seis planes, cuando se revisa fila por fila, entonces cada una queda `HECHO` con evidencia, o abierta solo por iPhone / parámetro sin fuente / acción destructiva.
**DoD:** `python3 .claude/hooks/plan_status.py` sin errores; evidencia literal en `evidencia/`.
**Estado:** A MEDIAS

### H1.S1 — producción-beta: pausa y CU-69
**CA:** Dado el tope del piloto en 0, cuando se intenta un alta de persona o de grupo, entonces se rechaza; cuando un grupo ya admitido se inicia (CU-69), entonces sigue funcionando.
**DoD:** tests de grupos en verde con salida pegada.
**Estado:** A MEDIAS

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Decidir y probar que CU-69 no se frena con la pausa (supuesto a confirmar con Pablo) | tope 0 rechaza alta de grupo (AP-CU20-09) y un grupo con 8/10 cupos se inicia | `./gradlew :servicios:grupos:test --tests '*CU20LimiteDelPiloto*' --tests '*CU69IniciarGrupoTest' --rerun` → BUILD SUCCESSFUL | HECHO — `H1S1M1-cu69-pausa-tests.txt`: CU20LimiteDelPilotoTest 3/3, CU69IniciarGrupoTest 6/6 |

### H1.S2 — recorridos: tablero de sistemas contra Prometheus y Collector reales
**CA:** Dado Prometheus y el Collector reales recibiendo métricas por OTLP, cuando el backoffice consulta `/indicadores/operacion/endpoints`, entonces la lista coincide con lo emitido y con la fuente caída dice «sin fuente».
**DoD:** salida pegada en `evidencia/`.
**Estado:** A MEDIAS

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Levantar Prometheus + Collector reales y ejercitar el endpoint de auditoría | el endpoint devuelve lo emitido; apagado Prometheus → `fuenteDisponible=false` | script + salida en `evidencia/H1S2M1-*.txt` | HECHO — `H1S2M1-sistemas-prometheus-real.txt`, `H1S2M1-sistemas-fuente-caida.txt` |
| H1.S2.M2 | Corregir la consulta de auditoría (hallazgo: la métrica real es `_milliseconds`) | `ConsultasDeTraficoTest` y `PrometheusDobleTest` en verde | `./gradlew :servicios:auditoria:test` | HECHO — `H1S2M2-consultas-trafico-tests.txt` (8/8) |
| H1.S2.M3 | Pantalla de sistemas = fuente, capturas 3×2 | spec real PASS y capturas inspeccionadas | `yarn playwright test -c playwright.real.config.ts tablero-sistemas` | HECHO — 1 passed; `evidencia/tablero-sistemas/` (6 PNG) |

### H1.S3 — campaña: guiones al contrato vigente
**CA:** Dado el stack local, cuando corre `campania_todo.py` actualizado al contrato vigente (D25, D28), entonces no hay 5xx y los 4xx esperados están clasificados.
**DoD:** salida pegada.
**Estado:** A MEDIAS

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S3.M1 | Revisar H5.S6.M1 y H6.S8.M1 contra el stack local | filas con estado real | salida pegada | HECHO — 2026-12-10 (dec7): stack local reconstruido de esta rama; la campaña completa corrió contra el proxy por prefijo (sustituto declarado de Kong): 0 respuestas 5xx y cada 4xx clasificado (guion viejo, D28 o contrato) en `docs/trabajo/2026-12-10-dec7-movil/evidencia/H1S2M1-clasificacion.md`, salida en `docs/trabajo/2026-12-10-dec7-movil/evidencia/H1S2M1-campania-base.txt`. No cubierto: los guiones h2_/h3_ no se reescribieron al contrato vigente (sus 4xx son TEST_BUG declarados). Historial en git |

### H1.S4 — recarga simulada: estado honesto
**CA:** H7.S2.M3 deja de figurar `BLOQUEADO` si lo hecho contra el doble está demostrado; H4.S3.M3 sigue abierta por la regla 97.5.4.
**DoD:** lectura del plan + `plan_status.py`.
**Estado:** A MEDIAS

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S4.M1 | Reclasificar H7.S2.M3 y dejar H4.S3.M3 con su motivo | estados coherentes con la evidencia | `plan_status.py` | HECHO — H7.S2.M3 pasa de BLOQUEADO a A MEDIAS; H4.S3.M3 queda BLOQUEADO (decisión de parámetro sin fuente, 97.5.4) |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Sin Flutter SDK, emulador ni iPhone | filas de app no se cierran | quedan abiertas, declaradas |
| Memoria / tiempo del stack local | corridas parciales | un build a la vez; declarar lo no corrido |
