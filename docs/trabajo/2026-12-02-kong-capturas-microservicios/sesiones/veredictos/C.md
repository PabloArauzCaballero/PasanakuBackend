# Veredicto — Lote C (inventario de microservicios, PR #570)

> **VEREDICTO DEL LOTE: FAIL.** 3 afirmaciones presentadas como HECHO son falsas (una en C1, una en C4, una en C6) y
> 1 hallazgo está mal clasificado (deriva de `borrador_onboarding`). Conteos y recolector: PASS, reproducidos exactos.

- Fecha: 2026-12-03 · Revisor independiente (sesión de nube, no escribió el lote) · Rama revisada: `claude/kong-c-inventario` @ `ba21d557`
- Rol: `sesiones/REVISOR.md`. Se re-ejecutó todo en un `git worktree` aparte; no se tocó código.
- Peldaño del lote según el propio lote: `DISCOVERED` (correcto: nada en runtime). Este veredicto también es estático (lectura + recolectores).
- Clon superficial (`git rev-parse --is-shallow-repository` → `true`): ver R-14.

## Bloqueantes (lo que hay que corregir para PASS)

| # | Dónde | Afirmación de la entrega | Realidad |
|---|---|---|---|
| F1 | `propuesta.md` C4 (Hechos y 98.7 (c)) | "El ingreso de webhooks ya es común, en biblioteca (ADR-058:78 RM-04)" y "el webhook público … ya está aislado en `comun-web`" | ADR-058:78 **pide** eso, pero no existe: `plataforma/comun-web` tiene **0** archivos con "webhook" en HEAD, `origin/dev` y la rama MVP. El webhook vive en `servicios/aportes` (`VerificadorDeFirmaWebhook.java`, `WebhookRepositorio.java`, `CU100RecibirWebhookPasarela.java`). La razón con la que C4 descarta el criterio (c) es falsa → C4 debe re-evaluarse. |
| F2 | `propuesta.md` C1 (Hechos) | "Las operaciones de dinero no consultan KYC en línea: leen el nivel **ya replicado** en `nucleo_financiero.cuenta_billetera.nivel_debida_diligencia`" | La cita `LimiteRepositorio.java:114-116` es exacta (lee esa columna), pero **no hay replicación**: el nivel se escribe una sola vez al abrir la cuenta, fijo en `"SIMPLIFICADA"` (`AperturaDeBilleteras.java:118-126`), no hay `UPDATE` de esa columna y **ningún `@KafkaListener` consume** `cumplimiento.diligencia_elevada`/`kyc_revisado`/`diligencia_observada`. HECHO que es hipótesis (y falsa). Hallazgo nuevo para Pablo: **elevar la diligencia hoy no cambia los topes de la billetera.** |
| F3 | `propuesta.md` C6 | "`aportes.disputa_pago` (atada a `pago`, **sin uso en `main`**)" | Se usa: `DisputaPagoRepositorio.java:18,42` (SELECT e INSERT), `CU19ReembolsarPago.java:270`. El propio recolector **no** la lista como sin uso (aportes sin uso: 8 tablas, `disputa_pago` no está). |
| F4 | `matriz.md` §1 y riesgo de `entregas/C.md` | `identidad.borrador_onboarding` = "**Deriva modelo → sql** (97.1.1 / 97.2)" | No es deriva: `scripts/generar_ddl.py:1295-1300` (`escribir_infra_borradores`) la emite a propósito como "Infraestructura del servicio, como la mensajeria: no es una entidad del modelo", con columnas en `BORRADOR_COLUMNAS` (`:1270`). La diferencia 412 vs 413 es una omisión del **recolector** (cuenta `modelo.INFRA_*` pero no esta infra del generador). Lo de PII y `monto_mensual_estimado TEXT` sí es cierto. |

## Tabla de verificación

