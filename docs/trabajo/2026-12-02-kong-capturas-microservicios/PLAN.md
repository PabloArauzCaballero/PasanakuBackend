# Plan — Capturas fuera del repo, raíz ordenada, Kong con balanceo, inventario de microservicios y stack

- Fecha: 2026-12-02 · Repos afectados: monorepo Pasanaku (remotos `origin` = PasanakuBackend y `frontend-mirror` = PasanakuFrontend)
- Rama: `pablo/plataforma/kong-capturas-microservicios` (desde `origin/dev`) + una rama por lote de nube
- Predecesor: ninguno. **Trabajo concurrente vivo**: MVP ciclo central, PR #562 (integración `claude/nice-mayer-29szbv`) y PRs #563, #565, #566, #568 y #569 (EJEC-3/7b/10/11/12)
- Resultado observable: (1) el repo no versiona capturas y pesa menos; (2) la raíz queda ordenada; (3) todo el tráfico entra por **Kong**, que balancea entre réplicas y saca de rotación la que cae; (4) Pablo tiene un inventario de microservicios con propuesta justificada y la ejecuta después de aprobarla; (5) las trazas se ven de punta a punta en Grafana.
- Kill-test: `git ls-files | grep -iE '\.(png|jpe?g|webp|gif|webm|mp4)$' | grep -vE 'goldens|AppIcon|mipmap|LaunchImage|web/icons|landing/assets|web/favicon|2026-10-11-alta-atlas-sesion-premium/evidencia'` devuelve algo (la última exclusión es la excepción P-A1: 284 PNG usadas como golden por tests Dart; deuda DT-A1, mover tras la tanda 2); **o** `curl -i <kong>/api/v1/...` con una réplica de `aportes` apagada da 5xx después del healthcheck.

## Decisiones de Pablo (2026-12-02, AskUserQuestion)

| Tema | Decisión |
|---|---|
| Capturas | Sacarlas del árbol **y** reescribir el historial (filter-repo + force-push a los dos remotos + re-clonado de las 5 máquinas) |
| Evidencia futura | Las capturas van como **artifact de CI / adjunto del PR**; el REPORTE enlaza. El repo no lleva binarios de evidencia |
| Kong | **Kong Gateway OSS, DB-less**, config declarativa generada por `scripts/generar_gateway.py` (validada con decK/`kong config parse`) |
| Balanceo | Usar **upstreams/targets de Kong** con healthchecks activos y pasivos (mensaje de Pablo) |
| Identidad | **Se mantiene `servicios/identidad`** como emisor. Kong valida el JWT y cada servicio lo vuelve a validar (98.6.1) |
| Inventario | El orquestador **propone** con justificación 98.7 y Pablo **aprueba** antes de crear un servicio |
| Kafka | Se mantiene como bus de eventos (mensaje de Pablo) |
| Stack | "Solo lo que realmente valga la pena": ver la tabla de decisiones técnicas abajo |
| Carpetas | Raíz limpia, código quieto: `apps/`, `servicios/`, `plataforma/` y `packages/` no se mueven |
| Ejecución | Ejecutores y revisores en **sesiones de nube** (RemoteTrigger). Esta sesión local orquesta |

## Decisiones técnicas tomadas (para que Pablo las confirme)

| Tecnología | Decisión | Evidencia |
|---|---|---|
| Grafana + Tempo + Loki | **SÍ** | El OTel Collector existe (`otel/opentelemetry-collector-contrib:0.115.1`) pero no hay backend para ver trazas ni logs (98.5.3) |
| Schema Registry | **SÍ** | Kafka `cp-kafka:7.7.1` sin registro de esquemas; contratos de evento sin versionar (98.1.3-4). Se espera a EJEC-12 para no chocar en `comun-mensajeria` |
| Debezium | **NO** (ADR) | Outbox existente con test E2E: `plataforma/comun-mensajeria/src/main/java/bo/aportaya/plataforma/mensajeria/Outbox.java`, `OutboxE2ETest.java` |
| Vault/OpenBao | **NO por ahora** (ADR) | Un solo VPS con secretos en Coolify; el unseal es operación nueva sin dueño. Se revisa al pasar a producción |
| mTLS / service mesh | **NO por ahora** (ADR) | 98.6.3 admite un token de servicio con alcance acotado; hay clientes HTTP entre servicios (`garantia/.../EfectoDeReclamosPorHttp.java`). H5.S3.M3 verifica si autentican y, si falta, se implementa el token de servicio |
| Framework de los servicios nuevos | **Spring Boot 21 + `plataforma/comun-*`** por defecto | Patrón presente (`id("aportaya.servicio")`). Otro framework se justifica con ADR por servicio en la propuesta (00.1.4) |
| Kong OIDC | **No disponible en OSS** (es plugin Enterprise): se usa el plugin `jwt` con la clave pública de `identidad` embebida al generar | El ejecutor de H3 lo verifica contra la documentación de la versión fijada antes de escribirlo (00.1.3) |

## Alcance
- IN: capturas versionadas (árbol, .gitignore, guard de CI, artifact de CI, reglas/skills que mandan capturas al repo); reescritura del historial (gated); reorganización de la raíz; Kong (rutas, rate limit, JWT, correlación, CORS, OTel, upstreams + healthchecks + balanceo) reemplazando a `plataforma/gateway` y al nginx de borde si su única función es proxy; inventario y propuesta de microservicios; ejecución de los servicios aprobados; Schema Registry; Grafana/Tempo/Loki; ADRs de lo descartado; tablero HTML del avance.
- OUT: goldens de test (`apps/movil/test/**/goldens`, `packages/diseno_flutter/test/goldens`), íconos y assets de las apps; código de los carriles EJEC del MVP; `plataforma/comun-mensajeria` hasta que mergee EJEC-12; Keycloak; Vault; Debezium; service mesh; migrar a Kubernetes.
- Ambigüedades registradas:
  - **AMB-1** "Pocos microservicios": **resuelta por Pablo el 2026-12-02** («solo lo justificado»): se separan `pagos` y `kyc`; nada se crea por cantidad (98.7).
  - **AMB-2** "Frameworks recomendados": se toma como Spring Boot por defecto, con excepción por ADR. Confirmar con Pablo en la propuesta.
  - **AMB-3** nginx de borde: si solo hace proxy al gateway, Kong lo reemplaza; si termina TLS o sirve estáticos, se queda delante. Lo decide H3.S1.M1 con evidencia.
  - **AMB-4** Reescritura del historial: GitHub guarda los objetos referenciados por PRs (`refs/pull/*`); el tamaño del repo en GitHub puede no bajar sin un pedido a GitHub Support. Se declara, no se promete.

## Topología de sesiones

- **Orquestador** = esta sesión local (Mac). Asigna lotes disjuntos en archivos, lanza las sesiones de nube por `RemoteTrigger`, integra los resultados, actualiza este PLAN y el tablero.
- **Ejecutores** (nube, una rama `claude/kong-<lote>` cada uno, push tras cada microtarea) y **revisores ultra estrictos** (nube, sesión distinta de la del ejecutor, solo lectura + correr el DoD). El revisor **rechaza** si: falta salida literal del DoD; un test se debilitó, se salteó o se borró; hay un literal donde va un token; aparece PII en logs o evidencia; un archivo está fuera del lote; o se afirma un peldaño sin su evidencia. Un rechazo devuelve la microtarea a `A MEDIAS`.
- Concurrencia: como máximo 4 sesiones a la vez (CLAUDE.md). Un build de Gradle y uno de Flutter por sesión.
- Prompts: `sesiones/ORQUESTADOR.md`, `sesiones/EJECUTOR.md`, `sesiones/REVISOR.md`, `sesiones/lote-*.md`.

