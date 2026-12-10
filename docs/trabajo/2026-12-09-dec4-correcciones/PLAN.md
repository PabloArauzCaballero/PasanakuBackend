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
**Estado:** A MEDIAS

### H1.S1 — Filas
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | H0.S1.M2: stack local sin minio de quay.io (imagen de mirror) | `docker compose ps` con los servicios sanos | `docker compose up -d` + readiness | DESCARTADO: duplicada de lo cerrado en dec3-correcciones-c (stack local, 17 readiness UP); minio no se trae de quay.io ni del mirror desde este sandbox (EXTERNAL, `evidencia/h1s1m1-minio.txt`); no se cambia el compose de producción por una limitación del sandbox |
| H1.S1.M2 | H1.S2.M3: pruebas BOLA de los huecos de `garantia`, `entregas`, `aportes` (dinero primero) | cada endpoint con `{id}` ajeno responde 403/404 | `./gradlew :servicios:garantia:webTest` + `verificar_matriz_negativa.py` baja | HECHO · dec8-lote3 2026-12-10: `verificar_matriz_negativa.py`: `garantia`, `entregas` y `aportes` en 0 huecos (15, 12 y 19 endpoints con prueba o retirada declarada); `levantarRestriccion` ya exige `COBRANZA_GESTIONAR` (CobranzaController:80, decision del propio codigo), `devolverFondo`/`cobroDeCuotaRetirado` son 410 incondicional y `pagarCuotaConSaldo` esta cubierta por `PagoConSaldoWebTest`; `:servicios:garantia:webTest` 78/0, `entregas:webTest` 117/0, `aportes:webTest` 129/0 (`2026-12-10-dec8-lote3/evidencia/webtest-conteo.txt`, `matriz-negativa.txt`). Supuesto a confirmar con Pablo: que `levantarRestriccion` lo levanta Riesgos/cobranza y no el administrador del grupo |
| H1.S1.M3 | H1.S2.M3: huecos de `grupos`, `kyc`, `inversiones`, `nucleo-financiero`, `cumplimiento` | ídem | webTest por servicio + verificador | TODO: no se empezó (`grupos` 9, `identidad` 13, `inversiones` 2, `nucleo-financiero` 2, `cumplimiento` 5, `kyc` 1). Cada hueco exige leer su caso de uso y decidir si el control existe; no se declaran cubiertos sin eso |
| H1.S1.M4 | H1.S2.M3: huecos restantes y `--bajar-tope` | tope baja con cada lote | `verificar_matriz_negativa.py --bajar-tope` | HECHO · **2026-12-10 (dec9-lote6):** los 104 huecos de esa tanda ya estan cerrados: `python3 scripts/verificar_matriz_negativa.py` → TOTAL con=303 huecos=0 (con las pruebas reales de organizador `AdministradorDelGrupoTest` 6/6 + `TareaAjenaWebTest` 3/3 + `AdministracionPorHttpTest` 5/5 y publicidad `VerificacionDeSocioWebTest` 3/3); `--bajar-tope` dejo `docs/auditoria-produccion/matriz-negativa-tope.json` en 0 para todos los servicios. Evidencia: `docs/trabajo/2026-12-10-dec9-lote6/evidencia/H1S1M9-organizador-bola.txt` |
| H1.S1.M5 | H2.S1.M6 (D25): contrato `organizador` sin CU-90/91/92 y retiro del consumo en `publicidad` | los endpoints retirados responden 410 y nada los consume | `organizador`/`publicidad` test + webTest | HECHO (dec8 decB 2026-12-10). Decision A de Pablo (D25, confirmada 2026-12-10): CU-93 se CONSERVA (regla 91.4.3); CU-90/91/92 se retiran con 410 en el contrato `organizador` 2.1.0 (17 operaciones, AP-CU90-08/AP-CU91-07/AP-CU92-06, sin efecto ni lectura, con el permiso que tenian: 401/403/410); `publicidad` 1.6.0 dejo de consumir `consultarEstadoDeOrganizador` y se borraron `Organizadores`, `OrganizadoresPorHttp` y su doble. DoD: `organizador:test` 15/0, `:webTest` 63/0 (OrganizadorFueraDelContratoWebTest: 17x410 con codigo + 17x401 + 17x403 + CU-93 intacto), `:integrationTest` 53/0; `publicidad:test` 103/0, `:webTest` 141/0, `:integrationTest` 228/0 (docs/trabajo/2026-12-10-dec8-decB/evidencia/h1s1m5-*.txt, h1s1m5-nada-consume.txt). Quedo sin consumidor la operacion `consultarEstadoDeOrganizador` (se conserva en el contrato; retirarla es otra decision). Historial: BLOQUEADO: DECISION_REQUIRED (producto, no de ejecución). D25 retira postulación, habilitación, contrato y evaluación (CU-90/91/92) pero no dice qué pasa con CU-93 (sanción y apelación: la regla 91.4.3 exige que la ruta de apelación exista) ni con `publicidad`, que consume `consultarEstadoDeOrganiza… |
| H1.S1.M6 | H1.S2.M2: datos de negocio del cliente en `garantia` leídos de su dueño (doble en tres niveles) | `diasMora`/`montoInvolucrado` ya no vienen del cliente | webTest `garantia` | TODO: no se empezó. `diasMora`/`montoInvolucrado`/posiciones y `deducciones` se leen de aportes y del mayor, que construyen H3.S2/H3.S3 (sesión b); la deducción es D23 |
| H1.S1.M7 | Merge de `origin/dev`, gates y reporte | gates sin diff | `verificar_criterios.py`, generadores, `spotlessApply testBarrido` | HECHO (`evidencia/gates-post-merge.txt`, `evidencia/gates-java.txt`) |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Las filas 8 y 9 de H2.S1 dependen del recargo por mora de la sesión b | no se pueden cerrar sin romper el recargo por mora | se declaran A MEDIAS/TODO con el contrato simulado (regla 65) |
| Gradle sin red | no compila | probar `--offline` y caché |
