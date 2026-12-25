> **AVANCE: 3 / 3 — 100 %.**

# Reporte — El CI de dev compara contra la última corrida verde (T1)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md)
- Peldaño de evidencia alcanzado: `TESTED` en local. Falta verlo correr en un push a dev.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Elige la última verde de confianza, o corre todo | `python3 -I scripts/ci/test_base_del_ci.py` | 13 de 13 |
| H1.S1.M2 | Clasificar rutas, portal del socio y capturas usan la misma base | lectura de `ci.yml` | YAML válido |
| H1.S1.M3 | El control de capturas ya puede fallar en un push a dev | `sin_capturas.sh` con una captura agregada | antes OK; ahora falla y la nombra |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
```text
push de 971a29d0a comparado con event.before     18 archivos ·  frontend, contracts, mobile y dependencies en false
el mismo push desde la última verde 0391f473c  1138 archivos ·  los cuatro en true
```
- Una corrida verde sirve de base si corrió todo (lanzada a mano) o si es de un push a dev cuyo `ci.yml` ya usaba este
  guion: así cada una se apoya en otra de confianza. Las verdes anteriores a este cambio no sirven.
- Contra la API real, hoy no hay ninguna de confianza y contesta «corre todo».
- Artifact de capturas: ninguno: sin cambio visual

## No cubierto
- El primer push a dev con este cambio no se vio correr todavía.
- Una corrida lanzada a mano desde otra rama se acepta por su commit: tiene que estar en la historia de dev.

## Desvíos del plan
- El control de capturas no estaba en el pedido como falla: en un push a dev descontaba todo lo que ya está en dev, y no
  podía dar rojo nunca. Se corrigió porque usa la misma base.

## Riesgos residuales
- Mientras no haya una verde de confianza, cada push a dev corre todo: tarda más. Se corta con la primera que termine.

## Decisiones y ambigüedades
- main también usa el guion, sin aceptar las lanzadas a mano: tiene un job que solo corre en su propio push.
