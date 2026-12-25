# Plan — Cada persona consulta su propia restricción (condición 253)

- Fecha: 2026-12-25 · Repos afectados: pasanakubackend (garantia) · Predecesor: condición 182
- Resultado observable: `consultarRestriccion` contesta solo a la persona de la que se pregunta.
- Kill-test: otra identidad recibe algo distinto de 403.

## Alcance
- IN: `CobranzaController.consultarRestriccion`, su contrato y sus pruebas.
- OUT: la admisión en `grupos`, que ya pregunta por la persona de la sesión; la app.
- Ambigüedades registradas: la orquestadora pidió evaluar si quien organiza necesita el dato. Nadie lo consume hoy; supuesto: no se expone. Confirmado por la orquestadora (2026-12-25).

## H1 — Solo lo propio
**CA:** Dada cualquier identidad, cuando pregunta por otra persona, entonces recibe 403 y no se lee nada.
**DoD:** suites de `garantia` y el contrato de `grupos` en verde.
**Estado:** HECHO

### H1.S1 — Servidor
**CA:** la persona ve lo suyo; el resto, la misma negativa.
**DoD:** la tabla.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Control por objeto | 403 con cualquier rol o permiso si no es uno mismo | `CobranzaControllerWebTest` → PASS | HECHO |
| H1.S1.M2 | La admisión no cambia | El pacto de `grupos` sigue igual | `RestriccionVigenteProductorContratoTest` y `HechosRestriccionGarantiaContratoTest` → PASS | HECHO |
| H1.S1.M3 | Contrato y generados | 403 documentado, sin diferencias al regenerar | `scripts/regenerar.sh` → 0 | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Un consumidor no visto | Recibiría 403 | Búsqueda en `servicios/`, `apps/` y `packages/` |
