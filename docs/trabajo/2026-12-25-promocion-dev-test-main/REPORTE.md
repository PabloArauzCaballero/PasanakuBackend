# Reporte — Promover dev → test → main

> **AVANCE: 2 / 7 — 28,6 %.** 5 microtareas DESCARTADO: el pase a test y a main lo hace la sesión D1 de la orquestadora de brechas, con toda su tanda adentro.

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/nice-cerf-mgl6z8` (PasanakuBackend)
- Peldaño de evidencia: `TESTED` en H1. #992 cambia solo configuración de pruebas y entró con CI en verde. H2 y H3 no se ejecutaron en esta sesión.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | #992 (apaga los trabajos programados en las pruebas de nucleo-financiero, causa del CU-10 intermitente) está en dev | `gh api pulls/992 --jq .merged` | PASS — merged=true, 587aa91e0, después de #989 (19f4dba49); CI de 70caf7160: 11 success + 8 skipped, sin rojos. `evidencia/H1.S1.M1-merge-992.txt` |
| H2.S1.M2 | #961 y #940 cerrados como superados, con comentario | `gh api pulls/{961,940} --jq .state` | PASS — los dos closed; `git log --no-merges <head> --not origin/dev origin/test` vacío en ambos. `evidencia/H2.S1.M2-cierre-961-940.txt` |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H2.S1.M1, H2.S1.M3, H3.S1.M1, H3.S1.M2, H3.S1.M3 | DESCARTADO | El usuario mandó el mismo pedido a la orquestadora de brechas (session_017i5ctAPMoR9XYA3eHbvrwZ). Se acordó un solo pase, a cargo de su sesión D1 (session_017i5ct7uoYJBLounR2rYA4U). S1 confirmó con el usuario «Sí, vía test». |

## Evidencia
```text
gh api pulls/992 → merged=true merge_commit=587aa91e0f1fd9601325c67af64155f9817f92b5 merged_at=2026-12-25T05:37:43Z
check-runs de 70caf7160: skipped=8 success=11
gh api pulls/989 → merged=true merge_commit=19f4dba49c1cd166b5f5d07d05bbef3986f7c604
gh api pulls/961 → state=closed closed_at=2026-12-25T04:55:24Z
gh api pulls/940 → state=closed closed_at=2026-12-25T04:55:26Z
```
- Antes de mergear #992 revisé el dev nuevo (después de #989): `git merge-tree` sin conflictos. El único cambio de #989 en `servicios/nucleo-financiero/src/main/resources/application.yml` es `spring.threads.virtual.enabled: false` (ADR-076); no toca las claves `aportaya.recarga.*` ni `aportaya.retiro.*` que apaga #992.
- Artifact de capturas: ninguno, no hay cambio visual.

## No cubierto
- El CI de #992 corrió sobre dev **antes** de #989. No se volvió a correr sobre 587aa91e0: se mergeó con el árbol sin conflictos y con el cambio de #989 ajeno a las claves que toca. El próximo CI de dev o del pase de D1 lo confirma.
- No se ejercitó que el CU-10 ya no falle intermitentemente en el CI remoto. La evidencia local está en `../2026-12-25-merge-y-relanzamiento/evidencia/h3-cu10-planificadores.txt`.

## Desvíos del plan
- H2 y H3 pasaron a DESCARTADO: los hace D1, para no tener dos pases en paralelo. Le pasé por mensaje lo que encontré: #961 y #940 superados, quién abrió #1001, los 13 commits que solo tiene test, los 20 de dependabot que solo tiene main, qué dispara un push a test o a main, y que #972 queda superado.

## Riesgos residuales
- dev tiene fallas de dinero conocidas, según la orquestadora de brechas: el rescate de inversiones (#1004), el reverso del fondo de garantía (#1002), el sellado de transparencia (E10, sin PR) y un esquema que borra `grupos.periodo.monto_recaudado`. No conviene promover a main sin esos arreglos.
- El broker del host usa cp-kafka 7.7.1 (Kafka 3.7), con CVE críticos previos a la autenticación y PLAINTEXT en la red interna (hallazgo de D1). No tiene dueño ni fecha, y las excepciones de OSV/Trivy no lo cubren.

## Decisiones y ambigüedades
- Corte de la promoción: lo decide D1 con su orquestadora («todo lo que haga falta»). Confirmarlo con el usuario a través de esa orquestadora.
- #972 lo cierra la orquestadora de brechas cuando su pase a main esté abierto.
