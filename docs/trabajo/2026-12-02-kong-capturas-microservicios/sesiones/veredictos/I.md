# Veredicto REV-I — Lote I (H4.S5.M1–M3), PR #575

> **VEREDICTO: PASS.** H4.S5.M1, M2 y M3 pasan, con todo re-ejecutado por el revisor, y no hay ningún FAIL. I.M2.5 queda
> `A MEDIAS`: según la regla 65 es aceptable, porque la simulación de tres niveles existe y la entrega la declara
> con honestidad. Hay 6 observaciones, ninguna bloquea (más abajo).

- Revisor: REV-I, sesión de nube independiente (no escribió el código) · Fecha: 2026-12-03
- Rama: `claude/kong-i-fronteras` @ `cfd094d50`. Es el último commit del ejecutor; el último que toca código es `8b945b8f1`.
- Entorno: Docker 29.9.3 local. PostgreSQL `postgres:16` en :5433 con `sql/aplicar.sql`, para `generateJooq`.
  Testcontainers con `postgres:16` y `apache/kafka:3.8.1`; las imágenes bajaron de Docker Hub, sin 429.
  Una sola build de Gradle a la vez.
- Peldaño reconocido (regla 30): **`TESTED`**. La caída del dueño se simuló con un servidor HTTP real que se apaga.
  **No llega a `VERIFIED`**: nadie apagó el proceso real de `nucleo-financiero` ni el de `organizador` (98.8.4).

## Tabla

