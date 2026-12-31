> **AVANCE: 4 / 4 — 100 %.**

# Reporte — «No pudimos comprobarlo» no es «no coincide» (CU-18)

- Fecha: 2026-12-30 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/cien-avisos-20261230`
- Peldaño: `TESTED`. El código ya estaba en `dev` (`d82b2ed3d2`, `fddd98d9e6`); acá se corrieron sus pruebas.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1–M2 | Solo una respuesta de `kyc` da «no»; lo demás es 503 AP-CU18-21 sin tocar la cuenta | suites de `entregas` | PASS |
| H1.S1.M3 | Contador por causa, sin datos de la persona, con su alarma ALR-29 | suites y `ensayo_metricas.py` | PASS |
| H1.S1.M4 | La app dice que no se pudo comprobar y no señala ningún campo | `flutter test` | PASS |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
[`evidencia/verificacion.txt`](./evidencia/verificacion.txt)

## No cubierto
- No se apagó un `kyc` real con `entregas` levantado: el 503 se probó contra un servidor HTTP de ensayo.
- Sin captura de la app: el texto no cambió en esta rama.

## Desvíos del plan
- La prueba web del 503 vive en `CuentaSinTitularComprobadoWebTest`, no en `CuentasBancariasControllerWebTest`.

## Riesgos residuales
- `apps/movil/test/pasanaku/mi_cuenta_de_cobro_test.dart` falla en 4 casos en `dev` al 2026-12-30. Esta rama no toca la app.

## Decisiones y ambigüedades
ninguna
