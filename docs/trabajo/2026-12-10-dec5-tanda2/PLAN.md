# Plan — dec5: filas abiertas de tanda2 (l1, l2, l3l5, l4l6, dec3-tanda2-2)

- Fecha: 2026-12-10 · Repos afectados: PasanakuBackend · Predecesor: 2026-12-09-dec4-recarga-tanda2
- Rama: `claude/dec5-tanda2-20261210` (desde `origin/pablo/tren-20261209`; `origin/claude/dec4-recarga-tanda2-20261209` mergeado sin conflictos)
- Resultado observable: cada fila abierta de los cinco planes queda HECHO con salida pegada, o BLOQUEADO/DESCARTADO con motivo y simulación de tres niveles (regla 65); nada se presenta como más de lo verificado.
- Kill-test: una fila marcada HECHO cuyo comando del DoD no produzca la salida pegada.

## Alcance
- IN: servicios `nucleo-financiero`, `grupos`, `transparencia`, `garantia`, `identidad` (solo lo que una fila abierta nombra), docs de los cinco planes.
- OUT: todo lo que exige a Pablo en persona (iPhone, TestFlight), decisiones de negocio sin tomar, despliegues, merges, push a dev/test/main.
- Ambigüedades registradas: ver cada fila; las DECISION_REQUIRED (disolución, anunciante, cuentas 9.x) siguen abiertas.

## H1 — Cierre de las filas abiertas de tanda2
**CA:** Dado el recuento de las cinco tablas de plan, cuando termina la sesión, entonces cada fila abierta tiene un estado honesto con evidencia o con su causa y su doble de tres niveles.
**DoD:** `python3 .claude/hooks/plan_status.py --path <plan>` por plan · gates (testBarrido, verificar_criterios, verificar_matriz_negativa, spotlessApply) en verde.
**Estado:** EN CURSO

### H1.S1 — Filas
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | l3l5 H1.S1.M5 (DINERO-002): un alias homónimo no resuelve destino y la transferencia responde 422, nunca paga a un cualquiera | homónimos → 422 AP-CU12-02 sin llamar al caso de uso | `:servicios:nucleo-financiero:test --tests '*ResolverDestinoTest'` → verde, tres niveles | HECHO (3/0 + grupos 11/0, evidencia/H1S1M1-alias-homonimo.txt) |
| H1.S1.M2 | l3l5 H1.S2.M13: disparo del sello al cerrar periodo/entrega/disolución (productor, consumidor idempotente, dueño apagado) | periodo cerrado queda sellado sin llamada manual; el mismo evento dos veces sella una vez | `:servicios:transparencia:integrationTest` dirigido | HECHO (para el CA del periodo; ENTREGA/DISOLUCION → l3l5 H1.S2.M14; evidencia/H1S1M2-sello-por-periodo.txt) |
| H1.S1.M3 | l1 H1.S1.M16: partición mensual de `webhook_pasarela` + `webhook_clave` | partición vencida se suelta sin DELETE; el mismo aviso en otro mes es DUPLICADO | psql + `generar_ddl.py` + deriva | TODO |
| H1.S1.M4 | l1 H2.S1.M3 / l2 H1.S2.M7 / dec3 H1.S1.M4 / l3l5 H1.S2.M12: DECISION_REQUIRED de negocio | simulación de tres niveles ya corrida; se registra a quién confirmar | doc | TODO |
| H1.S1.M5 | Organizador profesional (D25) y aprobaciones eliminables: l3l5 H2.S1.M1/M2, l4l6 H2.S1.M1/M2/M3/M13 | triage con lo que sí se puede cerrar hoy | — | TODO |
| H1.S1.M6 | Resto: l3l5 H1.S1.M7/M8, H1.S2.M1/M7/M9/M11, H3.S1.M4; l4l6 H1.S3.M2/M8/M9, H1.S4.M4; l2 H1.S2.M8; l1 | triage con motivo | — | TODO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Sin Flutter en el entorno | filas de apps/movil no verificables | BLOQUEADO(entorno) + doble |
| Filas con datos vivos en TEST | no se aplican DDL a TEST | solo base descartable local |