| Lote | Hitos | Archivos (dueño exclusivo) | Cuándo |
|---|---|---|---|
| A — capturas | H1.S1, H1.S2 | binarios de evidencia, `.gitignore`, `.github/workflows/*` (solo el paso de artifact y el guard), `.claude/rules/40*`, `.claude/rules/95*`, skill `visual-proof` | corre ya; **merge recién después de la tanda 2 del MVP** (H1.S1.M7) |
| B — Kong | H3 | `scripts/generar_gateway.py`, `despliegue/kong/**`, `despliegue/compose/base.yml`, `docker-compose.coolify.yml`, `despliegue/nginx/**`, `plataforma/gateway/**`, `settings.gradle.kts`, `postman/**` | corre ya; **merge recién después de #562 y la tanda 2 del MVP** (H3.S4.M5) |
| C — inventario | H4.S1 | `docs/trabajo/2026-12-02-kong-capturas-microservicios/inventario/**` (solo lectura del resto) | ya |
| D — observabilidad | H5.S2, H5.S3 | `despliegue/observabilidad/**` (nuevo), config del OTel Collector, `docs/Arquitectura/adr/*` nuevos | ya |
| E — carpetas | H2 | movimientos de la raíz + referencias | **después** de mergear #562 y los lotes A, B y D |
| F — kyc | H4.S3 (`kyc`; `pagos` descartado) | `servicios/kyc/**`, las clases que salen de `identidad`, ruta y upstream de Kong | después de la tanda 2 del MVP, el lote B y el lote I (M1–M3, M6) |
| I — fronteras | H4.S5 | `servicios/erp`, `cumplimiento/.../LimiteRepositorio`, `publicidad/...` (M1–M3); `aportes`/`entregas` (M4–M5); modelo 09→12 (M6) | M1–M3 cuando haya un cupo de sesión libre (no chocan con el MVP, verificado con el diff); M4–M5 tras la tanda 2; M6 tras EJEC-7 |
| G — Schema Registry | H5.S1 | `despliegue/infra.yml` (kafka), registro de esquemas | después de mergear EJEC-12 (#565) |
| H — historial | H1.S3 | reescritura del historial | **al final**, sin PRs vivos y con OK explícito de Pablo en el momento |

---

## H0 — Orquestación y tablero
**CA:** Dado este trabajo, cuando Pablo abre el tablero, entonces ve en una página el avance `HECHO/total`, cada lote con su estado, y qué espera su decisión.
**DoD:** PLAN en disco; tablero publicado con URL; sesiones lanzadas y listadas por `RemoteTrigger list`.
**Estado:** HECHO

### H0.S1 — Arranque
**CA:** Plan, prompts y tablero existen y los lotes A–D corren en la nube.
**DoD:** los comandos de cada microtarea.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H0.S1.M1 | Escribir este PLAN.md | Existe con las tres capas | `python .claude/hooks/plan_status.py` lista este plan | HECHO |
| H0.S1.M2 | Publicar el tablero HTML de avance | URL de claude.ai accesible | `db_write` → versión 1 en https://claude.ai/artifact/Tb11gyzgdte1SDipcnQZEn (evidencia/H0.S1.M2.txt) | HECHO |
| H0.S1.M3 | Escribir los prompts de orquestador, ejecutor, revisor y lotes A–D | Tres archivos de rol y cuatro de lote | `ls sesiones/` → ORQUESTADOR, EJECUTOR, REVISOR, lote-A..D (evidencia/H0.S1.M3.txt) | HECHO |
| H0.S1.M4 | Pushear la rama a los dos remotos | La rama existe en ambos | `git ls-remote origin <rama>` y `git ls-remote frontend-mirror <rama>` → mismo sha (evidencia/H0.S1.M4.txt: 98f5dc7b91 en ambos) | HECHO |
| H0.S1.M5 | Lanzar ejecutores A–D en la nube | 4 triggers creados | `RemoteTrigger create` → 4 × HTTP 200 (evidencia/H0.S1.M5.txt) | HECHO |

## H1 — Capturas fuera del repo
**CA:** Dado un clon nuevo del repo, cuando se listan los binarios versionados, entonces no hay ninguna captura de evidencia; los goldens y los íconos siguen; y un PR que intenta agregar una captura falla en CI.
**DoD:** kill-test en 0; goldens sin diff; guard rojo con una captura de prueba y verde sin ella; un run de CI con artifact de capturas.
**Estado:** TODO

### H1.S1 — Árbol limpio y guard
**CA:** Las capturas no están en el árbol y no pueden volver a entrar.
**DoD:** kill-test = 0 y guard probado en rojo y en verde.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Inventariar los binarios versionados clasificados (captura / golden / asset) | Cada binario cae en una clase | `inventario/binarios.tsv` con conteos por clase; total = `git ls-files` de binarios (6024 al 2026-12-02) | HECHO — REV-A3 PASS 8/8, `sesiones/veredictos/A.md` ronda 2 (rama `claude/kong-a-capturas`), PR #571; merge tras la tanda 2 |
| H1.S1.M2 | `git rm` de las capturas de evidencia | Ninguna captura en el árbol | kill-test → vacío | HECHO — REV-A3 PASS 8/8, `sesiones/veredictos/A.md` ronda 2 (rama `claude/kong-a-capturas`), PR #571; merge tras la tanda 2 |
| H1.S1.M3 | Patrones en `.gitignore` para la evidencia binaria | Una captura nueva en `docs/trabajo/x/evidencia/` aparece como ignorada | `git check-ignore -v docs/trabajo/x/evidencia/a.png` → regla | HECHO — REV-A3 PASS 8/8, `sesiones/veredictos/A.md` ronda 2 (rama `claude/kong-a-capturas`), PR #571; merge tras la tanda 2 |
| H1.S1.M4 | Guard de CI que falla si el PR **agrega** una captura respecto de su base (las existentes no lo hacen fallar; acordado con la sesión del MVP) | El job falla con una captura nueva y pasa con capturas preexistentes | script del guard: exit 1 con fixture y exit 0 sin ella (pegar ambas salidas) | HECHO — REV-A3 PASS 8/8, `sesiones/veredictos/A.md` ronda 2 (rama `claude/kong-a-capturas`), PR #571; merge tras la tanda 2 |
| H1.S1.M5 | Goldens y assets intactos | Sin diff en goldens e íconos | `git diff --stat origin/dev -- '*goldens*' '*AppIcon*' '*mipmap*'` → vacío | HECHO — REV-A3 PASS 8/8, `sesiones/veredictos/A.md` ronda 2 (rama `claude/kong-a-capturas`), PR #571; merge tras la tanda 2 |
| H1.S1.M6 | Reglas 40 y 95.7 y la skill `visual-proof` dicen "artifact de CI", no "evidencia/ en el repo" | No queda ninguna instrucción de versionar capturas | `grep -rn 'png' .claude/rules/40* .claude/rules/95* .claude/skills/visual-proof` sin la instrucción vieja | HECHO — REV-A3 PASS 8/8, `sesiones/veredictos/A.md` ronda 2 (rama `claude/kong-a-capturas`), PR #571; merge tras la tanda 2 |
| H1.S1.M7 | Tras el merge de la tanda 2 del MVP: rebase de `claude/kong-a-capturas` sobre `dev` y repetir el `git rm` sobre las capturas que el MVP agregó (264 a 478 por rama, según su orquestadora) | Kill-test en 0 sobre el `dev` rebasado | kill-test sobre la rama rebasada → vacío | HECHO — 845 capturas fuera y 6 goldens-en-evidencia restauradas (`831815329`, excepción P-A1); kill-test 0 y guard exit 0 sobre dev; CI del PR #571 verde por job (el e2e `catalogo-gobierno.e2e.ts:151` falló por un flaky ajeno y pasó al re-correr el job). Mergeado a dev `9a2b3eca4`. `evidencia/H1.S1.M7.txt` |
### H1.S2 — Capturas como artifact de CI
**CA:** Un run que produce capturas las publica como artifact descargable y el REPORTE puede enlazarlo.
**DoD:** `gh run view <id> --json artifacts` lista el artifact.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Paso `actions/upload-artifact` (versión verificada contra la doc) en los workflows que generan capturas | El artifact existe tras el run | `gh run view <id> --json artifacts` → nombre del artifact | HECHO — REV-A3 PASS 8/8, `sesiones/veredictos/A.md` ronda 2 (rama `claude/kong-a-capturas`), PR #571; merge tras la tanda 2 |
| H1.S2.M2 | La plantilla del REPORTE enlaza el artifact | La sección Evidencia tiene un campo de enlace | `grep -n artifact .claude/rules/40-reporte-obligatorio.md` | HECHO — REV-A3 PASS 8/8, `sesiones/veredictos/A.md` ronda 2 (rama `claude/kong-a-capturas`), PR #571; merge tras la tanda 2 |
### H1.S3 — Reescritura del historial (acción destructiva sobre algo compartido: requiere el OK de Pablo en el momento)
**CA:** Dado un clon nuevo después de la reescritura, cuando se cuenta el pack, entonces el historial no contiene las capturas y todas las ramas vivas conservan su contenido de código.
**DoD:** backup restaurado y verificado; `git count-objects -vH` antes y después; `git log --all -- '<ruta de captura>'` vacío; las 5 máquinas re-clonadas.
**Estado:** A MEDIAS — M1–M4 HECHO el 2026-12-08 (historial reescrito en los dos remotos); falta M5: ticket a GitHub Support por `refs/pull/*` y re-clonado de las otras 4 máquinas.

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S3.M1 | Backup `git clone --mirror` de los dos remotos y prueba de restauración | El mirror restaurado pasa `fsck` | `git fsck --full` exit 0 sobre el restaurado | HECHO — 2026-12-08: mirror de los dos remotos justo antes de reescribir, `fsck --full` OK en mirror y restaurado, huellas de refs IGUALES (Backend d7d4a6f9437f, Frontend 19674b00ed52); bundle del clon de la Mac. [evidencia](evidencia/H1.S3.M1-M4-reescritura.txt) |
| H1.S3.M2 | Confirmar la precondición y pedir el OK de Pablo | `gh pr list` sin ramas de trabajo + OK escrito | salida de `gh pr list` + mensaje de Pablo | HECHO — OK escrito de Pablo en el chat del 2026-12-08 («si, hace la reescritura de una vez. OK de una vez»); 0 sesiones de nube activas, remotos == respaldo (0 diferencias), sin ramas de trabajo vivas. [evidencia](evidencia/H1.S3.M1-M4-reescritura.txt) |
| H1.S3.M3 | `git filter-repo` con la lista de rutas de H1.S1.M1 | El historial no contiene las capturas | `git log --all --oneline -- <muestra>` vacío; `count-objects` antes/después | HECHO — `git filter-repo --paths-from-file --invert-paths`: 8045 rutas en Backend y 7582 en Frontend (regla del guard, solo evidencia/ y apps/web/capturas/, excluidos los archivos vivos en dev/test/main); size-pack 783.65→257.52 MiB y 745.11→232.84 MiB; árboles de dev/test/main idénticos; muestra en `git log --all` = 0; fsck OK. [evidencia](evidencia/H1.S3.M1-M4-reescritura.txt) |
| H1.S3.M4 | Force-push de todas las ramas y tags a los dos remotos | Los remotos coinciden con el local reescrito | `git ls-remote` de ambos = refs locales | HECHO — force-push con `--force-with-lease` ref por ref (Backend 9/9 lotes, Frontend 2/2); `ls-remote` = local salvo 3 ramas dependabot/* que Dependabot borró y recrea. Clon nuevo verificado y push del clon viejo deshabilitado. [evidencia](evidencia/H1.S3.M1-M4-reescritura.txt) |
| H1.S3.M5 | Guía de re-clonado para las 5 máquinas y pedido a GitHub Support por `refs/pull` (AMB-4) | Guía escrita y ticket abierto | archivo de guía + número de ticket | DESCARTADO · 2026-12-11, decisión de Pablo («descartalo»): el pedido a GitHub Support por `refs/pull/*` solo libera espacio de capturas viejas, sin secretos ni datos en juego, y no bloquea nada del producto. Las 4 máquinas se reclonan con `GUIA-RECLONADO.md` cuando se usen. |


## Decisiones de Pablo sobre las ambigüedades de E y F (2026-12-04, por selección explícita)

| ID | Decisión |
|---|---|
| AMB-E1 | `infra/` con subcarpetas (`infra/bd/`, `infra/seeders/`, `infra/carga/`…). Hay que reescribir las líneas que suben niveles. |
| AMB-E2 | El proyecto Gradle conserva el nombre `:bd`; solo cambia `projectDir`. |
| AMB-E3 | **`sql/` se queda en la raíz** (ADR-025/032 vigentes). Sale del movimiento de H2.S2.M2. |
| AMB-E4 | `evidencia/` de la raíz → `docs/evidencia/`. |
| AMB-E5 | `carga/` → `infra/carga/`. |
| AMB-E6 | **`despliegue/` se queda por ahora**. Pasa a `infra/` en un paso posterior, coordinado con el servidor, cuando haya acceso al VPS (igual que H3.S4.M4). |
| AMB-F1 | La foto de perfil (`perfil/`) se queda en identidad; a kyc pasan solo las del expediente (`identidad/<usuarioId>/`). |
| AMB-F2 | kyc valida que el documento no se repita, con un índice `UNIQUE` en su base. |
| AMB-F3 | `VerificarTitularidad` pasa a kyc; entregas la llama vía Kong. |
| AMB-F4 | identidad emite el token del alta y kyc lo valida con el JWKS de identidad. |
| AMB-F5 | `borrador_onboarding` pasa a kyc, después del merge de #590. **Restricción de contrato (pasanaku-c2, reglas 96.4 y 98.1.3):** retomar el alta (#586, en test y en TestFlight 3) depende de que la confirmación de correo devuelva el borrador (`BorradorOnboardingRepositorio.resolverResultado`; en la app, `AltaNotifier.confirmarCodigoCorreo`). Se aplica la opción (a): la confirmación lo sigue devolviendo mientras conviven las dos versiones, kyc lo expone por su lado, y se retira recién con la app migrada y una fecha de retiro declarada. El PR de F lleva test del flujo «Continuar mi registro», y pasanaku-c2 revisa ese punto. |
| AMB-F6 | Solo pasan las 3 tablas (`documento_identidad`, `verificacion_kyc`, `borrador_onboarding`). |
| AMB-F7 | `nivel_kyc` es de kyc, que publica `kyc.verificacion_resuelta`; identidad guarda una proyección. |
| AMB-F8 | Bitácora de lecturas del expediente en kyc, salvo que exista otra equivalente (se verifica antes de crearla); se prueba en H4.S3.M5. |
| AMB-F10 | kyc obtiene el nombre y el contacto del titular **consultando la API de identidad**: token de servicio, timeout y circuit breaker, sin copiar datos personales (decisión de Pablo, 2026-12-04). |
| AMB-F11 | **identidad reenvía a kyc el documento del alta CU-01** con una llamada sincrónica idempotente. La app no cambia; un documento repetido devuelve el mismo error de contrato (decisión de Pablo, 2026-12-04). |
| AMB-F12 | «Vía Kong» de AMB-F3: ningún servicio llama a otro por Kong. **Supuesto (EJEC-F4):** entregas llama directo a `http://kyc:8080` con token `SERVICIO_ENTREGAS`, timeout y circuito propio. **DECIDIDO por Pablo (2026-12-04): entregas llama directo a kyc (opción recomendada).** |
| AMB-F13 | kyc comparte `SEGURIDAD_PIMIENTA` con identidad porque los hashes guardados la usan. **Supuesto:** se mantiene hasta una rotación planificada. **DECIDIDO por Pablo (2026-12-04): pimienta compartida hasta rotación planificada (opción recomendada).** |
| AMB-F14 | Los criterios gherkin de CU-01 quedaron partidos por servicio (identidad + kyc). **Supuesto:** la conjunción equivale al original. **DECIDIDO por Pablo (2026-12-04): criterios de CU-01 partidos por servicio (opción recomendada).** |
| AMB-F15 | Quién origina el cotejo de titularidad. **Cerrada con código (EJEC-F7):** la persona, con su token (`CuentasBancariasController.java:150-159`); se reenvía y el rastro queda como lectura propia. |
| AMB-F16 | El rastro de lectura guarda la IP de kyc, no la del cliente: no hay mecanismo de IP real detrás de Kong (los servicios usan `getRemoteAddr()`, sin `forward-headers-strategy`). **Abierta: Pablo + Seguridad.** Riesgo: el rastro 90.2.7 no identifica el origen de red. |
| B → test | Se promueve después de que Pablo termine la prueba de TestFlight 4. |

## H2 — Raíz ordenada, código quieto (lote E, después de #562 y de los lotes A, B y D)
**CA:** Dado un clon, cuando se lista la raíz, entonces solo quedan entradas de código, configuración de build y un `docs/` y un `infra/` agrupadores; todo comando de CI, Gradle y Coolify sigue funcionando.
**DoD:** `ls` de la raíz contra el mapa; `./gradlew projects` exit 0; `docker compose ... config -q` exit 0 en cada compose; CI verde en el PR; grep de rutas viejas = 0.
**Estado:** TODO

### H2.S1 — Mapa
**CA:** Cada carpeta de la raíz tiene su destino y la lista de referencias que la nombran.
**DoD:** `inventario/carpetas.md` con origen → destino y la cuenta de referencias por ruta.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Mapa origen→destino (propuesta: `planes/`, `entregables/`, `evidencia/`, `PROGRESO.md` y `PENDIENTES.md` → `docs/`; `despliegue/`, `bd/`, `sql/`, `seeders/` y `carga/` → `infra/`; `tools/` + `herramientas/` → `herramientas/`) | Todas las entradas de la raíz tienen destino o "se queda" | `inventario/carpetas.md` | HECHO — REV-E1 PASS en M1 (#594, `60323a3c6`, `sesiones/veredictos/E.md` ronda 1; 48 entradas, 12 se mueven; AMB-E1…E6 abiertas) |
| H2.S1.M2 | Referencias por ruta en CI, Gradle, Coolify, scripts y docs | Lista completa | `grep -rn` por cada ruta → conteo en el mapa | HECHO — REV-E3 PASS ronda 3 (#594, `22b2f7ae0`, `sesiones/veredictos/E.md`; kill-test `evidencia/H2.S2.M4-kill-test.py` con --autotest 16/16) |
### H2.S2 — Movimientos
**CA:** Los movimientos preservan el historial (`git mv`) y no queda ninguna referencia vieja.
**DoD:** grep de rutas viejas = 0.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S2.M1 | Mover el grupo docs | Las rutas nuevas existen | `git log --follow` de un archivo movido muestra su historia | HECHO — REV-E4 PASS (#597, `beebf4075`, `sesiones/veredictos/E.md` «Ronda 1 — movimientos») |
| H2.S2.M2 | Mover el grupo infra y actualizar `include(":bd")` | Gradle resuelve el proyecto de base | `./gradlew projects` exit 0 | HECHO — REV-E4 PASS (#597, `beebf4075`, `sesiones/veredictos/E.md` «Ronda 1 — movimientos») |
| H2.S2.M3 | Unificar `tools/` y `herramientas/` | Una sola carpeta | `ls herramientas` | HECHO — REV-E4 PASS (#597, `beebf4075`, `sesiones/veredictos/E.md` «Ronda 1 — movimientos») |
| H2.S2.M4 | Reescribir las referencias | Ninguna ruta vieja | `grep -rnE '(^|[^/])(despliegue|seeders|planes|entregables)/' --exclude-dir=node_modules` → 0 fuera de docs históricos | HECHO — REV-E4 PASS ronda 2 (#597, `11a0f5150`, `sesiones/veredictos/E.md`); #597 mergeado a dev (`dc0bd1dad`) |
| H2.S2.M5 | Mover `seeders/` → `infra/seeders/` (agregada el 2026-12-04: quedó fuera de H2.S2.M2 porque #588 lo tocaba) | Sin referencias vivas a `seeders/` en la raíz | kill-test excluyendo solo `sql/` y `despliegue/` → exit 0; CI en verde | HECHO — REV-E5 PASS sobre `835199f7b` (`sesiones/veredictos/E.md`, rama `claude/kong-e-seeders` `64a491746`): kill-test exit 0, contra el árbol previo 274 (no ciego), 0 líneas fuera de alcance; CI 14 pass. Nit: `--autotest` 11/16 por los casos de `sql/`/`carga/` que la variante excluye (AMB-E3/E6) |
### H2.S3 — Verificación
**CA:** CI, Gradle y Coolify funcionan con la estructura nueva.
**DoD:** los tres comandos en verde.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S3.M1 | Gradle | Configura sin error | `./gradlew projects` exit 0 | HECHO — REV-E4 PASS (#597, `beebf4075`, `sesiones/veredictos/E.md` «Ronda 1 — movimientos») |
| H2.S3.M2 | Compose | Todos validan | `docker compose -f <cada uno> config -q` exit 0 | HECHO — REV-E4 PASS (#597, `beebf4075`, `sesiones/veredictos/E.md` «Ronda 1 — movimientos») |
| H2.S3.M3 | CI | PR verde | `gh pr checks <n>` todo pass | HECHO — REV-E4 PASS ronda 2 (#597, `11a0f5150`, `sesiones/veredictos/E.md`); #597 mergeado a dev (`dc0bd1dad`) |
## H3 — Kong como gateway, con balanceo (lote B)
**CA:** Dado el stack levantado, cuando un cliente llama a `/api/v1/...`, entonces Kong enruta al servicio correcto, aplica el rate limit en las rutas sensibles, rechaza sin JWT válido, propaga `correlationId`, reparte entre réplicas, y al caer una réplica deja de mandarle tráfico sin que el cliente vea 5xx después del healthcheck.
**DoD:** `kong config parse` / `deck file validate` exit 0; matriz 401/429/200 pegada; distribución de 20 requests entre 2 réplicas; failover y recuperación ejercitados apagando un contenedor (98.8.4); traza con span de Kong; smoke en TEST.
**Estado:** TODO

### H3.S1 — Diseño
**CA:** Cada función del gateway actual tiene su equivalente en Kong OSS o una decisión registrada.
**DoD:** ADR con la tabla filtro → plugin sin huecos y la versión de Kong fijada.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | ADR "Kong OSS DB-less reemplaza a Spring Cloud Gateway" con la tabla de equivalencias y la resolución de AMB-3 (nginx) | Ninguna función queda sin equivalente o sin decisión | archivo ADR + `grep -c` de filas = filtros/rutas de `rutas.yml` y de `application.yml` | HECHO — REV-B PASS ronda 1 + REV-B3 PASS ronda 3 (failover round-robin 0 × 5xx, retiro del gateway viejo), `sesiones/veredictos/B.md` (rama `claude/kong-b-gateway`), PR #574; merge tras la tanda 2 |
### H3.S2 — Configuración generada
**CA:** `kong.yml` sale del generador y cubre rutas, plugins y upstreams.
**DoD:** validación de la config + matriz de pruebas.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H3.S2.M1 | `generar_gateway.py` emite `despliegue/kong/kong.yml` (services, routes, upstreams, targets) desde `scripts/modelo.py` | Una ruta por prefijo real y nada más | `kong config parse kong.yml` exit 0 + test del generador | HECHO — REV-B PASS ronda 1 + REV-B3 PASS ronda 3 (failover round-robin 0 × 5xx, retiro del gateway viejo), `sesiones/veredictos/B.md` (rama `claude/kong-b-gateway`), PR #574; merge tras la tanda 2 |
| H3.S2.M2 | `rate-limiting` (policy redis) en `RUTAS_SENSIBLES` | El request 11 de `/api/v1/sesiones` en 1 s → 429 | salida de curl en bucle | HECHO — REV-B PASS ronda 1 + REV-B3 PASS ronda 3 (failover round-robin 0 × 5xx, retiro del gateway viejo), `sesiones/veredictos/B.md` (rama `claude/kong-b-gateway`), PR #574; merge tras la tanda 2 |
| H3.S2.M3 | Plugin `jwt` con la clave pública de `identidad` | Sin token → 401, vencido → 401, válido → 200 | salida de los tres curl (token enmascarado) | HECHO — REV-B PASS ronda 1 + REV-B3 PASS ronda 3 (failover round-robin 0 × 5xx, retiro del gateway viejo), `sesiones/veredictos/B.md` (rama `claude/kong-b-gateway`), PR #574; merge tras la tanda 2 |
| H3.S2.M4 | `correlation-id` + `opentelemetry` | El mismo id aparece en el log de Kong y en el del servicio | grep del id en ambos logs | HECHO — REV-B PASS ronda 1 + REV-B3 PASS ronda 3 (failover round-robin 0 × 5xx, retiro del gateway viejo), `sesiones/veredictos/B.md` (rama `claude/kong-b-gateway`), PR #574; merge tras la tanda 2 |
| H3.S2.M5 | `cors` con los orígenes actuales | Preflight del backoffice → 200 con los headers; un origen ajeno no recibe `Access-Control-Allow-Origin` | curl -X OPTIONS de los dos casos | HECHO — REV-B PASS ronda 1 + REV-B3 PASS ronda 3 (failover round-robin 0 × 5xx, retiro del gateway viejo), `sesiones/veredictos/B.md` (rama `claude/kong-b-gateway`), PR #574; merge tras la tanda 2 |
| H3.S2.M6 | Las rutas de la pasarela SIMULADA (`PasarelaSimuladaController`, y la que sume EJEC-18) solo se generan en `kong.yml` de entornos no productivos; en producción no existen | El generador con perfil prod no emite la ruta; con perfil test sí | test del generador por perfil + `grep` sobre los dos `kong.yml` | HECHO — REV-B8-L PASS (`862f68f7c`, `sesiones/veredictos/B.md` ronda 8, `evidencia/H3.REV-B8/`) |
| H3.S2.M7 | Segunda defensa en el borde, agregada el 2026-12-04 después de REV-B8: (a) `/cuentas-bancarias/{id}/verificacion-de-prueba` (de TEST, de #591) no existe en `kong.desplegado.yml` y la guardia de arranque la rechaza fuera de local y test; (b) `terminadora()` (`inyectar.lua:62-83`) también mira `consumer`, `consumer_group` y `protocols` del `request-termination` (bypass X15 de REV-B8) | En producción, las dos rutas dan 404 en el borde y una config que las alcanza no arranca | `probar_guardia.sh` con los casos nuevos en verde, más su mutante en rojo; lanzar cuando TestFlight 4 esté en test (acuerdo con pasanaku-c2) | HECHO — REV-B11 PASS ronda R11 sobre `65617f1e9` (código `031ed7c7c`; veredicto `e001e87f1`, `sesiones/veredictos/B.md` «Ronda R11»): Z1, Z2 y R10-16 dan exit 4 y 10 variantes nuevas no pasan |
| H3.S2.M8 | Errores del borde (502/503/504 por upstream caído, colgado o sin réplicas) con el contrato de errores de la casa (agregada el 2026-12-04, H4.S3.M7; decisión de Pablo «contrato de la casa») | Cuerpo `{codigo, mensaje, detalle, trazaId}` con código estable documentado en el ADR-060, sin texto de Kong | Kong 3.9.1 real: sano / colgado → 504 / apagado → 503 y 502, salidas pegadas; `generar_gateway.py --verificar` exit 0; `probar_guardia.sh` en verde | HECHO — REV-B13 PASS (#606, veredicto `8d8a2c731`): 503 `AP-BOR-02`, 504 `AP-BOR-03` y 502 `AP-BOR-01` con el contrato, también con `Accept: text/html`; guardia 85/0; `--verificar` 0 |
| H3.S2.M9 | `generar_compose.py` emite entre comillas los valores de entorno que YAML tiparía (agregada el 2026-12-04, P-F6-1: identidad no arranca en compose por `IDENTIDAD_STEP_UP_V1_HASTA`) | Fechas, booleanos, ceros a la izquierda, `null` y `~` llegan como texto | test del generador + `docker compose config` + gate de compose en verde | HECHO — REV-B13 PASS (#606): `test_generar_compose.py` en verde y `docker compose config` con los valores como texto |
### H3.S3 — Balanceo de carga
**CA:** Kong reparte entre réplicas y saca de rotación la que cae.
**DoD:** distribución + failover + recuperación pegados.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H3.S3.M1 | Upstream por servicio con algoritmo declarado y healthchecks activos (`/actuator/health/readiness`) y pasivos | La config los contiene y Kong los reporta | `curl :8001/upstreams/<u>/health` (admin, local) → targets HEALTHY | HECHO — REV-B PASS ronda 1 + REV-B3 PASS ronda 3 (failover round-robin 0 × 5xx, retiro del gateway viejo), `sesiones/veredictos/B.md` (rama `claude/kong-b-gateway`), PR #574; merge tras la tanda 2 |
| H3.S3.M2 | 2 réplicas de `aportes` en compose como targets | 20 requests se reparten entre las dos | conteo por host en los logs | HECHO — REV-B PASS ronda 1 + REV-B3 PASS ronda 3 (failover round-robin 0 × 5xx, retiro del gateway viejo), `sesiones/veredictos/B.md` (rama `claude/kong-b-gateway`), PR #574; merge tras la tanda 2 |
| H3.S3.M3 | Failover: `docker stop` de una réplica | Tras el healthcheck, 0 respuestas 5xx en 50 requests | salida del bucle + `/health` → UNHEALTHY | HECHO — REV-B PASS ronda 1 + REV-B3 PASS ronda 3 (failover round-robin 0 × 5xx, retiro del gateway viejo), `sesiones/veredictos/B.md` (rama `claude/kong-b-gateway`), PR #574; merge tras la tanda 2 |
| H3.S3.M4 | Recuperación: `docker start` | La réplica vuelve a recibir tráfico | `/health` → HEALTHY + conteo | HECHO — REV-B PASS ronda 1 + REV-B3 PASS ronda 3 (failover round-robin 0 × 5xx, retiro del gateway viejo), `sesiones/veredictos/B.md` (rama `claude/kong-b-gateway`), PR #574; merge tras la tanda 2 |
### H3.S4 — Despliegue y retiro del gateway viejo
**CA:** Kong corre en local y en TEST; `plataforma/gateway` deja de existir sin romper nada.
**DoD:** compose valida; smoke Postman contra Kong; `./gradlew projects` sin gateway; smoke en el VPS.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H3.S4.M1 | Kong en `compose/base.yml` y `docker-compose.coolify.yml` | Compose válido y Kong arriba | `docker compose config -q` exit 0 + `curl :8000` → respuesta de Kong | HECHO — REV-B PASS ronda 1 + REV-B3 PASS ronda 3 (failover round-robin 0 × 5xx, retiro del gateway viejo), `sesiones/veredictos/B.md` (rama `claude/kong-b-gateway`), PR #574; merge tras la tanda 2 |
| H3.S4.M2 | Colección Postman de smoke contra Kong | Todos los requests pasan | salida de `postman collection run` | HECHO — REV-B PASS ronda 1 + REV-B3 PASS ronda 3 (failover round-robin 0 × 5xx, retiro del gateway viejo), `sesiones/veredictos/B.md` (rama `claude/kong-b-gateway`), PR #574; merge tras la tanda 2 |
| H3.S4.M3 | Quitar `plataforma/gateway` de `settings.gradle.kts` y del repo | Gradle configura sin el módulo | `./gradlew projects` exit 0 | HECHO — REV-B PASS ronda 1 + REV-B3 PASS ronda 3 (failover round-robin 0 × 5xx, retiro del gateway viejo), `sesiones/veredictos/B.md` (rama `claude/kong-b-gateway`), PR #574; merge tras la tanda 2 |
| H3.S4.M4 | Despliegue en TEST (VPS) | Smoke en verde en el VPS | curl al dominio de TEST con las salidas | HECHO — 2026-12-05 16:46Z, humo en el VPS de TEST desde el repo y **sin parche** (pasanaku-49; `evidencia/H3.S4.M4-vps.txt`). Gateway con imagen `aportaya/kong:test` `sha256:3e460bd03278…` (build de origin/test `9a287e6`), healthy, OOM=false, restarts=0; `KONG_NGINX_WORKER_PROCESSES=2` viene de la imagen (master + 2 workers); en 75 min de logs, 0 workers muertos, 0 `signal 9` y 0 OOM. `GET /api/v1/version` 200, `GET /api/v1/grupos` sin token 401, preflight CORS con el origen del backoffice 200 con `access-control-allow-origin`, con un origen no permitido sin la cabecera. Ráfaga en paralelo a `/api/v1/sesiones` con cuerpo sintético: 12 → 2×429, 20 → 10×429. Newman con token de operador pasó a H3.S4.M8 |
| H3.S4.M8 | Newman `humo-kong` autenticado contra TEST | Dado un token real de operador de prueba, cuando corre la colección por el gateway de TEST, entonces todas las aserciones pasan | `newman run` contra el dominio de TEST con la salida pegada (token enmascarado) | HECHO — 2026-12-07, newman humo-kong contra TEST con el token del operador sintético OP: 49 requests, 114 aserciones, 0 fallidas (`evidencia/H3.S4.M8-newman-test.txt`). Antes fallaban 3: /permisos 500 por 41 filas con nivel_riesgo NULL (arreglado en la semilla por #725/#728, ahora 0/81 NULL) y la aserción CORS (pm.variables). |
| H3.S4.M5 | Tras el merge de #562 y la tanda 2 del MVP: rebase de `claude/kong-b-gateway` sobre `dev`, resolver `despliegue/nginx/aportaya.conf`, `scripts/modelo.py` y `docker-compose.coolify.yml`, y regenerar `kong.yml` con los endpoints nuevos del MVP (entregas 2.10.0, step-up v2 de identidad 1.2.0, aportes, garantía) | Toda ruta de `modelo.py` del `dev` nuevo existe en Kong | test del generador + `kong config parse` + smoke Postman sobre la rama rebasada | HECHO — REV-B5 PASS (ronda 5, `sesiones/veredictos/B.md`, rama `claude/kong-b-gateway`, PR #574): 36/36 × 404 `AP-VAL-05` del `grupos` real compilado de la rama, 0 × 404 de Kong; kong.yml generado del modelo.py de dev, diff vacío; las 8 altas presentes |
| H3.S4.M6 | `APORTAYA_CORS_ORIGENES` documentada para TEST y fail-closed antes del despliegue (incidente del 2026-12-05: la variable existía vacía en Coolify, Kong quedó en bucle de reinicio y la API de TEST se cayó) | Dado un entorno con la variable vacía o ausente, cuando se dispara la reconstrucción del host, entonces el script aborta antes de bajar el gateway que estaba corriendo, con un mensaje que nombra la variable. `despliegue/TEST.md` dice el valor exigido en TEST | `bash -n` + una corrida del chequeo con la variable vacía → exit != 0 y una con valor → exit 0, pegadas en `evidencia/H3.S4.M6.txt` | HECHO — #626 en dev y en test. Instalado en `/opt/aportaya/bin` del VPS de TEST (sha256 `4c081ab7…8b30` = origin/test; el anterior quedó respaldado). `leer_cors_de_coolify` lee el valor real. `--verificar-cors` da exit 0 con ese valor y exit 2 con vacío, `*` y una lista que contiene `*`. La primera corrida del temporizador con el guion nuevo dio `Result=success` (`evidencia/H3.S4.M6.txt`) |
| H3.S4.M7 | Kong en TEST con workers acotados al límite del contenedor y healthcheck que prueba el proxy (incidente del 2026-12-05: `nginx_worker_processes=auto` levantó 12 workers con mem_limit 512m/cpus 0.5, el cgroup los mataba por OOM, Traefik daba 502 y el healthcheck en :8100 seguía diciendo healthy) | Dado el contenedor gateway con 512m y 0.5 CPU, cuando arranca Kong, entonces levanta la cantidad fija de workers declarada, no hay OOM con carga del humo, y el healthcheck queda unhealthy si el proxy en :8080 no responde, aunque :8100 responda | `docker run --memory 512m --cpus 0.5` de la imagen construida → `ps` con N workers, `dmesg`/logs sin `signal 9`, el humo con 200/401; healthcheck en rojo con el proxy caído; `generar_compose --verificar`; `probar_guardia.sh` 132 PASS (todo en `evidencia/H3.S4.M7.txt`) | HECHO — #627 en dev: `despliegue/kong/Dockerfile:31` con `KONG_NGINX_WORKER_PROCESSES=2` y healthcheck `salud.sh` (GET al proxy). Medido en la Mac con `--memory 512m --cpus 0.5`: con `auto` hubo 10 workers, 924 `signal 9` y 0 respuestas; con 2 workers, 50×200 + 10×401, 0 OOM y 212 MiB. El healthcheck pasa a rojo con los workers detenidos y con el proxy sin listener; `probar_guardia` 132 PASS (`evidencia/H3.S4.M7.txt`). En el host de TEST falta repetir el humo cuando entre #621 (eso queda en H3.S4.M4) |
## H4 — Inventario y división de microservicios (solo lo justificado)
**CA:** Dado el sistema, cuando se separa `kyc` (de `identidad`) y se corrigen las fronteras que violan 98.1.1 y los contratos de eventos, entonces cada servicio es dueño de sus datos, corre detrás de Kong y cumple 98.8; el alta CU-01 y el cobro de aportes siguen funcionando de punta a punta; y nada más se separa ni se fusiona sin aprobación de Pablo.
**DoD:** inventario en disco; decisión de Pablo citada; H4.S2 y H4.S3 con su evidencia 98.8 y 91.6; descartes registrados.
**Estado:** EN CURSO

> **Decisión de Pablo (2026-12-02; ajustada el 2026-12-03 tras el inventario: `pagos` DESCARTADO, solo `kyc`; se suman las correcciones de frontera 1, 3 y 4):** «hagamos solo lo que esta justificado asi que ajustemos el plan porfavor para que lo realmente vale la pena».
> Se toma como aprobación de la propuesta preliminar del orquestador: separar **`pagos`** y **`kyc`**, descartar por ahora `reclamos` y `emparejamiento`, no separar contabilidad ni sorteo, y no fusionar nada sin otra aprobación. Condición: si la matriz del lote C contradice con datos alguna de las dos separaciones, se vuelve a Pablo antes de ejecutar (H4.S1.M4).

### H4.S1 — Inventario (lote C, solo lectura) y decisión
**CA:** Inventario completo, decisión registrada y contrastada con los datos.
**DoD:** archivos + decisión citada + contraste.
**Estado:** EN CURSO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Matriz contextos × servicios: tablas, endpoints, eventos Kafka y dependencias sincrónicas por servicio, contrastados contra `docs/CasosDeUso`, `docs/Modelos` y `docs/entidades` | Cada tabla y cada endpoint tiene un dueño | `inventario/matriz.md` + conteo de tablas = conteo de tablas del modelo | HECHO — REV-C2 PASS (F1–F4 corregidos), `sesiones/veredictos/C.md` ronda 2 (rama `claude/kong-c-inventario`), PR #570 |
| H4.S1.M2 | Propuesta (justificación 98.7) incluida la evaluación de fusiones (`organizador`+`grupos`, `publicidad`, `erp`, `notificaciones`, `garantia`), **solo como evaluación** | Cada propuesta y cada fusión con veredicto y evidencia | `inventario/propuesta.md` | HECHO — REV-C2 PASS (F1–F4 corregidos), `sesiones/veredictos/C.md` ronda 2 (rama `claude/kong-c-inventario`), PR #570 |
| H4.S1.M3 | Decisión de Pablo registrada | Decisión citada en el plan | cita textual arriba (2026-12-02) | HECHO |
| H4.S1.M4 | Contrastar la decisión con la matriz del lote C: confirma o contradice `pagos` y `kyc` | Veredicto por servicio; si contradice, consulta a Pablo antes de H4.S2/H4.S3 | `inventario/contraste-decision.md`: `kyc` confirmado; `pagos` **contradicho** (misma transacción, `CU21CobrarAporte` `@Transactional`) → consulta a Pablo 2026-12-03 | HECHO |

### H4.S2 — Servicio `pagos` (sale de `aportes`) — lote F
**Por qué (98.7, perfil de riesgo):** integración con un tercero externo, firma de webhook y conciliación con el proveedor. Hoy vive en `aportes` (`PasarelaDePagos`, `VerificadorDeFirmaWebhook`, `InterpreteDeWebhook`, `ConciliacionTripartita`, `CU100RecibirWebhookPasarela`, `CU99EnrutarProveedor`) y la necesitan también las recargas de billetera y los desembolsos.
**CA:** Dado un pago confirmado por el proveedor, cuando llega el webhook a `pagos`, entonces se valida la firma, se registra una sola vez aunque llegue dos veces, y `aportes` acredita la obligación una sola vez a través de un evento con outbox.
**DoD:** 98.8 completo (saltos, contratos, duplicado, caída del dependido apagando el contenedor, traza, inconsistencia declarada) + 91.6 (asientos, idempotencia, cuadre, reversa, redondeo) en el REPORTE.
**Estado:** DESCARTADO — Pablo, 2026-12-03, tras el contraste H4.S1.M4 (`inventario/contraste-decision.md`): obligación y pago se escriben en la misma transacción (`CU21CobrarAporte`, `@Transactional`) y la pasarela solo la usa `aportes`; separarlo vuelve saga cada cobro sin beneficio medido. Se reevalúa si entra un segundo proveedor de pagos con volumen propio.

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H4.S2.M1 | Límite exacto (incluida la pasarela simulada: `PasarelaSimulada`, `GuardiaDePasarelaSimulada`, `PasarelaSimuladaController` y el endpoint de EJEC-18, que se mueven con la pasarela y siguen detrás de su guardia): qué clases, tablas y endpoints pasan de `aportes` a `pagos` y qué se queda (obligaciones y sus endpoints, que consume `notificaciones` por EJEC-12g; mora y P-16; calendario; apertura y reversa de EJEC-8; CU-14 y CU-21) | Cada pieza con destino; ningún endpoint de obligaciones se mueve | `inventario/limite-pagos.md` + grep de cada clase listada | DESCARTADO |
| H4.S2.M2 | Esqueleto `servicios/pagos` (Spring Boot + `plataforma/comun-*`) con `descriptor.yml` y nivel ADR-037 | El módulo compila | `./gradlew :servicios:pagos:build -x test` exit 0 | DESCARTADO |
| H4.S2.M3 | Migración expand → migrate → contract de las tablas de pasarela, webhook y conciliación | Sin deriva; conteos iguales antes y después | verificación de deriva + consulta de conteos pegada | DESCARTADO |
| H4.S2.M4 | OpenAPI de `pagos` + tests de contrato `pagos`↔`aportes` y `pagos`↔`nucleo-financiero` | Productor y consumidores en verde | salida de los tests de contrato | DESCARTADO |
| H4.S2.M5 | Webhook en `pagos`: firma válida e inválida, y el mismo evento dos veces | Inválida → rechazo; duplicado → mismo `id`, sin segundo registro | salida de los tres casos | DESCARTADO |
| H4.S2.M6 | Evento «pago confirmado» por outbox → `aportes` acredita una vez | Mensaje procesado dos veces → un solo asiento; cuadre desde el mayor | salida del duplicado + asientos + consulta de cuadre | DESCARTADO |
| H4.S2.M7 | Ruta y upstream en Kong + caída del dependido (`aportes` apagado: `pagos` guarda y encola) + traza | Sin pérdida al volver `aportes`; traza con `correlationId` en los dos | salidas + consulta a Tempo | DESCARTADO |

### H4.S3 — Servicio `kyc` (sale de `identidad`) — lote F
**Por qué (98.7, ciclo de datos y riesgo propios):** el expediente (documentos, fotos, revisión humana, conservación legal) no es autenticación. `identidad` (179 clases, el servicio más grande) queda solo con cuentas, sesiones, roles, JWKS y step-up.
**CA:** Dado un participante en el alta CU-01, cuando carga su expediente, entonces lo guarda `kyc`, la revisión la hace una persona, la cuenta se habilita en `identidad` por evento, toda lectura del expediente queda auditada, y el login sigue funcionando aunque `kyc` esté caído.
**DoD:** 98.8 completo + gate de seguridad 90.6 (autorización negativa, auditoría de lectura, sin PII en logs) en el REPORTE.
**Estado:** TODO — espera la tanda 2 del MVP (EJEC-10 cambia `identidad`: step-up v2, 1.2.0), el merge del lote B, y las correcciones H4.S5.M1–M3 y H4.S5.M6 (orden que propone el inventario). Confirmado por el contraste H4.S1.M4.

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H4.S3.M1 | Límite exacto: expediente, documento, fotos, verificación y borrador de onboarding pasan; cuentas, sesiones, roles, JWKS y step-up se quedan | Cada pieza con destino | `inventario/limite-kyc.md` + grep de cada clase listada | HECHO — REV-F1 PASS (#593, `fbabccac3`, `sesiones/veredictos/F.md` ronda 1; ambigüedades AMB-F1…F8 abiertas para Pablo) |
| H4.S3.M2 | Esqueleto `servicios/kyc` con `descriptor.yml` y nivel | El módulo compila | `./gradlew :servicios:kyc:build -x test` exit 0 | HECHO — REV-F2 PASS (veredicto `848e977e2`, ronda 2): `:servicios:kyc:build -x test` y `integrationTest --rerun` exit 0 sobre `a083c4c42` |
| H4.S3.M3 | Migración expand → migrate → contract de las tablas del expediente; los objetos en MinIO siguen en su carpeta por usuario y cambian de dueño, no de lugar | Sin deriva; conteos iguales; ningún objeto con URL pública | deriva + conteos + listado de políticas del bucket | HECHO — migrate, deriva, semillas, humo y contract: REV-F2 PASS. Listado en vivo de las políticas (EJEC-F9, `3ecdde296`, `evidencia/H4.S3.M3-minio-vivo.txt` «EJEC-F9 (Mac)»): `aportaya-archivos` `private`, sin reglas anónimas; GET anónimo 403 y prefirmada 200 (control); mutante `set download` → 200 → restaurado 403. Imagen sustituta declarada: `cgr.dev/chainguard/minio` (`quay.io/minio` da 401) |
| H4.S3.M4 | Contrato `kyc`→`identidad` (evento de verificación que habilita la cuenta) + test de contrato, **y la API de aprobación de KYC del backoffice que usa EJEC-3x** sigue igual vía Kong (o versión nueva con convivencia) | Ambos lados en verde; la aprobación del backoffice responde igual que antes | salida del test | HECHO — REV-F3 PASS rondas 3 y 3b sobre `0c2858ed7` (veredicto `6205daebf`, `sesiones/veredictos/F.md` «Ronda 3»; comentario en #601) |
| H4.S3.M5 | Autorización negativa (otro usuario, rol insuficiente, sin token) + auditoría de lectura (90.2.7) | 403/404 en los tres; cada lectura deja su registro | salida de los tests + consulta a la bitácora de lectura | HECHO — REV-F3 PASS (veredicto `6205daebf`, comentario en #605). Desvío aceptado: sin token responde 401, el contrato de la casa (`GuardiaDePermiso`) |
| H4.S3.M6 | Alta CU-01 de punta a punta vía Kong con `identidad` + `kyc`, incluida la aprobación de KYC desde el backoffice (recorrido de EJEC-3x) | El alta completa con cuenta habilitada | salida de la colección Postman o el e2e contra el stack real | HECHO — REV-F4 PASS (#605, `a5ea8c89a`): recorrido 10/10, las 20 llamadas por Kong y 0 × 5xx. Base consultada por el revisor: la cuenta queda ACTIVO/BASICO; el evento reinyectado 2 veces más da ACTIVADA/DUPLICADO/DUPLICADO, con 1 consumo y la DLT vacía; el cotejo da 201/200/422 y el rastro queda como lectura propia |
| H4.S3.M7 | Caída de `kyc`: el login y el step-up siguen; la carga del expediente responde un error del contrato, no 500 | Login 200 con `kyc` apagado; carga → error controlado | salidas con el contenedor apagado | HECHO — REV-F4 PASS: con kyc apagado, login y step-up dan 200, nada da 500 y no quedan cuentas sin documento; con el Kong de #606 el 503 sale `AP-BOR-02` con el contrato. El cuerpo depende de que #606 entre a dev |

### H4.S5 — Correcciones de frontera sin servicio nuevo (lote I; aprobadas por Pablo el 2026-12-03: puntos 1, 3 y 4 del inventario)
**CA:** Ningún servicio lee la base de otro; los eventos con consumidor tienen su productor (o el consumidor se retira con decisión registrada); las tablas AML tienen un solo dueño.
**DoD:** grep de consultas a esquema ajeno = 0 en los tres servicios; tests de integración contra base real; verificación de deriva en verde. (El punto 3, eventos huérfanos, pasó al MVP: ver M4 y M5.)
**Estado:** TODO
**No aprobadas (quedan como hallazgo):** punto 2 (niveles ADR-037 invertidos) y punto 5 (dueño del mercado de turnos).

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H4.S5.M1 | `erp` deja de leer el libro de `nucleo-financiero`: API o proyección por evento | 0 consultas de `erp` al esquema ajeno | `grep` de `nucleo_financiero.` en `servicios/erp/src/main` → 0 + test de integración de `erp` en verde | HECHO — REV-I PASS (sin lecturas cruzadas, permisos de servicio, timeouts; I.M2.5 A MEDIAS aceptado por regla 65), `sesiones/veredictos/I.md` (rama `claude/kong-i-fronteras`), PR #575 |
| H4.S5.M2 | `cumplimiento` deja de leer `nucleo_financiero.consumo_limite` y `cuenta_billetera` (`LimiteRepositorio.java:84,116`) | 0 consultas al esquema ajeno; la evaluación de límites da el mismo resultado | grep → 0 + test de CU40 contra base real, antes y después | HECHO — REV-I PASS (sin lecturas cruzadas, permisos de servicio, timeouts; I.M2.5 A MEDIAS aceptado por regla 65), `sesiones/veredictos/I.md` (rama `claude/kong-i-fronteras`), PR #575 |
| H4.S5.M3 | `publicidad` deja de leer `organizador.organizador` (`CU110AltaDeAnunciante.java:177`, `CreativaRepositorio.java:94`) | 0 consultas al esquema ajeno | grep → 0 + test de CU110 en verde | HECHO — REV-I PASS (sin lecturas cruzadas, permisos de servicio, timeouts; I.M2.5 A MEDIAS aceptado por regla 65), `sesiones/veredictos/I.md` (rama `claude/kong-i-fronteras`), PR #575 |
| H4.S5.M4 | `aportes.periodo_recaudado`: confirmar con el dueño si es un defecto (AMB-C4) y conectar el productor o retirar el consumidor. **Después de la tanda 2 del MVP** (toca `aportes` y `entregas`) | El evento se produce y la entrega automática se dispara, o el consumidor se retira con decisión escrita | test de integración: evento producido → consumido | DESCARTADO — transferida al MVP: pasanaku-c2 confirmó en `origin/dev` que es un **defecto** del ciclo central (`entregas` consume con `ConsumidorDePeriodoRecaudadoKafka` y existe el pacto `contratos/pactos/aportes-entregas-periodo-recaudado.json`, pero `aportes` no lo publica; además, una reversa no lo retracta, según el REPORTE de EJEC-8). Lo corrige el MVP en su carril de aportes + entregas; acá solo se sigue |
| H4.S5.M5 | `entregas.derecho_cedido`: lo mismo. **Después de la tanda 2** | Ídem | ídem | DESCARTADO — no es un defecto: es alcance retirado. Pablo prohibió permutas y subastas de turno (P-17.1, 2026-12-02), así que `ConsumidorDeCesionesKafka` en `grupos` es código muerto, y lo retira el MVP en el carril de EJEC-11 / tanda 2 |
| H4.S5.M6 | Mudar las tablas AML/listas/ROS de `auditoria` (09) a `cumplimiento` (12), expand → contract, con conteo en TEST antes del contract. **Después del merge de EJEC-7** (#566 cambia `12_cumplimiento_asfi.puml` y sus tablas) | Un solo dueño; sin deriva | deriva en verde + conteos antes y después | HECHO — expand, migrate y contract aplicados en TEST. #609 entró a dev (`8a2643b8b`) con 3 revisiones independientes FAIL→corregido (F-1, F-2, F-3) y REV-I13 PASS; pasó a test por #643 (`75cc95729`) con el OK explícito de Pablo y un respaldo verificado por restauración antes (`/opt/aportaya/respaldos/pasanaku-test-20261205T1641Z-pre609.dump`). Autodespliegue de `75cc957` en TEST: las 5 tablas `eliminada (0 filas distintas)`, `esquema: listo`, de 483 a 478 tablas; `cumplimiento` con los mismos conteos (11/5/0/0/0) y los servicios cumplimiento y auditoria healthy (`evidencia/H4.S5.M6.txt`) |
### H4.S4 — Descartes registrados
**CA:** Cada separación no hecha tiene su motivo escrito.
**DoD:** esta tabla.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H4.S4.M1 | `reclamos` fuera de `cumplimiento` | Motivo escrito | Pablo, 2026-12-02: solo lo justificado; contexto distinto pero sin urgencia ni perfil de riesgo nuevo. Se revisa si los reclamos crecen | DESCARTADO |
| H4.S4.M2 | `emparejamiento` fuera de `grupos` | Motivo escrito | Pablo, 2026-12-02: sin evidencia de que escale o cambie por separado de la admisión | DESCARTADO |
| H4.S4.M3 | Contabilidad fuera de `nucleo-financiero` | Motivo escrito | Billetera y mayor cambian juntos en cada movimiento; separarlos vuelve saga cada operación de dinero (91, 98.3) | DESCARTADO |
| H4.S4.M4 | Sorteo/orden de cobro fuera de `grupos` | Motivo escrito | Es estado del grupo, y EJEC-11 (#568) lo está reemplazando por la calificación | DESCARTADO |
| H4.S4.M5 | Frameworks distintos por servicio | Motivo escrito | Duplicaría outbox, seguridad, idempotencia y trazabilidad de `plataforma/comun-*` (00.1.4) | DESCARTADO |

## H5 — Kafka, contratos de eventos y observabilidad
**CA:** Dado un aporte que cruza Kong → servicio → Kafka → consumidor, cuando se busca su `correlationId` en Grafana, entonces se ve la traza completa y sus logs; y cada evento tiene esquema versionado.
**DoD:** consulta a Tempo con la traza; consulta a Loki con los logs; `curl /subjects` del registry; ADRs de lo descartado en disco.
**Estado:** TODO

### H5.S1 — Kafka y Schema Registry (lote G: arranca desde `nice-mayer`, que ya trae EJEC-12; mergea después de la tanda 2 — decisión de Pablo 2026-12-03)
**CA:** Topics y consumidores inventariados; esquemas registrados.
**DoD:** salidas de `kafka-topics` y del registry.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H5.S1.M1 | Inventario de topics, productores y consumidores | Cada topic con dueño | `kafka-topics --list` + `inventario/kafka.md` | HECHO — REV-G5 PASS (ronda 5): `--verificar` mata los 15 mutantes de REV-G3/G4, los 10 del ejecutor y los nuevos del revisor; control sano exit 0. Veredicto en `sesiones/veredictos/G.md` (rama `claude/kong-g-schema-registry` @ `f55abe747`), PR #577 |
| H5.S1.M2 | Schema Registry en infra + registro de los esquemas existentes con compatibilidad BACKWARD | Subjects registrados | `curl :8081/subjects` | HECHO — REV-G5 PASS (ronda 5): `extraer --verificar` 224/0 deriva, registro idempotente y tres niveles de compatibilidad contra Schema Registry real. Veredicto en `sesiones/veredictos/G.md`, PR #577 |
### H5.S2 — Observabilidad (lote D)
**CA:** Trazas y logs visibles en Grafana.
**DoD:** consultas pegadas.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H5.S2.M1 | Tempo + Loki + Grafana en `despliegue/observabilidad/` y exporters del OTel Collector | Los tres arriba | `docker compose ... ps` healthy + `curl` de los ready | HECHO — REV-D2 PASS, `sesiones/veredictos/D.md` ronda 2 (rama `claude/kong-d-observabilidad`), PR #572 |
| H5.S2.M2 | Traza de punta a punta con span de Kong | Tempo devuelve la traza con ≥ 2 servicios | `curl tempo/api/traces/<id>` | HECHO — REV-D2 PASS, `sesiones/veredictos/D.md` ronda 2 (rama `claude/kong-d-observabilidad`), PR #572 |
| H5.S2.M3 | Logs sin PII en Loki | Consulta por `correlationId` con resultado; grep de patrones de PII = 0 | salidas | HECHO — REV-D2 PASS, `sesiones/veredictos/D.md` ronda 2 (rama `claude/kong-d-observabilidad`), PR #572 |
### H5.S3 — Decisiones registradas (lote D)
**CA:** Lo descartado tiene ADR y la autenticación entre servicios está verificada.
**DoD:** ADRs en disco + test.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H5.S3.M1 | ADR Debezium descartado | Existe con la evidencia del outbox | archivo | HECHO — REV-D2 PASS, `sesiones/veredictos/D.md` ronda 2 (rama `claude/kong-d-observabilidad`), PR #572 |
| H5.S3.M2 | ADR Vault descartado por ahora | Existe con el disparador de revisión | archivo | HECHO — REV-D2 PASS, `sesiones/veredictos/D.md` ronda 2 (rama `claude/kong-d-observabilidad`), PR #572 |
| H5.S3.M3 | Verificar la autenticación entre servicios; ADR mTLS/mesh | Una llamada sin credencial de servicio → 401 | salida del test; si falla, se agrega una microtarea de token de servicio | HECHO — REV-D2 PASS, `sesiones/veredictos/D.md` ronda 2 (rama `claude/kong-d-observabilidad`), PR #572 |
## H6 — Revisión estricta, regresión y cierre
**CA:** Cada lote pasó un revisor independiente, la regresión completa y `yarn lint` corrieron antes del PR, `dev` y `test` quedaron iguales y el REPORTE existe.
**DoD:** veredicto del revisor por lote; salida de la regresión; `git rev-list --count origin/dev..origin/test` = 0 y al revés; REPORTE.md.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H6.S1.M1 | Revisor A–D: veredicto PASS/FAIL por microtarea | Todas PASS o devueltas | `sesiones/veredictos/<lote>.md` | HECHO — índice en `evidencia/H6.S1.M1.txt`: cada lote revisado cierra con una ronda final PASS (A, B, C, D, E, F, G, I). Excepción anotada: la revisión de R-UIF-09 (F10 ronda 2) sigue pendiente y se exige antes de mergear #601 |
| H6.S1.M2 | Regresión completa + `yarn lint` por lote | Verde | salidas | HECHO — regresión final en la nube. **Backend:** corrida única `./gradlew build webTest integrationTest contractTest sagaTest testBarrido --continue` sobre dev `1ddffa299` (incluye #652, #653, #654, #658, #659 y #667): exit 0, 6357 tests, 0 fallos, 0 errores, 0 salteados (`evidencia/H6.S1.M2-e-backend.txt`, #671). **Resto**, sobre `73928c4f8`: gates Python 19/19; el paso nuevo de CI de generados, sin divergencia; Kong 132/0, `config parse` ×3 y `test_generar_gateway` 35; `yarn lint` 10/10, typecheck 14/14, test:front 14/14 (app 1331/1331), a11y 14/14, builds; e2e web 36/36; Flutter con goldens en Linux, diseno 20/20 y app 294/294 (`evidencia/H6.S1.M2-d-gates-web.txt`, #669). Historia: REG-H6c dio 11 rojos y REG-H6d 1; todos se clasificaron y corrigieron por causa demostrada (#652, #653, #654 y #667), sin reintentos ni timeouts. Por grupos: A 2068/0, B 2707/0, C 1582/0 (`H6.S1.M2-d-{A,B,C}.txt`). Antes: `evidencia/H6.S1.M2.txt`, `-mac.txt` y `-c.txt` |
| H6.S1.M6 | Intermitente de `CU71RechazosTest` «rechaza por R-REP-03» (`range lower bound must be less than or equal to range upper bound`) | Causa demostrada con reproducción y arreglo sin debilitar el test | el test repetido N veces sin rojo + la reproducción del fallo antes del arreglo | HECHO — TEST_BUG con causa demostrada: el test cerraba el rango con el reloj de la base y el CU escribe con el de la JVM. Reproducción determinista con 2 s de desfase; arreglo en el test (`greatest(now(), vigente_desde)`); `@RepeatedTest(30)` 34/0; transparencia test 27/0 e IT 166/0; CI 10/10. #653 mergeado a dev (`f6a5b889f`), `evidencia/H6.S1.M6.txt` |
| H6.S1.M8 | CU-71 recalcula aunque el puntaje anterior lo haya escrito una JVM con el reloj adelantado | Dado un puntaje vigente con `vigente_desde` posterior al reloj del CU, cuando se recalcula, entonces se cierra sin rango invertido y sin huecos ni solapes | test de integración nuevo, rojo antes del arreglo y verde después, más `:servicios:transparencia:integrationTest` | HECHO — PRODUCT_BUG corregido en #654 (`ef90f38b7` en dev). `greatest(:reloj, vigente_desde)` dentro del `UPDATE … RETURNING` y el puntaje nuevo arranca en el instante devuelto (patrón `bea1352d6`). El test nuevo da 4/6 rojo antes y 6/6 después. **REV-H6M8 PASS**: con 15 rondas de carrera y relojes a ±2 s hay un solo ganador y el perdedor falla limpio con 23505 → `DUPLICADO`, sin rangos invertidos, sin dos vigentes ni huecos; transparencia IT 172/0; CI 10/10; `evidencia/H6.S1.M8.txt` |
| H6.S1.M9 | Lo versionado de los clientes generados y de los ejemplos del simulado coincide con lo que producen los contratos, y el CI lo vigila | Dado dev, cuando se regenera, entonces `git status` queda limpio; y una divergencia hace fallar el CI | regenerar dos veces → `git status` vacío + paso de CI probado en rojo y en verde | HECHO — lo versionado se regeneró desde los OpenAPI sin edición a mano: 2 barriles Dart, 31 ejemplos nuevos y 2 reescritos por reglas del generador (una operación retirada que ahora responde 410 y un código alineado al catálogo de errores). Regenerar dos veces deja `git status` vacío. Paso nuevo de CI «Clientes Dart y ejemplos del simulado generados desde OpenAPI sin divergencia» en el job `contratos`: probado en rojo con una divergencia a propósito y en verde, y en verde en la CI real de #658. simulado 480/0 y `yarn lint` 10/10 con Flutter. #658 en dev (`1dfbf9956`), `evidencia/H6.S1.M9.txt` |
| H6.S1.M10 | Intermitente del e2e de `apps/web` `invitacion.e2e.ts:71` (`page.screenshot: Protocol error (Page.captureScreenshot)`) | Causa demostrada y arreglo sin debilitar el test | `--repeat-each` >= 50 sin rojo + `test:e2e` de web completo CUARTA SESIÓN 2026-12-09 (dec3-c, `2026-12-09-dec3-correcciones-c/evidencia/H6S1M10-*.txt`): sobre `dev` actual el e2e de invitación con `--repeat-each=60` da 60 passed, otros 60 con 4 bucles de CPU competidores 60 passed, `test:e2e` completo 36 passed, y una sonda que replica la secuencia exacta del trace (`setViewportSize` + `evaluate(data-theme)` + `screenshot fullPage` sin frame intermedio, contexto nuevo por iteración) da 0/360 bajo carga. El DoD de repetición queda en verde pero NO demuestra la causa (el fallo no se reproduce en local en ninguna de las 4 sesiones; solo existe el trace de CI). Sin arreglo especulativo (regla 10 fase 5): la barrera de dos `requestAnimationFrame` solo se puede evaluar en el CI con `--repeat-each=50` con y sin ella. Sigue A MEDIAS; el dueño y la fecha de revisión no cambian. | A MEDIAS · 2026-12-11 (lote20, 4.ª vuelta): 149 corridas fallidas de ci.yml revisadas; único rojo real = run 47517719090 (sin trace, 1.ª captura tras setViewportSize tablet/dark, 2 workers). Suite completa en condiciones CI (frío, 2 workers, --retries=0 --trace on) 9/9 verde, 8 con carga de CPU. Qué anda: reproducción CI-like sin rojo. Qué no anda: causa sin demostrar, sin trace del fallo. Qué falta: trace de un rojo nuevo (`gh run download <id> -n web-e2e-reporte`); sin arreglo especulativo (80.5.3). Dónde quedó: sin código; evidencia en docs/trabajo/2026-12-11-dec11-lote20/. ·  2026-12-11 (lote14): reproducción bajo carga sin fallo (300/300 y 200/200, `taskset -c 0,1` + bucles de CPU, `--trace on --retries=0`; evidencia en `docs/trabajo/2026-12-10-dec11-lote14/evidencia/`). Qué anda: la prueba pasa bajo carga. Qué no anda: causa sin demostrar, sin trace de un fallo. Qué falta: trace de un rojo real; TEST en el runner de GitHub o en el Mac: `yarn --cwd apps/web playwright test pruebas/e2e/invitacion.e2e.ts --workers=2 --repeat-each=100 --trace on --retries=0`. Dónde quedó: sin código tocado (arreglo especulativo prohibido por 80.5). · (historial)  · 2026-12-09 (dec4): no hay trace nuevo. Los dos fallos de CI más recientes en `dev` (runs 48327057659 y 48297809135) son `14 · integrationTest` (CU10ConsultaConcurrenciaTest de nucleo-financiero, no es esta fila) y `bootJar y docker build`; ninguno es `invitacion.e2e.ts`. Sin trace nuevo no se aplica arreglo especulativo: sigue A MEDIAS. · 2026-12-10 (dec6): sin trace nuevo. Los fallos de CI posteriores (p. ej. run 48440565610, job «Portal del socio… E2E») son `Failed to install browsers` (apt: `Unable to locate package fonts-unifont…`, ENVIRONMENT del runner), no este síntoma. Sigue A MEDIAS: sin causa demostrada no se aplica arreglo especulativo (regla 10, fase 5) · dec8-lote7 2026-12-10: sin trace nuevo ni reproducción; sigue A MEDIAS sin arreglo especulativo (regla 10, fase 5) · **dec9 lote3 (2026-12-10):** sin trace nuevo ni reproducción; sin arreglo especulativo. TEST: en CI `yarn workspace web playwright test invitacion.e2e.ts --repeat-each=50` con y sin barrera de dos rAF · **2026-12-30:** hay tres ocurrencias más con trace (runs 48196672466, 48480161733 y 51708965914: 9, 10 y 25 de diciembre), todas `fullPage` de la página de invitación tras `setViewportSize` (`../2026-12-25-s5-kong-intermitente/evidencia/H1.S1.M3-ocurrencias-20261230.txt`). Local 300/300 sin rojo. Detección puesta: `apps/backoffice/e2e/apoyo/captura-diagnosticada.ts` deja `CAPTURA-FALLIDA` en el log sin reintentar. Falta: abrir los traces (artifacts 16236043049, 16370379924 y 17820696075, `gh run download`, desde una máquina que los pueda bajar; vencen a los 90 días) o el próximo rojo con esa línea. · **2026-12-31:** apoyo común espera dos cuadros; CI 52913103627 (44c33b25fb) con `test:e2e` de web 61/61 y `invitacion.e2e` `--repeat-each=60` 300/300 en la Mac. Sigue A MEDIAS: la causa no está demostrada (`../2026-12-31-captura-intermitente/REPORTE.md`). · **2027-01-01:** medida sobre la página real: sin esperar 1 falla en 14251, esperando 0 en 14244; no es concluyente. Sigue A MEDIAS (`../2027-01-01-tareas-sueltas/REPORTE.md`). · **2027-01-02:** experimento con el renderizador frenado 20 veces: 0 fallas en 250 capturas sin esperar y 0 en 250 esperando dos cuadros (corrida 53288598982). Sin causa demostrada; la CI ahora guarda además la salida de errores de Chromium ([reporte](../2027-01-02-matriz-pila/REPORTE.md)). Sigue A MEDIAS. |
| H6.S1.M11 | Intermitente del e2e del backoffice `catalogo-gobierno.e2e.ts:151` (`page.evaluate: AbortError` al esperar `getAnimations().finished`) | Causa demostrada y arreglo sin debilitar el test; el mismo patrón corregido en todo `apps/` | `--repeat-each` >= 50 sin rojo + e2e completo del backoffice | HECHO — TEST_BUG con causa demostrada: `Animation.finished` se rechaza con AbortError al cancelarse la animación (MDN `Animation.cancel()`, citado) y `Promise.all` lo propaga. Instrumentado: es una `CSSTransition` de `background-color` de un botón. Reproducido 7/40 antes; después `--repeat-each 60` 60/60 y el e2e completo del backoffice 434 passed. Arreglo `Promise.allSettled` en `catalogo-gobierno.e2e.ts` (en dev llegó con #620) e `inactividad-visual.e2e.ts` (#674, `f56330c53`, CI en verde). A test: #675. `evidencia/H6.S1.M11.txt` |
| H6.S1.M7 | El contrato del aliado simulado de `inversiones` corre donde solo hay `python3` | `AliadoSimulado*` 23/23 sin symlink en una máquina sin `python` | `./gradlew :servicios:inversiones:contractTest` sin `python` en el PATH | HECHO — TEST_BUG de portabilidad: el arnés elige `PYTHON_EJECUTABLE`, `python` o `python3`, con el patrón de `ProveedorPythonLocal.interprete()`. En la nube: 9 fallos antes y 23/23 después; solo con `python` 23/23. En la Mac, con un PATH que solo tiene `python3`: contractTest 23/0. CI 10/10; #652 mergeado a dev, `evidencia/H6.S1.M7.txt` |
| H6.S1.M5 | Intermitente de `nucleo-financiero` `CU1xServidorRealTest` (CU10 y CU11): `IOException: HTTP/1.1 header parser received no bytes` en `ProveedorPythonLocal.control`. Rompió la CI de #601 y de #626, que no tocan el servicio | Dado el proveedor Python local de los tests, cuando corre `:servicios:nucleo-financiero:integrationTest` repetido, entonces no aparece la IOException y la causa queda demostrada y corregida sin reintentos ni timeouts a ciegas (regla 80.5) | la clase 20 veces seguidas en verde + `integrationTest` completo con exit 0 (`evidencia/H6.S1.M5.txt`) | HECHO — #629 en dev: `Connection: close` en el proveedor simulado (causa demostrada con un experimento: 200/200 POST fallidos antes, 0/200 después), CU10/CU11 ServidorReal 20/20 en verde, `integrationTest` completo 577/0 y CI de #629 en verde (`evidencia/H6.S1.M5.txt`) |
| H6.S1.M3 | PRs a `dev` y `test`, mergeados; espejo sincronizado | Sin diferencias entre ramas ni remotos | `rev-list --count` = 0 en ambos sentidos | HECHO — PLAN, REPORTE y evidencia en dev (#660) y en test (#661); arreglos de la regresión en test (#662, `5f8b1c1da`, cherry-pick `-m 1` de #652, #653, #654, #658, #659 y #667). Los 7 archivos de código y CI de esos arreglos son idénticos en dev y en test, y los espejos `frontend-mirror/dev` y `test` están sin diferencias (`evidencia/H6.S1.M3.txt`). La versión final de los documentos se lleva a dev y a test en el mismo PR que este cambio. Quedan diferencias dev/test que no son de Kong: los ejemplos de la tienda (#613) y lo que el marketplace mergea a dev |
| H6.S1.M4 | REPORTE.md | Con las tres secciones y el avance primero | `report_gate.py` no bloquea | HECHO — se reescribieron Completado, A medias, Pendiente, Evidencia y No cubierto con el estado del 2026-12-06; se conservaron los Desvíos, los Riesgos y las Decisiones. El avance va en la primera línea. `report_gate.py` sale con exit 0 sobre este trabajo y su self-test da 14/0 (`evidencia/H6.S1.M4.txt`) |

## Coordinación con el MVP (pasanaku-c2, 2026-12-03 ~02:00 UTC)

Datos de su orquestadora, medidos con `git diff origin/dev...rama`:
- Todas las ramas EJEC y `nice-mayer` cambian `despliegue/nginx/aportaya.conf` y `scripts/modelo.py`, y casi todas `docker-compose.coolify.yml`. Ninguna toca `plataforma/gateway`, `rutas.yml`, `generar_gateway.py` ni `compose/base.yml`.
- `nice-mayer` agrega 264 capturas en `docs/trabajo/*/evidencia`, y la tanda 2 entre 264 y 478 por rama (evidencia que las reglas 30/95 les exigen hoy).
- Estimación de ellos, sin garantía: #562 a dev en ~20–40 min; tanda 2, incluida #565, en 2–4 h o más (EJEC-12 tiene 5 microtareas bloqueadas por decisión).
- Acuerdos: lote A y lote B mergean después de la tanda 2 (B también después de #562); el guard rechaza solo capturas nuevas; Schema Registry, la raíz y filter-repo esperan; el force-push solo con 0 PRs vivos y el OK de Pablo. Ellos avisan por este canal cuando mergeen.

### Choques avisados por el MVP para `pagos` y `kyc` (pasanaku-c2, 2026-12-03 ~02:10 UTC)
- `identidad`: EJEC-10 y EJEC-13 (step-up v2, ya en `nice-mayer`) cambian actos de gobierno, step-up y `VERIFICAR_CUENTA_DESTINO`. Todo eso **se queda en identidad**. Ningún carril activo toca expediente, documento ni fotos, pero **EJEC-3x aprueba el KYC por la API del backoffice**: esa API no puede romperse al moverla a `kyc` (misma ruta vía Kong, o una versión nueva con convivencia, 98.1.3). Se agrega a H4.S3.M4 y H4.S3.M6.
- `aportes`: EJEC-8 cambió la apertura de periodos y la reversa (CU-14, CU-21 compensar). La decisión P-16 de Pablo (se abre el periodo N con cuotas N-1 impagas, que pasan a mora) toca `aportes` en la tanda 2. Ningún carril toca la pasarela, el webhook, `ConciliacionTripartita`, CU99 ni CU100.
- EJEC-12g: `notificaciones` consulta las obligaciones abiertas a `aportes` por API. **Las obligaciones y sus endpoints se quedan en `aportes`**; `pagos` no se lleva ninguno (H4.S2.M1).

### Protocolo de trabajo con el MVP (acordado con pasanaku-c2, pedido de Pablo)
1. Antes de lanzar un lote que toque un archivo que también cambia una rama `claude/mvp-*`, se avisa por el canal entre sesiones, y viceversa con las ramas `claude/kong-*` y `pablo/plataforma/kong-*`. Se consulta con `git diff --name-only origin/dev...<rama>`.
2. El MVP avisa cada merge a `dev` o `test` (tanda 1 = #562 + #561; después, la tanda 2).
3. EJEC-18 (`claude/mvp-ejec18-pasarela-simulada`) agrega botones de pasarela simulada y quizás un endpoint en `aportes` bajo el prefijo de `PasarelaSimuladaController`, detrás de `GuardiaDePasarelaSimulada`. El MVP pasa la ruta exacta para Kong (H3.S2.M6: nunca en producción).
4. Si un lote se traba, se avisa y se ordena entre las dos orquestadoras.

## Riesgos y bloqueos previstos

| Riesgo | Impacto | Mitigación |
|---|---|---|
| La reescritura del historial rompe ramas y PRs vivos (hoy 6 del MVP, 623 ramas remotas) | Trabajo perdido en otras máquinas o sesiones | H1.S3 va al final, con backup restaurado, precondición de 0 PRs vivos y OK de Pablo en el momento |
| `refs/pull/*` retienen las capturas en GitHub | El repo remoto no baja de tamaño | AMB-4: pedido a GitHub Support |
| El plugin `jwt` OSS no lee JWKS | Una rotación de clave de identidad exige regenerar `kong.yml` | Generador + ADR; revisar Enterprise solo si la rotación se vuelve frecuente |
| Mover `sql/` y `despliegue/` choca con los carriles EJEC | Conflictos masivos | H2 va después de mergear #562 |
| Schema Registry choca con EJEC-12 en `comun-mensajeria` | Conflictos | H5.S1 va después de #565 |
| Sesiones de nube sin Remote Control | El orquestador no las ve en ListAgents | Seguimiento por `RemoteTrigger` y por push a la rama de cada lote |
