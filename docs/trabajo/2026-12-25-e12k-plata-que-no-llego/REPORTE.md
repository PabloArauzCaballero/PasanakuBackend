> **AVANCE: 6 / 6 — 100 %.**

# Reporte — Cuando la plata no llega, la persona sabe qué pasó, dónde está y qué corregir (E12)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e12-autenticador-20261225-h11`, encima de `-h6` · Peldaño: `TESTED`

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | `entregas.desembolso_rechazado` dice de quién era la entrega y en qué moneda | `DesembolsoRechazadoRepositorioTest` | PASS |
| H1.S1.M2 | `nucleo_financiero.recarga_rechazada` dice de quién es, el importe y si la cerró el banco o la persona | `LibroTitularEnLosEventosTest` | PASS |
| H1.S1.M3 | «No pudimos enviar tu entrega»: motivo en palabras, el dinero sigue guardado y corregir la cuenta de cobro | `AvisosDePlataQueNoLlegoRepositorioTest` | PASS |
| H1.S1.M4 | «Tu recarga no se confirmó», solo si la cerró el banco | la misma | PASS |
| H1.S1.M5 | El retiro fallido dice dónde está el dinero y qué revisar, en persona y en negocio | la misma | PASS |
| H1.S2.M1 | Regresión | ver Evidencia | PASS |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
```text
servicio pruebas fallos errores salteadas
notificaciones 466 0 0 0
entregas 473 0 0 0
nucleo-financiero 1101 0 0 0
semilla 1 rc=0 61|190|210
semilla 2 rc=0 61|190|210
```
- **Dinero (regla 91.6).** No mueve ni calcula importes: se agregan campos a eventos que ya se emitían.
- **Seguridad (regla 90).** Sin importe en la pantalla bloqueada. El código del banco no se muestra.
- **Entre servicios (regla 98.8).** `entregas` o `nucleo-financiero` → Kafka → `notificaciones`. El evento repetido no avisa dos veces.
- Artifact de capturas: ninguno: sin cambio visual.

## No cubierto
- Un rechazo real del banco: los proveedores son simulados.
- Un teléfono y un correo reales, y el servidor de TEST.

## Desvíos del plan
ninguno

## Riesgos residuales
- El aviso pide corregir la cuenta «para que se pueda enviar de nuevo». Reenviarla sigue siendo un paso de Operaciones.
- Los eventos publicados antes de este cambio no traen la persona y no avisan.

## Decisiones y ambigüedades
- La recarga que cierra la propia persona no se avisa: ya lo sabe.
- «Se cargó o cambió tu cuenta de cobro» ya estaba en `-h6`, con el número enmascarado y también por correo.
