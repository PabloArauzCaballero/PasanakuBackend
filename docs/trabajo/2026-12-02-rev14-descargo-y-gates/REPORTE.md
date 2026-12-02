# Reporte — REV-14

> **AVANCE: 6 / 6 — 100,0 %.** EJEC-14 **FAIL** (1 media: borra la sección del coordinador en el REPORTE central y genera conflicto de merge). EJEC-17 **PASS**.

- Fecha: 2026-12-02 · Plan: [PLAN.md](./PLAN.md) · Informe: [INFORME.md](./INFORME.md) · Rama: `claude/mvp-rev14-descargo`
- Peldaño: revisión con gates ejecutados (`TESTED` de lo revisado); ver INFORME §0.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Regresión y gates de EJEC-14 | `./gradlew :servicios:garantia:test webTest integrationTest testBarrido spotlessCheck --continue` | 41/55/108 en verde; barrido y spotless en rojo por deuda previa (`evidencia/ejec14-gates.txt`) |
| H1.S1.M2 | Semillas idempotentes con base vieja | `psql -f sql/60_semillas/10-roles-y-permisos.sql` ×4 | PASS (`evidencia/ejec14-semillas.txt`) |
| H1.S2.M1 | Regresión y gates de EJEC-17 | ídem | BUILD SUCCESSFUL (`evidencia/ejec17-gates.txt`) |
| H1.S2.M2 | Partición sin pérdida | comparación normalizada | 9/9 idénticos (`evidencia/ejec17-particion.txt`) |
| H1.S3.M1 | Integración 14+17 | ídem | BUILD SUCCESSFUL (`evidencia/integracion-14-17-gates.txt`) |
| H1.S3.M2 | Informe | `head -4 INFORME.md` | veredictos en las líneas 3-4 |

## A medias
Ninguna.

## Pendiente
Ninguna.

## Evidencia
Ver `evidencia/` e INFORME §0.

## No cubierto
Ver INFORME, «No cubierto por esta revisión».

## Desvíos del plan
Ninguno.

## Riesgos residuales
R14-03 (step-up MFA no exigido en `resolverDescargo`) sigue abierto.

## Decisiones y ambigüedades
A3 de EJEC-14 («plazo cumplido» = descargo presentado): queda pendiente de confirmar con Pablo; ver INFORME §1.2.
