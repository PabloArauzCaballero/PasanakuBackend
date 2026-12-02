# Plan — EJEC-7b · Moneda en el resto de los contratos (B-10) y R7-18

- Fecha: 2026-12-02 · Repos: PasanakuBackend · Orquestadora: session_01979NUjuGtxGjtpR6w8PLXu · Predecesor:
  `docs/trabajo/2026-12-01-ejec7-importe-con-moneda/` (integrado en `claude/nice-mayer-29szbv` @ e950b783).
- Rama: la orquestadora pidió una rama NUEVA `claude/mvp-ejec7b-moneda-resto`. Esta sesión solo tiene permiso de push
  sobre `claude/mvp-ejec7-importe-con-moneda`. Desvío declarado: esa rama se avanzó por fast-forward a
  `origin/claude/nice-mayer-29szbv` @ e950b783 (la misma base pedida) y el trabajo va ahí. La rama nueva se puede crear
  desde el SHA final.
- Resultado observable: (1) CU-14 no adopta un contra-asiento que no sea el inverso exacto del original; (2) los importes
  de los contratos de cumplimiento, garantia, organizador y tarifas viajan con su `moneda` ISO-4217, tomada de su fuente real.
- Kill-test: el caso de REV-7 (un contra-asiento de 1.00 sobre un original de 300.00, escrito por fuera) queda adoptado
  y la reversa se ejecuta; o un importe de esos contratos sigue sin `moneda`, o la trae de un literal.

## Alcance
- IN: `servicios/nucleo-financiero/**` (R7-18); `servicios/{cumplimiento,garantia,organizador,tarifas,inversiones}/**`
  (B-10); los derivados de sus generadores (postman, catálogos, clientes) y la bóveda que los describe.
- OUT: `servicios/aportes/**` y `servicios/grupos/**` (ramas abiertas de EJEC-8 y EJEC-11): quedan como pendientes.
  `apps/**` salvo derivados generados.
- Ambigüedades: se registran por campo cuando no exista fuente real de moneda.

## H1 — R7-18: la adopción exige el inverso exacto
**CA:** Dado un asiento con un contra-asiento escrito por fuera que no es su inverso (1.00 sobre 300.00), cuando se autoriza
el reverso, entonces se rechaza con un código de contrato, no se escribe nada y la solicitud sigue pendiente; con el
inverso exacto, se adopta como antes.
**DoD:** prueba roja → verde; regresión.
**Estado:** EN CURSO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Prueba del caso REV-7 en ROJO (contra 1.00 sobre 300.00) | hoy se adopta: la prueba falla | `integrationTest --tests '*CU14ContraAsientoTest'` rojo, salida pegada | HECHO (`evidencia/H1-S1-M1-rojo.txt`: «Expecting code to raise a throwable»; la 1.ª corrida fue ENVIRONMENT, docker caído, descartada) |
| H1.S1.M2 | CU-14 compara línea por línea (cuenta, debe ↔ haber, moneda) antes de adoptar; si no coincide, AP-CU14-06 declarado en contrato y bóveda | la prueba pasa; nada escrito | misma prueba en verde + `verificar_criterios.py` | HECHO (`evidencia/H1-S1-M2-verde.txt`: CU14* 40/40; verificar_criterios OK) |

## H2 — B-10: importes con moneda (a detallar con el descubrimiento)
**CA:** Dado cada importe listado por el barrido de EJEC-7 en cumplimiento (5), garantia (1), organizador (2) y tarifas (5),
cuando el contrato lo expone, entonces trae `moneda` ISO-4217 de su fuente real, sin quitar ni renombrar nada. Inversiones:
se decide con evidencia si sus 5 campos son importes.
**DoD:** por servicio: compila, tests dirigidos y regresión del servicio con `--rerun-tasks`; `ci_pasos.sh` «FALLOS: ninguno».
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H2.S0.M1 | Descubrimiento por campo: quién lo llena y cuál es la fuente real de su moneda | tabla con ruta:línea en este plan | agente de solo lectura + revisión propia | EN CURSO |
