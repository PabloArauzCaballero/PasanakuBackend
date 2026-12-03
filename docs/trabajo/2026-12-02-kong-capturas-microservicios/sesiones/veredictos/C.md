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
