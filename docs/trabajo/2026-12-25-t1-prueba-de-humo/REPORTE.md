> **AVANCE: 4 / 4 — 100 %.**

# Reporte — La prueba de humo no puede pasar rota (T1)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/t1-permisos-reales-20261225-h10`
- Peldaño de evidencia alcanzado: `TESTED` en local; los dos flujos todavía no corrieron en GitHub

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Cada comprobación declarada tiene que responder OK | `revisar_humo.py --self-test` | 10/10 |
| H1.S1.M2 | Un rechazo por un motivo ajeno a la regla da FALLA | el caso R-UIF-07 como estaba | rojo |
| H1.S1.M3 | R-UIF-07 prueba la conclusión obligatoria | la base sin `ck_alerta_conclusion` | FALLA |
| H1.S1.M4 | Un solo veredicto para los dos flujos y `probar_humo.py` | `actionlint` | sin errores nuevos |

## A medias
Ninguna.

## Pendiente
Ninguna de este plan.

## Evidencia
```text
base recien creada:           159 OK de 159 declaradas · 0 problemas
base con semillas:            159 OK de 159 declaradas · 0 problemas
rota como en #985 (tres lineas de mas; «FALLA» no aparece nunca en la salida):
  158 OK de 159 declaradas · 2 problemas
  ERROR del motor: syntax error at or near "ELSE"
  no respondio: OK    · R-AUD-01 las 70 tablas append-only están selladas
R-UIF-07 como estaba:
  FALLA · … → rechazado por otro motivo: null value in column "regla_monitoreo_id"
```
- Artifact de capturas: ninguno: sin cambio visual.

## No cubierto
- `probar_humo.py` no se corrió entero: usa un contenedor con otro nombre. Su veredicto es el mismo código.

## Desvíos del plan
- Aparecieron dos cosas no pedidas y se agregaron al plan: el rechazo por otro motivo y el caso R-UIF-07, que nunca había
  probado su regla. La restricción existe y funciona; lo que fallaba era la prueba.

## Riesgos residuales
- Quitar una comprobación del archivo baja lo declarado y no da rojo: se ve en el diff.
- Un caso nuevo con el nombre armado en vez de un texto fijo da rojo, con ese mensaje.

## Decisiones y ambigüedades
- Cuentan como rechazo de una regla: CHECK, UNIQUE, EXCLUDE, trigger, columna generada y permiso.
