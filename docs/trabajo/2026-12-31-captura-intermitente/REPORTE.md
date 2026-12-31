> **AVANCE: 1 / 2 — 50,0 %.** Medido y corregido en los apoyos comunes; falta ver la CI en verde.

# Reporte — Captura intermitente en las pruebas de la web

- Fecha: 2026-12-31 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-captura-intermitente-20261231` · Peldaño: `RUNS`

## Causa
Muy probable, no demostrada: la captura se pide antes de que el navegador dibuje un cuadro del tamaño nuevo.
- En las tres trazas guardadas, la captura sale 15 a 72 ms después de cambiar el tamaño.
- Con carga, en Linux: **sin esperar, 11 fallas en 7599 capturas; esperando dos cuadros, 0 en 7372**. Mismo mensaje.
- Reserva: las fallas salieron juntas en dos máquinas, así que no son sucesos independientes. En la Mac no se reprodujo.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Falla reproducida sin la espera y no con ella | `medir.cjs` en GitHub, corridas 52898663608 y 52901572256 | `evidencia/medicion.txt` |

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
- El flujo temporal de medición se borró al terminar.

## Riesgos residuales
- Si la causa fuera otra, la falla puede volver; el apoyo sigue dejando en el registro el estado de la página.

## Decisiones y ambigüedades
- Sin reintentos ni plazos: se espera por una condición del navegador.
