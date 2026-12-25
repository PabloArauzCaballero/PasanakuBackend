> **AVANCE: 3 / 3 — 100,0 %.**

# Reporte — Sacar un correo real de los datos de desarrollo (E12 · 3)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e12-autenticador-20261225-h4` · Peldaño: `VERIFIED`

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | `USR000091` usa `operador.dev@example.com` en el seeder y en el SQL generado | `python3 scripts/generar_semillas.py` | PASS |
| H1.S1.M2 | La dirección no queda en ningún archivo | `git grep` del usuario del correo | PASS: ninguno |
| H1.S1.M3 | La segunda corrida no agrega nada | `sembrar_dev.sql` dos veces, PostgreSQL 16 | PASS |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
```text
usuarios|canales|roles|correos de gmail
corrida 1: 21|10|17|0
corrida 2: 21|10|17|0
```
- Artifact de capturas: ninguno: sin cambio visual.

## No cubierto
- Una base de desarrollo ya sembrada conserva el correo viejo: la semilla no pisa filas. Se recrea o se cambia por el generador.

## Desvíos del plan
ninguno

## Riesgos residuales
- **El correo viejo sigue en el historial de git**, que es público. No se reescribe, por decisión del usuario.
- El seeder trae otro correo que parece de una persona: el de `USR000090`, con dominio de una universidad. No estaba autorizado.
- `USR000091` conserva el nombre de una persona real.

## Decisiones y ambigüedades
- Quien entraba al backoffice de desarrollo con ese correo ahora entra con `operador.dev@example.com`. La clave no cambia.
