> **AVANCE: ver tabla; cierre parcial en curso (1 de 8 filas cerradas: H3.S1.M4 y su espejo H1.S1.M16).**

# Reporte — dec10 lote6
- Peldaño: H3.S1.M4 VERIFIED (Playwright real contra `ng serve`, red simulada declarada); resto sin tocar aún.

## Completado
| ID | Qué | Comando | Resultado |
|---|---|---|---|
| l3l5 H3.S1.M4 / dec6-a H1.S1.M16 | Pantalla CU-132 con 4 estados, 3 viewports × 2 temas | `npx playwright test e2e/visual-parametros-financieros.e2e.ts --workers=1 --retries=0` | 17 passed; vitest configuracion 56/0; capturas en evidencia/capturas |

## A medias
Ninguna cerrada como tal todavía; ver Pendiente.

## Pendiente
| ID | Estado |
|---|---|
| l3l5 H1.S1.M7 (+ dec6-a H1.S1.M15) | TODO |
| l3l5 H1.S2.M7 (+ dec6-a H1.S1.M4) | TODO |
| l4l6 H1.S4.M4 (+ dec6-b H3.S1.M2) | A MEDIAS |

## Evidencia
Capturas: evidencia/capturas/*.png (revisadas: móvil oscuro).
## No cubierto
Doble de red en el E2E; no se ejercitó contra el backend real.
## Desvíos del plan
Ninguno.
## Riesgos residuales
Ninguno nuevo.
## Decisiones y ambigüedades
Ninguna.