| ID o cita | Veredicto | Mi comando | Mi salida (recortada) | Motivo |
|---|---|---|---|---|
| H4.S1.M1 recolector | PASS | `python3 -I docs/…/evidencia/H4.S1.M1-recolector.py > rec.txt; echo exit=$?` + `diff` contra `H4.S1.M1.txt` | `exit=1`; las 950 líneas idénticas a las pegadas (el diff solo muestra la cabecera y el anexo MVP) | Reproducible |
| 412/412 tablas | PASS | recolector §1 + conteo independiente `grep -hc "^\s*entity\s" docs/entidades/*.puml` | `TOTAL 363 49 412 413`; grep: `363` | Coincide |
| 413 en `sql/` | PASS | `grep -rhoiE "CREATE TABLE … <esq>.<tabla>" sql \| sort -u \| wc -l` | `417` − 4 particiones (`*_desborde`, `*_`) = `413` | Coincide por método independiente |
| 396 endpoints | PASS | recolector §2a | `operaciones OpenAPI en total: 396` · `prefijos … con mas de un servicio dueño: ninguno` | Coincide |
| 276 eventos | PASS | recolector §2a | `tipos de evento producidos: 276 · con al menos un consumidor en servicios/: 46` | Coincide |
| 16 consumidores | PASS | suma de `consumidores (N)` | `16` | Coincide |
| 22 clientes HTTP | PASS | suma de `clientes http salientes (N)` | `22` | Coincide |
| H4.S1.M2 DoD estructural | PASS | chequeo propio por sección (`98.7` y veredicto en C1–C9, F) | 10/10 `98.7: True` | El script del lote no está pegado (solo "(chequeo …)"); lo rehíce |
| C1 `CU02ElevarDiligencia.java` + 5 `CU02*` en identidad | PASS | `ls …/aplicacion/ \| grep ^CU02` | `CU02ActualizarFechaExpiracion … CU02RevisarExpediente` (5) | Cierto |
| C1 `identidad/descriptor.yml:9` | PASS | `sed -n 9p` | `nivel: N1` | Cierto |
| C1 75 ops identidad | PASS | `yaml` sobre `identidad.yaml` | `75` | Cierto |
| C1 139/372 y 129/356 commits | PASS | script propio de co-cambio (`co.py`) | `all commits 372 identidad 139` · `sin barridos commits 356 identidad 129` | Cierto (ver R-14) |
| C1 MVP 82 archivos, `CU02NivelKycTest`, `BorradorOnboarding*Test` | PASS | `git diff --name-only <merge-base> origin/claude/nice-mayer-29szbv -- servicios/identidad \| wc -l` | `82`; los 3 tests presentes | Cierto |
| C1 `LimiteRepositorio.java:114-116` | PASS (cita) / **FAIL (afirmación)** | `sed -n 112,118p`; `grep nivel_debida_diligencia`; `grep @KafkaListener … diligencia` | lee `nucleo_financiero.cuenta_billetera`; apertura con `"SIMPLIFICADA"`; consumidores: ninguno (`rc=1`) | F2 |
| C1 `CU02ElevarDiligencia.java:113,159`, `CU03DeclararPep.java:149`, `CU06RevisarConocimiento.java:164` | PASS | `sed -n <l>p` | `diligencia_observada`, `diligencia_elevada`, `pep_declarado`, `kyc_revisado` | Cierto |
| C1 ADR-058 `VerificadorDeIdentidad` | PASS | `grep -n VerificadorDeIdentidad ADR-058*` | `:56`, `:103 PX-4 … en identidad` | Cierto |
| C1 `cumplimiento/descriptor.yml:9` N3, 45 tablas | PASS | `sed -n 9p`; recolector | `nivel: N3`; `cumplimiento 45` | Cierto |
| C1 `grupos/descriptor.yml:13` | PASS | `sed -n 13p` | `min: 3` | Cierto |
| C1 `identidad.yaml:1089` | PASS | `sed -n 1089,1091p` | `/usuarios/{usuarioId}/kyc: get: operationId: consultarNivelKyc` | Cierto |
| C1 `IdentidadPorHttp.java:27` (transparencia) | PASS con nota | `sed -n 27p`; `grep -n kyc` | `:27` es el constructor; la llamada `/kyc` está en `:35` | Cita al cliente, no a la línea de la llamada |
| C1 `PersonasPorHttp` (grupos) consume `/kyc` | PASS | `grep -n kyc PersonasPorHttp.java` | `:25 .consultar("/usuarios/" + usuarioId + "/kyc"` | Cierto |
| C1 `aportes/descriptor.yml:22` | PASS | `sed -n 22p` | `readiness: /actuator/health/readiness` | Cierto |
| C1 `scripts/modelo.py:199` | PASS | `sed -n 199p` | `PREFIJOS = {` | Cierto |
| C1/encabezado `aportes/build.gradle.kts:1,5` | PASS | `sed -n '1p;5p'` | `generado por scripts/nuevo_servicio.py` · `id("aportaya.servicio")` | Cierto |
| C1 "rama `claude/kong-b-*` no publicada (`git branch -r`)" | NO VERIFICABLE | `git ls-remote origin 'refs/heads/claude/kong-b*'` | hoy existe `claude/kong-b-gateway`, con commits fechados 02:07Z y 02:10Z, antes del commit de C (02:11Z) | Depende del momento del push; no se puede refutar ni confirmar. Debió decir "no lo vi al <hora>" con la salida |
| C4 `aportes/descriptor.yml:9-14` | PASS | `sed -n 9,14p` | `nivel: N1` · `min: 4` · `max: 10` | Cierto |
| C4 `CU21CobrarAporte.java:44-45,58` | PASS | `sed -n 40,60p`; `grep obligaciones.\|pagos.` | `:44 ObligacionRepositorio`, `:45 PagoRepositorio`, `:58 @Transactional`; dentro: `pagos.registrar(`, `obligaciones.acreditar(` | Cierto |
| C4 ADR-058 `:78` RM-04 | PASS (cita) / **FAIL (afirmación)** | `sed -n 78p ADR-058*`; `git grep -il webhook <ref> -- plataforma/comun-web` en HEAD, `origin/dev`, MVP | la línea dice lo citado; `0` / `0` / `0` archivos | F1 |
| C4 `qr_cobro`, `orden_cobro`, `intento_pago`, `extracto_bancario` sin uso | PASS | recolector §2b + `grep -rnw` | sin uso en la lista; solo comentarios, catálogo JSON y `extracto_bancario` como tipo de agregado en un evento (`ConciliarLoteTripartito.java:121`) | Sin acceso a tabla |
| C6 `disputa_pago` sin uso | **FAIL** | `grep -rnw disputa_pago servicios/*/src/main` | `DisputaPagoRepositorio.java:18 DSL.name("aportes","disputa_pago")`, `:42 insertInto` | F3 |
| C6 `EfectoDeReclamosPorHttp` (garantia `:33`, organizador `:32`) | PASS | `grep -n reclamos` | `.consultar("/reclamos/usuarios/" + usuarioId + "/efecto"` en ambos | Cierto |
| C7 `PeriodoRepositorio.java:158-163`, `PresupuestoRepositorio.java:134-136,193` | PASS | `sed -n` | `nucleo_financiero.asiento_contable/movimiento_contable/cuenta_contable`; comentario "vista materializada … alimentada por eventos" | Cierto |
| C7 `03_permisos.sql:27-31` | PASS | `sed -n 20,40p` | `:27-31` = solo `erp`, `catalogo`, `comun` para `svc_erp` | Cierto |
| C7 ADR-014 `:61-71` | PASS | `sed -n 61,71p` | "`nucleo-financiero` es el único servicio que fusiona dos módulos … una sola transacción ACID" | Cierto |
| C8 ADR-034 `:50-61`, `:181` | PASS | `grep -n` | `:52/:57 AlmacenDeArchivos`; `:181 Hueco declarado — no hay tabla de objetos` | Cierto |
| C9 `ServicioDeImpuestos.java:8-12` | PASS | `sed -n 8,12p` | "su caida no puede detener la operacion" | Cierto |
| F ADR-057 `:65-80` | PASS | `sed -n 65,80p` | "O4. No se crea un servicio nuevo … módulo nuevo dentro de `publicidad`" | Cierto |
| F Jaccard (0,20 / 0,12 / 0,40) | PASS | `python3 -I co.py ba21d557` | `(0.2,('erp','publicidad'),2)`, `(0.12,('aportes','nucleo-financiero'),8)`, todo: `(0.4,('erp','publicidad'),6)` | Cierto (ver R-14) |
| C2 "`alerta_monitoreo_lft` 9 usos", C6 "`reclamo_cliente` 6 usos" | NO VERIFICABLE | `grep -n` en `rec.txt`, `H4.S1.M1.txt`, `H4.S1.M2.txt`; `grep -rnw` | no aparecen en ninguna evidencia; mi grep da 15 y 14 líneas | Número sin salida que lo respalde |
| Hallazgo 1 — lecturas de esquema ajeno | **CONFIRMADO** | `sed -n` en los 4 archivos; `grep -rnE "GRANT .*(nucleo_financiero\|organizador)" sql \| grep svc_(erp\|cumplimiento\|publicidad)` | lecturas presentes en `erp`, `cumplimiento` (`:84`, `:116`), `publicidad` (`CU110…:177`, `CreativaRepositorio:94`); grants: ninguno (`rc=1`), también en `02_esquemas.sql` (solo `rol_auditor`/`rol_migracion`) | El `42501` sigue siendo hipótesis, bien marcada |
| Hallazgo 2 — eventos sin productor | **CONFIRMADO con omisión** | `grep -rn "periodo_recaudado\|derecho_cedido" servicios/*/src/main`; `git grep` en la rama MVP; `sed -n 55,60p entregas/application.yml` | solo consumidores y comentarios; MVP: nada; `application.yml:57-59`: "APAGADA por omision: los productores no existen todavia y el metodo de desembolso es DECISION_REQUIRED" | Que no haya productor es cierto. La entrega lo omite: el repo **ya declara** el hueco y apaga el consumo, así que "entrega posiblemente muerta" (riesgo) y AMB-C4 están respondidas por el código. `grupos` en cambio consume `derecho_cedido` **encendido** por omisión (`grupos/application.yml:115-118`) |
| Hallazgo 3 — ADR-040 | **CONFIRMADO con imprecisión** | `sed -n 48,62p; 84,96p ADR-040*`; `grep -rnE "reputacion[._]recalculada\|restriccion[._](aplicada\|levantada)\|sorteo[._]revelado"`; `grep -rln PaquetesDeSorteo` | ADR dice lo citado (`:59` "no llama a `grupos`"); código: `grupos.sorteo_revelado` (`CU60Sortear.java:220`) y `garantia.restriccion_levantada` (`CU27RestringirDeudor.java:146`); el puerto lo usa `PublicoController` (`/publico/sorteos/{id}/verificacion`) | Incumplimiento real. Pero `matriz.md` §5 dice que `restriccion.levantada` "no existe en el código": existe como `garantia.restriccion_levantada`, sin consumidor |
| Hallazgo 4 — niveles invertidos | **CONFIRMADO** | `sed -n 9p servicios/*/descriptor.yml`; `sed -n 39,45p ADR-037*`; `grep rechaza HechosDeGruposPorHttp.java`; `git grep -l CuotasDelPeriodoPorHttp <MVP>` | aportes/identidad/nucleo-financiero N1 → grupos/organizador N2; garantia/organizador/grupos N2 → cumplimiento/transparencia N3; ADR-037 `:39` "El nivel lo impone el peor dependiente"; `:13` "para dinero eso se rechaza"; MVP agrega `CuotasDelPeriodoPorHttp` | Bien separado HECHO / HIPÓTESIS |
| Hallazgo 5 — `borrador_onboarding` | **CONFIRMADO lo literal / REFUTADA la clasificación** | `grep -rn borrador_onboarding docs/entidades scripts/modelo.py`; `sed -n 1262,1300p scripts/generar_ddl.py`; `sed -n 1,22p sql/15_infra/borradores.sql` | `.puml`: nada; generador: "Infraestructura del servicio … no es una entidad del modelo"; tabla con `numero_documento`, `fecha_nacimiento`, `monto_mensual_estimado TEXT` | F4 |
| Archivos fuera del lote | PASS | `git diff --name-only origin/pablo/plataforma/kong-capturas-microservicios...HEAD` | 6 archivos: `evidencia/H4.*` (3), `inventario/` (2), `sesiones/entregas/C.md` | Dentro del lote |
| Binarios de captura | PASS | `… --diff-filter=A … \| grep -iE '\.(png\|jpe?g\|webp\|gif\|webm\|mp4)$'` | `rc=1` (ninguno) | — |
| PII / secretos | PASS | `git diff … \| grep -E "^\+" \| grep -inE "<correo>\|password\|secret\|PRIVATE\|eyJ…"` | sin coincidencias | — |

