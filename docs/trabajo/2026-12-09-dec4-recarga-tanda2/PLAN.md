# Plan — dec4: recarga simulada y cierre tanda2 (productores reales de los dobles)

- Fecha: 2026-12-09 · Repos afectados: PasanakuBackend · Predecesor: 2026-12-09-dec3-tanda2-2, 2026-10-24-recarga-simulada-hexagonal
- Rama: `claude/dec4-recarga-tanda2-20261209` desde `origin/dev` (91187c954)
- Resultado observable: (a) transparencia sella con hechos que sale a buscar al mayor de nucleo-financiero por HTTP con identidad de servicio, y con el mayor apagado no sella (503); (b) garantía disuelve con cifras que salen de sus dueños; (c) las filas de recarga quedan con su estado real y su triage.
- Kill-test: `curl`/webTest a `GET /contabilidad/grupos/{id}/hechos` con un token sin el rol de servicio devuelve 200 (debe ser 403), o `CU72SellarDesdeElMayor` sigue sin adaptador real.

## Alcance
- IN: filas l3l5 H1.S2.M6 (sello), l2 H1.S2.M7 y l3l5 H1.S2.M7→ solo lo que dice cada fila, dec3-tanda2-2 H1.S1.M4/M7, recarga H4.S3.M3/H7.S2.M3/H7.S2.M4 (triage y lo ejecutable), cierre-tanda2 H1.S1.M2–M5 (recuento).
- OUT: DROP real en TEST, TestFlight/iPhone (Pablo en persona), parámetro «saldo máximo» (decisión de negocio sin tomar, 97.5.4), cualquier otro servicio.
- Ambigüedades: ver REPORTE.

## H1 — El mayor entrega los hechos del grupo y transparencia sella con ellos (F4.L5.M52, parte sello)
**CA:** Dado un grupo con asientos confirmados en el mayor, cuando transparencia sella un periodo, entonces el bloque lleva los hechos del mayor; con el mayor apagado responde 503 y la cadena no avanza.
**DoD:** webTest + integrationTest de nucleo-financiero y transparencia en verde, generadores sin diff, regla 91.6/98.8 en el REPORTE.
**Estado:** TODO

### H1.S1 — Productor en nucleo-financiero
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Contrato `GET /contabilidad/grupos/{grupoId}/hechos?desde&hasta` (yaml), permiso `SERVICIO_TRANSPARENCIA`, caso de uso y repositorio sobre `asiento_contable` | solo identidad de servicio; sin ese rol 403; otro rol 403; periodo sin asientos → lista vacía | `:servicios:nucleo-financiero:webTest --tests '*HechosDelGrupo*'` + `integrationTest --tests '*HechosDelGrupo*'` | TODO |
### H1.S2 — Consumidor en transparencia
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S2.M1 | `HechosDelMayorPorHttp` + credencial de servicio + circuito, fail-closed | mayor caído/timeout/cuerpo ilegible → vacío | `:servicios:transparencia:test --tests '*HechosDelMayorPorHttp*'` | TODO |
| H1.S2.M2 | Prueba de punta a punta transparencia→mayor real y con el mayor apagado | sella con hechos del mayor; apagado → 503 AP-CU72-05 y cadena igual | `integrationTest --tests '*SelloConMayorReal*'` | TODO |
## H2 — Cifras de disolución de sus dueños (CU-67)
**CA:** Dada una disolución, cuando garantía calcula lo aportado/entregado/masa, entonces salen de aportes, entregas y el mayor y no del cuerpo.
**Estado:** TODO
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Evaluar el alcance real (3 productores) y cerrar lo que quepa; lo demás BLOQUEADO con doble de 3 niveles ya existente | cada productor con su pacto | ver REPORTE | TODO |
## H3 — Recarga simulada y cierre de tanda2
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | recarga H4.S3.M3: triage EXCEDE_SALDO_MAXIMO (DECISION_REQUIRED, 97.5.4) | fila con pregunta | plan_status | TODO |
| H3.S1.M2 | recarga H7.S2.M3: intentar `humo:recorrido`/`test:e2e` contra stack local | salida pegada o BLOQUEADO con triple simulación | comando | TODO |
| H3.S1.M3 | recarga H7.S2.M4: capturas desde la app en TEST (iPhone/TestFlight: Pablo en persona) | queda como está | — | TODO |
| H3.S1.M4 | cierre-tanda2 H1.S1.M2–M5: recuento con `plan_status.py` | números reales | `python3 .claude/hooks/plan_status.py` | TODO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Sin Flutter en este entorno | H7.S2.M3 no corre `flutter test` | declarar BLOQUEADO con simulación (regla 65) |
| Cambio de contrato 3.0.0 del cuerpo de CU-72 | rompe consumidores | agregar operación nueva y no quitar la vieja |
