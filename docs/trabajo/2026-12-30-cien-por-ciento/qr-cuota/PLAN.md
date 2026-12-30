# Plan — emisión de la orden de cobro de una cuota por QR externo

- Fecha: 2026-12-30 · Repos afectados: PasanakuBackend · Predecesor: `2026-12-27-cierre-recorridos` H1.S2.M4 (origen: a1 H4.S3.M11)
- Rama: `claude/cien-qr-cuota-20261230` (desde `claude/f1-union-nube-20261230`, con `origin/dev` unida)
- Resultado observable: quien tiene una cuota propia puede pedir su QR externo y la cuota se acredita solo con el aviso firmado de la pasarela.
- Kill-test: pedir la orden de una cuota por HTTP contra la pila desechable; si no existe la ruta o el mayor no cuadra, no está hecho.

## Alcance
- IN: emisión desde `aportes`, contrato, interruptor apagado por defecto, pruebas, recorrido del grupo.
- OUT: `garantia`, ERP, `tarifas`; encender interruptores; servidor, `main`, `dev`, `test`, ramas ajenas; PR.

## H1 — La cuota se puede cobrar por QR externo (nace apagado)
**CA:** Dado un participante con una cuota propia pendiente y el interruptor encendido en pruebas, cuando pide la orden dos veces, entonces recibe la misma orden; el aviso firmado la acredita una vez.
**DoD:** `:contractTest`, `:integrationTest`, `testBarrido`, `scripts/verificar_*.py`, recorrido del grupo con 0 MAL.
**Estado:** A MEDIAS

### H1.S0 — Rama y descubrimiento
**CA:** la rama se puede empujar y se conoce lo existente. **DoD:** `git push` con salida 0. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S0.M1 | Comprobar que se puede empujar | el push no responde 403 | `git push -u origin claude/cien-qr-cuota-20261230` → 0 | HECHO (rama nueva creada en el remoto) |
| H1.S0.M2 | Inventario de lo que ya existe | rutas y archivos citados | `grep` sobre aportes, contrato y app | HECHO |

### Hallazgos (H1.S0.M2)
- Existen: `aportes/.../CU21EmitirOrdenDeCobro` (sin llamador en `src/main`), tabla `aportes.orden_cobro` con `uq_orden_cobro_idem`,
  webhook firmado `CU100RecibirWebhookPasarela` + `AcreditacionDeOrdenDeCobro`, outbox `aportes.aporte_cobrado`,
  `PasarelaDePagos` con su doble `PasarelaSimulada`, rutas `/qr/simulador/**`. No hay ruta HTTP de emisión ni pantalla en la app.
- La salida del 2026-12-27 (a1 H4.S3.M11) dio este camino por cerrado («código sin uso, a retirar»). El pedido de hoy lo revive: se
  implementa apagado y la contradicción queda como pregunta al dueño.

### H1.S1 — Emisión desde `aportes`
**CA:** el CA del hito. **DoD:** `./gradlew :servicios:aportes:test :servicios:aportes:webTest :servicios:aportes:integrationTest :servicios:aportes:contractTest`. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Contrato `emitirOrdenDeCobroDeCuota` y `AP-CU21-21` | la operación está publicada y genera | `./gradlew :servicios:aportes:openApiGenerate compileJava` | HECHO — `evidencia/gates.txt` |
| H1.S1.M2 | Caso de uso, ruta e interruptor en false | compila; apagado responde AP-CU21-21 sin escribir | prueba por HTTP | HECHO — `evidencia/gates.txt` |
| H1.S1.M3 | Pruebas correcto, límite, inválido y matriz negativa | 401, 403, cuota ajena, dos pedidos una orden, aviso doble acredita una vez, importe distinto no acredita | `integrationTest --tests '*CuotaPorQr*'` | HECHO — `evidencia/gates.txt` |
| H1.S1.M4 | Regenerar clientes, catálogos, compose, Postman, simulado | sin divergencia | `bash scripts/regenerar.sh` → 0 | HECHO — `scripts/regenerar.sh` al día; `yarn workspace @aportaya/simulado build` sin archivos sueltos |
| H1.S1.M5 | Gates | contractTest, integrationTest, testBarrido, `verificar_*.py` en verde | salidas en `evidencia/` | HECHO — `evidencia/gates.txt` |

### H1.S2 — Recorrido y cierre
**CA:** ciclo de grupo iniciado con cuota por QR externo, 0 MAL, mayor cuadrado. **DoD:** salida de `guiones/grupo_umbral.py`. **Estado:** A MEDIAS

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Pila desechable arriba | servicios sanos | healthchecks | HECHO — `evidencia/grupo-cuota-qr.txt` |
| H1.S2.M2 | Recorrido con QR externo, asientos y cuadre | 0 MAL; debe = haber | salida en `evidencia/` | A MEDIAS — anda: cuotas por QR 0 MAL, mayor cuadrado, grupo FINALIZADO. No anda: el paso «registro al sumar» (P5u) FAIL. Falta: la decisión de Cumplimiento (DECISION_REQUIRED) y repetir el guion. Rama y código compilan |
| H1.S2.M3 | Cerrar H1.S2.M4 y a1 H4.S3.M11 si el CA se cumple | estado con salida enlazada | `plan_status.py` | BLOQUEADO — DECISION_REQUIRED: el CA de a1 H4.S3.M11 no se cumple por la cuota por QR; lo destraba Cumplimiento. No se cerró ninguna fila |

## Decisiones tomadas sin confirmación
- Una sola orden vigente por cuota: un segundo pedido (con otra clave) devuelve la misma mientras no venza y el importe no cambie.
- Vigencia sin valor por omisión (`CUOTA_POR_QR_VIGENCIA`): encendido sin ella, `aportes` no arranca. No se inventa el plazo.
- Con la cuenta suspendida (sesión restringida) no se emite (falla cerrado).

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| La decisión del 2026-12-27 dejó la cuota por QR externo como camino cerrado (410 AP-CU21-11) | Puede haber contradicción con este pedido | Verificarlo en H1.S0.M2 antes de escribir código |