## Observaciones (no bloquean solas, pero hay que corregirlas con F1–F4)

- **R-14 · historia superficial.** El clon es `shallow` (corte en commits del 2026-09-23). `H4.S1.M2.txt:4` dice "Desde el primer commit:
  2026-09-23": es el corte del clon, no el primer commit del repo. El veredicto F ("ninguna fusión") se apoya en 372 commits truncados y no
  lo declara en "No cubierto".
- **Recolector, etiqueta equivocada:** en `H4.S1.M1.txt` las líneas `REFERENCIA A OTRO ESQUEMA` del anexo MVP salen todas rotuladas
  `transparencia |` aunque son de `erp`, `cumplimiento`, `publicidad`, etc. La matriz §6 las atribuye bien; el anexo no.
- **Scripts del DoD no pegados:** el chequeo de M2 y el de co-cambio figuran como `python3 -I (chequeo …)` y `<co-cambio …>`. Se
  pudieron reproducir con scripts propios, pero la regla 40 pide el comando literal.

## Qué hace falta para PASS

1. C4: corregir el hecho (el webhook vive en `aportes`) y **re-evaluar 98.7 (c)** con eso.
2. C1: quitar "ya replicado"; registrar como hallazgo que el nivel de la billetera queda fijo en `SIMPLIFICADA` y nadie consume los
   eventos de diligencia (afecta el diseño de eventos de C1 y la lista corta).
