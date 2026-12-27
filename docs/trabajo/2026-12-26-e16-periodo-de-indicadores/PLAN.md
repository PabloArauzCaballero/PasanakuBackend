# Plan — Un periodo que no existe en los indicadores es una entrada inválida

- Fecha: 2026-12-26 · Repos afectados: pasanakubackend · Predecesor: motor de tableros
- Resultado observable: `GET /indicadores` con un periodo mal escrito o que no existe contesta 400 `AP-VAL-02`.
- Kill-test: `GET /indicadores?periodo=2026-13` contesta 500.

## Alcance
- IN: el parámetro `periodo` de `GET /indicadores`; revisar los demás parámetros de tableros.
- OUT: el lector de eventos de indicadores, que tiene su propio control.
- Ambigüedades registradas: ninguna.

## H1 — La entrada inválida se rechaza como tal
**CA:** Dado un periodo que no es un año, un mes ni un día que exista, cuando se piden los indicadores, entonces la respuesta es 400 `AP-VAL-02`.
**DoD:** `./gradlew :servicios:auditoria:check :servicios:auditoria:integrationTest` en verde.
**Estado:** HECHO

### H1.S1 — Borde HTTP
**CA:** el mismo del hito. **DoD:** las pruebas web de abajo. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | El periodo inválido se rechaza | 17 formas inválidas dan 400 y 5 válidas dan 200 | `./gradlew :servicios:auditoria:webTest --tests *IndicadoresControllerWebTest` → 33/0 | HECHO |
| H1.S1.M2 | Los demás parámetros de tableros tienen prueba de borde | Fuera del contrato dan 400 | `./gradlew :servicios:auditoria:webTest --tests *TablerosWebTest` → 20/0 | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Un cliente manda años anteriores a 1000 | 400 donde antes había una respuesta vacía | Ninguna pantalla lo hace |
