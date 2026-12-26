> **AVANCE: 14 / 16 — 87,5 %.** Falta repetir la app y el E2E completo del backoffice sobre la base común.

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

## A medias
### H4.S1.M3 — La app entera
- Qué anda: sobre a73a719e6, 2453 pruebas en verde. Sobre la base común, `flutter analyze` sin observaciones.
- Qué no anda: 3 pruebas de textos de error que ya fallaban en a73a719e6 sin este cambio.
- Qué falta exactamente: repetirla sobre la base común.
- Dónde quedó: esta rama; compila.
### H4.S1.M4 — E2E completo del backoffice
- Qué anda: las pruebas de esta pantalla.
- Qué no anda: nada conocido de este cambio.
- Qué falta exactamente: que termine la corrida completa.
- Dónde quedó: esta rama; compila.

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

## Riesgos residuales
- `FINANCE_MANAGER` también ve la pantalla de Tesorería: la regla D6 le da los mismos permisos.

## Decisiones y ambigüedades
- «En camino» dice que puede tardar unos minutos, sin prometer una hora: el pago lo hace un trabajo que corre cada diez minutos.
