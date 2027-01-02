> **AVANCE: 9/10 — 90,0 %.**

# Plan — cierre de la admisión humana (observaciones de la revisión de #1314)

- Fecha: 2027-01-02 · Repo: PasanakuBackend · Predecesor: `2027-01-02-matriz-pila`
- Resultado observable: quien organiza ve un texto verdadero sobre la recomendación y puede reintentar sin trabarse.
- Kill-test: borrar `setLoResuelveElEquipo` y ver si la prueba web sigue en verde.
- Alcance: `grupos`, la tarjeta de solicitud de la app, el emulador y el reporte de la matriz. OUT: pantallas de correo.

## H1 — Cierre
**CA:** Dado un pedido con una recomendación ajena, cuando quien organiza lo abre, entonces no se le atribuye.
**DoD:** pruebas en Actions y CI del PR en verde. **Estado:** A MEDIAS

### H1.S1 — Observaciones
**CA:** cada una con su prueba o su propuesta. **DoD:** corridas citadas. **Estado:** A MEDIAS

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Prueba web con el interruptor en ambos valores y lectura en la app | sin `setLoResuelveElEquipo` da rojo | `webTest`, `flutter test` | HECHO |
| H1.S1.M2 | Ocultar por propuesta solo si decide el equipo | con `false` hay botones | prueba de widget | HECHO |
| H1.S1.M3 | Distinguir la recomendación propia | la ajena no se atribuye | `CU68PropuestaEnLaColaTest` y widget | HECHO |
| H1.S1.M4 | Clave de idempotencia por contenido y relectura | el botón contrario lleva otra clave | `recomendar_reintento_test` | HECHO |
| H1.S1.M5 | Historial de `grupos.yaml` | 4.3.0 y 4.4.0 | lectura y CI | HECHO |
| H1.S1.M6 | Goldens de la tarjeta, claro y oscuro | 6 imágenes generadas en Linux y miradas | corrida 53304337041 y 53305820674 | HECHO |
| H1.S1.M7 | Reporte de la matriz | rojos anotados y M4 cerrada | lectura | HECHO |
| H1.S1.M8 | Propuesta para `CU04SinEnumeracionTest` | sin cambiar la prueba | reporte de la matriz | HECHO |
| H1.S1.M9 | Recarga en revisión en el emulador | la pantalla real PASA | corrida 53304381364 | HECHO |
| H1.S1.M10 | PR a `dev` con la CI en verde | corrida del PR success | `gh run view` | A MEDIAS: termina después de este archivo |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| `flutter drive` no sale | el trabajo del emulador queda rojo aunque las pruebas pasen | se cita la línea de cada prueba |
