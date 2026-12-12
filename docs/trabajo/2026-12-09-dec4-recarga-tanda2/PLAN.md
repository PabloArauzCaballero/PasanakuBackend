# Plan — dec4: recarga simulada y cierre tanda2 (productores reales de los dobles)

- Fecha: 2026-12-09 · Repos afectados: PasanakuBackend · Predecesor: 2026-12-09-dec3-tanda2-2, 2026-10-24-recarga-simulada-hexagonal
- Rama: `claude/dec4-recarga-tanda2-20261209` desde `origin/dev` (91187c954)
- Resultado observable: (a) transparencia sella con hechos que sale a buscar al mayor de nucleo-financiero por HTTP con identidad de servicio, y con el mayor apagado no sella (503); (b) garantía disuelve con cifras que salen de sus dueños; (c) las filas de recarga quedan con su estado real y su triage.
- Kill-test: `curl`/webTest a `GET /contabilidad/grupos/{id}/hechos` con un token sin el rol de servicio devuelve 200 (debe ser 403), o `CU72SellarDesdeElMayor` sigue sin adaptador real.

## Alcance
- IN: filas l3l5 H1.S2.M6 (sello), l2 H1.S2.M7, dec3-tanda2-2 H1.S1.M4/M7, recarga H4.S3.M3/H7.S2.M3/H7.S2.M4 (triage y lo ejecutable), cierre-tanda2 H1.S1.M2–M5 (recuento).
- OUT: DROP real en TEST, TestFlight/iPhone (Pablo en persona), parámetro «saldo máximo» (decisión de negocio sin tomar, 97.5.4), cualquier otro servicio.
- Ambigüedades: ver REPORTE.

## H1 — El mayor entrega los hechos del grupo y transparencia sella con ellos (F4.L5.M52, parte sello)
**CA:** Dado un grupo con asientos confirmados en el mayor, cuando transparencia sella un periodo, entonces el bloque lleva los hechos del mayor; con el mayor o aportes apagados responde 503 y la cadena no avanza.
**DoD:** webTest + integrationTest de nucleo-financiero, aportes y transparencia en verde, generadores sin diff, evidencia 98.8 en el REPORTE.
**Estado:** HECHO

