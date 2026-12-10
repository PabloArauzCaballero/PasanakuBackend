> **AVANCE: 5 / 6 — 83,3 %.** (microtareas HECHO / total de este plan; H1.S3.M1 queda A MEDIAS)

# Reporte — dec6-movil

- Fecha: 2026-12-10 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec6-movil-20261210` (desde `origin/dev`)
- Peldaño de evidencia alcanzado: backend de auditoría y de grupos **TESTED** (tests contra Postgres real) y tablero de sistemas **VERIFIED** contra Prometheus y Collector reales en local, con prueba visual inspeccionada; no es `REGRESSION_VERIFIED` (no se corrió la regresión completa del módulo), así que no se declara «cerrado».

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Decisión CU-69 + prueba (supuesto a confirmar con Pablo) | `./gradlew :servicios:grupos:cleanIntegrationTest :servicios:grupos:integrationTest --tests '*CU20LimiteDelPiloto*' --tests '*CU69IniciarGrupoTest'` | PASS, 3/3 y 6/6 (`evidencia/H1S1M1-cu69-pausa-tests.txt`) |
| H1.S2.M1 | Endpoints del tablero de sistemas contra Prometheus 2.55.1 + Collector 0.111.0 reales | `python3 evidencia/ensayo/h1s2m1_sistemas_real.py` | PASS: API = Prometheus directo; fuente caída → `fuenteDisponible=false`; participante 403; sin token 401 (`H1S2M1-*.txt`) |
| H1.S2.M2 | Corrección de la métrica HTTP (`_milliseconds`, sin ×1000) | `./gradlew :servicios:auditoria:cleanTest :servicios:auditoria:test` | PASS, `ConsultasDeTraficoTest` 3/3, `PrometheusDobleTest` 5/5, Arquitectura 5/5 |
| H1.S2.M3 | Pantalla = API = fuente, 3 viewports × 2 temas | `yarn playwright test -c playwright.real.config.ts tablero-sistemas` | 1 passed; 6 capturas inspeccionadas (`evidencia/tablero-sistemas/`) |
| H1.S4.M1 | H7.S2.M3 deja de figurar BLOQUEADO | lectura + `plan_status.py` | estado coherente |

Filas de los planes de origen cerradas: produccion-beta **H2.S1.M3**, recorridos **H2.S1.M2**. Reclasificada: recarga-simulada **H7.S2.M3** (BLOQUEADO → A MEDIAS).

## A medias
### H1.S3.M1 — campaña H5.S6.M1 y H6.S8.M1
- Qué anda: la última corrida (dec3) sin 5xx está documentada en los planes de origen.
- Qué no anda: los guiones `h2_*`/`h3_*` son anteriores a D25/D28/CU-22 (410) y dan 4xx clasificados como TEST_BUG.
- Qué falta exactamente: actualizarlos al contrato vigente y repetir con imágenes reconstruidas.
- Dónde quedó: sin cambios; no se reintentó por tiempo, y se prefirió cerrar el hallazgo de producto de auditoría.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| testflight H1.S3.M1, H1.S6.M3, H1.S8.M4 | A MEDIAS | iPhone de Pablo |
| face-id H1.S1.M4 | TODO | iPhone de Pablo |
| recarga H4.S3.M3 (noveno escenario EXCEDE_SALDO_MAXIMO) | BLOQUEADO | valor de «saldo máximo» y desenlace de negocio con fuente (regla 97.5.4); no se inventa |
| recarga H7.S2.M3 y H7.S2.M4 | A MEDIAS | Flutter + emulador/iPhone, stack con Kafka/MinIO/JWKS, o TEST |
| campania H5.S7.M1 (app en emulador), H5.S1.M1, H5.S4.M5 | BLOQUEADO | emulador; decisiones de permisos/modelo ya registradas en el plan de origen |

## Evidencia
Ver `evidencia/`: `H1S1M1-cu69-pausa-tests.txt`, `H1S2M1-sistemas-prometheus-real.txt`, `H1S2M1-sistemas-fuente-caida.txt`, `H1S2M2-consultas-trafico-tests.txt`, `tablero-sistemas/*.png`, `ensayo/` (config del Collector recortado, Prometheus local y script). Gates: `verificar_criterios.py` y `verificar_matriz_negativa.py` sin divergencias; `catalogo_de_datos.py --escribir` sin diff; `spotlessApply` sin cambios pendientes; `:servicios:auditoria:testBarrido` verde.

## No cubierto
- CU-69 vivo con tope 0 (no hay grupo sembrado al 75 %); reversa del pago en pausa.
- Collector completo (Tempo, Loki, filelog): se usó el pipeline de métricas recortado, declarado.
- Tarjetas de Tráfico y Latencia del tablero (origen `indicador_kpi`; el período por defecto no tiene datos).
- Regresión completa de `auditoria` y `grupos`; TEST/producción; iPhone y emulador.
- Un `increase` de Prometheus no cuenta la primera muestra de una serie nueva (p. ej. `/sesiones` 422 salió 0 la primera vez): comportamiento de Prometheus, no del código.

## Desvíos del plan
- Se agregaron H1.S2.M2 y H1.S2.M3 (el hallazgo de la métrica salió de la corrida real y la prueba visual lo exigía).
- Se creó un worktree (`/home/user/wt-movil`) porque el árbol principal tenía un cambio local de fin de línea en `gradlew.bat` que no era mío.
- Ramas `dec5-*`: solo `dec5-atlas` y `dec5-backoffice-cierres` ya estaban en `dev`; ninguna otra toca estos planes salvo `dec5-rediseno` (archivos de `apps/movil`, sin relación con estas filas) y no se mergeó.

## Riesgos residuales
- El supuesto de CU-69 (no frenar) puede no ser lo que Pablo quiere: si quiere frenar, es un tope nuevo.
- Antes de este cambio el tablero de sistemas mostraba vacío en cualquier despliegue real; si algún entorno fijó `aportaya.prometheus.metrica-http` a `_seconds`, el p95 saldrá sin escalar mal (ahora ya no se multiplica).

## Decisiones y ambigüedades
1. CU-69 no se frena con la pausa del piloto (D31 limita altas de persona y de grupo). A confirmar con **Pablo**.
2. La unidad de la métrica HTTP es milisegundos (verificado contra el pipeline real). A confirmar con quien opere la observabilidad en TEST/producción que el Collector desplegado es el mismo.
