> **AVANCE: 5 / 5 — 100,0 %.** Veredicto de la revisión: **FAIL — cambios requeridos** (0 Bloqueante · 3 Alta · 5 Media · 3 Baja).

# Reporte — REV5 · revisión de `claude/mvp-ejec5-punta-a-punta` (`028bf0e2`)

- Fecha: 2026-12-02 · Plan: [PLAN.md](./PLAN.md) · Informe: [INFORME.md](./INFORME.md) · Rama: `claude/mvp-rev5-punta-a-punta` (solo docs)
- Peldaño de esta revisión: VERIFIED para lo reproducido (stack, recorrido ×2, repro de B1, traza en logs); el resto por lectura de código, declarado.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Stack desde cero | `bash despliegue/ensayos/ciclo_central_stack.sh` | 1.ª RC=5 (falta `servicios.yml`); tras `generar_compose.py` RC=0, 16/16 — `evidencia/stack-limpio*.txt` |
| H1.S1.M2 | Recorrido ×2 | `python3 scripts/ciclo_central_recorrido.py` | RC=1 ×2, misma tabla normalizada — `evidencia/recorrido-rev5-*.stdout` |
| H1.S1.M3 | Repro B1 | guion de la revisora (P1–P4a reales + pago sin `UPDATE`) | 3/3 PAGADO con periodo PROGRAMADO — `evidencia/repro-b1.txt` |
| H1.S1.M4 | Ítems 2–9 | ver INFORME | 9 veredictos + 11 hallazgos |
| H1.S1.M5 | Publicación | `git push` + `send_message` a la orquestadora | ver chat |

## A medias
ninguna

## Pendiente
ninguna (las correcciones son de EJEC5 y de los dueños de `grupos`/`aportes`/`entregas`)

## Evidencia
Ver [INFORME.md](./INFORME.md) y `evidencia/`. `huellaDispositivo` enmascarada a mano en la evidencia de esta revisión.

## No cubierto
O2/O3/O4 no re-ejercitados; caída del dependido y duplicado Kafka no ejercitados (se señala que faltan); B3 solo en código.

## Desvíos del plan
- Generé `despliegue/compose/servicios.yml` a mano (gitignored, no se commitea) para poder seguir tras el RC=5.
- Moví a mi carpeta las dos evidencias que el recorrido escribió en la carpeta de EJEC5 (ruta fija).

## Riesgos residuales
El stack quedó arriba en este contenedor efímero (se descarta con la sesión).

## Decisiones y ambigüedades
- R5-01 asume que la cuota 1 con periodo `PROGRAMADO` es lo intencionado (R-GRP-20 y el comentario de `periodoAdmitePago`). Confirmar con el dueño de `grupos`.
