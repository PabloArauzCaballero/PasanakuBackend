# Plan — Correcciones H0–H2 abiertas, tercera ronda (rama dec3-correcciones-a)

- Fecha: 2026-12-09 · Repo: monorepo · Predecesor: `docs/trabajo/2026-12-09-dec2-correcciones-resto/PLAN.md`
- Resultado observable: filas abiertas de H0, H1 y H2 de `docs/trabajo/2026-11-21-plan-correcciones/PLAN.md` cerradas con DoD o con su estado real.
- Kill-test: `CampoMonto` convierte «1.250,50» en un importe distinto de `1250.50`.

## Alcance
- IN: filas TODO y A MEDIAS de H0, H1 y H2 del plan de correcciones. Otra sesión (dec3-correcciones-b) hace H3 en adelante.
- OUT: lo que exige a Pablo en persona (D32, iPhone, jurídico, proveedores, capital, fiscal, Cumplimiento).
- Entorno nuevo: Flutter 3.44.9 (Dart 3.12.2) descargado de `storage.googleapis.com` a `/opt/flutter-dl` (no estaba instalado); Docker con `sudo dockerd`.

## H1 — Cierres de esta sesión
**CA:** Cada fila tomada queda HECHO con su DoD o A MEDIAS con las cuatro respuestas.
**DoD:** `python3 .claude/hooks/plan_status.py --path` de este plan y del plan de correcciones.
**Estado:** A MEDIAS

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | H1.S4.M1: `CampoMonto`/`interpretarMonto` con casos límite regionales | «12.50»→12.50 y «1.250,50»→1250.50 | `flutter test` de `diseno_flutter` (466 sin capturas) + 37 vectores | HECHO (evidencia/h1s4m1-diseno-flutter.txt) |
| H1.S1.M2 | H1.S4.M1: `flutter analyze` de `diseno_flutter` y `apps/movil` | exit 0 | `flutter analyze` | HECHO (evidencia/h1s4m1-movil-analyze.txt) |
| H1.S1.M3 | H1.S2.M3: matriz negativa de autorización por endpoint, automatizada | Cada operación con `{id}` tiene su prueba negativa o excepción declarada | `python3 scripts/verificar_matriz_negativa.py` | HECHO — dec9 lote5 (2026-12-10): el hallazgo BOLA de `organizador` (`aprobarTarea`/`anotarEjecucion`) quedo cerrado con prueba real (`CU96TareaAjenaTest` 3/3, base real) y la matriz bajo a 1 hueco total (`publicidad`, ajeno a esta fila); `verificar_matriz_negativa.py` rc=0, tope bajado. Ver `../2026-12-10-dec6-corr-h12/PLAN.md` H2.S1.M4 y `../2026-12-10-dec9-lote5/evidencia/`. |
| H1.S1.M4 | H1.S1.M4: doble envío en `entregas`, `garantia`, `nucleo-financiero` | Segundo envío no duplica | `integrationTest` filtrado | HECHO (evidencia/h1s1m4-resumen.txt) |
| H1.S1.M5 | H2.S1.M7: retirar `pago.es_manual` y estados manuales | No existen en modelo/DDL/código | suites aportes + DDL x2 + humo | HECHO (evidencia/h2s1m7-aplicar.txt) |
| H1.S1.M6 | H2.S1.M4: clientes regenerados y typecheck | `RespaldoApi` y `cubiertoEmpresa` no existen | `generateOpenApiClients` + `yarn typecheck` + `flutter analyze` | HECHO (evidencia/h2s1m4-clientes.txt) |
| H1.S1.M7 | H0.S1.M2: stack local con healthchecks | servicios sanos | `docker compose ps` | HECHO — 2026-12-10 (dec8 lote4): `bash despliegue/ensayos/ciclo_central_stack.sh --sin-build` rc=0, «servicios healthy: 18/18» (17 servicios + gateway Kong) y `docker compose ps` con los 22 contenedores `healthy` (`docs/trabajo/2026-12-10-dec8-lote4/evidencia/H1.S1.M7-docker-compose-ps.txt`, `H1.S1.M7-stack-sin-build.log`). Cambios en el guion de ensayo (no en producto): faltaban `transparencia` (no arrancaba sin `TRANSPARENCIA_SERVICIO_CLAVE`), `kyc` y `conversaciones` en la lista; el contador `16` pasó a calcularse; el JWKS se comprueba en identidad (el gateway no lo expone). Declarado: almacén S3 contra doble (`adobe/s3mock`, regla 65), minio/quay.io no accesible |
| H1.S1.M8 | H2.S1.M1: retirar las 6 rutas `/garantia/respaldo/*` (garantia 3.0.0) | Ninguna ruta, símbolo ni evento de respaldo vivo | grep + `garantia`/`entregas`/`nucleo-financiero` suites | HECHO (evidencia/h2s1m1-grep.txt, h2s1m1-integration.txt) |
| H1.S1.M9 | H1.S2.M1: retirar `EntradaPublicacion.aprobadoPor` (tarifas 2.0.0) | Cuerpo con aprobador = 400 AP-VAL-02 | `TarifarioAprobadorWebTest` | HECHO (evidencia/h1s2m1-aprobadopor.txt) |
| H1.S1.M10 | H1.S2.M3: BOLA en `CU18.disponibilidad` (cuenta ajena) | Otro usuario no consulta la cuenta de otro | `AislamientoDeCuentaDestinoTest` falla antes y pasa después; `*CU18*` 51/51 | HECHO (evidencia/h1s2m3-entregas-cu18.txt) |
