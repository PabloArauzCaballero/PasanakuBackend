> **AVANCE: 16 / 16 — 100 %.** El E2E completo deja 56 fallas que vienen de la base común, ninguna de estas pantallas.

# Reporte — Pantallas: por qué no puedo salir del grupo y qué me corresponde al terminar (E11, condición 269)

- Fecha: 2026-12-26 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e11-libro-asientos-20261225-h24`, sobre 88e35be31
- Peldaño de evidencia alcanzado: `TESTED`. Las pantallas se probaron contra dobles del contrato, no contra los servicios reales.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1 | Quien no puede salir del grupo ve por qué, cuánto debe, cómo pagarlo y soporte. Antes de confirmar ve cuánto se le devolvería, y si la cuenta cambió, la ve de nuevo | `test/pasanaku/retiro_con_cuota_vencida_test.dart` | PASS |
| H2.S1 | «Lo que te toca»: importe, motivo y estado de cada pago, solo lo propio | `test/pasanaku/lo_que_me_corresponde_test.dart` | PASS |
| H3.S1 | Tesorería ve los pagos que esperan y los grupos que no cerraron en cero; ningún botón mueve plata | `repartos-por-revisar.spec.ts`, `cierres-por-revisar.spec.ts` | PASS |
| H4.S1.M1 | Solo cambian estas pantallas, sus pruebas y sus textos | `git diff --stat 88e35be31` | PASS |
| H4.S1.M2 | Tesorería entra con los permisos de su cargo; Contabilidad, Auditoría, Soporte y Administración de plataforma no entran ni la piden | `playwright e2e/visual-repartos.e2e.ts` | 29 de 29 |
| H4.S1.M3 | La app entera sobre la base común | `apps/movil/scripts/test_front.sh` | 2496 en verde |
| H4.S1.M4 | E2E completo, sobre 5856cd478: 1036 pasan y 62 fallan. 6 eran de esta condición (ver Desvíos) y ya pasan; 56 son de la base común: `visual-pagos-sin-aplicar` (48), `visual-estados-generados` (6) y `visual-erp-360` (2) entran con permisos escritos a mano que ya no alcanzan | `playwright test` | 0 fallas de estas pantallas |
| H1.S1 (R2) | Lo que se lee después de retirarse es lo que se vio antes de confirmar; a quien no aportó no se le promete nada | `retiro_con_cuota_vencida_test.dart` | PASS |

## A medias
Ninguna.

## Pendiente
Ninguno.

## Evidencia
```text
yarn lint                                     sin observaciones
flutter analyze                               sin observaciones
scripts/verificar_*.py                        los 17, sin fallas
playwright e2e/visual-repartos.e2e.ts         29 passed
```
- Artifact de capturas: ninguno; se miraron en local (360, 834 y 1440 px, claro y oscuro, cuatro estados; la app, a 360 px).

## No cubierto
- App y backoffice contra los servicios reales. La app en un teléfono.

## Desvíos del plan
- La condición pedía un solo commit de la rama vieja. No alcanzaba: esa pantalla dependía de otra. Se trajeron las cinco.
- El caso `operacion-repartos` de `visual-carril-b.e2e.ts` falló (6 de 6) porque entraba solo con `TESORERIA_OPERAR`, que no abre la sección Operación. Primero se quitó, sin decirlo acá, y estuvo mal: es el único recorrido de la pantalla contra el simulador del contrato. Se repuso con el cargo completo.

## Riesgos residuales
- `FINANCE_MANAGER` también ve la pantalla de Tesorería: la regla D6 le da los mismos permisos.

## Decisiones y ambigüedades
- Si la persona vio que no quedaba nada por devolver, la app no manda ningún importe para comparar: el contrato pide 0.00 con moneda, y la previa no trae la moneda en ese caso. Solo puede cambiar a su favor. Va con el cambio del servidor que pidió R1.
- «En camino» dice que puede tardar unos minutos, sin prometer una hora: el pago lo hace un trabajo que corre cada diez minutos.
