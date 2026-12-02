# Reporte — B-08: DELETE legítimo sin GRANT en los roles `svc_*` (+ correcciones REV-9)

> **AVANCE: 33 / 33 — 100 %.** Quedan abiertas 3 decisiones de Pablo (ver Pendiente). CU-03 sigue sin
> funcionar con el rol real hasta que se rediseñe `beneficiario_final`.

- Fecha: 2026-12-02 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mvp-ejec9-grant-delete` (base `dev` da44e755, sin PR)
- Revisión: REV-9 (`claude/mvp-rev9-grant-delete`, `docs/trabajo/2026-12-01-rev9-grant-delete/INFORME.md`) pidió
  CAMBIOS dos veces y APROBÓ en la 3.ª pasada; este reporte cubre H1 (B-08 + ATQ-7), H2 (R9-01 a R9-06), H3 (R9-07
  a R9-09) y H4 (Bajas R9-10 a R9-12, pedidas después del APROBADO).
- Peldaño de evidencia: `TESTED` en todo el alcance (tests dirigidos con el rol real, antes rojo / después verde),
  más la regresión de los módulos tocados (H2: 1.111 tests en `test` + `integrationTest` de transparencia, notificaciones, identidad y cumplimiento con `--rerun-tasks`, 0 fallos — `evidencia/h2-gates-regresion.txt`) y la réplica de la CI termina en «FALLOS: ninguno» (`evidencia/h2-ci-pasos.txt`). **No** `VERIFIED` de punta a punta: ningún servicio se levantó
  por HTTP (ver No cubierto).

## Decisión por tabla (vigente tras REV-9)

| Tabla (rol) | Sitio que borra | Decisión | Criterio |
|---|---|---|---|
| `notificaciones.cola_envio` (`svc_notificaciones`) | `EnvioRepositorio.java:177` (`aColaMuerta`), `:205` (`sacarDeLaCola`) | **GRANT DELETE** | cola técnica sin datos propios: el envío queda en `envio_notificacion` y el agotado en `cola_muerta` |
| `identidad.rol_permiso` (`svc_identidad`) | `RolesPersonalizadosRepositorio.java:143` (`quitarPermisos`) | **GRANT DELETE** | tabla de enlace `(rol_id, permiso_id)`; lo quitado queda en `identidad.rol_editado` (`EventosDeRoles.detalleDeEdicion`, outbox) — REV-9 verificó que tiene consumidor hacia `comun.bitacora_evento` |
| `transparencia.puntaje_reputacion` (`svc_transparencia`) | ninguno: CU-71 ya no borra | **SIN DELETE (NO_BORRABLES) — historizado** | R9-01: CU-71 exige cerrar la vigencia y conservar el anterior con su `modelo_id`; el puntaje decide el orden de cobro. `cerrarVigencia` (`ReputacionRepositorio.java:202`) hace UPDATE de `vigente_hasta` |
| `transparencia.componente_score` (`svc_transparencia`) | ninguno | **SIN DELETE (NO_BORRABLES)** | única copia de las mediciones con que se calculó cada puntaje (las mediciones vienen del cuerpo HTTP) |
| `cumplimiento.beneficiario_final` (`svc_cumplimiento`) | `DeclaracionPepRepositorio.java:47` | **SIN DELETE (NO_BORRABLES) — rediseño** | R-AUD-08 (`docs/Restricciones.md:81`, Ley 393, 10 años). `DECISION_REQUIRED` |
| `identidad.factor_mfa` (`svc_identidad`) | `FactorTotpRepositorio.java:60` | **SIN DELETE (NO_BORRABLES)** | factor de autenticación; ejec2 (H2.S1.M5) reemplaza el DELETE por UPDATE. Roto en `dev` hasta ese merge |
| `cumplimiento.declaracion_pep` | ninguno | NO_BORRABLES | R-AUD-08, protegida de forma preventiva |
| `transparencia.snapshot_reputacion` | ninguno | **APPEND_ONLY** (R9-04) | foto que respalda un certificado: sin UPDATE ni DELETE para la app, también en contexto de sistema y de soporte |
| `identidad.borrador_onboarding` | `BorradorOnboardingRepositorio.java:79` | ya tenía GRANT | `sql/15_infra/borradores.sql:51`, sin cambio |

Mecanismo (fuente única, `scripts/generar_ddl.py`, sección de permisos): `BORRABLES` (`:927`) da el GRANT tabla por
tabla; `NO_BORRABLES` (`:920`) lista lo que nunca se borra y se REVOCA de forma explícita (converge una base que
tuvo el GRANT); el guardia aborta si una tabla de `BORRABLES` está en `APPEND_ONLY` o en `NO_BORRABLES`, o si no
existe. `ON CONFLICT … DO UPDATE`: 8 sitios, todos con UPDATE y ninguno append-only.

**Lectores del puntaje vigente (para la integración con EJEC-11), archivo:línea:**
- `servicios/transparencia/src/main/java/bo/aportaya/transparencia/infraestructura/ReputacionRepositorio.java:170`
  (`puntajeDe`), filtro `vigente_hasta IS NULL` en la `:180`. Lo usan `ConsultarPuntaje` y, en la rama de EJEC-11,
  `ConsultarCalificacionesParaOrden`. Lo fija `CU71RecalcularRolRealTest.puntajeDeDevuelveSoloElVigente`.
- `servicios/transparencia/src/main/java/bo/aportaya/transparencia/infraestructura/PerfilEnGrupoRepositorio.java:37`
  (`WHERE usuario_id = ? AND vigente_hasta IS NULL`).
- La escritura que cierra la vigencia: `ReputacionRepositorio.java:202` (`cerrarVigencia`, condición en la `:206`).
- Desde H3 la historia es inmutable en la base: `componente_score` append-only y `tg_puntaje_historia_inmutable`
  (`docs/Restricciones.md:2530`, R-REP-02): un puntaje cerrado no se toca; del vigente solo se fija `vigente_hasta`.

**Cómo se lee «el puntaje vigente» desde ahora (para EJEC-11):** `puntaje_reputacion` guarda la historia; el
vigente es la única fila con `vigente_hasta IS NULL` (`uq_puntaje_reputacion_vigente`, índice único parcial,
`docs/Restricciones.md:2517`, R-REP-02; `ex_puntaje_vigente` sigue impidiendo rangos superpuestos). Toda lectura del
vigente filtra `vigente_hasta IS NULL`: `ReputacionRepositorio.puntajeDe` (`:180`) y
`PerfilEnGrupoRepositorio` ya lo hacen. Una consulta que filtre solo por `usuario_id` ahora puede devolver varias filas.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Inventario de los `DELETE` de `servicios/**/src/main` y `plataforma/**` contra `has_table_privilege` | `python3 evidencia/inventario.py` | PASS — antes 8 sitios / 6 tablas sin DELETE (`h1s1m1-inventario-antes.txt`); hoy 6 sitios, todos con privilegio o protegidos a propósito (`h2-inventario-despues.txt`) |
| H1.S1.M2 | `ON CONFLICT DO UPDATE` cruzado con UPDATE y APPEND_ONLY | `psql` + `grep` | PASS — 8/8 con UPDATE, 0 append-only (`h1s1m2-on-conflict-do-update.txt`) |
| H1.S2.M1 | `BORRABLES` + guardia en la sección de permisos de `generar_ddl.py` | `python3 scripts/generar_ddl.py` | PASS — exit 0; guardia 4/4 abortos + corrida completa exit 1 (`h1s2m1-generar.txt`, `h1s2m1-guardian.txt`). **Decisión sobre el puntaje revertida en H2.S1.M1** |
| H1.S2.M2 | Aplicación ×2 en base existente y en base nueva; deriva 0 | `psql -f sql/aplicar.sql` ×2 ×2 · regenerar ×2 | PASS (`h1s2m2-aplicar-x2.txt`) |
| H1.S3.M1 | CU-83 con `svc_notificaciones`: sale una vez y deja la cola; agotado y sin proveedor van a cola muerta | `… :servicios:notificaciones:integrationTest --tests '*CU83RolRealTest'` | ANTES 3/4 rojos (`permission denied for table cola_envio`) → DESPUÉS 4/4 (`h1s3m1-cu83-rol-real.txt`) |
| H1.S3.M2 | CU-135 editar con `svc_identidad`: el permiso quitado sale de `rol_permiso` | `… :servicios:identidad:integrationTest --tests '*CU135QuitarPermisoRolRealTest'` | ANTES 2/2 rojos → DESPUÉS 2/2 (`h1s3m2-cu135-rol-real.txt`) |
| H1.S3.M3 | CU-71 con `svc_transparencia` | `… --tests '*CU71RecalcularRolRealTest'` | ANTES 2/2 rojos → DESPUÉS 2/2 (`h1s3m3-cu71-rol-real.txt`). **El test fijaba el borrado: reescrito en H2.S1.M2 (R9-05)** |
| H1.S3.M4 | `beneficiario_final` sigue protegido con `svc_cumplimiento` | `… --rerun --tests '*CU03BeneficiarioFinalRolRealTest'` | 2/2 verde antes y después, por diseño (`h1s3m4-cu03-rol-real.txt`) |
| H1.S3.M5 | ATQ-7: `snapshot_reputacion` en `lectura_por_titular` (R-SEG-03) | `… --rerun --tests '*CU71SnapshotTitularRolRealTest'` | ANTES 1/3 rojo → DESPUÉS 3/3 (`h1s3m5-snapshot-titular-rol-real.txt`, `h1s3m5-aplicar-deriva-gates.txt`) |
| H1.S4.M1 | `cola_envio`: orden envío/commit | caracterización temporal | envío dentro de la transacción reproducido (`h1s4m1-cola-envio-orden.txt`); **corregido en H2.S2.M1** |
| H1.S5.M1 | Verificadores del repo | `verificar_boveda.py` · `verificar_seguridad.py` | EXIT=0; 7 avisos preexistentes, iguales en `dev` (`h1s5m1-verificadores.txt`) |
| H1.S5.M2 | Regresión de los 4 módulos (H1) | `./gradlew --continue :servicios:<s>:test :servicios:<s>:integrationTest --rerun`, en serie | 1.102 tests, 0 fallos (`h1s5m2-regresion.txt`) |
| H2.S1.M1 | R9-01 en la fuente: `<<FK, UQ>>` → `<<FK, IDX>>` en `06_transparencia_reputacion.puml`; R-REP-02 quita `uq_puntaje_reputacion_usuario_id` y crea `uq_puntaje_reputacion_vigente … WHERE vigente_hasta IS NULL`; puntaje y componentes fuera de BORRABLES | `generar_ddl.py` + aplicar ×2 en base existente (con el GRANT y el único viejo) y nueva | PASS — ambas convergen: único viejo ausente, parcial presente, DELETE=false, deriva 0 (`h2s1m1-aplicar.txt`) |
| H2.S1.M2 | CU-71 cierra la vigencia con UPDATE (`CU71RecalcularPuntaje.java:102`) | `… --rerun --tests '*CU71RecalcularRolRealTest'` (reescrito) | ANTES (código viejo, sql nuevo) 2 rojos `permission denied for table componente_score` → DESPUÉS 3/3: 1 vigente, el anterior con vigencia cerrada, `modelo_id` y desglose entero, sin DELETE (`h2s1m2-cu71-historiza.txt`) |
| H2.S1.M3 | Tests existentes de CU-71 ajustados al vigente; criterio 3 («el anterior conserva su `modelo_id`») ahora se afirma en la tabla | `gradlew --continue :servicios:transparencia:test :servicios:transparencia:integrationTest --rerun` | PASS — 27 + 153, 0 fallos (`h2s1m2-cu71-historiza.txt`) |
| H2.S1.M4 | `ReputacionRepositorio.puntajeDe` (`:170`, filtro en `:180`) devuelve solo el vigente; lo usan `ConsultarPuntaje` y el orden por calificación de EJEC-11 | `… --rerun --tests '*CU71RecalcularRolRealTest'` | sin el filtro: `TooManyRowsException` → con el filtro 4/4 (`h2-puntajede-vigente.txt`) |
| H2.S2.M1 | R9-02/B-24: CU-83 tomar-reservar (tx corta) → enviar fuera de la base con la `clave_idempotencia` del envío → marcar cada envío en su transacción → liberar si la marca falla → cola muerta al tope (estado FALLIDO en savepoint) | `… --rerun --tests '*CU83VenenoRolRealTest'` | ANTES (test de REV-9, código viejo): 3 lotes deshechos, ambos mensajes reenviados 3 veces, veneno `intentos=0` sin cola muerta → DESPUÉS 2/2: el bueno sale 1 vez, el veneno 3 (misma clave) y termina en cola muerta; la reserva ya está confirmada cuando sale el envío (`h2s2m1-cu83-veneno.txt`) |
| H2.S2.M2 | B-25: `trabajos/DespachoDeLaCola` (`@Scheduled` + `@SchedulerLock`, apagado por propiedad) llama a `ejecutar()` por partición | `CU83DespachoDeLaColaTest` | PASS 2/2 (`h2s2m1-cu83-veneno.txt`) |
| H2.S2.M3 | Suite de notificaciones con el despacho nuevo | `gradlew --continue :servicios:notificaciones:test :servicios:notificaciones:integrationTest --rerun` | PASS — 27 + 84, 0 fallos |
| H2.S3.M1 | R9-03: `NO_BORRABLES` en el guardia | guardia parcheado en memoria | 6/6 abortan + tabla inexistente aborta (`h2s3m1-guardia-no-borrables.txt`) |
| H2.S3.M2 | R9-04: `snapshot_reputacion` append-only (`modelo.py:322`) | `… --rerun --tests '*CU71SnapshotTitularRolRealTest'` con sql de 711afde2 y actual | ANTES el UPDATE de sistema se aceptaba → DESPUÉS `permission denied` para sistema y BACKOFFICE, foto intacta (`h2s3m2-snapshot-append-only.txt`) |
| H2.S3.M3 | R9-06: RLS de `rol_permiso` y `cola_envio` evaluada | revisión del modelo | Decisión registrada abajo (Decisiones, punto 5) |
| H2.S3.M4 | Frases falsas del REPORTE corregidas | `grep -n "recalculable desde\|elimina el bucle" REPORTE.md` | 0 coincidencias en afirmaciones de estado |
| H3.S1.M1 | R9-08 fuente: `componente_score` a `APPEND_ONLY` (`scripts/modelo.py`); `fn_rep_historia_inmutable` + `tg_puntaje_historia_inmutable` en R-REP-02 (`docs/Restricciones.md:2530`) | `generar_ddl.py` + aplicar ×2 en base existente y nueva | PASS — disparadores presentes en las dos, `componente_score UPDATE=false`, deriva 0 (`h3s1-historia-puntaje.txt`) |
| H3.S1.M2 | R9-08 tests: sistema y BACKOFFICE con `svc_transparencia` no reescriben el puntaje cerrado, ni el vigente (salvo cerrar), ni un `valor_crudo`; `CU71RechazosTest`: R-REP-03 por INSERT, HUECO H-3 cerrado (R-AUD-01), UPDATE del total rechazado por R-REP-02 | `… --rerun --tests '*CU71RecalcularRolRealTest' --tests '*CU71RechazosTest'` | ANTES (sql de b7b976ce) 2 rojos (la reescritura se aceptaba) → DESPUÉS 5/5 + 4/4 (`h3s1-historia-puntaje.txt`) |
| H3.S2.M1 | R9-07/R9-09 código: el lote se reserva con una marca sin contar intentos (`EnvioRepositorio.reservarLote:129`); cada envío se reclama justo antes de mandarlo y SOLO si conserva la marca (`reclamar:146`, intentos+1 ahí); cada envío aislado (`CU83DespacharLote:151`, `registrar:235` para TODAS las ramas, también cola muerta); cada partición aislada (`DespachoDeLaCola:72`); tiempo máximo del proveedor (`enviarConTiempoMaximo:210`, `aportaya.envios.tiempo-maximo-del-proveedor: PT2S`); al arrancar, reserva > tiempo máximo, `4 × tanda × tiempo máximo ≤ PT5M` (candado) y `tanda × tiempo máximo ≤ reserva`; `tanda` 50 → 30 | compila y suite | PASS (`h3s2-cu83-aislado-y-reserva.txt`) |
| H3.S2.M2 | R9-07 test: veneno que ya agotó sus intentos y que `cola_muerta` no acepta + sano detrás + transaccional, 3 vueltas del trabajo | `… --rerun --tests '*CU83VenenoRolRealTest'` | ANTES: el sano no sale nunca (0) → DESPUÉS: sano y transaccional salen 1 vez, el sano gasta 1 intento, el veneno no sale y sigue en cola |
| H3.S2.M3 | R9-09 tests: proveedor lento (400 ms) con reserva de 1 s y otra réplica entrando a mitad del lote → cada mensaje 1 vez; proveedor que no contesta (3 s, tiempo máximo 800 ms) → `TIEMPO_AGOTADO`, reprogramado con 1 intento; configuración que no cabe en el candado o en la reserva no arranca | ídem + `CU83DespachoDeLaColaTest` | ANTES: un mensaje salió 2 veces → DESPUÉS 6/6 + 2/2, estable en 3 corridas más |
| H3.S3.M1 | Gates finales | `ci_pasos.sh` · regresión `--rerun-tasks` en serie | `ci_pasos.sh` → «FALLOS: ninguno»; transparencia 27 + 156 y notificaciones 27 + 88, 0 fallos (`h3-ci-pasos.txt`, `h3-gates-regresion.txt`) |
| H4.S1.M1 | R9-10: `CU83DespacharLote.contarAtascados` + gauge `aportaya.notificaciones.envios_atascados` y `LOG.error` en cada vuelta de `DespachoDeLaCola` | `… --rerun --tests '*CU83VenenoRolRealTest'` | con el veneno de R9-07, tras 3 vueltas el gauge vale 1 y el log de error lo cuenta (`h4-bajas.txt`) |
| H4.S1.M2 | R9-11: el puerto `AdaptadorMensajeria` escribe el requisito: `TIEMPO_AGOTADO` = resultado desconocido; el adaptador real DEBE mandar la clave y el proveedor deduplicar, o no se conecta | grep del javadoc | PASS (`h4-bajas.txt`); dependencia en Pendiente |
| H4.S1.M3 | R9-12: las 729 FK son `ON UPDATE CASCADE` (generador); nadie cambia ids de `usuario`/`modelo_scoring`/`puntaje_reputacion`; documentado en R-REP-02 y fijado por `rechaza por R-REP-02: cambiar el id de un modelo con puntajes…` | `… --rerun --tests '*CU71RechazosTest'` | 5/5 (`h4-bajas.txt`) |
| H4.S2.M1 | Gates H4 | `ci_pasos.sh` · regresión `--rerun-tasks` en serie | «FALLOS: ninguno»; transparencia 27 + 157 y notificaciones 27 + 88, 0 fallos (`h4-ci-pasos.txt`, `h4-gates-regresion.txt`) |

## A medias
Ninguna.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| Rediseño de `beneficiario_final` (CU-03) | `DECISION_REQUIRED` — Pablo / oficial de cumplimiento | Propuesta: columna `sustituido_en TIMESTAMPTZ NULL` en `docs/entidades/12_cumplimiento_asfi.puml` y `reemplazarBeneficiarios` con `UPDATE … SET sustituido_en = now() WHERE usuario_id = ? AND sustituido_en IS NULL`. Ya **no** es «una línea en BORRABLES»: está en `NO_BORRABLES` y el guardia lo impide |
| CU-04 TOTP con rol real (`factor_mfa`) | depende del merge de `claude/mvp-ejec2-seguridad-rls` (H2.S1.M5) | merge de ejec2 |
| Adaptador real de mensajería (R9-11) | `TODO` — dependencia externa: no hay proveedor integrado (`MensajeriaSimulada`) | integrar SOLO un proveedor que deduplique por la `claveIdempotencia` del envío; requisito escrito en `CU83DespacharLote.AdaptadorMensajeria` |
| Alerta sobre `aportaya.notificaciones.envios_atascados > 0` (R9-10) | `TODO` — la métrica existe; la regla de alerta vive en el monitoreo del despliegue | quien opere el monitoreo |
| Encolar en producción (`EnvioRepositorio.ponerEnCola` sin llamador en `src/main`) | `TODO`, fuera de alcance (CU-80, otro dueño) | quien cablee CU-80 → cola. Hoy el despacho existe pero nada encola |

## Evidencia
Todo en `evidencia/`:
H1: `inventario.py` · `h1s1m1-inventario-antes.txt` · `h1s1m2-on-conflict-do-update.txt` · `h1s2m1-generar.txt` ·
`h1s2m1-guardian.txt` · `h1s2m2-aplicar-x2.txt` · `resultado_junit.py` · `h1s3m1-cu83-rol-real.txt` ·
`h1s3m2-cu135-rol-real.txt` · `h1s3m3-cu71-rol-real.txt` · `h1s3m4-cu03-rol-real.txt` ·
`h1s3m4-CU03CaracterizacionTest.java.txt` · `h1s4m1-cola-envio-orden.txt` · `h1s4m1-CU83CaracterizacionTest.java.txt` ·
`h1s5m1-verificadores.txt` · `h1s3m5-snapshot-titular-rol-real.txt` · `h1s3m5-aplicar-deriva-gates.txt` · `h1s5m2-regresion.txt`
H2: `h2s1m1-aplicar.txt` · `h2s1m2-cu71-historiza.txt` · `h2s2m1-cu83-veneno.txt` · `h2s3m1-guardia-no-borrables.txt` ·
`h2s3m2-snapshot-append-only.txt` · `h2-inventario-despues.txt` · `h2-gates-regresion.txt` · `h2-ci-pasos.txt` · `h2-puntajede-vigente.txt`
H3: `h3s1-historia-puntaje.txt` · `h3s2-cu83-aislado-y-reserva.txt` · `h3-gates-regresion.txt` · `h3-ci-pasos.txt`
H4: `h4-bajas.txt` · `h4-gates-regresion.txt` · `h4-ci-pasos.txt`

```text
$ has_table_privilege(...)   (base existente y base nueva, sql/ de H2 aplicado ×2 — h2s1m1-aplicar.txt)
svc_transparencia transparencia.puntaje_reputacion DELETE=false UPDATE=true
svc_transparencia transparencia.componente_score DELETE=false UPDATE=true
svc_transparencia transparencia.snapshot_reputacion DELETE=false UPDATE=false
svc_cumplimiento cumplimiento.beneficiario_final DELETE=false UPDATE=true
svc_notificaciones notificaciones.cola_envio DELETE=true UPDATE=true
svc_identidad identidad.rol_permiso DELETE=true UPDATE=true
indices puntaje_reputacion: …, ix_puntaje_reputacion_usuario_id, uq_puntaje_reputacion_vigente [WHERE (vigente_hasta IS NULL)]
total GRANT DELETE svc_*: 3   (cola_envio, rol_permiso, borrador_onboarding)
```

## No cubierto
- Ningún servicio se levantó por HTTP: todo se ejercitó en pruebas de integración (Testcontainers, PostgreSQL 16
  real, `sql/aplicar.sql` real, rol `svc_*` real).
- CU-83: entre vueltas el test adelanta `disponible_en` (simula la espera del retroceso). No hay adaptador real que
  deduplique por la clave (`MensajeriaSimulada`); que el proveedor no muestre dos veces el mismo mensaje depende
  de que el adaptador real pase la clave, que el puerto ahora le entrega.
- `DespachoDeLaCola` no se probó arrancando el contexto Spring con la propiedad encendida: se ejercitó `despachar()`
  directo contra la base y se verificaron sus anotaciones.
- `CU83DespacharLote.ejecutar` llamado DENTRO de una transacción ajena se suma a ella (`PROPAGATION_REQUIRED`) y
  vuelve al comportamiento de «un lote = una transacción». Lo usan así los tests previos; el único llamador de
  producción (`DespachoDeLaCola`) lo llama sin transacción.
- CU-03 completo con sesión PARTICIPANTE choca antes con la política de fila de `declaracion_pep`: ajeno, no tocado.
- CU-135 con cuatro ojos no se corrió con el rol real.

## Desvíos del plan
- H2 entero es una ampliación pedida por la orquestadora tras REV-9 (mensaje de 01:24), con el alcance ampliado a la
  lógica de transparencia (CU-71) y notificaciones (CU-83). Revierte una decisión de H1 (DELETE sobre el puntaje).
- R9-04 se resolvió con `APPEND_ONLY` en `scripts/modelo.py` (fuera del alcance de archivos original): es el
  mecanismo del repo para «sin UPDATE ni DELETE» (REVOKE + disparador R-AUD-01).
- Se editaron tests existentes (`CU71Test`, `CU71RechazosTest`, `BaseDeNotificaciones`): por el cambio de semántica
  pedido (contar el vigente; índice nuevo) y por la firma nueva del puerto y del constructor de CU-83. Ninguna
  aserción se debilitó; `CU71Test.criterio3` se fortaleció.
- ATQ-7 (H1.S3.M5) y la cuenta de 12/12 de la versión anterior se mantienen.
- La primera réplica de la CI falló en dos pasos (`h2-ci-pasos.txt` guarda la buena): `verificar_criterios` (19 pruebas
  nuevas con nombres que no eran escenarios de la bóveda) y el catálogo de datos sin regenerar tras el cambio de
  modelo. Se siguió la convención del repo para pruebas con el rol real (prefijo `rls:`, como `CU69`/`CU04`), sin
  cambiar lo que prueban; la del despacho por partición pasó a correr con el rol real; el catálogo se regeneró.
  `verificar_seguridad` también marcó SQL partido con `+` en dos tests nuevos: se unieron en un solo literal.
- Gradle: `integrationTest` no declara `sql/` como entrada; todas las corridas usan `--rerun`, y la regresión de H2
  `--rerun-tasks`.

## Riesgos residuales
- CU-03 sigue inutilizable con el rol real hasta que se decida el rediseño de `beneficiario_final`.
- CU-83: un envío cuyo registro falla, o cuyo proveedor no contesta dentro del tiempo máximo, se vuelve a mandar en
  cada intento (hasta `max_intentos`) con la misma clave: es entrega al-menos-una-vez y depende de que el proveedor
  real deduplique por la clave. Lo que ya no pasa: que dos réplicas manden el mismo envío por una reserva vencida.
- CU-83: la marca del lote es el valor de `bloqueada_hasta` (microsegundos). Dos réplicas que tomaran filas en el
  mismo microsegundo tendrían la misma marca; `SKIP LOCKED` impide que tomen la MISMA fila, así que no hay doble
  envío, pero queda anotado.
- Un envío que nunca puede registrarse (ni en cola muerta) queda en la cola reintentando su registro cada
  retroceso, sin volver a mandarse. Desde H4 se ve en la métrica `aportaya.notificaciones.envios_atascados` y en un
  `LOG.error` por vuelta; la regla de alerta sobre la métrica es del monitoreo del despliegue.
- Lectores de `puntaje_reputacion` en otras ramas (EJEC-11) que filtren solo por `usuario_id` verán varias filas.
- `integrationTest` sin `sql/` como entrada (preexistente, no corregido).

## Decisiones y ambigüedades
1. `beneficiario_final` sin DELETE (R-AUD-08), protegido por `NO_BORRABLES`. **Confirmar con Pablo / oficial de cumplimiento**.
2. `rol_permiso` con DELETE (enlace sin datos propios; rastro en el evento de bitácora, consumido hacia la bitácora
   según REV-9). **Confirmar con Pablo**.
3. `factor_mfa` sin DELETE: se prefiere el cambio de lógica de ejec2. **Confirmar con Pablo**.
4. Puntaje: historizado con cierre de vigencia (R9-01, pedido por la orquestadora); el anterior se conserva para
   explicar el orden de cobro.
5. R9-06 · RLS en `rol_permiso` y `cola_envio`: **no se agrega**. Ninguna de las dos tiene `usuario_id` ni datos de
   personas (`rol_permiso` = `(rol_id, permiso_id)`; `cola_envio` = `envio_id, particion, disponible_en, intentos,
   bloqueada_hasta` — el destinatario vive en `envio_notificacion`, que sigue sin DELETE), así que la política del
   titular (`fn_seg_aplicar_rls`) no tiene sobre qué filtrar. El borrado lo acotan el `WHERE` por id del repositorio
   y el rol de quien lo invoca: en CU-135, `ROLES_INTERNOS_GESTIONAR` + step-up y, según el riesgo de los permisos, cuatro ojos; en CU-83, solo el
   trabajo de despacho. Regla para no generalizarlo: una tabla con datos de personas no entra a `BORRABLES` sin RLS.
6. CU-83 envía con la `clave_idempotencia` del envío (paso 4 de CU-83): el puerto `AdaptadorMensajeria.enviar` suma
   ese parámetro.
