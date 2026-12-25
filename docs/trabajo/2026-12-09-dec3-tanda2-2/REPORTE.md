# Reporte — dec3-tanda2-2: cierre de las 8 filas que dejó abiertas tanda2

> **AVANCE: 6 / 8 — 75,0 %.** Las otras 2 (H1.S1.M4 y H1.S1.M7) quedan BLOQUEADAS por productores que no existen, verificadas solo contra un doble de tres niveles (regla 65): no son HECHO.

- Fecha: 2026-12-09 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec3-tanda2-2-20261209`
- Peldaño de evidencia alcanzado: `TESTED` en las seis filas cerradas con Postgres real (testcontainers y psql); `VERIFIED_FUNCTIONAL_ONLY` no aplica (sin cambio visual). Las dos bloqueadas: `TESTED` contra un doble.
- Nota de entorno: las filas de «recorrido en TEST» se verificaron en stack local (Postgres 16 real); el recorrido en TEST lo hace el orquestador desde la Mac.

## Completado
| ID | Fila original | Qué se logró | Comando | Resultado |
|---|---|---|---|---|
| H1.S1.M1 | l4l6 H2.S1.M4 | App sin subasta: `dart analyze --fatal-infos` limpio, `test:front` 1457 pruebas, simulado 554/554 | `evidencia/M1-*.txt` | PASS |
| H1.S1.M2 | l2 H1.S1.M2 (D12, D27, #805) | Tablas de subastas fuera del modelo; contract aborta con 1 fila viva (exit 3) y las borra vacías; generadores sin diff | `evidencia/M2-*.txt` | PASS |
| H1.S1.M3 | l2 H1.S2.M4 (D27) | Cobertura manual retirada del contrato; garantía test 69/0 y webTest 65/0 | `evidencia/M3-garantia-tests.txt` | PASS |
| H1.S1.M5 | l1 H1.S1.M5 | `ENTREGA_EJECUTAR` retirado del recaudo; matriz negativa 403; adaptadores de entregas y garantía usan identidad de servicio | `evidencia/M5-aportes-webtest.txt` | PASS |
| H1.S1.M6 | l1 H1.S1.M13 | `webhook_pasarela` e `historial_estado_webhook` append-only; `svc_aportes` UPDATE/DELETE → permission denied; resultado del aviso al historial | `evidencia/M13-psql-sellado.txt`, `M13-aportes-suites.txt` | PASS |
| H1.S1.M8 | l3l5 H1.S2.M10 | Impresión y clic únicos por clave de idempotencia (R-PUB-15/16); el encabezado `Idempotency-Key` se descartaba y un reintento cobraba dos veces | `evidencia/M8-*.txt` | PASS |

## A medias
### H1.S1.M4 — l2 H1.S2.M7 (cifras de disolución de sus dueños) — BLOQUEADO
- Qué anda: `CU67DisolverConCifrasDeSusDuenos` + puerto `CifrasDeLosDuenos`; contra un doble, tres niveles (correcto, límite, inválido): 3/0 con Postgres real (`DisolucionConCifrasDeDuenosResilienciaTest`), CU67 sin regresión.
- Qué no anda: no existen los endpoints de aportes, entregas ni del mayor; en producción la clase responde 503 siempre. El controlador sigue tomando las cifras del cuerpo (ningún cliente del monorepo lo llama).
- Qué falta exactamente: lecturas de servicio en los tres dueños con prueba de contrato; adaptadores con credencial de servicio y circuito; quitar las cifras del cuerpo (contrato 3.0.0); prueba con cada dueño apagado.
- Dónde quedó: `servicios/garantia`, compila, suites en verde.

### H1.S1.M7 — l3l5 H1.S2.M6 (sello desde el mayor) — BLOQUEADO
- Qué anda: `CU72SellarDesdeElMayor` + puerto `HechosDelMayor`; tres niveles contra un doble (`SelloDesdeElMayorResilienciaTest` 3/0), CU72 sin regresión.
- Qué no anda: falta el endpoint F4.L5.M52 de nucleo-financiero; adaptador real, disparo programado y cambio del cuerpo de CU-72.
- Qué falta exactamente: ese endpoint con su prueba de contrato, luego el adaptador, el trabajo programado y la prueba con nucleo-financiero apagado.
- Dónde quedó: `servicios/transparencia`, compila, suites en verde.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| l1 H1.S1.M16 (nueva) | TODO | Partición mensual de `webhook_pasarela` + `webhook_clave` + purga a 24 meses (Opción A); antes de que el primer aviso cumpla 24 meses |
| l3l5 H1.S2.M12 (nueva) | BLOQUEADO (DECISION_REQUIRED) | Pablo: quién actúa por un anunciante (propiedad de la cuenta) |

## Evidencia
Todo en [`evidencia/`](./evidencia/): `M1-*` (Flutter, simulado), `M2-*` (contract, generadores), `M3`, `M5`, `M6`, `M7`, `M8-*`, `M13-*`, `gates-finales.txt` (spotlessCheck + test/webTest/integrationTest/testBarrido de aportes, publicidad, garantía y transparencia: BUILD SUCCESSFUL).

## No cubierto
- DROP real de las cuatro tablas en TEST (conteo previo, respaldo): lo hace el orquestador desde la Mac.
- Credenciales de servicio cargadas en TEST para el recaudo (M5): verificado por contrato y adaptadores, no en TEST.
- Dobles de M4/M7: no sustituyen la integración con los productores.
- Prueba visual: no aplica; la verificación de Flutter es de código, sin capturas.
- Backfill/retención de `webhook_pasarela` con datos vivos de TEST: no probado (filas viejas cubiertas con una simulación en psql).

## Desvíos del plan
- Dos filas se separaron en una fila cerrada y una nueva (M13 → M16; M10 → M12) en vez de forzar HECHO.
- Dos fallos del gate de criterios y de los corredores (nombres `CU*Test`) se resolvieron renombrando mis tres clases nuevas, sin tocar tests existentes. Se actualizaron los tests de `CU100*`/fixtura para seguir el sellado (leen el resultado del historial; limpian con la barrera de prueba abierta); el contenido de sus aserciones se mantiene.

## Riesgos residuales
- `webhook_pasarela` conserva las columnas mutables como obsoletas (contraer después); los lectores caen a la fila para las filas viejas.
- Sin partición todavía, no hay forma de purgar sin DELETE: plazo 24 meses.
- `CU72SellarDesdeElMayor` y `CU67DisolverConCifrasDeSusDuenos` son código sin adaptador real hasta que existan los productores.

## Decisiones y ambigüedades
- D12/D27 (subastas), D25 (organizador), D28 (cobrarAporte 410): citadas en las filas.
- **Opción A de la propuesta de partición del webhook** tomada como recomendada sin respuesta de Pablo; solo se aplicó el sellado, no la partición. Confirmar con Pablo.
- **Idempotencia de publicidad por clave de encabezado**, sin imponer «un clic por impresión» (no hay decisión de negocio): confirmar con Pablo si se quiere esa regla.
- **`politica_cobertura`**: D27 no nombra su DROP; no era parte del CA de l2 H1.S2.M4 y se dejó intacta (la usa `fondo_garantia.politica_cobertura_id`). Confirmar con Pablo.
- **Propiedad de la cuenta publicitaria**: no existe actor anunciante; a decidir por Pablo (l3l5 H1.S2.M12).
- CA original «410» de las filas de cobertura y app → hoy 404 porque las operaciones ya no existen (D27, D12).
