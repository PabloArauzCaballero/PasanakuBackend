> **AVANCE: 5 / 6 — 83,3 %.** (H2.S1.M1 A MEDIAS: la firma exacta del intermitente CU11 no se reprodujo)

# Reporte — Intermitentes CU-64 y CU-11

- Fecha: 2026-12-07 · Plan: [PLAN.md](./PLAN.md) · Rama: claude/intermitentes-cu64-cu11 (desde origin/dev 93d52a905)
- Peldaño de evidencia alcanzado: CU-64 `TESTED` (integración real contra Postgres, 370/0; sin servicio HTTP levantado). CU-11 `TESTED` (sin cambio de código; 104 y 642 pruebas verdes).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Rojo reproducido (AP-CU64-06 en el reintento) y causa: titular evaluado antes que la respuesta idempotente | `:servicios:grupos:integrationTest --tests *CU64TitularYAcuerdoTest` | FALLO esperado, `evidencia/cu64-rojo.xml`, `cu64-causa.txt` |
| H1.S1.M2 | Reintento del mismo acuerdo devuelve el mismo traspaso (solo al saliente); carrera x100 | idem | 110 tests, 0 fallos, `cu64-verde.xml` |
| H1.S1.M3 | integrationTest completo de grupos | `./gradlew :servicios:grupos:integrationTest --rerun-tasks` | 370 tests, 0 fallos, rc=0 |
| H2.S1.M2 | corteAntesDeLlegar x100 (1 CPU) sin fallos; sin cambios de código (ya corregido por a80f53c7b) | `taskset -c 0 ./gradlew ... CU11ServidorRealTest` con x100 temporal | 104 tests, 0 fallos |
| H2.S1.M3 | integrationTest completo de nucleo-financiero | `./gradlew :servicios:nucleo-financiero:integrationTest --rerun-tasks` | 642 tests, 0 fallos, rc=0 |

## A medias
### H2.S1.M1 — Reproducir CU11
- Qué anda: causa documentada y cubierta por a80f53c7b; kill-test temporal sin `Connection: close` + cierre demorado da 20/20 rojos (otra firma: `expected 1 but was 0`).
- Qué no anda: la firma `header parser received no bytes` no se reprodujo ni antes ni después (0/100 sobre dev).
- Qué falta exactamente: observar el mensaje exacto, solo posible con el arnés anterior a a80f53c7b; si reaparece en CI sobre dev, abrir caso nuevo.
- Dónde quedó: sin cambios de código; evidencia en `cu11-causa.txt`.

## Pendiente
Ninguna.

## Evidencia
Ver `evidencia/`: cu64-causa.txt, cu64-rojo.xml, cu64-verde.xml, cu64-integrationTest.txt, cu11-causa.txt, cu11-verde-x100*.xml, cu11-rojo-sin-connection-close-con-cierre-demorado.xml, cu11-integrationTest.txt.

## No cubierto
- CU-64: la carrera real x100 no reproducía el rojo con el código anterior en esta máquina; el rojo es el determinista. No se probó por HTTP ni con dos servicios (el cambio no cruza servicios; no toca importes ni esquema: sin DDL, sin deriva que verificar).
- Suite de regresión de otros servicios; front.

## Desvíos del plan
CU-11: el plan preveía arreglar; la causa ya estaba arreglada en dev (a80f53c7b). No se agregó nada.

## Riesgos residuales
Los dos tests de CU-64 que fijaban AP-CU64-06 (`mismoAcuerdoEnParalelo`, `mismoAcuerdoLlegaDespues`) cambian al contrato pedido; el commit a7b984244 los había relajado como TEST_BUG.

## Decisiones y ambigüedades
- Se priorizó el encargo (mismo traspaso o AP-CU64-05, nunca 06) sobre a7b984244. Confirmar con grupos (CU-64). Seguridad: el reintento solo lo recibe quien fue el saliente (negativo probado: otro participante recibe 06).
- Las filas H3.S3.M6 y H3.S3.M9 del PLAN de mvp-ciclo-central no se editaron; quedan para cerrarse citando este reporte.
