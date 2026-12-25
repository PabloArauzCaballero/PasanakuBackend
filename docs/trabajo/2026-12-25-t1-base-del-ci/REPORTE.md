> **AVANCE: 5 / 5 — 100 %.**

# Reporte — El CI de dev compara contra la última corrida verde (T1)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md)
- Peldaño de evidencia alcanzado: `TESTED` en local. Falta verlo correr en un push a dev.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Elige la última verde de confianza, o corre todo | `python3 -I scripts/ci/test_base_del_ci.py` | 18 de 18 |
| H1.S1.M2 | Clasificar rutas, portal del socio y capturas usan la misma base | lectura de `ci.yml` | YAML válido |
| H1.S1.M4 | En un PR no se cuenta como propio lo que dev sumó después de abrirlo | la misma prueba, y #1007 real | 529 archivos con iOS → 81 sin iOS |
| H1.S1.M3 | El control de capturas ya puede fallar en un push a dev | `sin_capturas.sh` con una captura agregada | antes OK; ahora falla y la nombra |
| H1.S2.M1 | La corrida a mano escanea desde la última historia revisada completa hasta su commit | `bash scripts/ci/test_escanear_secretos.sh` | 5 de 5: un secreto nuevo, uno escondido al resolver una fusión y la falta de punto de partida dan rojo |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
```text
push de 971a29d0a comparado con event.before     18 archivos ·  frontend, contracts, mobile y dependencies en false
el mismo push desde la última verde 0391f473c  1138 archivos ·  los cuatro en true
```
- #1007 (6243b993f) unido a dev 971a29d0a: con `base.sha`, 529 archivos y `mobile=true`; con la base calculada, 81 y
  `mobile=false`.
- Una corrida verde sirve de base si corrió todo (lanzada a mano) o si es de un push a dev cuyo `ci.yml` ya usaba este
  guion: así cada una se apoya en otra de confianza. Las verdes anteriores a este cambio no sirven.
- Contra la API real, hoy no hay ninguna de confianza y contesta «corre todo».
- Escaneo de secretos: a mano, la acción no recibía rango y revisaba todas las ramas (115 hallazgos). R4 revisó los 102 de
  la historia de dev hasta 971a29d0a, uno por uno: identificadores de ejemplo, claves de pruebas locales, rellenos para
  probar el enmascarado, secretos sintéticos y un vector público. **Ninguna credencial real.** Desde ahí hasta la punta de
  #1069: 8 commits, sin hallazgos.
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
- El punto de partida del escaneo es el último commit con la historia **completa** revisada, escrito en el guion, y no «el
  último push con escaneo verde»: ese push solo miró sus propios commits y dejaría sin escanear lo de las corridas
  canceladas. Es más estricto, no depende de la API y se adelanta con una revisión escrita. No agrega excepciones a
  `.gitleaksignore`. A confirmar por R4.
- main también usa el guion, sin aceptar las lanzadas a mano: tiene un job que solo corre en su propio push.
