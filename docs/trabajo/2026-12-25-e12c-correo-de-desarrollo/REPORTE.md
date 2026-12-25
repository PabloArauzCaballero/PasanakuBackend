> **AVANCE: 6 / 6 — 100,0 %.**

# Reporte — Sacar datos personales reales de los datos de desarrollo (E12 · 3)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e12-autenticador-20261225-h4` · Peldaño: `VERIFIED`

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | `USR000091` usa `operador.dev@example.com` en el seeder y en el SQL generado | `python3 scripts/generar_semillas.py` | PASS |
| H1.S1.M2 | La dirección no queda en ningún archivo | `git grep` del usuario del correo | PASS: ninguno |
| H1.S1.M3 | La segunda corrida no agrega nada | `sembrar_dev.sql` dos veces, PostgreSQL 16 | PASS |
| H1.S1.M4 | `USR000090` y `USR000091` llevan correo, nombre y fecha de nacimiento inventados | `git grep` del correo | PASS: ninguno |
| H1.S1.M5 | Seis pruebas de kyc y entregas y una de comun-web usaban el mismo nombre: ahora usan uno inventado | `git grep` y las pruebas tocadas | PASS |
| H1.S1.M6 | La segunda corrida no agrega nada | `60_semillas/sembrar.sql` y `sembrar_dev.sql` × 2 | PASS |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
```text
usuarios|canales|roles|correos de gmail
corrida 1: 21|10|17|0
corrida 2: 21|10|17|0

Ampliación: usuarios|canales|roles|billeteras
corrida 1: 21|10|17|22
corrida 2: 21|10|17|22
correos fuera de .test, .invalid y example.*: 0
pruebas tocadas: comun-web 4, entregas 13, kyc 51 → 0 fallos
```
- Artifact de capturas: ninguno: sin cambio visual.

## No cubierto
- Una base de desarrollo ya sembrada conserva el correo viejo: la semilla no pisa filas. Se recrea o se cambia por el generador.

## Desvíos del plan
ninguno

## Riesgos residuales
- **El correo viejo sigue en el historial de git**, que es público. No se reescribe, por decisión del usuario.
- El nombre sigue en documentos de trabajo y en CODEOWNERS como autor de decisiones o dueño del repositorio: no es un dato de prueba.
- Se revisaron los demás seeders y no apareció otro dato que parezca de una persona real.

## Decisiones y ambigüedades
- Quien entraba al backoffice de desarrollo con ese correo ahora entra con `operador.dev@example.com`. La clave no cambia.
- Quien entraba a la app con `USR000090` ahora entra con `participante.dev@example.com`.
- La fecha de nacimiento se cambió porque acompañaba a ese nombre y podía ser la verdadera.
