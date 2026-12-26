> **AVANCE: 4 / 4 — 100 %.**

# Reporte — Cada porcentaje sembrado dice su unidad y tiene tope

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e1-dinero-servidor-20261225-h30`
- Peldaño de evidencia alcanzado: TESTED (el script y las pruebas corrieron en local; el paso todavía no corrió en CI)

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Unidad, piso y tope por concepto; una columna sin declarar falla | `python3 scripts/verificar_porcentajes.py --self-test` | PASS, 12 casos ([salida](./evidencia/control.txt)) |
| H1.S1.M2 | El 0.3 del turno avisa, y falla en cuanto un servicio lo cotice | caso «si alguien lo cobra falla» | PASS |
| H1.S1.M3 | Paso 6b5 en `ci.yml` | lectura del YAML | PASS |
| H1.S1.M4 | El trabajo diario de recargos, con la política leída del seeder y contra PostgreSQL: 500 → 10,00; 2.000 → 40,00; 8.000 → 100,00 (tope); el día del vencimiento, 0 | `*CU21RecargoSembrado*` | PASS ([regresión](./evidencia/pruebas.txt)) |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| Valor del turno | fuera de alcance | decisión del usuario: 0,30 % parejo o por tramos |

## Evidencia
- [control.txt](./evidencia/control.txt): autoprueba, corrida real y kill-test (`valor_recargo` 200 → falla con código 1).
- Artifact de capturas: ninguno, sin cambio visual.

## No cubierto
- Los bloques de seeder escritos como SQL suelto y los seeders `dev` y `volumen`.
- `sql/60_semillas`: se genera desde estos seeders y otro control de CI exige que coincida.
- Precios que se cargan por el backoffice: este control no los ve.

## Desvíos del plan
- Se sumó la prueba del recargo (M4): es el único porcentaje que hoy se cobra.

## Riesgos residuales
- Los días de gracia de `politica_mora` no los usa el recargo: valen los del grupo (hoy también 3). Cambiarlos en la política no tendría efecto.
- El tope también debería vivir en el servicio de tarifas, para frenar un 30 % cargado a mano.

## Decisiones y ambigüedades
- Los topes son propuesta técnica (turno 0,5 %, proveedores 5 %, quita 70 %). El de mora, 3 %, es el legal ya aplicado
  (R-GRP-22). Confirmar los demás con el dueño de negocio.
- La versión 1 del tarifario conserva su 0.3 a propósito: una versión vigente no se edita, se reemplaza.
