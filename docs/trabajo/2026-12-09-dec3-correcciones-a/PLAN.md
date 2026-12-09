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
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | H1.S4.M1: `CampoMonto`/`interpretarMonto` con casos límite regionales | «12.50»→12.50 y «1.250,50»→1250.50 | `flutter test` de `diseno_flutter` (unidad+widget) | TODO |
| H1.S1.M2 | H1.S4.M1: `flutter analyze` de `diseno_flutter` y `apps/movil` | exit 0 | `flutter analyze` | TODO |
| H1.S1.M3 | H1.S2.M3: matriz negativa de autorización por endpoint, automatizada | Cada operación con `{id}` tiene su prueba negativa o excepción declarada | `python3 scripts/verificar_seguridad.py` + prueba | TODO |
| H1.S1.M4 | H1.S1.M4: doble envío en `entregas`, `garantia`, `nucleo-financiero` | Segundo envío no duplica | `./gradlew ...integrationTest --tests *Idempot*` | TODO |
| H1.S1.M5 | H2.S1.M7: retirar `pago.es_manual` y estados manuales | No existen en modelo/DDL/código | suites aportes + DDL x2 | TODO |
| H1.S1.M6 | H2.S1.M4/M1: clientes regenerados y typecheck | generadores sin diff | `generateOpenApiClients` + `yarn typecheck` | TODO |
| H1.S1.M7 | H0.S1.M2: stack local con healthchecks | servicios sanos | `docker compose ps` | TODO |
