> **AVANCE: 1 / 2 — 50,0 %.** Medido y corregido en los apoyos comunes; falta ver la CI en verde.

# Reporte — Captura intermitente en las pruebas de la web

- Fecha: 2026-12-31 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-captura-intermitente-20261231` · Peldaño: `RUNS`

## Causa
Muy probable, no demostrada: la captura se pide antes de que el navegador dibuje un cuadro del tamaño nuevo.
- En las tres trazas de la CI que se abrieron, la captura sale 15 a 72 ms después de cambiar el tamaño. Las trazas no están en esta carpeta; sus ids, en el PLAN.
- Las dos mediciones no se suman, porque se hicieron distinto:
  - **Por tandas (52898663608):** 10 fallas en 2288 capturas sin esperar y 0 en 2069 esperando. Cada condición corrió en máquinas distintas y las 10 fallas salieron en una sola, así que puede ser la máquina.
  - **Alternando en el mismo navegador (52901572256), la comparación justa:** 1 en 5311 sin esperar y 0 en 5303 esperando. **No es concluyente.**
- Las dos fallas dan el mismo mensaje que la CI. En la Mac no se reprodujo; de eso no quedó registro.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Falla reproducida en Linux con carga | `medir-por-tandas.cjs` (52898663608) y `medir.cjs` (52901572256) | `evidencia/medicion.txt` |

## A medias
### H1.S1.M2 — Esperar el dibujo antes de capturar
- Qué anda: `capturaDiagnosticada` y `capturar` esperan dos cuadros; los tipos cierran.
- Qué no anda: nada conocido.
- Qué falta exactamente: ver las pruebas de pantalla de la CI en verde.
- Dónde quedó: `apps/backoffice/e2e/apoyo/`.

## Pendiente
ninguna

## No cubierto
- Unas 60 pruebas visuales capturan por su cuenta tras cambiar el tamaño, sin este apoyo. Ninguna falló así en la CI.

## Desvíos del plan
- El flujo temporal de medición se borró al terminar. Carga usada: el doble de bucles ocupados que de núcleos y tres procesos de medición a la vez, tres tandas por condición.

## Riesgos residuales
- Si la causa fuera otra, la falla puede volver; el apoyo sigue dejando en el registro el estado de la página.

## Decisiones y ambigüedades
- Sin reintentos ni plazos: se espera por una condición del navegador.
