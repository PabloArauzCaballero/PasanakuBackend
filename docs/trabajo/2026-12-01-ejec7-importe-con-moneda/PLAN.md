# Plan — EJEC-7 · Importe con moneda en el contrato de nucleo-financiero (UX-P-02)

- Fecha: 2026-12-01 (ejecutado 2026-12-02) · Repos afectados: PasanakuBackend · Rama: `claude/mvp-ejec7-importe-con-moneda` (base `dev` `da44e755`)
- Orquestadora: session_01979NUjuGtxGjtpR6w8PLXu · Predecesor: ambigüedad A-7 (carril A backoffice, `docs/trabajo/2026-10-16-backoffice-carril-a/`)
- Resultado observable: quien consulta `GET /contabilidad/cierres` y `GET /contabilidad/reversos` recibe, al lado de
  cada importe, la moneda ISO-4217 tomada de su fuente real (el recaudo informado al cerrar / la transacción del mayor),
  sin que se quite ni renombre ningún campo existente.
- Kill-test: un `ReversoEnLista` o `CierreDiarioEnLista` (de un cierre nuevo) sin `moneda` en la respuesta real contra
  Postgres; o un `BOB` literal en el código de producción que la produzca.

## Alcance
- IN: `servicios/nucleo-financiero/**` (contrato, repositorios, casos de uso, controller, tests); clientes generados
  de nucleo-financiero (`clientes/angular/nucleo-financiero`, `clientes/dart/nucleo-financiero`, regenerados por
  `generarClientes`); este directorio.
- IN por exigencia del generador de esquema (desvío declarado, ver «Decisiones»): `docs/entidades/03_aportes_pagos_qr.puml`
  (una línea: `moneda : CHAR(3) <<NULL>>` en `cierre_diario`), `scripts/generar_ddl.py` (una entrada en
  `COLUMNAS_AGREGADAS`) y lo que `generar_ddl.py` regenere en `sql/` para esa columna.
- Desvío registrado (2026-12-02): `postman/` regenerado (lo exige el CI); el catálogo de operaciones NO (toca `apps/**` y
  `servicios/auditoria/**`), ver H1.S2.M4.
- OUT: `apps/**` (EJEC-3/EJEC-4), los demás servicios (solo barrido de lectura), seeds de `seeders/`/`sql/61_dev`,
  backfill de cierres históricos.
- Ambigüedades registradas:
  - **AMB-1 · Cierres históricos y días sin recaudo.** `cierre_diario` nunca guardó la moneda. Las filas viejas no tienen
    fuente real de la que derivarla, y un día sin recaudo (`porMoneda` vacío) no tiene moneda. Supuesto: `moneda` es
    `null` en esos casos y el contrato lo declara («moneda no registrada»); nunca se supone BOB. Backfill desde el
    recaudo de `aportes` = trabajo aparte. Confirmar con: Pablo Arauz (dueño del modelo M3) / orquestadora.
  - **AMB-2 · Respuesta con `additionalProperties: false`.** Agregar una propiedad a una respuesta es compatible para
    los clientes generados (Angular ignora claves extra; dart-dio con json_serializable también). Un cliente que valide
    estrictamente con el esquema viejo la rechazaría. Supuesto: no hay tal cliente (los consumidores son los generados).

## H1 — Los importes de nucleo-financiero viajan con su moneda
**CA:** Dado un reverso o un cierre registrado, cuando Tesorería/Auditoría lista `/contabilidad/reversos` o
`/contabilidad/cierres`, entonces cada fila trae `moneda` (ISO-4217) de su fuente real, y los campos existentes siguen
iguales.
**DoD:** compilación + tests web + integración contra Postgres real en verde; regresión `nucleo-financiero`; deriva
de esquema verificada; clientes regenerados; verificador de contratos del repo. Salidas en `evidencia/`.
**Estado:** A MEDIAS — falta solo H1.S2.M4 (fuera de alcance)

