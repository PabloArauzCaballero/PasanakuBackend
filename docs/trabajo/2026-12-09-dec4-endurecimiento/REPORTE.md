> **AVANCE: 1 / 2 — 50,0 %.** (microtareas de este plan). En el plan de origen `2026-10-08-endurecimiento-integral` **ninguna** de las 15 filas abiertas cambió de estado (sigue 102/118); `A MEDIAS` cuenta como no hecha.

- Fecha: 2026-12-09 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec4-endurecimiento-20261209`
- Peldaño de evidencia: stack local `RUNS` (15 servicios + Kong `healthy`). Ninguna fila de origen llegó a `TESTED`/`VERIFIED`.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Stack local completo: 15 servicios + gateway Kong `healthy`, tras corregir dos defectos de los guiones de ensayo | `bash despliegue/ensayos/ciclo_central_stack.sh` + `docker ps` | PASS · `evidencia/H1.S1.M1-docker-ps.txt`, `H1.S1.M1-hallazgos.md` |

## A medias
### H1.S1.M2 — filas que el stack destraba
- Qué anda: el stack levanta; el arnés H14 conecta, siembra y llega a la base.
- Qué no anda: `recorridos.py h14m1` falla con `relation "garantia.capacidad_respaldo" does not exist`: el arnés usa las tablas de respaldo empresarial que H2.S1.M3 / ADR-056 retiró. Ninguna fila de origen (H3.S1.M4, H12.S1.M2/M4, H14.S1.M1/M4/M5, H16.S1.M2) se cerró.
- Qué falta exactamente: (1) reescribir `despliegue/ensayos/integracion/{mundo,acciones,h14,recorridos}.py` al modelo de cobertura vigente; (2) instalar Flutter 3.44.8 (no está en el contenedor) para los recorridos de móvil; (3) navegador + lector de pantalla para H12.S1.M4; (4) correr los recorridos de cliente contra el gateway en `http://127.0.0.1`.
- Dónde quedó: guiones corregidos y subidos; el stack se bajó al cerrar.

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
