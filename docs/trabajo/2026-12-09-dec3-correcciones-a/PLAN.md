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
| H1.S1.M3 | H1.S2.M3: matriz negativa de autorización por endpoint, automatizada | Cada operación con `{id}` tiene su prueba negativa o excepción declarada | `python3 scripts/verificar_matriz_negativa.py` | A MEDIAS: la matriz y su puerta existen y miden 176 con prueba / 120 huecos; falta escribir la prueba de los huecos (evidencia/h1s2m3-matriz-negativa.txt) |
| H1.S1.M4 | H1.S1.M4: doble envío en `entregas`, `garantia`, `nucleo-financiero` | Segundo envío no duplica | `integrationTest` filtrado | HECHO (evidencia/h1s1m4-resumen.txt) |
| H1.S1.M5 | H2.S1.M7: retirar `pago.es_manual` y estados manuales | No existen en modelo/DDL/código | suites aportes + DDL x2 + humo | HECHO (evidencia/h2s1m7-aplicar.txt) |
| H1.S1.M6 | H2.S1.M4: clientes regenerados y typecheck | `RespaldoApi` y `cubiertoEmpresa` no existen | `generateOpenApiClients` + `yarn typecheck` + `flutter analyze` | HECHO (evidencia/h2s1m4-clientes.txt) |
| H1.S1.M7 | H0.S1.M2: stack local con healthchecks | servicios sanos | `docker compose ps` | A MEDIAS: minio en quay.io (401) y 17 builds no entraron; sin cambios de código |
| H1.S1.M8 | H2.S1.M1: retirar las 6 rutas `/garantia/respaldo/*` (garantia 3.0.0) | Ninguna ruta, símbolo ni evento de respaldo vivo | grep + `garantia`/`entregas`/`nucleo-financiero` suites | HECHO (evidencia/h2s1m1-grep.txt, h2s1m1-integration.txt) |
| H1.S1.M9 | H1.S2.M1: retirar `EntradaPublicacion.aprobadoPor` (tarifas 2.0.0) | Cuerpo con aprobador = 400 AP-VAL-02 | `TarifarioAprobadorWebTest` | HECHO (evidencia/h1s2m1-aprobadopor.txt) |
| H1.S1.M10 | H1.S2.M3: BOLA en `CU18.disponibilidad` (cuenta ajena) | Otro usuario no consulta la cuenta de otro | `AislamientoDeCuentaDestinoTest` falla antes y pasa después; `*CU18*` 51/51 | HECHO (evidencia/h1s2m3-entregas-cu18.txt) |
