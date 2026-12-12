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
| H1.S1.M4 | H6.S3.M8 rendimiento gama media | captura overlay en Android | — | A MEDIAS · re-triage 2026-12-11 (dec11 lote13), hardware físico: 1) Qué anda: el analizador del informe de cuadros contra un doble (`python3 scripts/analizar_informe_de_cuadros.py --self-test`: correcto 1 · límite 3 · inválido 7) y `apps/movil/test/rendimiento/informe_de_cuadros_doble_test.dart`; además la app web corre completa contra el stack local, pero Chromium sobre CPU de servidor no mide cuadros de un Android gama media. 2) Qué no anda: no hay medición real de p95 de cuadros en un dispositivo. 3) Qué falta exactamente: en un Android gama media con la app en modo profile correr `flutter drive --profile -t integration_test/h6_s3_m8_profile_test.dart --driver=test_driver/h6_s3_m8_profile_test.dart -d <id>` y pasar el informe por `python3 scripts/analizar_informe_de_cuadros.py <informe>` (umbral 16 ms, supuesto a confirmar con Pablo). 4) Dónde quedó: rama `claude/dec11-lote13-20261210`, sin cambios de código; el analizador y los tests existen y compilan. |
| H1.S1.M5 | H2.S2.M2 recorrido backoffice | 3 viewports × 2 temas | — | HECHO · 2026-12-10 (orquestador, en vivo contra TEST): espejo de recorrido-real-local H2.S2.M2 (y portar-atlas H1.S1.M4, ya cerrada); evidencia en ese plan. |
| H1.S1.M6 | H3.S3.M1 resto de campaña | `kyc` + almacén | — | HECHO — 2026-12-10 (dec11-lote10): espejo de dec3-atlas-campania H3.S3.M1, que queda HECHO con `kyc` y el almacén vivos; evidencia en `docs/trabajo/2026-12-10-dec11-lote10/evidencia/` (campaña, `h7s1m3-salida.txt`, `H3S3M1-clasificacion.md`). |
| H1.S1.M7 | REPORTE, PR a dev | PR abierto | `gh api` | HECHO |
