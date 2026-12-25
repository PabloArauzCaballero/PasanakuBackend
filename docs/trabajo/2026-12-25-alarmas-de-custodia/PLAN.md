# Plan — Alarmas de custodia (ALR-33 y ALR-34)

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: `2026-12-25-e16-alarma-custodia` (la función que se lee)
- Resultado observable: si en custodia hay menos plata que la que debería haber, Tesorería y Contabilidad lo ven en la campana a los 15 minutos, sin importes.
- Kill-test: con un faltante cargado en la base, el evaluador entrando como `rol_alarmas` dice «en orden».

## Alcance
- IN: las dos reglas, el tiempo sostenido por regla, qué respalda lo que va en camino, sus procedimientos y pruebas.
- OUT: la función de la base (E16), ALR-35 (espera la función de E11), «tomar» una alarma y escalarla (condición 140).
- Ambigüedades registradas: si lo cobrado que todavía no llegó a la custodia (1.1.02) respalda. Supuesto: en TEST sí, porque la pasarela simulada nunca liquida; en cualquier otro ambiente no. A confirmar con Contabilidad.

## H1 — Un faltante o un sobrante en custodia se avisa solo
**CA:** Dado un faltante que dura 15 minutos, cuando el evaluador da su vuelta, entonces avisa una vez a cada rol; si dura menos, no avisa.
**DoD:** pruebas del evaluador, contratos de alarmas y ensayo contra la base real en verde.
**Estado:** HECHO

### H1.S1 — Reglas y evaluador
**CA:** las dos reglas se evalúan con el rol de las alarmas y sin leer cuentas ni importes.
**DoD:** los comandos de la tabla.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Una regla puede fijar su propio tiempo sostenido | 14 vueltas no avisan y 15 sí; las demás reglas siguen igual | `python3 despliegue/alertas/test_avisos.py` → OK | HECHO |
| H1.S1.M2 | Lo que va en camino respalda solo donde se enciende | sin la variable, o con un valor raro, rige lo estricto | `python3 despliegue/alertas/test_avisos.py` → OK | HECHO |
| H1.S1.M3 | ALR-33 y ALR-34 con su procedimiento | el contrato de alarmas las acepta | `./gradlew :plataforma:comun-pruebas:contractTest --tests '*Alarmas*'` → 0 fallas | HECHO |
| H1.S1.M4 | Suenan y se resuelven contra la base real | cuadrado, faltante, en camino y sobrante dan lo esperado con `rol_alarmas` | `bash despliegue/ensayos/alarmas/ensayo_custodia.sh` → PASS | HECHO |
| H1.S1.M5 | Se pueden dejar apagadas con su motivo (pedido de la orquestadora) | apagada no consulta ni avisa; al encenderla empieza de cero | `python3 despliegue/alertas/test_avisos.py` → OK | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| TEST sin la variable encendida | ALR-33 suena siempre en TEST | está en `despliegue/TEST.md` y en el aviso a F1 |
