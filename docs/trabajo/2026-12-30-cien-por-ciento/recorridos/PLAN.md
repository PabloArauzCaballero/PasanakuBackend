# Plan — Lote `recorridos` (cien por ciento)

- Fecha: 2026-12-30 · Repo: PasanakuBackend · Rama: `claude/cien-recorridos-20261230` · Contrato: la guía de lotes (`origin/claude/cien-guia-20261230`)
- Resultado observable: cada fila pendiente de los planes del lote queda cerrada con una prueba real, o con el paso exacto que falta y quién lo hace.
- Kill-test: una fila en `HECHO` sin salida en `evidencia/` de su plan.

## Alcance
- IN: filas pendientes de los planes del lote (H14/H17 de endurecimiento, dec4-endurecimiento, cierre-recorridos, t2, cuenta suspendida, s4, g3-mora, cierre-backoffice, pase-test, ci-verde, l8, e16-motor-tableros, rediseño bancario y las cuatro filas del intermitente).
- OUT: ERP, `garantia`, `aportes`, `tarifas`, servidor de TEST, PR, `dev`, `test`, `main`, ramas ajenas.
- Ambigüedades registradas: ninguna al empezar.

## H1 — Lote cerrado
**CA:** Dado un plan del lote, cuando se mira una fila, entonces tiene prueba o el paso que falta.
**DoD:** `python3 .claude/hooks/plan_status.py` lee los estados y `evidencia/` tiene las salidas.
**Estado:** A MEDIAS

### H1.S1 — Filas que solo piden comprobar
**CA:** ídem. **DoD:** comando y salida por fila. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Estados mal escritos | el lector da el mismo estado que la nota | `scratchpad/estados.py` sin diferencias | HECHO — `evidencia/estados-20261230.txt` |
| H1.S1.M2 | cierre-backoffice H2 y H3 | cada fila con su estado real en `dev` | rutas y pruebas | HECHO |
| H1.S1.M3 | pase-test H4, H5, H6 y ci-verde | ídem | salidas | HECHO |
| H1.S1.M4 | l8 H3.S1.M9 | las 8 capturas, o la variante que falta agregada | e2e visual | HECHO |
| H1.S1.M5 | e16 H3.S1.M3: pedidos vencidos, solo cantidad y solo Cumplimiento (decisión del dueño) | correcto, límite e inválido | pruebas de `cumplimiento` | HECHO |

### H1.S2 — Pila completa y pantallas
**CA:** ídem con servicios reales. **DoD:** salida y capturas miradas. **Estado:** A MEDIAS

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Construir imágenes de a una y levantar en olas | servicios y gateway sanos | `docker ps` | HECHO |
| H1.S2.M2 | Ciclo de un grupo completo | recorrido sin fallas y mayor cuadrado | guion del ciclo | HECHO |
| H1.S2.M3 | Cuenta suspendida con servicios reales | suspender, responder, pagar y volver | guion | HECHO |
| H1.S2.M4 | Matriz de lo mostrado en pantalla | sin filas de dinero o identidad «sin probar» | la matriz y las capturas | A MEDIAS: quedan seis casillas en «sin probar»; cada una con lo que falta en la matriz |
| H1.S2.M5 | s4 H7.S1.M2: suite completa de la app | verde | `flutter test` | HECHO |
| H1.S2.M6 | Intermitente de `invitacion.e2e` | causa o detección puesta y qué haría falta | repetición con trazas | HECHO |
| H1.S2.M7 | Rediseño y filas que piden teléfono o TEST | paso exacto y quién | nota en la fila | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Memoria para 18 contenedores | caídas falsas | olas y topes |
| Docker Hub limita | no arranca la pila | `mirror.gcr.io` |
