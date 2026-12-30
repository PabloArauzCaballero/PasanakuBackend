# Plan — Cada persona consulta su propia restricción (condición 253)

- Fecha: 2026-12-25 · Repos afectados: pasanakubackend (garantia, grupos) · Predecesor: condición 182
- Resultado observable: `consultarRestriccion` contesta solo a la persona de la que se pregunta.
- Kill-test: otra identidad recibe algo distinto de 403.

## Alcance
- IN: `CobranzaController.consultarRestriccion`, su contrato y sus pruebas.
- IN (agregado 2026-12-26, pedido por la orquestadora): la admisión probada con los dos servicios y el mensaje de `grupos` cuando `garantia` no responde.
- OUT: la app.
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

### H1.S2 — Admisión con los dos servicios
**CA:** sin restricción entra; con restricción no; con `garantia` caída no entra y el mensaje es cierto.
**DoD:** la tabla.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | 503 `AP-CU68-21` cuando `garantia` no responde | Nadie entra, no se afirma una restricción, el reintento devuelve lo ya hecho | suite de `grupos` → 0 fallas | HECHO |
| H1.S2.M2 | Prueba con `grupos` y `garantia` reales | Tres casos: 201, 422 y 503 | recorrido por HTTP → los tres códigos | HECHO |
| H1.S2.M3 | El mismo criterio cuando no responde `identidad` | 503 al entrar (`AP-CU68-21`) y al crear un grupo (`AP-CU20-10`); un enlace que no se pudo mirar no se da por vencido | suite de `grupos` y recorrido por HTTP → PASS | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Un consumidor no visto | Recibiría 403 | Búsqueda en `servicios/`, `apps/` y `packages/` |

## H2 — Integración sobre `claude/f1-cierre-tableros-20261227` (2026-12-28)
**CA:** Dada la punta `4ae5d347cf`, cuando una persona pregunta por la deuda o la restricción de otra, entonces solo la recibe
quien tiene el cargo con permiso para ese expediente; la persona dueña recibe lo suyo.
**DoD:** `regenerar.sh`, `verificar_*.py`, suites de `garantia`, cobertura y `spotlessCheck` en verde.
**Estado:** A MEDIAS

### H2.S1 — Unir y comprobar
**CA:** el cambio de H1 queda sobre la punta y las lecturas de deuda quedan inventariadas.
**DoD:** la tabla.
**Estado:** A MEDIAS

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Unir H1 y ajustar la versión | garantia 6.1.0 sin marcas de conflicto | `scripts/regenerar.sh` → 0 | HECHO |
| H2.S1.M2 | Inventario de lecturas de deuda | cada lectura con su control | revisión de contratos y controladores | HECHO |
| H2.S1.M3 | Verificación | suites en verde | `gradlew` y `verificar_*.py` | A MEDIAS |

`H2.S1.M3`: pasan las pruebas dirigidas, `spotlessCheck` y los verificadores; faltan las suites completas de `garantia` y la
cobertura, que quedan para la CI.
