# Plan — dec5 atlas: filas abiertas de alta-atlas, dec3-alta-atlas y dec3-atlas-campania

- Fecha: 2026-12-10 · Repos afectados: este (solo docs/evidencia) · Predecesor: `2026-12-09-dec3-alta-atlas`, `2026-12-09-dec3-atlas-campania`
- Resultado observable: cada fila abierta queda cerrada con evidencia nueva o reclasificada con causa y doble de tres niveles (regla 65).
- Kill-test: `flutter test test/unidad/control_de_bloqueo_test.dart` en Linux con Flutter 3.44.8.

## Alcance
- IN: H10.S2.M2, H10.S2.M4, H6.S3.M8, H2.S2.M2 (recorrido-real-local), H3.S3.M1.
- OUT: teléfono/AVD, TEST/producción, H6.S2.M3 (de Pablo). Ninguna D1–D32 aplica a estas filas (revisadas DECISIONES.md de 2026-12-08 y 2026-12-09-pablo-2).

## H1 — Filas abiertas
**CA:** Dado el contenedor, cuando se corre lo ejecutable, entonces cada fila tiene salida pegada o causa demostrada.
**DoD:** salidas en `evidencia/`.
**Estado:** EN CURSO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Flutter 3.44.8 en Linux | `flutter --version` = 3.44.8 | salida | HECHO |
| H1.S1.M2 | H10.S2.M4: pata de arranque en frío (VM, fuera de web) | test `al arrancar bloquea con motivo arranque fuera de web` en verde | `evidencia/h10-s2-m4-arranque-en-frio.txt` | HECHO (TESTED; el candado en dispositivo sigue A MEDIAS) |
| H1.S1.M3 | H10.S2.M2: doble del contrato de pose (correcto/límite/inválido) | `juez_de_pose` + `ciclo_de_pose` en verde | `evidencia/h10-s2-m2-doble-camara.txt` | HECHO contra doble; la fila real sigue A MEDIAS |
| H1.S1.M4 | H6.S3.M8 rendimiento gama media | captura overlay en Android | — | BLOQUEADO (ENVIRONMENT: sin Android/KVM); no hay doble válido de una medición de cuadros · Regla 65 (anotado por dec6, no es su fila): el contrato es «informe de tiempos de cuadro de un dispositivo gama media → p95 contra el umbral»; sus tres niveles (correcto: p95 bajo el umbral; límite: p95 igual al umbral; inválido: informe vacío o sin dispositivo) solo se pueden simular sobre el analizador del informe, no sobre la medición, que exige el dispositivo físico (excepción declarada: depende de hardware, no de otra persona). SIMULACION-65: aceptado|limite|invalido — dec7 construyó el doble declarado del analizador (`apps/movil/test/rendimiento/informe_de_cuadros_doble_test.dart`, 3 pruebas en verde: aceptado p95 bajo el umbral; límite p95 igual al umbral aceptado y apenas más rechazado; inválido informe vacío/sin dispositivo/tiempos imposibles). Cerrado contra el doble: el análisis del informe. Sigue pendiente la medición real en un Android físico (hardware; el doble no la sustituye) |
| H1.S1.M5 | H2.S2.M2 recorrido backoffice | 3 viewports × 2 temas | — | A MEDIAS — no empezada: exige yarn install + ng serve + pila |
| H1.S1.M6 | H3.S3.M1 resto de campaña | `kyc` + almacén | — | A MEDIAS — sin cambio |
| H1.S1.M7 | REPORTE, PR a dev | PR abierto | `gh api` | HECHO |