3. C6: corregir `disputa_pago` (en uso) y revisar si cambia el veredicto.
4. Matriz §1 / riesgo: reclasificar `borrador_onboarding` como infraestructura emitida por `generar_ddl.py` (el recolector debe contarla), no
   como deriva; mantener la observación de PII y `TEXT`.
5. Hallazgo 2: citar `entregas/application.yml:57-59` y reformular el riesgo; Hallazgo 3: mencionar `garantia.restriccion_levantada`.
6. Respaldar o quitar "9 usos" / "6 usos"; declarar el clon superficial; pegar los scripts de los DoD.

## No cubierto por esta revisión

- Nada en runtime (igual que el lote): ni el `42501`, ni las cadenas sincrónicas, ni el efecto real de los consumidores apagados.
- No revisé las 396 operaciones una por una ni los 276 eventos: solo el conteo y las citas de la muestra (44 filas).
- No re-ejecuté el recolector sobre la rama MVP (solo las 3 comprobaciones puntuales de arriba sobre ella).
- §3 de la matriz (contextos × servicios) y la columna "Módulo · CU" de §2: no muestreadas salvo lo que coincide con C1–C9.

---

## Ronda 2

> **VEREDICTO RONDA 2: PASS.** F1–F4 corregidos y verificados contra el código; recolector re-ejecutado con conteos idénticos a
> los publicados; muestra aleatoria propia de 30 citas `archivo:línea`: 30/30 correctas; decisiones de Pablo reflejadas
> (`kyc` sí, `pagos` DESCARTADO). Quedan 3 observaciones menores (O1–O3) que no bloquean.

