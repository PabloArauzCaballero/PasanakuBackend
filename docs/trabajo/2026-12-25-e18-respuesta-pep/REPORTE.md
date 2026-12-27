> **AVANCE: 1 / 1 — 100 %.**

# Reporte — La respuesta de la declaración PEP trae solo el identificador

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e18-respuesta-pep-20261225`
- Peldaño de evidencia: REGRESSION_VERIFIED en local. No se probó en un servidor.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Quien declara recibe solo el identificador; `exigeDiligenciaReforzada` y `nivelRiesgo` van siempre vacíos | `:servicios:cumplimiento:webTest` | PASS |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
- [`evidencia/pruebas.txt`](./evidencia/pruebas.txt). Capturas: ninguna, sin cambio visual.
- Seguridad (90.6): respuesta mínima (90.1.8). La prueba compara el cuerpo entero con dos resultados internos distintos y falla si algún campo vuelve a traer valor.

## No cubierto
- La app contra el servidor real. Hoy ninguna pantalla de este repositorio lee esos dos campos.

## Desvíos del plan
ninguno

## Riesgos residuales
- Los campos siguen en el contrato para no romperlo; se retiran en la próxima versión incompatible.

## Decisiones y ambigüedades
ninguna