### H1.S1 — Contrato y backend
**CA:** El contrato declara `moneda` en `ReversoEnLista` (requerida) y `CierreDiarioEnLista` (requerida, nullable) y el
backend la devuelve desde la base.
**DoD:** tests dirigidos en verde contra Postgres real.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Barrido del contrato de nucleo-financiero: todo importe sin moneda | Lista archivo:línea completa | `python3 evidencia/barrido_importes.py servicios/nucleo-financiero/...yaml` → lista | HECHO (`evidencia/H1.S1.M1-barrido-nucleo.txt`) |
| H1.S1.M2 | Esquema: `cierre_diario.moneda CHAR(3) NULL` por el generador | `generar_ddl.py` regenera; el ADD COLUMN aparece en `columnas_agregadas.sql`; la tabla nace con la columna | `python3 scripts/generar_ddl.py` exit 0 + `git diff --stat sql/` | HECHO (`evidencia/H1.S1.M2-*.txt`) |
| H1.S1.M3 | Contrato: `moneda` en `ReversoEnLista` y `CierreDiarioEnLista` (+ descripciones A-7 actualizadas) | El yaml valida y el servidor generado compila | `./gradlew :servicios:nucleo-financiero:compileJava` exit 0 | HECHO (compileJava BUILD SUCCESSFUL) |
| H1.S1.M4 | Reverso: la moneda sale de `transaccion_billetera.moneda` (JOIN por `transaccion_original_id`) | Cada `ReversoEnLista` trae la moneda de la transacción original | test de integración del repositorio contra Postgres | HECHO (`evidencia/H1.S1.M4-M5-*.txt`) |
| H1.S1.M5 | Cierre: CU-51 guarda la moneda del recaudo; el listado la devuelve (null si no hay) | Cierre nuevo con recaudo BOB/USD → `moneda` = esa; día sin recaudo → null | test de integración + web | HECHO (`evidencia/H1.S1.M4-M5-*.txt`) |
| H1.S1.M6 | Tests web del controller actualizados (moneda presente / null) | `CustodiaControllerWebTest`/`ContabilidadController` tests en verde | `./gradlew :servicios:nucleo-financiero:webTest` | HECHO (`evidencia/H1.S1.M6-webtest-dirigido.txt`) |

### H1.S2 — Clientes y verificación
**CA:** Los clientes generados exponen `moneda`; regresión del servicio en verde.
**DoD:** `generarClientes` exit 0; regresión completa del servicio contra Postgres real.
**Estado:** A MEDIAS — todo HECHO salvo H1.S2.M4 (catálogo de operaciones, DECISION_REQUIRED de la orquestadora)

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Regenerar clientes Angular y Dart de nucleo-financiero | Los modelos `cierre_diario_en_lista`/`reverso_en_lista` tienen `moneda` | `./gradlew :servicios:nucleo-financiero:generarClientes` + grep | HECHO (`evidencia/H1.S2.M1-clientes.txt`) |
| H1.S2.M2 | Regresión del servicio (test + webTest + integrationTest) | Todo en verde | `./gradlew :servicios:nucleo-financiero:test webTest integrationTest` | HECHO (`evidencia/H1.S2.M2-regresion-servicio.txt`: 109+113+516 PASS, 0 fallos) |
| H1.S2.M3 | Verificadores del repo (contratos, deriva de esquema) | exit 0 o hallazgos ajenos declarados | `python3 scripts/verificar_contratos_limites.py`, verificación de deriva | HECHO (`evidencia/H1.S2.M3-verificadores.txt`, `H1.S2.M3-postman.txt`) |
| H1.S2.M4 | Catálogo de operaciones regenerado (paso de CI) | `generar_catalogo_operaciones.py` sin divergencia | `git diff --exit-code` de los 2 catálogos | BLOQUEADO — DECISION_REQUIRED de la orquestadora: los archivos que cambia están en `apps/backoffice/**` y `servicios/auditoria/**`, fuera del alcance de EJEC-7 (no es un colaborador caído, es una frontera de propiedad; se revirtieron, `evidencia/H1.S2.M3-catalogo-operaciones.txt`) |

## H2 — Barrido de solo lectura del resto de los servicios
**CA:** Tabla servicio → archivo:línea → campo de cada importe sin moneda, sin tocar ningún contrato ajeno.
**DoD:** script de barrido corrido, salida en `evidencia/`, tabla en el REPORTE.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Barrido de los 14 contratos restantes | Tabla completa en el REPORTE; `git diff servicios/` sin otros servicios | `python3 evidencia/barrido_importes.py servicios/*/...yaml` | HECHO (`evidencia/H2-barrido-clasificado.md`) |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Columna nueva en base desplegada no existe | 500 al listar cierres | `ADD COLUMN IF NOT EXISTS` vía `15_infra/columnas_agregadas.sql` (mecanismo existente) |
| Cierres viejos sin moneda | La UI sigue mostrando «moneda no registrada» en ellos | Declarado (AMB-1); `null` explícito en el contrato |
| Postgres no disponible en el contenedor | Sin integración real | Testcontainers/Docker; si no, `BLOCKED` con evidencia |