- Fecha: 2026-12-03 · Revisor REV-C2 (sesión de nube, independiente; no escribió el lote) · Rama: `claude/kong-c-inventario` @ `a3a890b3`
- Se trabajó en un `git worktree` aparte (`/home/user/rev-c2`); no se tocó código. Refs usadas: `origin/dev` @ `74849bee9`,
  MVP `origin/claude/nice-mayer-29szbv` @ `66e4043a3` (avanzó desde el `85c3d8e1f` de la entrega), PLAN en
  `origin/pablo/plataforma/kong-capturas-microservicios` @ `f60ef5a08`.
- Peldaño: estático (`DISCOVERED`), igual que el lote. Nada en runtime.
- Nota de método: el primer intento de `git grep` sobre `origin/dev` y el MVP dio 0 **porque las refs no existían en el clon**
  (`fatal: Needed a single revision`). Se hizo `git fetch` y se repitió; los resultados de abajo son los de la segunda corrida.

| ID | Veredicto | Comando | Salida (recortada) | Motivo |
|---|---|---|---|---|
| F1 — C4 sin "biblioteca común" | PASS | `git grep -il webhook <ref> -- plataforma/comun-web` en HEAD, `origin/dev`, MVP; `grep -rli webhook servicios/aportes/src/main --include=*.java \| wc -l`; `sed -n '44p;45p;58p;103p;127p' CU21CobrarAporte.java`; `sed -n '45,47p;83p;152,155p' CU100RecibirWebhookPasarela.java` | `0`/`0`/`0`; `23`; `ObligacionRepositorio obligaciones` · `PagoRepositorio pagos` · `@Transactional` · `pagos.registrar(` · `obligaciones.acreditar(`; CU100 `:83 @Transactional`, `:47 CU21CobrarAporte acredita de forma síncrona` | C4 corrige el hecho (webhook en `aportes`), re-evalúa 98.7 (c) como "en parte" y apoya el "no conviene" en la transacción de `CU21` (`@Transactional`). ADR-055 `:60` (E1) y ADR-058 `:78` (RM-04 "pide") citados con exactitud |
| F2 — C1 sin replicación + hallazgo de riesgo | PASS | `sed -n 116,127p AperturaDeBilleteras.java`; `grep -rn nivel_debida_diligencia servicios/*/src/main` (HEAD y `git grep` MVP); `sed -n 130,150p CuentaBilleteraRepositorio.java`; `grep -rnE "diligencia_elevada\|diligencia_observada\|kyc_revisado" servicios/*/src/main \| grep -v /cumplimiento/` (HEAD y MVP); `grep -rni nivel_debida_diligencia sql \| grep -iE "update\|trigger\|set "` | apertura con `"SIMPLIFICADA"`; únicas escrituras: `insertInto(… cuenta_billetera)` (`:135-145`), ningún `update(`; consumidores fuera de `cumplimiento`: `rc=1` en HEAD y MVP; `sql/`: sin `UPDATE`/trigger | "ya replicado" retirado; C1 declara la ausencia; **hallazgo 6** + punto 7 de la lista + AMB-C5; el consumidor en `nucleo-financiero` entra como obligatorio en el diseño `kyc`. La consecuencia está marcada "HECHO estático; HIPÓTESIS en runtime" (correcto) |
| F3 — `disputa_pago` fuera de "sin uso" | PASS | `sed -n '18p;42p' DisputaPagoRepositorio.java`; `sed -n 258p CU19ReembolsarPago.java`; recolector §2b de `aportes`; `grep -n disputa_pago inventario/*.md` | `DSL.name("aportes","disputa_pago")` · `insertInto(…disputa_pago)`; `:258 if (disputas.hayDisputaAbierta(…` ; `sin uso: [comprobante_manual, constancia_pago, enlace_pago_rapido, extracto_bancario, intento_pago, orden_cobro, plan_regularizacion, qr_cobro]`; solo `matriz.md:129` y `propuesta.md:222,230`, ambas "en uso" | Corregido en C6 y matriz §3. (La cita del R1 decía `CU19:270`; la línea real hoy es `:258`, la que usa la entrega) |
| F4 — `borrador_onboarding` no es deriva y se cuenta | PASS | `sed -n '715p;1270p;1284p;1295,1300p' scripts/generar_ddl.py`; recolector; `grep -n -i deriva inventario/matriz.md entregas/C.md` | `escribir_infra_borradores()` (`:715`), `BORRADOR_COLUMNAS` (`:1270`), `monto_mensual_estimado TEXT` (`:1284`), docstring "Infraestructura del servicio … no es una entidad del modelo"; recolector `infra emitida por el generador fuera de modelo.INFRA_* (1): identidad.borrador_onboarding`; "deriva" solo aparece en frases que dicen que **no** lo es | Reclasificado y contado (identidad 36+4=40) |
| Recolector — conteos | PASS | `python3 -I evidencia/H4.S1.M1-recolector.py > rec.txt; echo exit=$?`; `diff rec.txt evidencia/H4.S1.M1.txt`; diff de las 17 filas de `matriz.md` §1 contra el recolector | `exit=0`; `TOTAL 363 50 413 413` · `diferencias: ninguna`; las 951 líneas idénticas (el diff solo muestra cabecera, `exit=0` y el anexo MVP); §1: las 17 filas iguales | Reproducido |
| Conteo independiente | PASS | `grep -hcE "^\s*entity\s" docs/entidades/*.puml \| paste -sd+ \| bc`; `grep -rhoiE "CREATE TABLE( IF NOT EXISTS)? esq.tabla" sql \| sort -u \| wc -l` | `363`; `417` − 4 particiones (`comun.*_desborde`, `comun.*_`) = `413` | Coincide por método distinto del recolector |
| 396 / 276 / 16 / 22 | PASS | recolector; suma de `consumidores (N)` y `clientes http salientes (N)` | `operaciones OpenAPI en total: 396`; `tipos de evento producidos: 276 · … 46`; `cons=16`; `http=22` | Igual a matriz §2/§5 |
| Auditoría de citas "140/0" de la entrega | PASS (re-ejecución) | `python3 -I evidencia/H4.S1.M2-auditoria.py; echo $?`; `grep -c ^PASS`; `diff` contra `H4.S1.M2-auditoria.txt` | `fallas: 0` · `exit 0`; `140` PASS, `0` FALLA; `citas archivo:línea distintas revisadas: 103`; diff: solo la línea del comando y `exit=0` | Reproduce. Pero ver **O1** (la propuesta dice "108 citas") |
| Muestra aleatoria propia de citas (30) | PASS 30/30 | extraje las 123 citas `archivo:línea` distintas de `propuesta.md`+`matriz.md` y tomé 30 con `random.seed(20261203)`; leí cada línea con `sed -n` y la contrasté con la afirmación del texto | `ConsumidorDeRevocacionesKafka:41 @KafkaListener` · `CU02ElevarDiligencia:113 diligencia_observada / :159 diligencia_elevada` · `RecaudoDelDiaPorHttp:26 @Value(aportaya.servicios.aportes)` · `modelo.py:185 def esquema_de` · `organizador EfectoDeReclamosPorHttp:32 @Value(…cumplimiento)` · `cumplimiento/descriptor.yml:9 nivel: N3` · `ConsumidorDeGruposCreadosKafka:44 topics grupos.grupo_creado` · `registro_acceso_datos.sql:23 …_desborde` · `modelo.py:177 def tablas_infra_de` · `PersonasPorHttp:25 /usuarios/…/kyc` · `LimiteRepositorio:114-117 nivel_debida_diligencia FROM cuenta_billetera` · `ConsumidorDeIndicadoresKafka:40 @KafkaListener` · `aportes.yaml:321 uq_webhook_idem` · `bitacora_evento.sql:34 …_desborde` · `modelo.py:138 COMPARTIDAS_LECTURA bitacora_evento→auditoria` · `PeriodoRepositorio:158-161` comentario "vista materializada…" · `garantia EfectoDeReclamosPorHttp:52 /reclamos/usuarios/…/efecto` · `DisputaPagoRepositorio:18` · `modelo.py:101 CATALOGO_ESCRITOR` (cumplimiento/tarifas) · `tarifas/descriptor.yml:9 N1` · `generar_ddl.py:1284/1295` · `CU03DeclararPep:149 pep_declarado` · `grupos/descriptor.yml:13 min: 3` · `ADR-014:61-71` "único servicio que fusiona dos módulos" · `CU06RevisarConocimiento:164 kyc_revisado` · `ServicioDeImpuestos:8-12` "su caída no puede detener la operación" · `CU19:258` | Ninguna cita falsa ni fuera de rango |
| Citas nuevas de la ronda 2 (fuera de la muestra) | PASS | `sed -n <l>p` sobre cada una | `CesionRepositorio:22 .from(entregas.cesion_derecho)`; `CU25:190,245 descargo_participante`; `ExpedienteRepositorio:188`; `CU93:107 sancion_organizador`, `:229 apelacion_sancion_org`; `DesempenoRepositorio:93,163 insertInto`, `:138 from`; `CU27:146 garantia.restriccion_levantada`; `CU60:220 grupos.sorteo_revelado`; `entregas/application.yml:57-59` "APAGADA por omision"; `grupos/application.yml:115-118` `CESION_CONSUMO_HABILITADO:true`; ADR-054 `:15-17` "Dejan de regir: … D6"; ADR-055 `:64` E5; `alerta_monitoreo_lft` 4 archivos, `reclamo_cliente` 3 | Todas correctas; los "4 errores más" que encontró la entrega están bien corregidos |
| Scripts de DoD pegados | PASS | `python3 -I evidencia/H4.S1.M2-chequeo.py; echo $?`; `python3 -I evidencia/H4.S1.M2-cocambio.py ba21d557` | `exit=0`, 6 guardas `False`, `candidatos: 10`; `372 … 2026-09-23 … 2026-11-30`, `identidad 139`, `erp+publicidad jaccard=0.40`, `356 · excluidos 16` | Reproduce los números de R1 |
| HECHO que sea hipótesis | PASS con O2 | `grep -nE HECHO inventario/*.md \| grep -iE "42501\|falla\|probabl\|cadena\|runtime"`; `grep -niE "probablemente\|seguramente\|debería\|asumo"`; lectura de matriz §3–§6 | `42501`, cadenas de 3+ saltos, niveles y retiro de `organizador` marcados HIPÓTESIS; "probablemente" solo en `propuesta.md:209`, marcado HIPÓTESIS; consecuencia del hallazgo 6 "HECHO estático; HIPÓTESIS en runtime" | No encontré hipótesis presentadas como hecho. Una imprecisión de agrupación en una fila HECHO (O2) |
| Coherencia con decisiones de Pablo | PASS | `git show origin/pablo/…:PLAN.md`; `grep -nE "H4\.S[2-5]\|kyc\|pagos\|DESCARTADO"` | `:222` "`pagos` DESCARTADO, solo `kyc`"; H4.S2 y M1–M7 `DESCARTADO`; H4.S3 `TODO` "Confirmado por el contraste"; H4.S5 M1–M3, M6 aprobadas; M5 `DESCARTADO` P-17.1; H4.S4 M1–M5 descartes | La propuesta (resumen, C4, lista corta) solo separa `kyc`, deja `pagos` DESCARTADO y no propone otro servicio ni fusión. Coincide |
| Archivos fuera del lote | PASS | `git diff --name-only origin/pablo/plataforma/kong-capturas-microservicios...HEAD` | 12 archivos: `evidencia/H4.*` (8), `inventario/` (2), `sesiones/entregas/C.md`, `sesiones/veredictos/C.md` | Dentro del lote (+ el veredicto del revisor) |
| Binarios de captura | PASS | `… --diff-filter=A … \| grep -iE '\.(png\|jpe?g\|webp\|gif\|webm\|mp4)$'` | `rc=1` | — |
| PII / secretos | PASS | `git diff … \| grep -E "^\+" \| grep -inE "@gmail\|password=\|secret=\|BEGIN .*PRIVATE\|eyJ…"` | sin coincidencias | — |