### H1.S1 — Productores
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | nucleo-financiero: `GET /contabilidad/grupos/{grupoId}/hechos` (yaml, rol `SERVICIO_TRANSPARENCIA`, caso de uso, repositorio, pacto) | solo ese rol; otro rol 403; sin asientos → lista vacía | `:servicios:nucleo-financiero:webTest --tests '*HechosDelGrupoPactoWebTest'` 4/0 y `integrationTest --tests '*HechosDelGrupoRepositorioTest'` 4/0 (`evidencia/H1S1M1-productor-hechos.txt`) | HECHO |
| H1.S1.M2 | aportes: `GET /aportes/grupos/{grupoId}/excepciones-de-conciliacion` (R-BIL-12), pacto | solo ese rol; resuelta/otro grupo/borde no cuentan | `:servicios:aportes:webTest --tests '*ExcepcionesDelGrupoPactoWebTest'` 4/0 y `integrationTest --tests '*CU72ExcepcionesDelGrupoTest'` 3/0 (`evidencia/H1S1M2-productor-excepciones.txt`) | HECHO |
### H1.S2 — Consumidor
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S2.M1 | `HechosDelMayorPorHttp` + credencial de servicio + circuito, falla cerrado | caído/timeout/ilegible/otro grupo → vacío | `:servicios:transparencia:test --tests '*HechosDelMayorPorHttpTest'` 5/0 | HECHO |
| H1.S2.M2 | Caso de uso real + adaptador real + PostgreSQL con los dueños apagados | sella con hechos del dueño; apagado → 503 AP-CU72-05 y la cadena no avanza | `integrationTest --tests '*SelloDelMayorRealResilienciaTest'` 3/0 | HECHO |
| H1.S2.M3 | Ruta `sellarBloqueDesdeElMayor` (`sellarBloque` deprecada), variables de la cuenta en `generar_compose.py` | CADENA_SELLAR; cuerpo sin hechos; dueño caído 503 | `webTest --tests '*SelloDesdeElMayorWebTest'` 4/0; transparencia 286/0 (`evidencia/H1S2-consumidor-transparencia.txt`) | HECHO |
## H2 — Cifras de disolución de sus dueños (CU-67)
**CA:** Dada una disolución, cuando garantía calcula lo aportado/entregado/masa, entonces salen de aportes, entregas y el mayor y no del cuerpo.
**Estado:** BLOQUEADO
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Evaluar el alcance real (3 productores) y cerrar lo que quepa | cada productor con su pacto | ver REPORTE | BLOQUEADO — DECISION_REQUIRED (decisión de negocio): las cuatro cifras no están definidas (neto vs bruto de «recibido», si «aportado» incluye recargos y cobertura del fondo, qué es la «masa»); el CU-67 pide además una prelación que `CuadreDeDisolucion` no implementa. SIMULACION-65: aceptado|limite| HECHO · dec8 decA 2026-12-10 · decisión de Pablo 2026-12-10 CONFIRMADA (D23 recibido = entrega neta; D24 aportado sin recargos ni cobertura del fondo; masa = suma desde el mayor; aportado − recibido por cupo, sin prelación). Implementado en los tres productores con pacto aditivo v1 (aportes `consultarAportadoPorParticipante`, entregas `consultarRecibidoPorParticipante`, nucleo-financiero `consultarMasaDelGrupo`, solo SERVICIO_GARANTIA) y consumido por `CifrasDeLosDuenosPorHttp` (garantía; circuito por dueño, falla cerrado) en `CU67DisolverConCifrasDeSusDuenos`. DoD ejecutado: pruebas de productor contra PostgreSQL real (`CU67AportadoDelGrupoTest` 4/0, `CU67RecibidoDelGrupoTest` 4/0, `MasaDelGrupoRepositorioTest` 4/0) y de pacto (5/0 ×3), consumidor `CifrasDeLosDuenosPorHttpTest` 7/0, disolución con cifras reales `DisolucionConCifrasRealesResilienciaTest` 4/0 (correcto, idempotencia mismo id, masa insuficiente, cada dueño caído), regresión de garantía/aportes/entregas en verde; evidencia y 91.6 en docs/trabajo/2026-12-10-dec8-decA/REPORTE.md. Declarado sin cubrir: mapeo contable A5 de POZO_GRUPO, y el controlador iniciarDisolucion sigue aceptando cifras en el cuerpo (contrato 3.0.0 aparte). |
## H3 — Recarga simulada y cierre de tanda2
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | recarga H4.S3.M3: triage EXCEDE_SALDO_MAXIMO | fila con pregunta | `plan_status.py` | HECHO (dec8 decB 2026-12-10): decision C de Pablo aplicada; ver H4.S3.M3 del plan 2026-10-24-recarga-simulada-hexagonal (noveno escenario verde con maximo sintetico; el valor real sigue pendiente de Pablo y es obligatorio para desplegar). Historial: BLOQUEADO — DECISION_REQUIRED (saldo máximo y desenlace no definidos; 97.5.4); SIMULACION-65: aceptado|limite|invalido de los otros 8 escenarios 10/0 |… |
| H3.S1.M2 | recarga H7.S2.M3: `humo:recorrido`/`test:e2e` contra stack local | salida pegada o BLOQUEADO con triple simulación | comando | HECHO · 2026-12-11 (dec11 lote13): fila espejo de H7.S2.M3 del plan `2026-10-24-recarga-simulada-hexagonal`, que quedó HECHO con el recorrido de la app web contra el stack local y su evidencia en `docs/trabajo/2026-12-10-dec11-lote13/evidencia/`. |
| H3.S1.M3 | recarga H7.S2.M4: capturas desde la app en TEST (iPhone/TestFlight: Pablo en persona) | queda como está | — | HECHO · 2026-12-10: capturas desde la app contra TEST en el simulador del iPhone 17 (D38), miradas. `docs/trabajo/2026-10-24-recarga-simulada-hexagonal/evidencia/H7S2M4-app-en-TEST-simulador.txt` |
| H3.S1.M4 | cierre-tanda2 H1.S1.M2–M5: recuento con `plan_status.py` | números reales | `python3 .claude/hooks/plan_status.py --path <PLAN>` | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Sin Flutter en este entorno | H7.S2.M3 no corre `flutter test` | declarar BLOQUEADO con simulación (regla 65) |
| Cambio de contrato 3.0.0 del cuerpo de CU-72 | rompe consumidores | agregar operación nueva y no quitar la vieja |
