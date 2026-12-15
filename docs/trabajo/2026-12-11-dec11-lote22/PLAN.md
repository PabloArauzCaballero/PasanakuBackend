# Plan — Código por correo para operadores en TEST (D39)

- Fecha: 2026-12-11 · Repos afectados: PasanakuBackend (identidad, scripts, despliegue) · Predecesor: ninguno
- Resultado observable: Pablo entra al backoffice de TEST con correo y clave y recibe el 2.º factor por correo (también en el step-up).
- Kill-test: con el interruptor encendido, el operador sin TOTP sigue recibiendo AP-CU04-06.
- Fuente de la lista de tareas: pedido directo de Pablo (`sesiones/dec8/dec11-lote22.md`, no versionado).

## Alcance
- IN: interruptor, `FactorAdmisible`, `CU04Autenticar`, `CU04StepUp`, compose, `sembrar_operador_test.sh`, D39, `despliegue/TEST.md`.
- OUT: TOTP, producción, servicios/organizador, backoffice web.
- Ambigüedades registradas: D39 es supuesto a confirmar con Pablo.

## H1 — Operador entra a TEST con código por correo
**CA:** Dado el interruptor encendido en TEST, cuando un operador con correo verificado y sin TOTP ingresa, entonces recibe AP-CU04-10 y entra con el código del correo; apagado, todo igual que hoy.
**DoD:** pruebas de tres niveles en verde, compose regenerado, guion probado dos veces contra Postgres.
**Estado:** HECHO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Interruptor + ingreso + FactorAdmisible | Ver H1 | `./gradlew :servicios:identidad:test --tests '*FactorCorreoOperador*'` | HECHO |
| H1.S1.M2 | Step-up de operador por correo | Ver H1 | mismo test | HECHO |
| H1.S1.M3 | Compose + D39 + TEST.md | Variable con `:-false` | `python3 scripts/generar_compose.py --coolify` sin diff luego | HECHO |
| H1.S1.M4 | `sembrar_operador_test.sh` idempotente | «cambios: 0» en la 2.ª corrida | corrida doble contra Postgres | HECHO |
