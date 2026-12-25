# Plan — el compose pasa las variables de FCM a `notificaciones`

- Fecha: 2026-12-06 · Repos: PasanakuBackend · Predecesor: PR #642 (push por FCM HTTP v1), interruptor de #636
- Resultado observable: `docker-compose.coolify.yml` y `despliegue/compose/servicios.yml` declaran en el servicio `notificaciones` las 5 variables `APORTAYA_NOTIFICACIONES_PUSH_*`; cargándolas en Coolify el push real se enciende.
- Kill-test: `grep APORTAYA_NOTIFICACIONES_PUSH docker-compose.coolify.yml` no devuelve nada.

## Alcance
- IN: `scripts/generar_compose.py`, su test, los compose generados, `despliegue/TEST.md` (sección de secretos), este plan y el reporte.
- OUT: `ConfiguracionDePush.java`, `application.yml` de notificaciones, APNs, valores reales de la cuenta de servicio (nunca se ven ni se escriben).
- Ambigüedades: ninguna. Hecho: `variables_de` solo declara lo que el `application.yml` nombra con `${VAR}`; las 5 se enlazan por enlace relajado y no figuran, por eso hace falta una lista explícita por servicio.

## H1 — Compose propaga las variables de FCM
**CA:** Dado el compose generado, cuando se cargan las variables en Coolify, entonces `notificaciones` las recibe; con el interruptor apagado y credenciales vacías el servicio arranca con el proveedor simulado.
**DoD:** generadores sin diff ajeno, verificadores en verde, `docker compose config -q` exit 0, test del generador en verde.
**Estado:** HECHO a nivel de microtareas (arranque ejecutado; CI del PR pendiente)

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Declarar las 5 variables en el generador (dev y coolify) | aparecen en ambos compose; interruptor `false`, proveedor `simulado`, credenciales sin valor | `python3 scripts/generar_compose.py` y `--coolify` + grep | HECHO — `grep PUSH docker-compose.coolify.yml`: 5 líneas; `docker compose config` resuelve `false`/`simulado`/vacías sin avisos |
| H1.S1.M2 | Test del generador | el test nuevo pasa con el cambio (no se corrió contra el generador anterior) | `python3 -I scripts/test_generar_compose.py` | HECHO — `evidencia/test-generar-compose.txt`: 9 tests OK |
| H1.S1.M3 | Arranque con interruptor apagado y credenciales vacías, y el inverso | apagado arranca con el simulado; encendido sin credenciales NO arranca | `ArranqueConPushTest` + jar real con variables | HECHO — `ArranqueConPushTest` 4 tests/0 fallos; jar real: apagado «Started Aplicacion», encendido sin credenciales exit 1 (`evidencia/arranque-real-push.txt`) |
| H1.S2.M1 | Generadores y verificadores sin diff ajeno | `git status` solo con archivos del alcance | generadores + `verificar_seguridad.py` + `verificar_boveda.py` + `docker compose config -q` | HECHO — generadores exit 0, sin diff ajeno; `verificar_seguridad.py` y `verificar_boveda.py` «OK» (todas las comprobaciones); `docker compose -f docker-compose.coolify.yml config -q` exit 0 |
| H1.S3.M1 | Documentar en `despliegue/TEST.md` | sección con las 5 variables, ruta de la cuenta, extracción sin imprimir, iOS por FCM | lectura + `git diff` | HECHO — `git diff despliegue/TEST.md` |
