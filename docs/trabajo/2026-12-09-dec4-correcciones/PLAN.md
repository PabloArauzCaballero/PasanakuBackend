# Plan — Correcciones abiertas, cuarta ronda (rama dec4-correcciones)

- Fecha: 2026-12-09 · Repo: monorepo · Predecesores: `2026-12-09-dec3-correcciones-a`, `2026-12-09-dec3-correcciones-c`, `2026-11-21-plan-correcciones`
- Resultado observable: las filas abiertas de H0–H2 del plan de correcciones quedan HECHO con DoD, o con su estado real y las cuatro respuestas.
- Kill-test: `python3 scripts/verificar_matriz_negativa.py` sigue reportando 117 huecos y el stack local no levanta con minio.

## Alcance
- IN: H0.S1.M2 (stack local), H1.S2.M3 (matriz negativa: huecos), H1.S2.M2, H2.S1.M6 (organizador, D25), H2.S1.M3/M5/M8/M9 en lo que no dependa de H3.S3.M4 ni de Pablo; filas A MEDIAS de dec3-correcciones-a y -c.
- OUT: H3.S8.M7 (Cumplimiento), `DROP COLUMN`/`CONTRAER_*` en TEST/producción (Pablo, 97.3.6), consulta de asientos 9.x en TEST, H3 en general (sesión b).
- Ambigüedades: CU-93 y destino de `publicidad` (D25 no lo dice): supuesto recomendado = se retira lo que exige organizador habilitado y se conserva lo que sirve al creador del grupo; confirmar con Pablo.

## H1 — Cierres de esta sesión
**CA:** cada fila tomada queda HECHO con salida literal o A MEDIAS con qué anda / qué no / qué falta / dónde quedó.
**DoD:** `python3 .claude/hooks/plan_status.py --path docs/trabajo/2026-12-09-dec4-correcciones/PLAN.md`
**Estado:** TODO

### H1.S1 — Filas
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | H0.S1.M2: stack local sin minio de quay.io (imagen de mirror) | `docker compose ps` con los servicios sanos | `docker compose up -d` + readiness | DESCARTADO: H0.S1.M2 ya está HECHO en dec3-correcciones-c (17 readiness UP); minio no se trae de quay.io ni del mirror desde este sandbox (EXTERNAL, `evidencia/h1s1m1-minio.txt`); no se cambia el compose de producción por una limitación del sandbox |
| H1.S1.M2 | H1.S2.M3: pruebas BOLA de los huecos de `garantia`, `entregas`, `aportes` (dinero primero) | cada endpoint con `{id}` ajeno responde 403/404 | `./gradlew :servicios:garantia:webTest` + `verificar_matriz_negativa.py` baja | TODO |
| H1.S1.M3 | H1.S2.M3: huecos de `grupos`, `kyc`, `inversiones`, `nucleo-financiero`, `cumplimiento` | ídem | webTest por servicio + verificador | TODO |
| H1.S1.M4 | H1.S2.M3: huecos restantes y `--bajar-tope` | tope baja con cada lote | `verificar_matriz_negativa.py --bajar-tope` | TODO |
| H1.S1.M5 | H2.S1.M6 (D25): contrato `organizador` sin CU-90/91/92 y retiro del consumo en `publicidad` | los endpoints retirados responden 410 y nada los consume | `organizador`/`publicidad` test + webTest | TODO |
| H1.S1.M6 | H1.S2.M2: datos de negocio del cliente en `garantia` leídos de su dueño (doble en tres niveles) | `diasMora`/`montoInvolucrado` ya no vienen del cliente | webTest `garantia` | TODO |
| H1.S1.M7 | Merge de `origin/dev`, gates y reporte | gates sin diff | `verificar_criterios.py`, generadores, `spotlessApply testBarrido` | TODO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| H2.S1.M8/M9 dependen de H3.S3.M4 (sesión b) | no se pueden cerrar sin romper el recargo por mora | se declaran A MEDIAS/TODO con el contrato simulado (regla 65) |
| Gradle sin red | no compila | probar `--offline` y caché |
