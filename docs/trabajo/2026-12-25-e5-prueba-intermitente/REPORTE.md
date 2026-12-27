# Reporte — Prueba intermitente de avisos entre réplicas

> **AVANCE: 3 / 3 — 100 %.**

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e5-soporte-20261225-h17`
- Peldaño de evidencia alcanzado: `TESTED`. La corrida se hizo sobre la rama `-h15`, que contiene a esta.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | El fallo sale siempre, no «a veces» | las dos clases con 6000 eventos sembrados | FAILED, 4 pruebas |
| H1.S1.M2 | Con la misma siembra, pasan | mismo comando | PASS |
| H1.S1.M3 | El módulo entero con 8 procesos ocupando 4 núcleos | `:servicios:conversaciones:integrationTest --rerun` | PASS, 189 pruebas |

**Causa (`TEST_BUG`).** La base es una sola para todo el módulo. Las otras pruebas dejan eventos sin publicar en
`conversaciones.evento_dominio` y nadie los releva hasta que arranca una de estas dos clases. El relevo saca primero lo
más viejo, de a 100. Medido en la suite completa: 650 eventos ajenos adelante, unos 10 segundos para sacarlos sin carga.
La espera de la prueba es de 20: una máquina el doble de lenta la pasa. Sola, la clase no tiene cola, y por eso
repetirla aislada siempre daba verde (4 de 4 con carga).

**Arreglo.** Al empezar, la clase da por publicado lo ajeno. El relevo real sigue publicando los eventos propios. No se
subió ninguna espera, no se agregaron reintentos y no se tocó ninguna aserción.

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
```text
Suite completa, cola vista desde afuera (antes del arreglo)
15:42:03 PENDIENTE:650
15:42:12 PENDIENTE:451 PUBLICADO:117 TOMADO:83
15:42:16 PENDIENTE:151 PUBLICADO:441 TOMADO:59
15:42:20 PUBLICADO:651

Con 6000 eventos sembrados, antes del arreglo
AvisosDeSoporteResilienciaTest … FAILED  [el relevo publica el evento]
CU153DosReplicasTest … FAILED  no llego un marco evento en PT20S
BUILD FAILED in 2m 28s

Con la misma siembra, después
BUILD SUCCESSFUL in 1m 22s

Módulo completo con carga, sin siembra
BUILD SUCCESSFUL in 3m 17s — 189 pruebas, 0 fallas
```
- Artifact de capturas: ninguno: sin cambio visual.

## No cubierto
- No se tuvo el registro de la falla original de `CU153DosReplicasTest`: se reprodujo el mecanismo, no aquella corrida.
- Si un aviso se publica justo cuando una réplica recién arranca, antes de que su consumidor fije la posición, ese
  aviso puede perderse hasta el siguiente evento o la reconexión. Es una hipótesis leída en el código, no observada.

## Desvíos del plan
El plan se escribió después del diagnóstico y no antes: el pedido empezó como una averiguación.

## Riesgos residuales
Una prueba nueva que use el relevo sobre la base compartida tiene que llamar a `apartarEventosAjenos()`.

## Decisiones y ambigüedades
ninguna
