# Plan — Intermitentes CU-64 (grupos) y CU-11 (nucleo-financiero)

- Fecha: 2026-12-07 · Repos afectados: PasanakuBackend (servicios/grupos, servicios/nucleo-financiero, herramientas/proveedor_simulado) · Predecesor: [2026-12-01-mvp-ciclo-central](../2026-12-01-mvp-ciclo-central/PLAN.md) filas H3.S3.M6 y H3.S3.M9 (solo citadas, no editadas)
- Resultado observable: (1) el 2.º pedido de traspaso con el MISMO acuerdo responde siempre el mismo traspaso o AP-CU64-05, nunca AP-CU64-06; (2) `CU11ServidorRealTest.corteAntesDeLlegar` no falla con `header parser received no bytes`.
- Kill-test: repetir cada prueba >= 50 veces seguidas; una sola falla = no hecho.

## Alcance
- IN: servicios/grupos (CU64TraspasarCupo y sus pruebas), servicios/nucleo-financiero (arnés de pruebas ProveedorPythonLocal) y herramientas/proveedor_simulado si la causa esta ahi; esta carpeta.
- OUT: todo lo demas; PLAN de mvp-ciclo-central; sin reintentos ni timeouts mas largos (regla 80.5).
- Ambigüedades: el commit a7b984244 declaro TEST_BUG y relajo la asercion para aceptar AP-CU64-06. El encargo de esta tarea fija el contrato mas estricto (mismo traspaso o 05). Supuesto: manda el encargo; confirmar con grupos (CU-64).

## H1 — Reintento idempotente de CU-64 (grupos)
**CA:** Dado un traspaso ya hecho con un acuerdo, cuando quien lo pidio repite el pedido (o llega en paralelo), entonces recibe el mismo traspaso (o AP-CU64-05 si perdio la carrera), nunca AP-CU64-06, y queda 1 sola fila.
**DoD:** rojo reproducido antes; >= 50 repeticiones verdes despues; `:servicios:grupos:integrationTest` completo; salida en evidencia/.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Reproducir el rojo (06) con repeticion y demostrar la causa | 06 observado, causa citada con linea | salida en evidencia/cu64-rojo.txt | HECHO |
| H1.S1.M2 | Arreglar: respuesta idempotente antes de la verificacion de titular | 0 apariciones de 06 en N repeticiones | evidencia/cu64-verde.txt (>= 50) | HECHO |
| H1.S1.M3 | integrationTest completo de grupos | rc=0, 0 fallos | evidencia/cu64-integrationTest.txt | HECHO |

## H2 — Arnés del proveedor Python (nucleo-financiero)
**CA:** Dado el proveedor simulado tras un corte PERDER_ANTES, cuando el arnés llama a /control/*, entonces no falla con `header parser received no bytes`.
**DoD:** rojo reproducido antes (si se logra); >= 50 repeticiones verdes despues; `:servicios:nucleo-financiero:integrationTest` completo; salida en evidencia/.
**Estado:** A MEDIAS

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Reproducir y demostrar la causa (comparar con #629 / CU10) | error observado o A MEDIAS | evidencia/cu11-rojo.txt | HECHO (2026-12-08): firma exacta reproducida con kill-test, ver ../2026-12-08-cierre-cu11-intermitente/evidencia/causa.txt |
| H2.S1.M2 | Arreglar sin timeouts ni reintentos | 0 fallos en >= 50 | evidencia/cu11-verde.txt | HECHO |
| H2.S1.M3 | integrationTest completo de nucleo-financiero | rc=0 | evidencia/cu11-integrationTest.txt | HECHO |

## Riesgos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| No se reproduce el rojo | Sin demostracion de causa | A MEDIAS con las cuatro respuestas |
