> **AVANCE: 2 / 2 — 100,0 %.** Microtareas cerradas; el hito sigue A MEDIAS porque la causa no está demostrada.

# Reporte — Captura intermitente en las pruebas de la web

- Fecha: 2026-12-31 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-captura-intermitente-20261231` · Peldaño: `TESTED` (pruebas de pantalla en verde en la CI)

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
| H1.S1.M2 | Los dos apoyos comunes esperan el dibujo; las pruebas de pantalla pasan | CI del PR #1286, corrida 52913103627 (44c33b25fb) | PASS: web 61 passed; backoffice 6, 832 y 818 passed, sin fallas ni inestables; `evidencia/ci-52913103627.txt` |
| (extra) | La prueba de invitación repetida con el arreglo | `playwright test invitacion.e2e.ts --repeat-each=60 --retries=0` en la Mac | PASS: 300 passed; `evidencia/invitacion-repeat-each-60.txt`. En la Mac la falla nunca se reprodujo: no prueba la causa |

## A medias
### H1 — Causa y arreglo
- Qué anda: el apoyo común espera el dibujo y las pruebas de pantalla pasan en la CI.
- Qué no anda: la causa sigue sin demostrar. La reproducción fue sobre una página sintética y la comparación justa (1 en 5311 contra 0 en 5303) no es concluyente.
- Qué falta exactamente: una medición concluyente con la página de invitación, o un rojo nuevo con su traza que confirme o descarte la causa. Las filas espejo (kong H6.S1.M10, dec3-cierres H1.S1.M8, dec3-correcciones-c H1.S1.M6, s5 H1.S1.M3) siguen A MEDIAS por esto.
- Dónde quedó: `apps/backoffice/e2e/apoyo/`, ya integrado.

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
