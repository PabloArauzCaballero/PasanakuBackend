# Plan — dec7 tanda2-b: filas abiertas de L4L6, cierre, impl4 y dec4-recarga

- Fecha: 2026-12-10 · Repos afectados: PasanakuBackend · Predecesor: 2026-12-10-dec6-tanda2-b
- Resultado observable: las fichas del resto del anexo L4 que se pueden cerrar solas (M13 login, M14, M20, M22) tienen código y prueba contra Postgres real, con kill-test.
- Kill-test: quitar el cambio de cada ficha y ver su prueba en rojo.

## Alcance
- IN: servicios/identidad, servicios/kyc, servicios/nucleo-financiero (trigger de encaje vía docs/Restricciones.md), criterios de la bóveda, planes tanda2.
- OUT: M04/M08/M09/M10/M11/M15–M17/M19/M21/M23/M24 de L4; L6 M05–M11 (Java y Playwright); productores reales de cifras de disolución; iPhone.
- Ambigüedades registradas: ver REPORTE.md.
- Desvío: este PLAN se escribió DESPUÉS del código (el hook plan_gate no estaba activo en el entorno remoto); queda declarado.

## H1 — Fichas de L4 cerrables sin decisión ajena
**CA:** Dado cada ficha, cuando se ejerce su camino real, entonces se comporta como el anexo pide y su kill-test falla sin el cambio.
**DoD:** pruebas dirigidas verdes + `testBarrido` + `verificar_criterios.py` + generadores sin diff.
**Estado:** A MEDIAS

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | F1.L4.M13 (login): hash señuelo | usuario inexistente paga el mismo Argon2 | `CU04SinEnumeracionTest` 3/0 | HECHO |
| H1.S1.M2 | F1.L4.M14: tope sin carrera + último administrador serializado | 12 hilos → 1 bloqueo; la 2.ª comprobación espera | `CU04ConcurrenciaTest`, `CU08ContinuidadConcurrenteTest` | HECHO |
| H1.S1.M3 | F1.L4.M20: evidencia inmutable tras la decisión | APROBADA/RECHAZADA/VENCIDA rechazan las 5 caras | `CUEvidenciaInmutableTest` | HECHO |
| H1.S1.M4 | F1.L4.M22: encaje por moneda y solo alta/AUTORIZADA | EN_PROCESO→PAGADA con encaje roto se acepta | `CU11EncajePorMonedaYTransicionTest` 3/0 | HECHO |
| H1.S1.M5 | Gates, merge con dev, PR | testBarrido, criterios, generadores | ver REPORTE | HECHO |
| H1.S1.M6 | dec4 H2.S1.M1 (cifras de disolución) | decisión registrada e implementada | — | HECHO · dec8 decA 2026-12-10 · decisión de Pablo 2026-12-10 CONFIRMADA (D23 recibido = entrega neta; D24 aportado sin recargos ni cobertura del fondo; masa = suma desde el mayor; aportado − recibido por cupo, sin prelación). Implementado en los tres productores con pacto aditivo v1 (aportes `consultarAportadoPorParticipante`, entregas `consultarRecibidoPorParticipante`, nucleo-financiero `consultarMasaDelGrupo`, solo SERVICIO_GARANTIA) y consumido por `CifrasDeLosDuenosPorHttp` (garantía; circuito por dueño, falla cerrado) en `CU67DisolverConCifrasDeSusDuenos`. DoD ejecutado: pruebas de productor contra PostgreSQL real (`CU67AportadoDelGrupoTest` 4/0, `CU67RecibidoDelGrupoTest` 4/0, `MasaDelGrupoRepositorioTest` 4/0) y de pacto (5/0 ×3), consumidor `CifrasDeLosDuenosPorHttpTest` 7/0, disolución con cifras reales `DisolucionConCifrasRealesResilienciaTest` 4/0 (correcto, idempotencia mismo id, masa insuficiente, cada dueño caído), regresión de garantía/aportes/entregas en verde; evidencia y 91.6 en docs/trabajo/2026-12-10-dec8-decA/REPORTE.md. Declarado sin cubrir: mapeo contable A5 de POZO_GRUPO, y el controlador iniciarDisolucion sigue aceptando cifras en el cuerpo (contrato 3.0.0 aparte). |
