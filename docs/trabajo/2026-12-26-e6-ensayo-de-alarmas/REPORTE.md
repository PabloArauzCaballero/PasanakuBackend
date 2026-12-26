> **AVANCE: 2 / 2 — 100 %.**

# Reporte — El ensayo de alarmas vuelve a decir la verdad

- Fecha: 2026-12-26 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e6-observabilidad-proveedores-20261225-h32`, sobre `8957640a2` (condición 266)
- Peldaño de evidencia alcanzado: `VERIFIED`. Solo cambia el ensayo; ningún servicio ni regla de alarma.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | El ensayo termina en PASS (antes: 5 fallas) | `PYTHON=python3 bash despliegue/ensayos/alarmas/ensayo_alarmas.sh` | rc 0 · [antes](./evidencia/antes.txt) · [después](./evidencia/despues.txt) |
| H1.S1.M2 | Sacando cada dato de partida suena solo su alarma | el mismo ensayo sin cada línea | PASS · [salida](./evidencia/sigue-detectando.txt) |

## A medias
Ninguna.

## Pendiente
Ninguna.

## Evidencia
```text
fallas: 0
ENSAYO DE ALARMAS: PASS
```
- Capturas: ninguna, sin cambio visual. Todos los datos son sintéticos; la cotización usa valor 1 y la dirección `ensayo.invalid`.

## No cubierto
- Las alarmas que salen de Prometheus: el ensayo las informa «sin evaluar».

## Desvíos del plan
- `antes.txt` se corrió sobre la rama de la condición 261, sin el caso de ALR-64.

## Riesgos residuales
- Nadie corre este ensayo en CI: por eso quedó en rojo sin aviso. Una alarma nueva puede volver a romperlo.

## Decisiones y ambigüedades
- Se corrigieron los datos de partida y no lo que el ensayo exige.