| ID | Veredicto | Comando (corrido por REV-I) | Salida (recortada) | Motivo |
|---|---|---|---|---|
| H4.S5.M1 (erp) | PASS | `grep -rnE 'nucleo_financiero\.\|DSL\.name\("nucleo_financiero"' servicios/erp/src/main servicios/cumplimiento/src/main \| wc -l` · `./gradlew :servicios:erp:{test,webTest,integrationTest}` | `0` · erp `test=5 webTest=52 integrationTest=123`, 0 fail, 0 skip · `CU100CaidaDelLibroTest` 2/2: AP-CU100-06 con el libro apagado, AP-CU100-07 con dos monedas | El código de producción de `erp` ya no lee el libro. Los saldos llegan por `GET /contabilidad/periodos/{id}/saldos-del-libro` y `/contabilidad/cuentas-contables`. Con el libro caído, el cierre falla cerrado |
| H4.S5.M2 (cumplimiento) | PASS | mismo grep · `./gradlew :servicios:cumplimiento:{test,webTest,integrationTest}` | `0` · cumplimiento `test=24 webTest=92 integrationTest=357`, 0 fail · `CU40Test` 8/8 + `CU40RechazosTest` 4/4 = 12, igual que la línea base I.M2.1 (12/12) y sin tocar sus aserciones · `ConsumoDeLimitesPorHttpTest` 8/8 (CORRECTO, LÍMITE ×2, INVÁLIDO ×4, CAÍDA) · `CU40CaidaDelDuenoTest` 1/1 | Con el dueño caído, CU-40 **deniega** con AP-CU40-04: falla cerrado. También deniega ante 401/403/5xx, JSON roto, importe negativo, moneda ajena, otra cuenta, timeout o falta de credencial |
| H4.S5.M3 (publicidad) | PASS | `grep -rnE '\borganizador\.[a-z_]+\|DSL\.name\("organizador"' servicios/publicidad/src/main` · `./gradlew :servicios:publicidad:{test,webTest,integrationTest}` · `select count(*) from pg_constraint where conname='fk_anunciante_organizador_id'` | sin coincidencias · publicidad `test=9 webTest=21 integrationTest=61`, 0 fail · `CU110CaidaDeOrganizadorTest` 2/2: AP-CU110-05 y AP-CU112-05 con organizador apagado · `0` en base nueva | CU-110 y CU-112 piden el estado a `GET /organizadores/{id}/estado`. La FK se retiró del modelo y no aparece en el sql generado |
| Punto 1 — auditoría | PASS | `python3 scripts/auditar_backend.py` · `grep -rn 'INVARIANTE-11' servicios/{erp,cumplimiento,publicidad} scripts/auditar_backend.py` | `exit=0` · 0 hallazgos «invariante 11» · 0 DECLARADAS · el grep solo devuelve el detector, `scripts/auditar_backend.py:232` | No queda ninguna excepción, así que no hay marcadores que justificar |
| Punto 1 — generadores (97.1) | PASS | `generar_ddl.py`, `generar_semillas.py`, `catalogo_de_datos.py --escribir`, `generar_catalogo_operaciones.py`, y después `git status` | los cuatro `exit=0` · sin diff en `sql/`, `seeders/`, `servicios/` ni `apps/` | Lo que cambió en `sql/10_tablas`, `sql/20_claves`, `sql/60_semillas`, los catálogos y `operaciones.json` sale del generador, no de DDL a mano |
| Punto 2 — productores y permisos | PASS | `./gradlew :plataforma:comun-pruebas:contractTest --rerun-tasks` · `:servicios:{nucleo-financiero,organizador}:{test,webTest,integrationTest}` | `exit=0` · contractTest 20/20, `MatrizDeAutorizacionContratoTest` 8/8 · nucleo 109/123/538 · organizador 15/47/123 · 0 fail | `@Permiso` lleva el literal `SERVICIO_CUMPLIMIENTO`, `SERVICIO_ERP` o `SERVICIO_PUBLICIDAD`, y la identidad se arma con `IdentidadDeServicio.como(...)`, igual que en `BilleteraController`. Los tres roles existen en `seeders/minimos/10-roles-y-permisos.json` y en el sql generado. Ninguna semilla los asigna a una cuenta: se aprovisionan en el entorno. Matriz negativa en los WebTest: sin token → 401; otro servicio (`SERVICIO_ENTREGAS`, `SERVICIO_CUMPLIMIENTO` contra el libro, `SERVICIO_GRUPOS`) o usuario sin permiso → 403; id mal formado → 400; inexistente → 404 |
| Punto 3 — 98.2 timeout | PASS | lectura de `plataforma/comun-web/.../ConfiguracionDeClientes.java:21-29` + pruebas «tarda más que el timeout» de los tres adaptadores | El `RestClient.Builder` que se inyecta trae conexión de 1 s y lectura de 3 s (`ClienteDeServicio.tiempoMaximo()`); circuit breaker por destino y sin reintento | El timeout es explícito, pero heredado de plataforma: no se fijó por llamada. La prueba de timeout de cada adaptador está en verde |
| Punto 3 — caída del proceso real | BLOCKED | — | — | El revisor no pudo apagar el proceso real. El CU-40 de `cumplimiento` no tiene ruta HTTP ni consumidor. Sin cuentas de servicio aprovisionadas, `identidad` no emite token, así que el único camino real termina en «sin credencial → deniega». Se destraba con P-I-2/3/4/7 (cuentas y claves en el entorno) y el stack con perfil dinero |
| I.M2.5 (A MEDIAS) | ACEPTADO como A MEDIAS (regla 65) | `ConsumoDeLimitesPorHttpTest` y `CU40CaidaDelDuenoTest`, que usa `DependidoDeEnsayo`: un puerto real que deja de escuchar | 8/8 y 1/1 en verde | Hay simulación en los tres niveles del contrato. Está declarada como doble en el código y en `entregas/I.md` § Regla 65, con lo que falta contra lo real. Nunca se presenta como integración real |
| Punto 4 — importes (91) | PASS | `git diff origin/dev...HEAD -- 'servicios/*.java' \| grep -E '^\+' \| grep -E '\b(double\|float\|Double\|Float)\b\|asDouble\|doubleValue'` | sin coincidencias | Los importes viajan como cadena dentro de `Dinero{monto,moneda}`, con escala 2 y `RoundingMode.UNNECESSARY`. Los totales se agrupan por moneda; no se suman monedas distintas. Los saldos para erp salen del mayor: `asiento_contable` + `movimiento_contable` en `LibroDelPeriodoRepositorio` |
| Punto 5 — regresión | PASS | `./gradlew :servicios:{erp,cumplimiento,publicidad,nucleo-financiero,organizador}:test --rerun-tasks` (una build); después `…:{webTest,integrationTest} --rerun-tasks` (otra build) | `BUILD SUCCESSFUL in 1m 29s` · `BUILD SUCCESSFUL in 5m 4s` · 162 + 335 + 1202 = 1699 pruebas, 0 fail, 0 skip | — |
| Punto 6 — merge sin pisar dev | PASS | `git merge-base --is-ancestor origin/dev HEAD` · `git diff --name-status --diff-filter=D origin/dev...HEAD` · grep de los archivos prohibidos en `git diff --name-only origin/dev...HEAD` | dev contenida · una sola eliminación: la nota de bóveda de la relación `anunciante.organizador_id → organizador`, que es la FK retirada · ningún archivo prohibido (`CU11RetirarSaldo`, `ConsultarRetiro`, `ResolucionDeRetiro`, `ActoDeOperador`, `CU02`, `CU43`, `CU46`) | Fuera de la lista del lote solo hay salida de generadores (bóveda, catálogos, Postman, `operaciones.json`, `catalogo-de-datos.md`), la spec de I.X.4 (`matriz-de-roles.spec.ts`) y el paso 6h autorizado por el orquestador |
| Punto 6 — CI | PASS | check-runs y runs de Actions del PR | run 47080603036 sobre `8b945b8f1` (último commit con código): **success**. El run sobre `cfd094d50` (solo `entregas/I.md`) se canceló cuando entró el push del revisor. Run 47088813505 sobre `bf338582a` (incluye todo el código de la rama): **success** (los cinco corredores, frontend, contratos, formato, bootJar/docker, gitleaks, bóveda y esquema en verde; OSV-Scanner, punta a punta y iOS omitidos por la propia CI) | — |
| Rechazo automático (REVISOR.md) | PASS | diff de `*Test*` contra `origin/dev` · binarios agregados · `@Disabled`/`skip`/`only` | No se borró ni se debilitó ninguna prueba: las modificadas solo cambian el armado (credencial vacía, doble declarado, gestor de transacciones). No hay binarios de captura. Sin secretos ni PII en `evidencia/H4.S5.*` | — |

