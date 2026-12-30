> **AVANCE: 2 / 2 — 100 %.**

# Reporte — La prueba de accesibilidad del tablero espera a la pantalla (T1)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/t1-permisos-reales-20261225-h11`
- Peldaño de evidencia alcanzado: `TESTED`

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Causa reproducida | sonda que corre axe apenas aparece el buscador | las mismas dos violaciones, 3 de 3 veces |
| H1.S1.M2 | La prueba espera por condición | `yarn playwright test --retries=0 --repeat-each=5 accesibilidad.e2e` | 5 de 5 en verde |

**Clase:** `TEST_BUG`. Angular crea el buscador y la campana unos 60 ms antes de ponerles `aria-expanded` y su nombre. Si axe corre en
ese intervalo, los ve incompletos. La persona no llega a usarlos así.

## A medias
Ninguna.

## Pendiente
Ninguna de este plan.

## Evidencia
```text
VENTANA {"sin":true,"campana":null,"ms":57.2,"axe":["aria-required-attr","button-name"]}
VENTANA {"sin":true,"campana":null,"ms":66,"axe":["aria-required-attr","button-name"]}
VENTANA {"sin":true,"campana":null,"ms":58.2,"axe":["aria-required-attr","button-name"]}
```
- Artifact de capturas: ninguno: sin cambio visual.

## No cubierto
- Las demás pruebas con axe usan otras esperas y no se revisaron una por una.

## Desvíos del plan
- El plan se escribió con la corrección hecha. La sonda no se versiona.

## Riesgos residuales
- Ninguno conocido.

## Decisiones y ambigüedades
- Sin espera fija, sin reintentos y sin quitar reglas de axe.
