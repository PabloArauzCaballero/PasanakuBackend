# Reporte — Mergear lo pendiente y relanzar los planes recientes

> **AVANCE: 6 / 6 — 100 %.**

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
- `evidencia/ramas-sin-integrar.txt`, `evidencia/filas-abiertas-recientes.txt`
```text
PRs abiertos tras el turno: base=dev → ninguno; base=test → #940, #961; base=main → #957, #963, #964, #965 (dependabot)
```

## No cubierto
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