### Observaciones de la ronda 2 (no bloquean; corregir en la próxima edición)

- **O1 · número de citas incoherente.** `propuesta.md:10` dice "(108 citas, 0 fallas)"; la auditoría pegada y re-ejecutada dice
  `140` comprobaciones PASS y `103` citas `archivo:línea` distintas, y la entrega repite 140/103. El 108 no sale de ninguna salida.
- **O2 · `solicitud_datos_personales` agrupada como AML.** `matriz.md:123` (fila "Listas, AML/LFT y ROS", tipo HECHO) la incluye
  entre las tablas AML de `auditoria` y dice "Las tablas AML de `auditoria` no tienen uso en `main`"; esa tabla **sí** se usa
  (2 archivos Java de `main`; no está en la lista "sin uso" del recolector) y no es AML. `propuesta.md` C2 la excluye
  correctamente de la mudanza; hay que sacarla de la fila de la matriz para que nadie la mude con el resto (H4.S5.M6).
- **O3 · "sin ninguna referencia en `src/main`" (C2) es más fuerte que el dato.** Lo cierto es "sin acceso a tabla": quedan un
  Javadoc (`CU03DeclararPep.java:168`, `coincidencia_lista`) y el `catalogo-datos.json` de `auditoria`. No cambia el veredicto.

### No cubierto por la ronda 2

- Nada en runtime (igual que el lote): ni el tope de la billetera antes/después de CU-02 (hallazgo 6), ni el `42501`, ni cadenas.
- No re-ejecuté el recolector sobre la rama MVP (avanzó a `66e4043a3`); solo los `git grep` de F1 y F2 sobre ella.
- No revisé las 396 operaciones ni los 276 eventos uno a uno; muestra de 30 citas al azar + las citas nuevas de la ronda 2 +
  las de F1–F4.
