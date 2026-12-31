> **AVANCE: 3 / 3 — 100 %.**

# Reporte — El gateway fuera de la red compartida y dos pruebas de pantalla

- Fecha: 2026-12-30 · Plan: [PLAN.md](./PLAN.md) · Peldaño: `TESTED`

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | El gateway sale de la red que comparten todas las aplicaciones del servidor | `python3 scripts/test_generar_compose.py` | 30 OK |
| H1.S1.M2 | El servidor simulado elige la ruta literal, como el real | `yarn vitest run pruebas/orden-de-rutas.spec.ts` | 3 pasan |
| H1.S1.M3 | La prueba exige ver el importe y a dónde vuelve antes de firmar | `playwright test visual-firmas-de-un-negocio` | 12 pasan |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
[salidas.txt](./evidencia/salidas.txt)

## No cubierto
- El compose nuevo todavía no se desplegó. En TEST se probó lo mismo sacando el gateway de esa red a mano: la web, la app y la API siguieron contestando.
- **Hasta desplegar este cambio, cada despliegue del stack vuelve a meter el gateway en la red compartida.** Hay que sacarlo a mano: `docker network disconnect coolify <gateway>`.

## Desvíos del plan
ninguno

## Riesgos residuales
- Los fronts siguen en las dos redes y buscan `gateway` por nombre: si otra aplicación usa ese nombre en `coolify`, les pasa lo mismo. Hoy ninguna lo usa.

## Decisiones y ambigüedades
ninguna
