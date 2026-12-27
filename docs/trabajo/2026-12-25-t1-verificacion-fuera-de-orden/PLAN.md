# Plan — Identidad aprobada que llega antes que la iniciada

- Fecha: 2026-12-25 · Repos afectados: este · Predecesor: `2026-12-25-t1-orden-del-outbox` (condición 164)
- Resultado observable: nadie con la identidad aprobada queda «en revisión» para siempre, y a quien ya quedó así se lo activa.
- Kill-test: aplicar la aprobada antes que la iniciada; si después la cuenta no se activa, esto no está hecho.

## Alcance
- IN: el oyente de identidad, la alarma, la puesta al día y la consulta de kyc que necesita, y el instructivo de reproceso.
- OUT: el orden al publicar (condición 166), los demás oyentes, correr nada en TEST.
- Ambigüedades registradas: ninguna. La orquestadora decidió rechazar y reintentar, con salida visible, y hacer la puesta al día.

## H1 — Ninguna aprobada se da por atendida sin activar
**CA:** Dado que la aprobada llega primero, cuando se atiende, entonces se rechaza, se reintenta y activa al llegar la iniciada.
**DoD:** pruebas con los dos órdenes, repetidas, a la vez y con la iniciada que no llega nunca.
**Estado:** HECHO

### H1.S1 — Código, alarma y puesta al día
**CA:** lo que no se puede resolver solo queda a la vista y con un paso para resolverlo.
**DoD:** `:servicios:identidad:check :servicios:kyc:check` y la corrida con los dos servicios reales.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Rechazar la aprobada sobre una cuenta sin iniciar | no se marca y se reintenta | `integrationTest --tests '*CUActivacionPorKyc*'` | HECHO |
| H1.S1.M2 | Alarma ALR-41 y su instructivo con la consulta | se dispara con una persona trabada y se resuelve | `evaluar_alarmas.py` y `*AlarmasContratoTest` | HECHO |
| H1.S1.M3 | kyc contesta quién está aprobado y vigente hoy | rechazada, vencida o reabierta después no vuelve | `integrationTest --tests '*CUAprobadasVigentes*'` | HECHO |
| H1.S1.M4 | Puesta al día: contar y aplicar | sólo activa las que kyc confirma, con registro | `integrationTest --tests '*CUPuestaAlDia*'` | HECHO |
| H1.S1.M5 | Probarla con los dos servicios reales | cuenta, activa, y la segunda vez no hace nada | corrida con `identidad` y `kyc` levantados | HECHO |
| H1.S1.M6 | Corregir el instructivo de reproceso | el comando arranca en `identidad` | la misma corrida | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Activar a quien no corresponde | alguien opera sin deber | pregunta a kyc hoy, precondición en la escritura, primero contar |
| La iniciada no llega nunca | la aprobada termina en la cola de fallos | alarma y reproceso |
