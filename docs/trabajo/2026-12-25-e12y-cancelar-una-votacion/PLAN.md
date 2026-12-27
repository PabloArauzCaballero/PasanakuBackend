# Plan — Quién puede cancelar una votación (condición 195)

- Fecha: 2026-12-25 · Repos afectados: pasanakubackend (grupos; en H2 además identidad, notificaciones y backoffice) · Predecesor: condición 185
- Resultado observable: una votación la cancela solo quien la propuso y mientras nadie votó; quien administra el grupo no puede bajar una ajena.
- Kill-test: con un voto puesto, o siendo quien administra, `POST /acuerdos/{id}/cancelacion` responde 200.

## Alcance
- IN: `cancelarAcuerdo` y el voto en `grupos`; el freno por abuso de Soporte o Riesgos (H2).
- OUT: encender disolución, reemplazo o traspaso; cancelar una gestión de `garantia`.
- Ambigüedades registradas: el voto de quien propuso también cuenta como voto. Decisión provisoria de la orquestadora (2026-12-25): sí; la confirma el usuario antes de producción.

## H1 — Cancelar no pisa votos
**CA:** Dada una votación abierta, cuando la quiere cancelar otra persona o ya tiene un voto, entonces sigue abierta.
**DoD:** `./gradlew :servicios:grupos:build :servicios:grupos:integrationTest` en verde y controles en 0.
**Estado:** HECHO

### H1.S1 — Servidor
**CA:** la regla vale también con un voto y una cancelación a la vez.
**DoD:** la tabla.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Solo quien la propuso | Quien administra recibe lo mismo que un extraño, `AP-CU63-01` | `CU63CancelarTest` → PASS | HECHO |
| H1.S1.M2 | Solo sin votos | Con un voto, 422 `AP-CU63-10` y sigue `ABIERTO` | `CU63CancelarTest` → PASS | HECHO |
| H1.S1.M3 | Voto y cancelación a la vez | Gana uno: nunca queda cancelada con un voto | prueba con dos transacciones reales → PASS | HECHO |
| H1.S1.M4 | Contrato y caso de uso | grupos 3.18.0 y CU-63 dicen lo mismo que el código | `verificar_criterios.py`, `verificar_boveda.py` → 0 | HECHO |

## H2 — Frenar un abuso
**CA:** Dada una votación abusiva, cuando Soporte o Riesgos la frena con un motivo, entonces se detiene aunque tenga votos, todo el grupo recibe un aviso y queda quién y por qué.
**DoD:** suites de grupos y notificaciones, pantalla mirada en tres tamaños y dos temas.
**Estado:** HECHO

### H2.S1 — Servidor y aviso
**CA:** sin motivo o sin permiso no se frena nada.
**DoD:** la tabla.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Permiso propio para Soporte y Riesgos | Otro rol recibe 403 | prueba web de `grupos` y semilla dos veces → PASS | HECHO |
| H2.S1.M2 | Frenar con motivo, quién y cuándo guardados | Sin motivo, 400; el rastro no se edita | prueba de base con el rol del servicio → PASS | HECHO |
| H2.S1.M3 | Aviso a todo el grupo | Uno por integrante, sin nombrar a nadie ni el motivo interno | prueba de `notificaciones` → PASS | HECHO |

### H2.S2 — Pantalla
**CA:** se frena desde el backoffice, con confirmación y motivo.
**DoD:** la tabla.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S2.M1 | Buscar la votación y frenarla | Cuatro estados, sin doble envío | `yarn test:front` y capturas miradas | HECHO |
| H2.S2.M2 | La app avisa a quien propuso, antes de votar, que después no va a poder cancelar | El aviso se ve antes de confirmar el voto, y solo a quien propuso | `flutter test` y capturas miradas | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Un voto entra mientras se cancela | Se pierde un voto | Los dos toman el candado de la fila antes de mirar |
