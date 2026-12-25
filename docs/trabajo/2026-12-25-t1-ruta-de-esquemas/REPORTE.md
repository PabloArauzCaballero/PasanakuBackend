> **AVANCE: 2 / 2 — 100 %.**

# Reporte — La conexión de prueba ve los mismos esquemas que el servicio desplegado (T1)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/t1-permisos-reales-20261225`
- Peldaño de evidencia alcanzado: `TESTED`.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | `ComoElServicio.conRol` aplica el `search_path` que la base le fija a ese rol | `./gradlew :plataforma:comun-pruebas:integrationTest` | PASS |
| H1.S1.M2 | El hueco no tapaba ninguna falla en dev | `./gradlew --no-build-cache --continue integrationTest` | 4525 pruebas, 0 fallas, los 17 servicios |

PostgreSQL aplica `ALTER ROLE … SET search_path` al iniciar sesión con el rol, no al tomarlo. La conexión de prueba lo toma,
así que veía todos los esquemas: un nombre ajeno sin calificar pasaba acá y habría fallado desplegado. Lo encontró E14.

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
```text
> Task :servicios:… integrationTest   (los 17 servicios, sobre dev 6849329f2)
BUILD SUCCESSFUL in 17m 16s
```
- Artifact de capturas: ninguno: sin cambio visual

## No cubierto
- Las 111 clases que toman el rol con `SET ROLE` por su cuenta siguen viendo todos los esquemas en ese tramo.
- Las ramas todavía sin integrar: al unirse, una consulta sin calificar puede quedar en rojo, y sería un defecto real.

## Desvíos del plan
ninguno

## Riesgos residuales
ninguno nuevo

## Decisiones y ambigüedades
- La ruta se lee de la base y no se repite en Java, para que no puedan divergir. Si el rol no tiene una, la prueba falla.
