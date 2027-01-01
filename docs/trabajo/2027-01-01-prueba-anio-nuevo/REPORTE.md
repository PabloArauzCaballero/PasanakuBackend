# Reporte — Una prueba de auditoría vencía con el año

> **AVANCE: 1 / 2 — 50,0 %.**

- Fecha: 2027-01-01 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-prueba-anio-nuevo-20270101`
- Peldaño de evidencia alcanzado: WRITTEN

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | La causa: `OffsetDateTime.now().minusYears(1)` en la fixtura deja de cubrir el inicio de 2026 | registro de «Corredores (parte 3 de 4)» | `274 tests completed, 1 failed` |

## A medias
### H1.S1.M2 — Vigencia fija
- Qué anda: el cambio está escrito.
- Qué no anda: nada observado.
- Qué falta exactamente: la corrida de la suite de `auditoria` en la CI.
- Dónde quedó: `FixturaDeAuditoria.definicion`.

## Pendiente
Ninguna.

## Evidencia
```text
CURegistroDeIndicadoresTest > una foto del momento recalculada más tarde no se corrige FAILED
    expected: YA_ESTABA
     but was: SIN_DEFINICION
```

## No cubierto
No se corrió en la Mac (Docker apagado).

## Desvíos del plan
Ninguno.

## Riesgos residuales
Ninguno conocido.

## Decisiones y ambigüedades
El producto no cambia: las definiciones sembradas valen desde el 2025-01-01.
