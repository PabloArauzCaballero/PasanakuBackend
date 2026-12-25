# Reporte — Mergear lo pendiente y relanzar los planes recientes

> **AVANCE: 11 / 11 — 100 %.**

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: claude/nice-cerf-mgl6z8
- Peldaño de evidencia alcanzado: VERIFIED (los estados de los PRs se observaron en GitHub). Los trabajos repartidos siguen en `UNKNOWN` hasta que cada sesión reporte.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | #960 mergeado en dev (a8866b7aa). GitHub marcó como mergeados #941–#956 (sus heads están contenidos) | `gh api pulls/960/merge` | PASS: merged=true |
| H1.S1.M2 | #894 mergeado en dev (383b5cdbb); aportaba 1 commit (`BaseDelPactoRestriccionVigente.java`) | `gh api pulls/894/merge` | PASS |
| H1.S1.M3 | #860, #876, #879 cerrados con comentario: diff 0 archivos contra dev; los checks obligatorios nunca corrieron y no se pueden mergear. Ramas conservadas | `gh api compare dev...<head>` → files=0 | PASS |
| H1.S1.M4 | 12 ramas de diciembre con cambios fuera de dev inventariadas (5–11 dic, PR cerrado o sin PR); se dejan cerradas por ser antiguas | ver `evidencia/ramas-sin-integrar.txt` | PASS |
| H1.S2.M1 | 23 planes ≥ 2026-12-09 con filas abiertas clasificados | `plan_status.py --json` | PASS, ver `evidencia/filas-abiertas-recientes.txt` |
| H1.S2.M2 | 5 sesiones lanzadas desde dev con lotes disjuntos | `create_session` | PASS (tabla abajo) |
| H2.S1.M1 | Tomcat 10.1.60 → 10.1.62 (CVE-2026-118028) en `buildSrc/.../aportaya.servicio.gradle.kts:44` y 16 lockfiles | grep de lockfiles + OSV | PASS, `evidencia/aplicabilidad-cves.txt` §2 y §6 |
| H2.S1.M2 | El barrido `SpringSinSuperficieVulnerableBarridoTest` prohíbe data binding (`@ModelAttribute`, `@InitBinder`, `DataBinder`, `BeanWrapper`) y `EndpointRequest`/`PathRequest`/`ELRequestMatcher` | `./gradlew :plataforma:comun-pruebas:testBarrido --rerun --tests '*SpringSinSuperficie*'` | PASS: 2/2 en limpio; con `@ModelAttribute` sembrado, 1 falla (kill-test) |
| H2.S1.M3 | Excepciones de Trivy/OSV con motivo y vencimiento 2027-01-24; arreglado lo que tiene parche (login/passwd en el Dockerfile; domutils 4.1.0, parse5 8.1.1, probe-image-size 7.5.0, hono 4.13.26) | diff + CI | PASS |
| H3.S1.M1 | Test intermitente del CU-10 (lo encontró S1 en #972): los tres trabajos programados quedan apagados en el classpath de pruebas de nucleo-financiero (`src/test/resources/config/application.yml`) | `./gradlew :servicios:nucleo-financiero:integrationTest test --rerun`, dos veces | PASS: 747+161 en verde, 0 hilos `scheduling-*`; sin el arreglo, 3 archivos con actividad del planificador. `evidencia/h3-cu10-planificadores.txt` |
| H2.S1.M4 | #974 con CI completo en verde y mergeado a dev (a113bf50c) | check-runs de 466a9cfee | PASS: 13 success, 7 skipped, 0 failure |

### Reparto
| Sesión | Id | Planes / filas | Archivos |
|---|---|---|---|
| S1 CI y filas | session_017i5ctAARRYCNAjB5VF6Ldi | ci-verde-para-mergear, l6-rutas, l5, l8 M9, l7 M5, cierre-backoffice H1, encabezados dec4-backoffice/dec6-corr-h12 | docs, .github/workflows, despliegue/ |
| S2 Triple factor | session_017i5ct8neDMmvjLKgN9Rboj | cierre-backoffice H2.S1.M1 | servicios/identidad, Kong /sesion |
| S3 Visuales backoffice | session_017i5ct6yWWjG1BLrDbnH486 | cierre-backoffice H2.S1.M2–M3, l11 H3.S4.M1 | apps/backoffice |
| S4 Comisión y registro | session_017i5ct7vR1SeCrcxkQSv5dm | dec7-corr-h3 M1–M3 | tarifas, garantia, entregas, aportes (QR) |
| S5 Kong intermitente | session_017i5ctAnmiR4pPgrT3QTf3V | dec3-cierres M8, dec3-correcciones-c M6 | e2e de invitación |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| #940 → test (código por correo, D39) | BLOQUEADO — acción sobre algo compartido | Exige respaldo restaurado de TEST antes de mergear; confirmación del usuario |
| #961 → test (promoción de #960) | BLOQUEADO — acción sobre algo compartido | Despliega a TEST; confirmación del usuario. Luego cierre-backoffice H3.S1.M1 |
| Dependabot a main #957, #963, #964, #965 | TODO | 3 checks en rojo; diagnóstico asignado a S1 |
| Dependabot del espejo PasanakuFrontend #64, #70, #72, #73 | TODO | el espejo se sincroniza desde dev; diagnóstico asignado a S1 |
| Filas que exigen dispositivo real (dec3-alta-atlas, dec3-atlas-campania, dec5-atlas, dec5-rediseno, dec6-rediseno-resto, dec7-atlas-premium, dec7-atlas, dispositivo-en-mac) | A MEDIAS (en su plan) | teléfono Android de gama media, iPhone, AVD con KVM o Pablo compartiendo la galería |
| dec6-corr-h3b H3.S3.M8 | BLOQUEADO — DECISION_REQUIRED | opinión escrita de Cumplimiento / Pablo |
| dec4-endurecimiento H1.S1.M2 | A MEDIAS | decisiones de negocio F10–F13, F20–F21 (H15) |

## Evidencia
- `evidencia/ramas-sin-integrar.txt`, `evidencia/filas-abiertas-recientes.txt`, `evidencia/aplicabilidad-cves.txt`
```text
#974 head 466a9cfee — Trivy: success · bootJar y docker build, multietapa y sin root: success · osv-scanner: success · Dependencias vulnerables (OSV-Scanner) / osv-scan: success
Local sobre 466a9cfee: yarn install --immutable exit 0 · yarn workspace @aportaya/backoffice build exit 0 · @aportaya/simulado build exit 0 · backoffice test:front → Test Files 261 passed (261)
```
```text
PRs abiertos tras el turno: base=dev → ninguno; base=test → #940, #961; base=main → #957, #963, #964, #965 (dependabot)
```

## No cubierto
- Revisé una captura del artifact de S3 (`l11-alta-proveedor-movil-dark.png`). El modal de alta aparece arriba, y debajo de él la lista se ve sin oscurecer. Puede ser un efecto de la captura de página completa (un fondo fijo cubre solo el alto de la pantalla) o un defecto del fondo del modal en móvil. No lo verifiqué: queda para quien revise los visuales en TEST.
- No se verificó el despliegue de dev en ningún servidor tras los merges.
- Planes anteriores al 2026-12-09 con filas abiertas (p. ej. 2026-12-02-kong-capturas-microservicios: 1 A MEDIAS) se dejaron cerrados por pedido del usuario, sin revisión.

## Desvíos del plan
ninguno

## Riesgos residuales
- #960 entró con +111k líneas; la regresión post-merge sobre dev la corre el CI de dev, no se revisó en este turno.

## Decisiones y ambigüedades
- "Reciente" = plan con fecha ≥ 2026-12-09. Confirmar con el usuario.
- No se mergeó a test ni a main sin confirmación (acción sobre entorno compartido).

## Actualización 2026-12-25 00:25 UTC
- S1 cerró su lote en PR #966 (solo docs/trabajo). Hallazgos: `main` no compila desde #764 (openapi-generator 7.28.0 en `buildSrc/.../aportaya.openapi.gradle.kts:42`), por eso fallan los dependabot a main; los del espejo PasanakuFrontend no arrancan por el límite de gasto de Actions (EXTERNAL).
- Corrección: el artifact de capturas válido de #960 es 17058429652 (run 49915618003); el 16827426369 citado en el PR #960 es de un run cancelado de otra rama.
- Respaldo de TEST: el usuario lo pidió antes de #940/#961; este contenedor no tiene acceso SSH al VPS, se le entregaron los comandos de `despliegue/TEST.md` etapa 2. API de TEST en 503 al 00:20 UTC (causa sin determinar).

## Actualización 2026-12-25 02:45 UTC
Merges a dev de esta tanda, todos con CI completo en verde en su head:
| PR | Qué | Merge |
|---|---|---|
| #969 | S3, visuales del backoffice (cierre-backoffice H2.S1.M2–M3) | d13dfb881 |
| #974 | Esta rama: Trivy/OSV (H2) | a113bf50c |
| #973 | S1, `scripts/ci/sin_capturas.sh` | c5175224f |
| #971 | S6, contra-asiento de comisión devuelta (nucleo-financiero) | 9954e7ac8 |
| #970 | S2, triple factor del SUPER_ADMIN (cierre-backoffice H2.S1.M1) | d121a339f |

- Orden de merges a dev acordado con la otra orquestadora y su fusionadora F1: #970 primero, #982 después (fila única, para no invalidar CI ajeno).
- Página de avance (artifact privado): https://claude.ai/artifact/UXmxw26JG5U5787D4m8PSv — datos al 02:40 UTC sobre dev d121a339f: planes recientes (≥ 2026-12-09) 663/692 = 95,8 % (18 A MEDIAS, 5 BLOQUEADO, 5 TODO); global 4296/4505 = 95,4 %.
- #972 (dev → main) actualizado por S1 con dev c5175224f; **no se mergea sin confirmación del usuario** (publica la landing y saltea test).
- #940 y #961 a test siguen esperando la salida del respaldo de TEST.
- El commit de docs de S3 (82fbff9b9) había quedado fuera de #969. Se incorporó a esta rama con cherry-pick (`-x`, conserva la referencia). Cierra backoffice-visuales en 11/11 y enlaza el artifact `backoffice-capturas-5865b5d…` (id 17815198617, run 51695431023 en success, 1052 PNG, 30 `l11-*`).

### Preguntas abiertas para Pablo
1. Versión del broker Kafka (la excepción de kafka-clients CRITICAL supone broker interno de confianza).
2. Migrar a Spring Boot 4 antes del 2027-01-24, cuando vencen las excepciones de Spring.
3. S2: duración de 8 h de la sesión SUPER_ADMIN.
4. S3: alcance de la migración visual, orden de columnas en Plantillas y qué pruebas visuales repetir en TEST.
5. S6: impuesto proporcional en devolución parcial y cuenta de caja del consumidor de `comision_cobrada`.
6. S4: sus tres preguntas registradas en su plan (dec7-corr-h3).
7. Arreglo de openapi-generator en main (main no compila desde #764).
8. Confirmar el corte "reciente" = ≥ 2026-12-09.

### Riesgos residuales (H2)
- kafka-clients CRITICAL exceptuado: explotable solo con un broker interno comprometido.
- CVE-2026-59276: no se pudo leer la lista completa de componentes afectados.
- Las excepciones vencen el 2027-01-24; sin migración a Spring Boot 4 el CI vuelve a rojo ese día.
