# Plan — E3 · La planilla del catálogo se puede usar

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend (publicidad, portal) · Predecesor: la pasada de E9 con servicios reales
- Resultado observable: un negocio baja la plantilla, la completa y la importa; si no entra en su paquete, lo sabe al cargarla.
- Kill-test: armar la planilla siguiendo la ayuda de la pantalla y que se rechace.

## Alcance
- IN: ayuda y plantilla en la pantalla, ZIP obligatorio (el servidor siempre lo exigió), tope y categorías del paquete, CSV
  con punto y coma.
- IN, sumado tras la segunda pasada de E9: centavos y coma decimal en el CSV, aviso de codificación, título mínimo.
- OUT: separadores de miles, leer un CSV que no sea UTF-8, productos sin imagen por planilla.
- Ambigüedades registradas: la ficha CU-144 exige imagen por fila y la pantalla la daba por opcional; se siguió la ficha.

## H1 — Importar sin adivinar
**CA:** Dada la plantilla bajada de la pantalla, cuando el negocio la completa y la sube, entonces ve sus filas o por qué no entran. **DoD:** los comandos de la tabla. **Estado:** HECHO

### H1.S1 — Servidor y portal
**CA:** ver H1. **DoD:** los comandos de la tabla. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | El paquete se consulta al cargar y al confirmar | 409 `AP-CU175-05` o `06`, sin guardar nada; si se llenó antes de confirmar, no crea nada | `integrationTest --tests '*TopeDelPaquete*'` → verde | HECHO |
| H1.S1.M2 | Se lee el CSV con punto y coma | una coma dentro del texto no separa | `test --tests '*LectorDePlanilla*'` → verde | HECHO |
| H1.S1.M3 | La pantalla ofrece la plantilla, lista las columnas en su orden y pide el ZIP | mismo orden que el servidor | `yarn test vista-de-importacion` → verde | HECHO |
| H1.S1.M4 | Se ve bien en tres anchos y dos temas | capturas miradas | `test:e2e` del portal → verde | HECHO |
| H1.S1.M5 | Recorrido real: bajar, completar, subir y confirmar | productos creados | recorrido con servicios reales → verde | HECHO |
| H1.S1.M6 | El precio que guarda una planilla en CSV se lee | 45.5, 1240 y 45,5 entran; «1.240» y «1.240,00» se marcan | `test --tests '*LectorDePlanilla*'` → verde | HECHO |
| H1.S1.M7 | Un CSV que no es UTF-8 dice cómo guardarlo | no habla de encabezados | `yarn test vista-de-importacion` → verde | HECHO |
| H1.S1.M8 | El título lleva 3 letras como mínimo, como en el alta de a uno | «Va» se marca | `test --tests '*ValidadorDeFila*'` → verde | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| El paquete cambia entre la vista previa y la confirmación | productos de más | se vuelve a preguntar en la transacción que crea |
