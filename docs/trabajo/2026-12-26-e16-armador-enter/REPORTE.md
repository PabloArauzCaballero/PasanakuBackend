# Reporte — Armador de tableros: repetir Enter no toca el indicador de al lado (condición 316)

> **AVANCE: 3 / 3 — 100 %.** Falta el visto de otra sesión y la CI.

- Fecha: 2026-12-26 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e16-armador-enter-20261226`, sobre `dev` 2dbb9fbc1
- Peldaño: `VERIFIED` en Chromium, con respuestas simuladas. No `REGRESSION_VERIFIED`: el E2E completo lo corre la CI.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | La prueba muestra la falla con el código de `dev` | `playwright test tableros-foco` | Rojo por esto: `evidencia/1-antes-en-rojo.txt` |
| H1.S1.M2 | Repetir o mantener Enter (o Espacio) agrega o quita uno solo, y no deshace un movimiento en la punta | la misma, 10 veces | 20 de 20: `evidencia/2-despues.txt` |
| H1.S1.M3 | Lo demás sigue igual | unitarias de `propios`; `tableros-propios` y `tableros-foco`; typecheck, eslint y `verificar_frontend.py` | 15 de 15; 6 de 6; los tres en 0 |

## A medias
Ninguna.

## Pendiente
Ninguna del plan. Para entrar a `dev`: visto de R6 o de otra sesión, y CI.

## Evidencia
`evidencia/`: 1, antes; 2, después; 3, unitarias; 4, regresión de tableros en navegador.

## No cubierto
- Firefox y Safari, lector de pantalla y servidor real.
- El resto del E2E del backoffice, que no toca este código.
- El doble clic del mouse: la lista sube y el segundo clic podría caer en el indicador siguiente. No se probó.

## Desvíos del plan
- La primera versión frenaba cualquier botón durante 500 ms, y `tableros-propios.e2e.ts` dio rojo con razón: quien se mueve a
  otro botón lo eligió. Ahora frena solo el botón al que el foco llegó solo. Esa prueba no se tocó.
- `tableros-foco.e2e.ts` apretaba Enter a los pocos milisegundos de que el foco cambiara: ahora adelanta el reloj 600 ms. No se quitó ninguna comprobación.

## Riesgos residuales
Quien agrega varios muy rápido con el teclado puede perder un Enter; el foco sigue visible y el siguiente anda.

## Decisiones y ambigüedades
500 ms, el tiempo de doble clic por omisión de Windows. A confirmar por R6.
