# Plan — «No existe» no es lo mismo que «no contestó» (condición 182)

- Fecha: 2026-12-25 · Repos afectados: pasanakubackend (aportes, garantia) · Predecesor: condición 185
- Resultado observable: una cuota en mora no se da por saldada porque una ruta falte o un 404 venga vacío; y quien quiere restringir a una persona sabe si la frena un reclamo o si `cumplimiento` no contestó.
- Kill-test: `aportes` contesta 404 `AP-VAL-05` (ruta inexistente) → hoy `garantia` descarta el aviso de mora como `YA_NO_SE_DEBE`.

## Alcance
- IN: `ObligacionesEnMoraPorHttp`, `EfectoDeReclamos` y su adaptador, `ReclamosEnCurso`; el 404 de `consultarObligacionParaDeclaracion`; los dos contratos, el pacto, CU-21, CU-26 y CU-27.
- OUT: el mismo patrón en `cumplimiento/ConsumoDeLimitesPorHttp`, `publicidad/CuentaDelNegocioPorHttp` y los adaptadores de identidad (se informa); interruptores; reglas de negocio de la mora.
- Ambigüedades registradas: ninguna de negocio. Frenar ante la duda ya estaba decidido (regla 91.4): solo cambia qué se le dice a quien opera.

## H1 — La duda se distingue de la respuesta
**CA:** Dado un `aportes` o un `cumplimiento` que no contesta lo pactado, cuando `garantia` pregunta, entonces no concluye nada, no escribe nada y lo dice con un error propio y reintentable.
**DoD:** pruebas de `garantia` y `aportes` en verde, contratos y pacto regenerados, `verificar_*` en 0.
**Estado:** HECHO

### H1.S1 — La deuda
**CA:** Solo el código pactado significa «no existe».
**DoD:** `./gradlew :servicios:aportes:webTest :servicios:garantia:test`
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | `aportes` responde 404 con `AP-CU21-20` | El pacto lleva el código y el productor lo devuelve igual | `./gradlew :servicios:aportes:webTest` → PASS | HECHO |
| H1.S1.M2 | `garantia` solo cree ese código | 404 vacío, `AP-VAL-05`, otro código o ilegible = sin respuesta | `ObligacionesEnMoraPorHttpTest` → PASS | HECHO |
| H1.S1.M3 | El aviso de mora queda para el reintento | Con un 404 ambiguo no se abre expediente ni se marca procesado; al volver, se abre una vez | `CU25AvisoViejoTest` → PASS | HECHO |

### H1.S2 — El reclamo
**CA:** «Hay un reclamo» es 422 `AP-CU27-07`; «no se pudo saber» es 503 `AP-CU27-09`; los dos frenan.
**DoD:** `./gradlew :servicios:garantia:check :servicios:garantia:integrationTest`
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Tercer valor `NO_SE_SUPO` en `EfectoDeReclamos` | Solo un `frena: true` entendible da `FRENA` | `EfectoDeReclamosPorHttpTest` → PASS | HECHO |
| H1.S2.M2 | Error propio y reintentable | 503 `AP-CU27-09` con `Retry-After`, sin restricción escrita | `CU27ReclamoEnCursoTest` e `IncumplimientosControllerWebTest` → PASS | HECHO |

### H1.S3 — Contratos y cierre
**CA:** Contratos, documentos, clientes y ejemplos dicen lo mismo que el código.
**DoD:** `verificar_*` en 0
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S3.M1 | aportes 4.9.0, garantia 5.6.0, CU-21, CU-26 y CU-27 | Códigos declarados en los dos lados | `python3 scripts/verificar_criterios.py` → 0 | HECHO (2026-12-30): `verificar_criterios.py` → 0; `evidencia/cierre-20261230.txt` |
| H1.S3.M2 | Clientes, ejemplos y catálogos regenerados | Segunda corrida sin diferencias | `bash scripts/regenerar.sh` → sin cambios | HECHO (2026-12-30): `regenerar.sh` completo, sin cambios; misma evidencia |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| `garantia` nueva contra `aportes` vieja (404 vacío) | Un aviso de una cuota inexistente se reintenta y termina en la cola de fallidos | Desplegar `aportes` primero; el error es seguro: nunca acusa ni descarta |