## Observaciones (no bloquean)

1. **Fuera de alcance, registrado:** la rama editó `PLAN.md`, que es del orquestador, para marcar `SIMULACION-65` en
   H4.S5.M1–M3. Lo hizo porque el candado `blocker_gate.py` solo lee ese archivo. Está declarado en `entregas/I.md` §
   Desvío. Lo concilia el orquestador.
2. **Estado inconsistente en la entrega:** `entregas/I.md` abre con `AVANCE: 11 / 12`, pero en su tabla I.X.4 sigue
   `EN CURSO`. Con la tabla tal como está, el avance es 10/12. El revisor re-ejecutó el DoD de I.X.4 (contractTest 20/20
   y la CI de `8b945b8f1` en verde), así que I.X.4 puede pasar a `HECHO`. Falta corregir la fila.
3. **Lectura cruzada que queda en la base (P-I-6):** el trigger `fn_pub_moderador_distinto` (R-PUB-05,
   `sql/40_reglas/restricciones.sql:3789-3810`) hace `JOIN organizador` desde publicidad. No entraba en las microtareas,
   cuyo alcance era el Java. Está declarado en `pedidos/I.md`, pero no lleva la marca `INVARIANTE-11 DECLARADO`, porque
   el auditor solo revisa Java. Lo mismo pasa con `fk_anunciante_organizador_id` en las bases ya provistas (P-I-5).
4. **FK cruzadas que siguen en el esquema (fuera de alcance):** en una base nueva, `erp` conserva 10 FK hacia
   `nucleo_financiero.cuenta_contable` y `asiento_contable`, y `cumplimiento` 5 hacia `nucleo_financiero.*`, además de
   las que van a `identidad`, `auditoria` y `tarifas`. No son lecturas desde código, pero siguen siendo acoplamiento de
   esquema (98.1.2). Conviene abrirles una microtarea propia.
5. **Pruebas que tocan el esquema ajeno:** `FixturaDeErp`, `CU100RechazosTest`, `CU106RechazosTest` y los dobles
   `LibroContableDeEnsayo` y `ConsumoDeLimitesDeEnsayo` siguen sembrando o leyendo `nucleo_financiero.*` en la base de
   prueba. Es solo `src/test` y el doble está declarado: no es una lectura de producción.
6. **Duplicación:** `ClienteConCircuito` y `ConfiguracionDeCircuito` se copian en `cumplimiento`, `erp` y `publicidad`,
   igual que en otros seis servicios. Sigue el patrón existente, pero agranda una duplicación que ya estaba. Va como
   deuda técnica.

## No cubierto por esta revisión

- Apagar el proceso real del dueño (98.8.4): BLOCKED, ver punto 3.
- Traza con `correlationId` entre servicios (98.8.5) y prueba de contrato consumer-driven en CI (98.8.2): la entrega
  las declara no cubiertas y el revisor tampoco las ejercitó.
- Bitácora de lectura (90.2.7) en las tres lecturas de servicio nuevas: no existe.
- Carrera en el cierre de erp (totales leídos antes de la transacción del cierre): declarada, sin ejercitar.
- `spotlessCheck` no lo corrió el revisor; lo cubre el job «Formato, reglas propias y compilacion» de la CI.

## Procesos

- `dockerd` y el contenedor `rev-i-pg` (PostgreSQL 16, :5433) se levantaron para esta revisión y se detienen al cerrar.
