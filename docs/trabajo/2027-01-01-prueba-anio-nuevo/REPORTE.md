# Reporte — Una prueba de auditoría vencía con el año

> **AVANCE: 2 / 2 — 100 %.**

- Fecha: 2027-01-01 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-prueba-anio-nuevo-20270101`
- Peldaño de evidencia alcanzado: TESTED

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | La causa: `OffsetDateTime.now().minusYears(1)` en la fixtura deja de cubrir el inicio de 2026 | registro de «Corredores (parte 3 de 4)» | `274 tests completed, 1 failed` |
| H1.S1.M2 | Vigencia desde el 2025-01-01; commit `faa6223440` | «Corredores (parte 1 a 4 de 4)» y «Los cinco corredores», [corrida 53100528070](https://github.com/PabloArauzCaballero/PasanakuBackend/actions/runs/53100528070) | success |

## A medias
Ninguno.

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
