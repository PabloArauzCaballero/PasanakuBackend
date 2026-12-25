> **AVANCE: 3 / 3 — 100,0 %.**

# Reporte — Ningún evento se emite sin que alguien lo escuche o se explique por qué (T1)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/t1-permisos-reales-20261225`
- Peldaño de evidencia alcanzado: TESTED. Falta el CI.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | El control distingue «informativo» de «falta quien lo escuche» | `--self-test` | PASS, 10/10 |
| H1.S1.M2 | De 296 eventos, 73 tienen oyente; los otros 223 están declarados | `verificar_eventos_sin_oyente.py` | salida 0 |
| H1.S1.M3 | Paso 6b5 del CI | `.github/workflows/ci.yml` | YAML válido; falta verlo correr |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
- `evidencia/control.txt`. Artifact de capturas: ninguno, sin cambio visual.

## No cubierto
- Quedan 148 en `sin_revisar`. Se leyeron primero los que tocan a una persona o plata; los demás no se miraron uno por uno.
- Lo que falta se dedujo leyendo quién emite y quién escucha; no se ensayó con Kafka.
- Que el oyente esté encendido o haga lo correcto: el control solo dice que existe.
- Un evento que se guarda y se consulta por HTTP aparece igual sin oyente: se declara informativo con ese motivo.

## Desvíos del plan
ninguno

## Riesgos residuales
- 63 huecos declarados, 27 de dinero; seis esperan dueña. El control evita que se sumen más; no los arregla.

## Decisiones y ambigüedades
- Notificaciones no puede escuchar ningún hecho de Cumplimiento, salvo cuatro aprobados por nombre.
- Resolver un hueco no pone en rojo a nadie: el control avisa, y `--bajar` limpia la declaración. Así las ramas de cada
  dueña no chocan por esa lista.
- Los emitidos salen de `registrar_esquemas.py` y los oyentes de `listar_topicos.py`, sin un tercer lector del código.
