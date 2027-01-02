> **AVANCE: 2 / 2 — 100,0 %.** (microtareas de este plan, 2027-01-01).

- Fecha: 2026-12-09 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec4-endurecimiento-20261209`
- Peldaño de evidencia: stack local `RUNS` (15 servicios + Kong `healthy`). Ninguna fila de origen llegó a `TESTED`/`VERIFIED`.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Stack local completo: 15 servicios + gateway Kong `healthy`, tras corregir dos defectos de los guiones de ensayo | `bash despliegue/ensayos/ciclo_central_stack.sh` + `docker ps` | PASS · `evidencia/H1.S1.M1-docker-ps.txt`, `H1.S1.M1-hallazgos.md` |

## A medias
ninguna

**2027-01-01:** H1.S1.M2 quedó HECHO al cerrar su última fila de origen, H14.S1.M1, con el criterio cambiado por el dueño ([evidencia](../2026-10-08-endurecimiento-integral/evidencia/H14.S1.M1-admision-20270101.txt)). El texto anterior, del 2026-12-09, está en el historial de git.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H15.S1.M1–M5, H16.S1.M3, H16.S1.M4 | BLOQUEADO (D30/D31) | decisión de Pablo; no se tocan |
| H17.S7.M3 | BLOQUEADO | clave SSH del dueño; simulado en 3 niveles en su fila |
| H3.S1.M4, H12.S1.M2, H12.S1.M4, H14.S1.M1, H14.S1.M4, H14.S1.M5, H16.S1.M2, H2.S1.M2 (dec3) | A MEDIAS | ver H1.S1.M2 |

## Evidencia
`evidencia/`: `H1.S1.M1-docker-ps.txt`, `H1.S1.M1-stack-log.txt`, `H1.S1.M1-hallazgos.md`, `H1.S1.M2-h14-arnes-obsoleto.txt`. Más `docs/evidencia/carril-D3/construccion-*.log` (build Docker fallido por CA del proxy).

## No cubierto
Todo recorrido de cliente (móvil, web, backoffice), WCAG con teclado/lector, capturas de saldos, ciclo F01–F21, `testBarrido` y `spotlessApply` (no se tocó Java), generadores (sin cambios de fuente), regla 65 en tres niveles para las filas A MEDIAS: no se simuló un doble porque el obstáculo es un arnés a reescribir, no un contrato ausente.

## Desvíos del plan
El plan pedía cerrar filas; solo se logró destrabar la infraestructura. Se agregaron dos arreglos a guiones (no estaban en el plan): `ciclo_central_stack.sh` (gateway Kong, cuentas) y `aprovisionar_cuentas_servicio_test.sh` (3 cuentas: erp, cumplimiento, publicidad; también afecta el aprovisionamiento de TEST por omisión).

## Riesgos residuales
Los servicios erp, cumplimiento y publicidad no arrancan sin su cuenta de servicio: si TEST no las tiene, no levantan. `gradlew.bat` modificado en el árbol `main` del contenedor no es mío y no se tocó.

## Decisiones y ambigüedades
Ninguna de negocio. Procesos al cerrar: stack Docker bajado; `dockerd` iniciado por mí sigue activo.
