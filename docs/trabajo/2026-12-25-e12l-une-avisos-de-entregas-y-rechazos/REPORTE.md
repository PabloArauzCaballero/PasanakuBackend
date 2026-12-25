> **AVANCE: 3 / 3 — 100 %.**

# Reporte — Un solo PR para «entrega en espera» y «plata que no llegó» (E12)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e12-autenticador-20261225-h12`, encima de `-h6` · Peldaño: `TESTED`
- El detalle y los límites de cada parte están en [entrega en espera](../2026-12-25-e12h-entrega-en-espera/REPORTE.md) y [plata que no llegó](../2026-12-25-e12k-plata-que-no-llego/REPORTE.md)

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Los avisos de las dos ramas, sin perder ninguno | `sembrar.sql` dos veces | PASS |
| H1.S1.M2 | Un pago automático que falla no avisa cada día: `aportes` dice cuándo avisar | `LecturaDeMovimientosTest` | PASS |
| H1.S1.M3 | Regresión de los cuatro servicios | suites completas | PASS |

## A medias
Ninguna.

## Pendiente
Ninguna.

## Evidencia
```text
servicio pruebas fallos errores salteadas
notificaciones 472 0 0 0
entregas 478 0 0 0
aportes 638 0 0 0
nucleo-financiero 1101 0 0 0
semilla 1 rc=0 63|196|216
semilla 2 rc=0 63|196|216
```
- **Dinero (regla 91.6).** La unión no cambia importes ni asientos.
- **SQL.** Solo cambia la semilla de avisos; no hay cambio de esquema.
- Artifact de capturas: ninguno: sin cambio visual.

## No cubierto
- `verificar_rol_real.py`: esa verificación todavía no está en esta base; se corre al unir #978.
- `aportes` todavía no publica `avisar`: lo agrega la rama `-h13` de E1. Se probó con el ejemplo del pacto.

## Desvíos del plan
Ninguno.

## Riesgos residuales
- Ninguno nuevo.

## Decisiones y ambigüedades
- Las dos ramas van en un solo PR por pedido de F1.
