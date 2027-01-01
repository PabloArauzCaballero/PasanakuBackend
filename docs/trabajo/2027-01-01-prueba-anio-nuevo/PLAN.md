# Plan — Una prueba de auditoría vencía con el año

> **AVANCE: 2 / 2 — 100 %.**

- Fecha: 2027-01-01 · Repos afectados: PasanakuBackend · Predecesor: ninguno
- Resultado observable: la CI de cualquier rama vuelve a pasar en 2027.
- Kill-test: `CURegistroDeIndicadoresTest.noPisa` da `SIN_DEFINICION` en la parte 3 de los corredores.

## Alcance
- IN: la fecha de vigencia de la definición de prueba en `FixturaDeAuditoria`.
- OUT: el código del servicio y las aserciones (no cambian).
- Ambigüedades registradas: ninguna.

## H1 — La fixtura no depende del día en que corre
**CA:** Dada la fecha de hoy en 2027, cuando se registra un valor del periodo 2026, entonces la definición de prueba está vigente.
**DoD:** corredores de la CI en verde.
**Estado:** HECHO

### H1.S1 — Vigencia fija
**CA:** la vigencia no se calcula desde «ahora». **DoD:** los de sus microtareas. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Causa demostrada | el límite explica el fallo | la definición valía desde el 2026-01-01 a las 06:07 UTC y el periodo 2026 empieza el 2026-01-01 a las 04:00 UTC; en la CI, `expected: YA_ESTABA but was: SIN_DEFINICION` | HECHO |
| H1.S1.M2 | Vigencia desde el 2025-01-01, igual que la semilla | las pruebas de `auditoria` pasan en 2027 | `:servicios:auditoria:integrationTest` en la CI → sin fallas | HECHO — commit `faa6223440`: «Corredores (parte 1 a 4 de 4)» y «Los cinco corredores» en success ([corrida 53100528070](https://github.com/PabloArauzCaballero/PasanakuBackend/actions/runs/53100528070)) |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Otra prueba contaba con una vigencia de un año | fallaría en la misma suite | corre la suite entera del servicio |
