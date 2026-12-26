> **AVANCE: 2 / 2 — 100 %.**

# Reporte — Diseño del reclamo de una compra (CU-176)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e3-marketplace-servidor-20261225` (próxima entrega)
- Peldaño de evidencia alcanzado: `WRITTEN` para el producto. Es solo diseño: **el reclamo no está implementado**.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Ficha CU-176 aceptada por la bóveda | `python3 scripts/verificar_boveda.py` | PASS, sin fallas |
| H1.S1.M2 | Contrato propuesto con máximos en todo texto, número y lista | recorrido del archivo | PASS: 9 rutas, referencias resueltas |

## A medias
Ninguna.

## Pendiente
Servidor, portal, app, cola de soporte y el freno de núcleo: empiezan cuando cierre la última unión.

## Evidencia
```text
verificar_boveda.py: ninguna línea FALLA
contrato: referencias y maximos ok 9
```
- Artifact de capturas: ninguno, sin cambio visual.

## No cubierto
El contrato no pasó por un validador completo de OpenAPI: no está en este entorno. Se comprobaron referencias y máximos.

## Desvíos del plan
Sumar un caso de uso obligó a actualizar la cifra «147 casos de uso» en los planes.

## Riesgos residuales
Sin el freno de núcleo el saldo puede volver mientras se decide: el reclamo no se habilita sin él.

## Decisiones y ambigüedades
A confirmar con el usuario: descargo de 5 días hábiles, sin devolución parcial, 3 días hábiles para apelar y 5 para decidir.
