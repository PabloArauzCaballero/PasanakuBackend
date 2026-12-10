# Plan — dec3-tanda2-2: cerrar las 8 filas que dejó abiertas tanda2

- Fecha: 2026-12-09 · Repos afectados: PasanakuBackend · Predecesor: 2026-12-09-dec3-tanda2
- Resultado observable: cada una de las 8 filas queda HECHO (DoD corrido, salida en evidencia/), DESCARTADO con su D, o BLOQUEADO con la simulación de tres niveles (regla 65).
- Kill-test: `python3 .claude/hooks/plan_status.py --path` de los cuatro planes sigue listando esas filas como A MEDIAS.

## Alcance
- IN: filas H1.S1.M5, H1.S1.M13 (l1); H1.S1.M2, H1.S2.M4, H1.S2.M7 (l2); H1.S2.M6, H1.S2.M10 (l3l5); H2.S1.M4 (l4l6).
- OUT: filas que exigen a Pablo en persona; DROP real en TEST.
- Ambigüedades: ver REPORTE.

## H1 — Cerrar las filas
**CA:** Dado el estado de dev, cuando se corre el DoD de cada fila, entonces queda HECHO/DESCARTADO/BLOQUEADO con evidencia.
**DoD:** plan_status de los cuatro planes sin las filas en A MEDIAS salvo DECISION_REQUIRED declaradas.
**Estado:** A MEDIAS

### H1.S1 — Las ocho filas
**CA:** cada fila con su estado final y evidencia.
**DoD:** `plan_status.py` de los cuatro planes.
**Estado:** A MEDIAS

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | l4l6 H2.S1.M4 app sin subasta | sin pantalla ni ruta de subasta | `flutter analyze`, `flutter test` | HECHO |
| H1.S1.M2 | l2 H1.S1.M2 tablas de subastas fuera (D27, #805) | tablas no existen en base nueva; contract aborta con filas | aplicar.sql + generadores sin diff | HECHO |
| H1.S1.M3 | l2 H1.S2.M4 cobertura manual 410 (D27) | 410 sin escritura | webTest garantía | HECHO |
| H1.S1.M4 | l2 H1.S2.M7 cifras de disolución/reemplazo de sus dueños | contrato simulado en 3 niveles | tests · dec4 2026-12-09 (revisado): DECISION_REQUIRED (decision de negocio). SIMULACION-65: aceptado|limite|invalido ya corridos contra el doble de dec3 (DisolucionConCifrasDeDuenosResilienciaTest 3/0). SIGUE BLOQUEADO, y ahora por una DEFINICION DE NEGOCIO, no por coordinacion. Los tres duenos podrian publicar sus lecturas con el molde del sello (pacto, SERVICIO_*, circuito), pero hacerlo exige decidir QUE CIFRA ES cada una y esa definicion no esta escrita: el CU-67 pide por cupo «lo aportado, lo cobrado, la deuda viva, los recargos y lo cubierto por el fondo» y un orden de prelacion (deudas propias, reposicion al fondo, costos, devolucion a quienes no cobraron a prorrata, remanente) mientras `CuadreDeDisolucion` calcula solo aportado − recibido; no esta dicho si «recibido» es la entrega neta o la bolsa bruta con sus deducciones (D23), si «aportado» incluye recargos y lo cubierto por el fondo (D24), ni si la «masa disponible» es el saldo de la billetera del grupo o una suma del mayor (regla 91.1.5). Inventar esas definiciones en un calculo de reparto viola 97.5.4/91.1. QUE LO DESTRABA: Contabilidad/Pablo fijan la definicion de las cuatro cifras y la prelacion; entonces: tres lecturas de servicio con su pacto (aportes, entregas, nucleo-financiero), adaptador `CifrasDeLosDuenosPorHttp` con credencial SERVICIO_GARANTIA y circuito (molde: `HechosDelMayorPorHttp`), quitar las cifras del cuerpo (contrato 3.0.0) y la prueba con cada dueno apagado. El doble de tres niveles (dec3) queda como esta | HECHO · dec8 decA 2026-12-10 · decisión de Pablo 2026-12-10 CONFIRMADA (D23 recibido = entrega neta; D24 aportado sin recargos ni cobertura del fondo; masa = suma desde el mayor; aportado − recibido por cupo, sin prelación). Implementado en los tres productores con pacto aditivo v1 (aportes `consultarAportadoPorParticipante`, entregas `consultarRecibidoPorParticipante`, nucleo-financiero `consultarMasaDelGrupo`, solo SERVICIO_GARANTIA) y consumido por `CifrasDeLosDuenosPorHttp` (garantía; circuito por dueño, falla cerrado) en `CU67DisolverConCifrasDeSusDuenos`. DoD ejecutado: pruebas de productor contra PostgreSQL real (`CU67AportadoDelGrupoTest` 4/0, `CU67RecibidoDelGrupoTest` 4/0, `MasaDelGrupoRepositorioTest` 4/0) y de pacto (5/0 ×3), consumidor `CifrasDeLosDuenosPorHttpTest` 7/0, disolución con cifras reales `DisolucionConCifrasRealesResilienciaTest` 4/0 (correcto, idempotencia mismo id, masa insuficiente, cada dueño caído), regresión de garantía/aportes/entregas en verde; evidencia y 91.6 en docs/trabajo/2026-12-10-dec8-decA/REPORTE.md. Declarado sin cubrir: mapeo contable A5 de POZO_GRUPO, y el controlador iniciarDisolucion sigue aceptando cifras en el cuerpo (contrato 3.0.0 aparte). |
| H1.S1.M5 | l1 H1.S1.M5 BOLA aportes / recaudo | matriz negativa | webTest aportes | HECHO |
| H1.S1.M6 | l1 H1.S1.M13 webhook_pasarela particionada | partición por retención | aplicar.sql + deriva | HECHO |
| H1.S1.M7 | l3l5 H1.S2.M6 sello de cadena | hechos desde el mayor, 3 niveles | test transparencia · cierre dec4 2026-12-09: los productores y el adaptador real existen (l3l5 H1.S2.M6, evidencia en 2026-12-09-dec4-recarga-tanda2/evidencia/); ya no queda contra un doble | HECHO |
| H1.S1.M8 | l3l5 H1.S2.M10 publicidad | tope; resto DECISION_REQUIRED | CU113Test | HECHO |
