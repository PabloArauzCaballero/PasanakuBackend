> **AVANCE: 4 / 4 — 100 %.**

# Reporte — El resto del chat, probado con el rol real, y quitar una reacción (T1)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/t1-permisos-reales-20261225-h4`, encima de #1084
- Peldaño de evidencia alcanzado: `TESTED` (PostgreSQL real y rol `svc_conversaciones`; sin probar en TEST)

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Se encontró que quitar una reacción falla siempre | `:servicios:conversaciones:integrationTest` | 155 pruebas, 1 roja |
| H1.S1.M2 | El servicio puede borrar en `reaccion_chat` y en ninguna otra | `python3 scripts/test_generar_permisos.py` | OK, 2 BORRABLES |
| H1.S1.M3 | Cada quien quita solo la suya | `--tests '*CU154*'` | verde; sabotaje: 1 roja |
| H1.S1.M4 | Todo el chat corre con el rol real | integración completa | 157 pruebas, 0 rojas, 0 salteadas |

**Causa.** `ReaccionRepositorio.quitar` borra la fila y ningún servicio recibe DELETE por omisión. Las pruebas corrían con el
dueño de la base, que se saltea los permisos.

**Las cuatro condiciones de la orquestadora.** La reacción es de quien la quita: la condición va en el mismo `DELETE`. Hay prueba
negativa con el otro lado de la conversación y con un extraño. Poner y quitar dejan su evento en el feed. Y una prueba fija la
lista de tablas con DELETE o TRUNCATE de `svc_conversaciones`.

## A medias
Ninguna.

## Pendiente
Ninguna de este plan.

## Evidencia
```text
antes:    CU154ReaccionarTest  ERROR: permission denied for table reaccion_chat
sql:      +GRANT DELETE ON conversaciones.reaccion_chat TO svc_conversaciones;
ahora:    157 pruebas, 0 rojas, 0 salteadas
sabotaje: [sin reaccion propia no toca la ajena]  expected: 1  but was: 0
tope:     conversaciones  27 operaciones, 27 con rol real, 0 huecos
```
- Artifact de capturas: ninguno, sin cambio visual.

## No cubierto
- No se probó en TEST ni con la app.
- Que una base ya desplegada reciba el permiso al reaplicar el esquema lo cubre el control de #1069, que no entró todavía.

## Desvíos del plan
- La orquestadora lo pidió dentro de #1084. Va aparte porque #1084 es urgente y su punta ya estaba anotada para entrar.

## Riesgos residuales
- Ninguno nuevo: la política de fila sigue pidiendo sistema para borrar.

## Decisiones y ambigüedades
- Dar DELETE sobre una sola tabla en vez de sumar una columna al modelo: lo decidió la orquestadora.
