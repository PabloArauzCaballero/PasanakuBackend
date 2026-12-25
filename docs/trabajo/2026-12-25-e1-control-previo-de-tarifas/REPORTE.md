> **AVANCE: 2 / 2 — 100 %.**

# Reporte — Antes de desplegar se sabe si falta alguna tarifa

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e1-dinero-servidor-20261225-h36` (sobre #1131)
- Peldaño: `TESTED` contra PostgreSQL con el esquema y las semillas reales. No se corrió en ningún ambiente.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Completa da SEGUIR. La vigente sin COM_COMPRA, una en preaviso incompleta (el caso de R5), dos que rigen o ninguna dan PARAR, con lo que falta | `psql -X -v ON_ERROR_STOP=1 -f despliegue/diagnosticos/tarifario_vigente_incompleto.sql` | PASS ([salida](./evidencia/control.txt)) |
| H1.S1.M2 | CI falla si la lista de la consulta no es la de las operaciones que los servicios cotizan | `python3 scripts/verificar_tarifas.py --self-test` | PASS, 13 casos |

## A medias
ninguna

## Pendiente
Engancharla en el pase a producción: D1.

## Evidencia
[evidencia/control.txt](./evidencia/control.txt). Sin cambio visual.

## No cubierto
- TEST y producción: la corre quien despliega.

## Desvíos del plan
ninguno

## Riesgos residuales y deuda
- La consulta termina en 0 aunque diga PARAR: hay que leer la última línea.
- `ponerVigente` no comprueba que la versión esté completa: si se carga una incompleta después del despliegue, nadie avisa.
- Necesita un rol que lea `catalogo` y `tarifas` sin políticas de fila; con otro, falla en vez de contestar mal.

## Decisiones y ambigüedades
ninguna
