# Plan — Regresión de dev tras #613 y #609

- Fecha: 2026-12-05 · Repos afectados: PasanakuBackend (solo docs/trabajo/2026-12-05-regresion-dev/) · Predecesor: ninguno
- Base verificada: `origin/dev` @ `8a2643b8bf4d44d61c12c5904113a8b6d9a4ffe3` (merge de #609, contiene #613)
- Resultado observable: el equipo lee en `REPORTE.md` qué etapas de regresión de dev pasan o fallan tras #613 (marketplace Ola 1) y #609 (AML → `cumplimiento`), con cada rojo clasificado (regla 80.4).
- Kill-test: correr `sql/aplicar.sql` sobre un PostgreSQL 16 vacío; si falla, dev no está sano.

## Alcance
- IN: ejecutar y registrar etapas 1–6; escribir PLAN/REPORTE/evidencia; rama `claude/regresion-dev-20261205`; PR a `dev`.
- OUT: cualquier cambio de código de producto, tests, esquema o generadores. `gradlew.bat` (solo EOL). CU10ServidorRealTest (lo arregla otra sesión en `claude/ci-cu10-intermitente`; solo se registra).
- Ambigüedades: ninguna registrada al abrir.

## H1 — Regresión de dev documentada
**CA:** Dado `origin/dev` @ 8a2643b8b, cuando se corren las 6 etapas en serie, entonces el REPORTE lista etapa → comando → resultado y cada rojo con su clase y dos reproducciones.
**DoD:** salidas literales en `evidencia/`, REPORTE.md con AVANCE en la primera línea, PR abierto.
**Estado:** EN CURSO

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Esquema desde cero en PG16 + semillas + dev | aplicar/sembrar/sembrar_dev terminan con exit 0 | `psql -v ON_ERROR_STOP=1 -f sql/aplicar.sql` … → exit 0 | HECHO (evidencia 01–06) |
| H1.S1.M2 | Segunda corrida aplicar + semillas (idempotencia) | exit 0 y conteos iguales antes/después | conteo de filas por tabla antes/después → diff vacío | HECHO (evidencia 01–06) |
| H1.S2.M1 | Generadores sin deriva | `git status --porcelain` vacío tras los 3 generadores | `python3 scripts/generar_ddl.py; …; git status --porcelain` → vacío | HECHO (evidencia 07) |
| H1.S3.M1 | Gates fuera de :test | testBarrido, verificar_criterios, verificar_boveda, verificar_pruebas_web exit 0 | comandos de ci.yml → exit 0 | HECHO (evidencia 08–09) |
| H1.S4.M1 | test/webTest/integrationTest por servicio, uno a la vez | cada servicio exit 0 | `./gradlew :servicios:<s>:test webTest integrationTest` | HECHO (evidencia 12) |
| H1.S5.M1 | Angular backoffice: yarn install/lint/test | exit 0 | `yarn install && yarn lint && yarn test` | HECHO (evidencia 10, 11, 13, 13b) |
| H1.S6.M1 | Flutter analyze/test en apps/movil y packages | exit 0 (si Flutter instalable) | `flutter analyze; flutter test` | TODO |
| H1.S7.M1 | REPORTE.md + PR a dev | PR abierto no draft | `gh api repos/.../pulls` → número | TODO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Flutter no instalable por red | etapa 6 BLOQUEADA | registrar ENVIRONMENT con evidencia |
| Tests intermitentes (CU10ServidorRealTest) | falso rojo/verde | reproducir dos veces; no marcar verde |
| Recursos (4 CPU / 15 GB) | timeouts espurios | servicios en serie, uno a la vez |
