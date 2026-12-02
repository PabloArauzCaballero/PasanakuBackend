# Informe de revisión — `claude/mvp-ejec9-grant-delete` (B-08, cabeza `711afde2`) vs `origin/dev`

> **VEREDICTO 4.ª PASADA (3c74ee5c / c10d8cde): APROBADO, sin observaciones abiertas** — R9-10..R9-12 cerrados. Ver «Cuarta pasada» al final.
>
> **VEREDICTO 3.ª PASADA (fd5b6edc / 91442aad): APROBADO** — R9-07, R9-08, R9-09 cerrados; quedan 3 Baja (R9-10..R9-12). Ver «Tercera pasada» al final.
>
> **VEREDICTO 2.ª VUELTA (86e6e903): CAMBIOS REQUERIDOS (menores)** — R9-01..R9-05 cerrados, R9-06 aceptado; nuevos: 0 Bloqueante · 0 Alta · 3 Media (R9-07, R9-08, R9-09). Ver «Segunda vuelta» al final.
>
> **VEREDICTO 1.ª VUELTA (711afde2): CAMBIOS REQUERIDOS.** 0 Bloqueante · 2 Alta · 2 Media · 2 Baja.
> El mecanismo (BORRABLES + guardia + GRANT) está bien construido y reproducido; lo que falla es **una de las
> cuatro decisiones** (`puntaje_reputacion`/`componente_score`) y **una afirmación del reporte** (el bucle
> infinito de `cola_envio` no desaparece: se reproduce con un ítem que falla).

- Fecha: 2026-12-02 · Sesión revisora (no corrige producto) · Rama del informe: `claude/mvp-rev9-grant-delete`
- Todo lo de abajo lo **re-ejecutó esta sesión**; no se usó la evidencia de ejec9 como prueba. Salidas en `evidencia/`.
- Entorno: PostgreSQL 16.15 local (bases descartables `r9_dev`, `r9_exist`, `r9_nueva`) + Docker 29.9.3 /
  Testcontainers `postgres:16` para `integrationTest`. jOOQ genera contra `BD_URL_ADMIN=…:5432/r9_nueva`.

## Veredicto por ítem

| # | Ítem pedido | Veredicto | Evidencia |
|---|---|---|---|
| 1 | ¿Alguna de las 4 tablas con DELETE es auditable/contable o historial de reputación? | **FAIL** (puntaje/componente) · PASS (`cola_envio`, `rol_permiso`) | ver §1, R9-01 |
| 2 | El guardia del generador aborta con tabla append-only / inexistente | **PASS** (con límite: R9-03) | `evidencia/r9-m2-guardia.txt` |
| 3 | Tests con rol real rojo (sql de dev) → verde (sql de la rama) | **PASS** | `r9-m4-rojo-sql-dev.txt`, `r9-m4-verde-sql-rama.txt` |
| 4 | Deriva 0; aplicar ×2 en base existente y nueva | **PASS** | `r9-m3-aplicar-x2.txt`, `r9-m3-verificadores.txt` |
| 5 | ATQ-7: titular ve solo la suya, otro no, nadie escribe | **PASS** para titular/otro · hallazgo preexistente R9-04 (soporte/sistema retocan la foto) | `r9-m5-atq7-psql.txt` |
| 6 | Los 8 `ON CONFLICT DO UPDATE` | **PASS** | `r9-m6-on-conflict.txt` |
| 7 | El bucle infinito de `cola_envio` desaparece; qué pasa si el commit falla | **FAIL** (R9-02) | `r9-m7-veneno.txt`, `r9-m7-CU83Rev9VenenoTest.java.txt` |
| 8 | Palabras del reporte vs evidencia | **FAIL** en 2 afirmaciones (§8) | — |
| — | Regresión de los 4 módulos (`test` + `integrationTest`) | **PASS** (1.105 tests, 0 fallos, 0 saltados) | `r9-m9-regresion.txt` |

## §1 — Clasificación de las 4 tablas (91.1.3, 91.4.2, auditoría)

**`notificaciones.cola_envio` — PASS.** Modelo `docs/entidades/05_notificaciones.puml:636`: `envio_id, particion,
disponible_en, intentos, bloqueada_hasta`; sin datos propios. El registro del envío vive en `envio_notificacion`
(sigue sin DELETE, verificado) y el agotado en `cola_muerta`. Cola técnica: borrable.

**`identidad.rol_permiso` — PASS.** Modelo `01_identidad_usuarios.puml:1163`: solo `(rol_id, permiso_id)`. El rastro
de quién quitó qué existe: `CU135GobernarRoles.java:166/173` y `:245/253` emiten `identidad.rol_editado` con
`permisosQuitados` (`EventosDeRoles.java:60-65`, `actorId`/`actorRol` en `:40-41`) por outbox en la misma
transacción, y **sí tiene consumidor** que lo lleva a la bitácora: `ConsumidorDeCambiosDeAccesoKafka.java:63`
(auditoría → `BitacoraRepositorio.java:49`, `comun.bitacora_evento` append-only). No ejercitado de punta a punta.

**`transparencia.puntaje_reputacion` + `componente_score` — FAIL → R9-01.** No es una proyección recalculable:
- El caso de uso dice lo contrario: `docs/CasosDeUso/CU-71 …md:34-36` «En la misma transacción **se cierra la
  vigencia** del puntaje anterior y se inserta el nuevo»; `:48` «los puntajes anteriores **conservan su
  `modelo_id`**: se puede explicar qué modelo regía cada día»; `:13-15` «un puntaje que no se puede explicar no se
  puede defender ante un reclamo». El modelo trae `vigente_desde`/`vigente_hasta` (`06_transparencia_reputacion.puml:572-573`).
- Las entradas del cálculo **no salen de `evento_reputacion`**: salen del cuerpo HTTP
  (`MapeoDeReputacion.java:68-69` → `CU71RecalcularPuntaje.java:94-95`, `entrada.mediciones()`); de
  `evento_reputacion` solo se cuenta cuántos hay (`eventosEnVentana`). La única copia persistida de esas
  mediciones es `componente_score.valor_crudo`, que es justamente lo que se borra.
- El rastro alternativo no existe: `transparencia.puntaje_recalculado` (`CU71RecalcularPuntaje.java:117`) lleva solo
  el número anterior, sin componentes ni `modelo_id`, y **no tiene consumidor** en `servicios/` ni `plataforma/`
  (grep sin resultados fuera del productor).
- El test nuevo lo fija: `CU71RecalcularRolRealTest.java:90` y `:100` exigen que el puntaje anterior y sus
  componentes **desaparezcan**.
El comentario de `BORRABLES` («proyección recalculable desde evento_reputacion») es falso, y el GRANT convierte en
permiso de producción la destrucción del historial explicable de reputación (regla 91.4.2: la reputación es
consecuencia de un expediente; 00.1.6: no cambiar la semántica del requisito).

## §2 — Guardia del generador (salida literal, `evidencia/r9-m2-guardia.txt`)

```text
$ python3 scripts/generar_ddl.py  (rama sin cambios)
EXIT=0
--- mutación: BORRABLES += transparencia.evento_reputacion
BORRABLES: evento_reputacion es append-only (regla 91.1.3): no se le da DELETE
EXIT=0/1
--- mutación: BORRABLES += contabilidad.asiento_contable
BORRABLES: asiento_contable es append-only (regla 91.1.3): no se le da DELETE
EXIT=0/1
--- mutación: BORRABLES += notificaciones.tabla_que_no_existe
BORRABLES: notificaciones.tabla_que_no_existe no existe en el modelo (esquema real: None)
EXIT=0/1
--- mutación (…): BORRABLES += identidad.envio_notificacion
BORRABLES: identidad.envio_notificacion no existe en el modelo (esquema real: notificaciones)
EXIT=1
(árbol restaurado)
```
(`EXIT=0/1` = código de `tail`/código de `generar_ddl.py`.) El cuarto caso del primer intento (`identidad.cola_envio`)
dio EXIT 0 por un defecto **de mi prueba**: la clave duplicada `cola_envio` en el literal del dict la pisaba la
entrada real; se repitió con una clave única. Límite: el guardia solo conoce `APPEND_ONLY` → R9-03.

## §3 — Rojo → verde con rol real (salida literal recortada)

`git checkout origin/dev -- sql` (temporal) y luego `git checkout HEAD -- sql`; misma orden ambas veces:
`./gradlew --continue :servicios:{notificaciones,identidad,transparencia,cumplimiento}:integrationTest --rerun --tests …`

```text
ROJO (sql/ de origin/dev)                                  VERDE (sql/ de la rama)   EXIT=0
CU83RolRealTest: tests=4 fallos=3                          CU83RolRealTest: tests=4 fallos=0
  … delete from "notificaciones"."cola_envio" …; ERROR: permission denied for table
CU135QuitarPermisoRolRealTest: tests=2 fallos=2            CU135QuitarPermisoRolRealTest: tests=2 fallos=0
  … delete from "identidad"."rol_permiso" … (y has_table_privilege=false)
CU71RecalcularRolRealTest: tests=2 fallos=2                CU71RecalcularRolRealTest: tests=2 fallos=0
  … delete from "transparencia"."componente_score" …
CU71SnapshotTitularRolRealTest: tests=3 fallos=1           CU71SnapshotTitularRolRealTest: tests=3 fallos=0
  (el titular leía 0 filas)
CU03BeneficiarioFinalRolRealTest: tests=2 fallos=0         CU03BeneficiarioFinalRolRealTest: tests=2 fallos=0
```
Coincide con lo declarado por ejec9 (3/4, 2/2, 2/2, 1/3 rojos). PASS.

## §4 — Aplicación ×2 y deriva (`r9-m3-aplicar-x2.txt`, `r9-m3-verificadores.txt`)

```text
## C) ANTES: base solo con sql/ de origin/dev  -> total GRANT DELETE svc_*: 1 (identidad.borrador_onboarding)
## A) base EXISTENTE (dev aplicado) + rama ×2: dev EXIT=0 · rama corrida 1 EXIT=0 (0 ERROR) · corrida 2 EXIT=0 (0 ERROR)
## B) base NUEVA + rama ×2:                   corrida 1 EXIT=0 (0 ERROR) · corrida 2 EXIT=0 (0 ERROR)
   (A y B idénticas) cola_envio/rol_permiso/puntaje_reputacion/componente_score DELETE=true
   beneficiario_final/factor_mfa/envio_notificacion/evento_reputacion/snapshot_reputacion DELETE=false
   total GRANT DELETE de roles svc_*: 5
## D) generar_ddl EXIT=0 · git diff sql/ docs/Restricciones.md: 0 archivos (0 = sin deriva)
$ python3 scripts/verificar_boveda.py   -> TODO OK  EXIT=0
$ python3 scripts/verificar_seguridad.py -> TODO OK · 7 aviso(s)  EXIT=0
```
No hay DDL a mano: los dos `.sql` cambiados se regeneran idénticos desde `scripts/generar_ddl.py` y
`docs/Restricciones.md`. PASS. No cubierto: deriva base ↔ clases jOOQ (solo cambian privilegios y una política, no columnas).

## §5 — ATQ-7 con rol real en psql (`r9-m5-atq7-psql.txt`, fixtura sintética)

```text
-- 1) titular A (PARTICIPANTE) lee:                 filas_visibles_titular = 1
-- 2) titular A intenta UPDATE de su foto:          ERROR: new row violates row-level security policy for table "snapshot_reputacion"
-- 3) titular A intenta INSERT de una foto propia:  ERROR: new row violates row-level security policy …
-- 4) titular A intenta DELETE de su foto:          ERROR: permission denied for table snapshot_reputacion
-- 5) otro participante B lee la de A:              filas_visibles_otro = 0
-- 6) B intenta UPDATE de la foto de A:             UPDATE 0
-- 7) contexto sistema con svc_transparencia: UPDATE de una foto congelada:   999.00  UPDATE 1
-- 8) soporte (BACKOFFICE) con svc_transparencia: UPDATE de una foto congelada: 999.00  UPDATE 1
```
1–6 PASS. 7–8: la «foto congelada» se puede retocar → R9-04 (preexistente, no lo introduce la rama).
Nota de diseño: la política es `FOR ALL USING (titular OR priv OR sistema)`; `DELETE` usa solo `USING`, así que si
algún día `snapshot_reputacion` entra a `BORRABLES`, **el titular podría borrar su propia foto**. Hoy lo impide
solo la falta de GRANT (caso 4).

## §6 — `ON CONFLICT DO UPDATE` (`r9-m6-on-conflict.txt`)

Búsqueda propia (`do update|.doUpdate()|onDuplicateKeyUpdate` en `servicios/*/src/main` y `plataforma/*/src/main`):
8 sitios (+1 comentario en `CadenaRepositorio.java:160`), los mismos 8 de ejec9. Las 8 tablas: `INSERT`, `UPDATE` y
`SELECT` concedidos al `svc_*` dueño, ninguna en `APPEND_ONLY`. Muestra leída: `TurnoDelGrupoRepositorio.java:29-32`,
`LimiteRepositorio.java:98-111`. PASS.

## §7 — `cola_envio`: el bucle infinito **no** desaparece (R9-02)

Prueba temporal (no versionada, retirada; fuente en `r9-m7-CU83Rev9VenenoTest.java.txt`), **con el sql de la rama**
(GRANT DELETE presente), rol `svc_notificaciones`: dos envíos en el mismo lote; el segundo falla al marcarse
(trigger de prueba: representa cualquier error del ítem — restricción, outbox, excepción del adaptador).

```text
REV9 lote 1: deshecho -> DataAccessException
REV9 lote 2: deshecho -> DataAccessException
REV9 lote 3: deshecho -> DataAccessException
REV9 enviados al proveedor = [SANO:6fe65db3…, SANO:bbaec4f7…, SANO:6fe65db3…, SANO:bbaec4f7…, SANO:6fe65db3…, SANO:bbaec4f7…]
REV9 bueno en cola = 1 · veneno en cola = 1 · intentos veneno = 0 · cola_muerta veneno = 0
    expected: 1L
     but was: 3L
```
Todo el lote es una transacción (`CU83DespacharLote.java:79-83`, `@Transactional` + `conContexto`) y el envío al
proveedor ocurre dentro (`:103-104`). Un ítem que falla deshace **también** el `intentos+1` y la cola muerta, así
que nunca se agota: cada lote reenvía los ya aceptados, sin fin. El GRANT eliminó **una** causa (42501), no el
bucle. Si el commit falla de forma transitoria: un reenvío (ejec9 lo caracterizó, coincide). Atenuante declarado:
`ejecutar()` no tiene llamadores en `src/main` (verificado: solo `MensajeriaSimulada` implementa el adaptador).

## §8 — Palabras del reporte vs evidencia

| Afirmación de `REPORTE.md` ejec9 | Evidencia | Veredicto |
|---|---|---|
| «proyección recalculable desde `evento_reputacion`» (Decisión por tabla; también en `generar_ddl.py` BORRABLES) | §1: entradas del cuerpo HTTP; CU-71 exige conservar | **FAIL** |
| «El GRANT elimina el bucle infinito, no el duplicado por fallo de commit» (Riesgos) | §7: bucle reproducido con el GRANT | **FAIL** |
| «guardián 4/4 abortos + corrida completa exit 1» | §2 | PASS |
| «ANTES 3/4 · 2/2 · 2/2 · 1/3 rojos → DESPUÉS verdes» | §3 | PASS |
| «4× EXIT=0 … huella de `sql/` idéntica» | §4 | PASS |
| «8/8 con UPDATE, 0 append-only» | §6 | PASS |
| «los permisos quitados quedan en el evento de bitácora de CU-135» | §1 (consumidor existe; no e2e) | PASS (no e2e) |
| Peldaño `TESTED`, «no VERIFIED de punta a punta» | coherente | PASS |
| «AVANCE 12/12 — 100 %» | cuenta del plan correcta; R9-01 cambia una decisión que el plan da por HECHO (H1.S2.M1/H1.S3.M3) | observación |

## §9 — Regresión

```text
notificaciones  test 27 · integrationTest 80   identidad test 155 · integrationTest 312
transparencia   test 27 · integrationTest 152  cumplimiento test 16 · integrationTest 336
TOTAL tests=1105 fallos=0 saltados=0 · gradle EXIT=0
```
Coincide con ejec9 (1.102 + los 3 de ATQ-7). PASS. Nota: la suite verde **incluye** el test que fija el borrado (R9-05).

## Hallazgos

### R9-01 · Alta · `GRANT DELETE` sobre `puntaje_reputacion`/`componente_score` contradice CU-71 y destruye la explicación del puntaje anterior
- Dónde: `scripts/generar_ddl.py` (BORRABLES, entradas `puntaje_reputacion` y `componente_score`) →
  `sql/00_base/03_permisos.sql:196,198`; uso en `ReputacionRepositorio.java:191-203` y `CU71RecalcularPuntaje.java:101`;
  fijado por `CU71RecalcularRolRealTest.java:90,100`.
- Reproducción: §1 (lecturas citadas) + `has_table_privilege('svc_transparencia','transparencia.puntaje_reputacion','DELETE') = true` (§4).
- Por qué: CU-71 `:34-36`, `:48` exige cerrar vigencia y conservar los anteriores con su `modelo_id`; las mediciones
  vienen del request y solo quedan en `componente_score`; el evento `puntaje_recalculado` no tiene consumidor.
  Ante un reclamo («¿por qué en marzo tenía 540?») no queda nada que mostrar salvo `snapshot_reputacion` periódico.
- Corrección: sacar ambas tablas de `BORRABLES` y tratarlas como `beneficiario_final` (`DECISION_REQUIRED`, Pablo):
  la opción alineada con CU-71 es historizar — `uq_puntaje_reputacion_usuario_id` → índice único parcial
  `WHERE vigente_hasta IS NULL` en el modelo, y `borrarPuntaje` → `UPDATE … SET vigente_hasta = now()`. Mientras
  tanto, el CU-71 con rol real seguirá en rojo: es preferible a legitimar el borrado.

### R9-02 · Alta · CU-83 sigue con reenvío infinito ante un ítem que falla (el reporte afirma lo contrario)
- Dónde: `servicios/notificaciones/.../aplicacion/CU83DespacharLote.java:79-83` (transacción de lote) y `:103-104`
  (envío dentro); afirmación en `docs/trabajo/2026-12-01-ejec9-grant-delete/REPORTE.md` (Riesgos residuales).
- Reproducción: §7, `evidencia/r9-m7-veneno.txt` (3 lotes → 3 envíos del mismo mensaje; el ítem roto queda con
  `intentos = 0` y nunca va a cola muerta).
- Corrección: (producto, dueño de notificaciones) transacción por ítem o patrón tomar-publicar-marcar (ADR-018) con
  el `intentos+1` confirmado **antes** del envío y la `clave_idempotencia` del envío pasada al proveedor (91.1.4,
  96.3.4). (Reporte) corregir la frase: el GRANT elimina el 42501, no el bucle.

### R9-03 · Media · El guardia solo protege `APPEND_ONLY`; las tablas con conservación obligatoria no están protegidas
- Dónde: `scripts/generar_ddl.py` `_grants_de_borrado()` (chequea `tabla in APPEND_ONLY` y existencia).
- Reproducción: `python3 -c "import modelo; print('beneficiario_final' in modelo.APPEND_ONLY)"` → `False`
  (igual `snapshot_reputacion`, `factor_mfa`, `declaracion_pep`). Agregar `beneficiario_final` a BORRABLES pasaría
  el guardia; el propio REPORTE ejec9 lo ofrece («es una línea en BORRABLES»). El comentario del bloque promete
  «documento con plazo de conservación (R-AUD-08) → NUNCA», pero nada lo hace cumplir.
- Corrección: conjunto `NO_BORRABLES` (o derivarlo de R-AUD-08/R-REP) verificado por el mismo guardia, con
  `beneficiario_final`, `snapshot_reputacion`, `factor_mfa`, y `puntaje_reputacion`/`componente_score` si se acepta R9-01.

### R9-04 · Media · Preexistente · `snapshot_reputacion` («foto congelada») es modificable por `svc_transparencia` en contexto de sistema o soporte
- Dónde: `scripts/modelo.py` `APPEND_ONLY` (no la incluye); único uso de escritura en código: INSERT
  (`SnapshotRepositorio.java:38`). Respalda `certificado_reputacion` (`hash_contenido`).
- Reproducción: §5 casos 7 y 8 (`UPDATE 1`, puntaje 612.50 → 999.00).
- Corrección: agregarla a `APPEND_ONLY` (el código no la actualiza). No lo introduce ejec9; lo expone ATQ-7.

### R9-05 · Baja · El test de CU-71 con rol real codifica el borrado del puntaje anterior
- Dónde: `servicios/transparencia/src/test/.../CU71RecalcularRolRealTest.java:90,100` (`isZero()` sobre el puntaje y
  los componentes previos). Se debe reescribir junto con R9-01 (esperar el anterior con `vigente_hasta` no nulo).

### R9-06 · Baja · `rol_permiso` y `cola_envio` sin política de fila: el alcance del DELETE depende solo del `WHERE`
- Dónde: `sql/00_base/03_permisos.sql:194,200`; declarado por ejec9 en «No cubierto». Riesgo aceptable para una
  tabla de enlace y una cola técnica; se registra para que no se generalice a tablas con datos de personas.

## No cubierto
- Ningún servicio levantado por HTTP; nada de punta a punta (outbox → Kafka → bitácora de `rol_editado` no ejercitado).
- CU-135 con cuatro ojos (aprobación de solicitud) con rol real: no ejecutado.
- Deriva base ↔ clases jOOQ: no ejecutada como herramienta (no hay cambio de columnas).
- El adaptador real de mensajería no existe (`MensajeriaSimulada`): no se probó si el proveedor deduplica por `envioId`.

---

# Segunda vuelta — ejec9 @ `86e6e903` (desde `711afde2`)

> **VEREDICTO 2.ª VUELTA: CAMBIOS REQUERIDOS (menores).** R9-01, R9-02, R9-03, R9-04, R9-05 **cerrados** con
> evidencia reproducida; R9-06 aceptado (decisión registrada). **3 hallazgos nuevos: 0 Bloqueante · 0 Alta · 3 Media.**
> Ninguno reabre el bucle de R9-02 en su forma original; los tres son bordes del rediseño.

Revisado en un worktree aparte (`../rev9-wt`, detached en `86e6e903`); la rama rev9 sigue con solo docs. Bases
descartables: `r9_dev` (sql de `origin/dev`), `r9_exist` (sql de `711afde2`, con el GRANT DELETE viejo y el único
total), `r9b_n2` (nueva). Pruebas adversarias temporales en `evidencia/r9b-CU83Rev9AdversarioTest.java.txt` (retiradas).

## Veredicto por ítem (2.ª vuelta)

| Ítem | Veredicto | Evidencia |
|---|---|---|
| R9-01 historización + todos los lectores del puntaje | **PASS** (con R9-08 nuevo) | §2.1 |
| R9-02 / B-24 veneno: bueno 1 vez, veneno misma clave y a cola muerta | **PASS** | `r9b-cu83-adversario.txt` (A) |
| B-24 muerte del proceso entre envío y marca | **PASS** (al-menos-una-vez con la misma clave) | ídem (C) |
| B-24 `bloqueada_hasta` y doble envío concurrente | **PASS** dentro de la reserva · **FAIL** si la reserva vence durante el lote (R9-09) | ídem (D, E) |
| B-24 «cola muerta al tope en savepoint» | **FAIL parcial**: el savepoint solo cubre `envio_notificacion`; un veneno que no entra en cola muerta corta el lote y las particiones (R9-07) | ídem (B, F, G) |
| B-25 `DespachoDeLaCola` | **PASS** (con R9-07) | §2.3 |
| R9-03 guardia `NO_BORRABLES` + REVOKE explícito | **PASS** | `r9b-guardia.txt`, `r9b-aplicar-x2.txt` |
| R9-04 `snapshot_reputacion` APPEND_ONLY | **PASS** | `r9b-aplicar-x2.txt`, `r9b-historia-puntaje-psql.txt` (4) |
| R9-05 test de CU-71 | **PASS** (reescrito: conserva el anterior; `elRolRealNoBorraLaHistoria`) | regresión |
| R9-06 RLS de `rol_permiso`/`cola_envio` | **ACEPTADO** (decisión 5 del REPORTE ejec9: sin `usuario_id` ni datos de personas) | — |
| Aplicar ×2 (base `dev`, base `711afde2`, base nueva) + deriva | **PASS** | `r9b-aplicar-x2.txt` |
| `ci_pasos.sh` | **PASS** — `FALLOS: ninguno`, 15/15 `exit=0` | `r9b-ci-pasos.txt` |
| Regresión 4 módulos `--rerun-tasks` | **PASS** en serie (1.111 tests, 0 fallos); la invocación conjunta falló en compilación (ENVIRONMENT, §2.5) | `r9b-regresion.txt` |

## §2.1 R9-01 — lectores del puntaje

Búsqueda de **todos** los lectores en el repo (`grep -rn "puntaje_reputacion\|componente_score\|PUNTAJE_REPUTACION"` en
`servicios/`, `plataforma/`, `sql/`, `scripts/`, sin tests ni build): hay **dos** consultas que leen la tabla, y las dos
filtran el vigente:
- `ReputacionRepositorio.puntajeDe` (`:179-180`, `usuario_id = ? AND vigente_hasta IS NULL`), usado por
  `ConsultarPuntaje.java:89` y `CU71RecalcularPuntaje.java:98,149`.
- `PerfilEnGrupoRepositorio.java:36-37` (`WHERE usuario_id = ? AND vigente_hasta IS NULL`).
`componente_score` solo se lee en el disparador `fn_rep_validar_componentes` (por `puntaje_id`, no por usuario).
`organizador` usa `puntaje_reputacion_al_solicitar` (copia propia, otra tabla). Ninguna vista ni función SQL lee por
`usuario_id`. **Ningún lector recibe varias filas.** El índice: `ix_puntaje_reputacion_usuario_id` +
`uq_puntaje_reputacion_vigente (parcial)` en las tres bases; `restricciones.sql` se regenera idéntico
(`generar_ddl EXIT=0 cambios=0`), así que no hay DDL a mano.

Pero la historia **se puede reescribir** → R9-08 (`r9b-historia-puntaje-psql.txt`):
```text
-- 1) soporte con svc_transparencia: UPDATE de un puntaje CERRADO (historia): nivel y modelo_version
 EN_OBSERVACION  | v9          UPDATE 1
-- 2) y el valor crudo de su componente (la «única copia de las mediciones»)
     99.0000                   UPDATE 1
-- 3) confirmado: EN_OBSERVACION | v9 | 99.0000
-- 4) R9-04: sistema con svc_transparencia intenta UPDATE de snapshot_reputacion
ERROR:  permission denied for table snapshot_reputacion
```

## §2.2 B-24 — CU-83 con el rol real, sin transacción de afuera (`r9b-cu83-adversario.txt`)

```text
A) veneno PRIMERO en el lote, dos buenos detrás, 6 vueltas:
REV9A veneno: salidas=3 claves=[idem-9ea31767…] enCola=0 colaMuerta=1 estadoEnvio=PENDIENTE
REV9A bueno1: salidas=1 … estadoEnvio=ENVIADO      REV9A bueno2: salidas=1 … estadoEnvio=ENVIADO
C) el proceso muere (Error) entre el envío y la marca:
REV9C tras la muerte: salidas=1 enCola=1 intentosCola=1 bloqueada=true
REV9C vuelta 2 SIN vencer la reserva: []
REV9C vuelta 3 con la reserva vencida: [… estado=ENVIADO, intentos=2]
REV9C final: salidas=2 claves=[idem-0027699a…] (una sola clave) estadoEnvio=ENVIADO
D) dos despachos concurrentes, 6 envíos, proveedor de 150 ms:
REV9D tomados: hilo1=0 hilo2=6 · cada envío salidas=1
E) reserva de 1 s, proveedor de 700 ms, segundo despacho 1,6 s después:
REV9E tomados: lote1=5 lote2=4 · total de salidas=9 para 5 envios
B/F/G) veneno de 1 intento que el proveedor rechaza y que cola_muerta no acepta (INSERT falla):
REV9F vuelta 2..4: EXCEPCION DataAccessException
REV9F transaccional: salidas=0 enCola=1 · REV9F masivo: salidas=0 enCola=1
REV9G sano (misma partición, detrás del veneno): salidas=0 intentosCola=5 (max 3) colaMuerta=0
```
Lectura: A cumple lo pedido (el veneno sale 3 veces con la misma clave y termina en cola muerta; los buenos, 1 vez).
`envio_notificacion` del veneno queda `PENDIENTE` estando en cola muerta: es el precio declarado del savepoint.
C es al-menos-una-vez con la misma `clave_idempotencia`: correcto **si** el proveedor deduplica por clave (hoy solo
existe `MensajeriaSimulada`; no verificable). D: `SKIP LOCKED` + reserva confirmada evitan el doble envío.

## §2.3 B-25 — `trabajos/DespachoDeLaCola.java`

`@Scheduled(fixedDelayString = intervalo)` + `@SchedulerLock(name = "notificaciones.cola-envio.despacho",
lockAtMostFor = "PT5M")`, `@ConditionalOnProperty(aportaya.envios.despacho.habilitado = true)` (por omisión `false`
en `application.yml`), las 4 particiones en orden de urgencia; tabla `notificaciones.shedlock` existe
(`sql/15_infra/mensajeria.sql:754`) y `@EnableScheduling/@EnableSchedulerLock` llegan por
`ConfiguracionMensajeria` (`comun-mensajeria`, dependencia del servicio). El test `CU83DespachoDeLaColaTest` solo
mira anotaciones; el recorrido de particiones con el rol real lo prueba `CU83VenenoRolRealTest.elTrabajoDespachaTodasLasParticiones`.
Defecto: una excepción en una partición aborta las siguientes de la vuelta (F) → R9-07.

## §2.4 R9-03 guardia (`r9b-guardia.txt`)

```text
--- mutación: BORRABLES += cumplimiento.beneficiario_final
BORRABLES: beneficiario_final no se borra nunca (declaración de debida diligencia: R-AUD-08 (Ley 393, 10 años); …)  EXIT=1
--- mutación: BORRABLES += transparencia.puntaje_reputacion   -> no se borra nunca (R-REP-02/CU-71 …)  EXIT=1
--- mutación: BORRABLES += transparencia.componente_score     -> no se borra nunca (…)                 EXIT=1
--- mutación: BORRABLES += transparencia.snapshot_reputacion  -> es append-only (regla 91.1.3)          EXIT=1
--- mutación: NO_BORRABLES += tabla_fantasma                  -> no existe en el modelo                EXIT=1
```
(Mi primer intento mutó `NO_BORRABLES` por coincidir `BORRABLES = {` como subcadena: defecto de la prueba, repetido y
anotado en el archivo.) En la base `r9_exist`, que tenía el GRANT DELETE de la 1.ª versión, la reaplicación lo quita:
`GRANT DELETE svc_*: identidad.borrador_onboarding, identidad.rol_permiso, notificaciones.cola_envio`.

## §2.5 Regresión (`r9b-regresion.txt`)

```text
notificaciones test 27 · integrationTest 84    identidad test 155 · integrationTest 312
transparencia  test 27 · integrationTest 154   cumplimiento test 16 · integrationTest 336
TOTAL tests=1111 fallos=0 saltados=0   (cada módulo: ./gradlew --continue --rerun-tasks … EXIT=0, en serie)
  CU83VenenoRolRealTest 3/3 · CU71RecalcularRolRealTest 3/3 · CU71SnapshotTitularRolRealTest 4/4 · CU83DespachoDeLaColaTest 1/1
```
Coincide con la cifra de ejec9 (1.111). La primera corrida, con los 4 módulos en **una** invocación
(`org.gradle.parallel=true` + `--rerun-tasks`), falló en `:servicios:transparencia:compileJava` (`cannot find symbol
…web.generado.modelo.AlertaDeRiesgo` y otros; el log muestra que el generador de OpenAPI sí escribió esa carpeta).
Aislado, `./gradlew --rerun-tasks :servicios:transparencia:compileJava` → EXIT=0. Clase **ENVIRONMENT/build**
(carrera entre tareas en paralelo bajo `--rerun-tasks`), no causada por el diff de ejec9 (no toca archivos de build);
causa no demostrada, solo acotada. Log: `r9b-regresion-conjunta-compile-fail.log`.

## Hallazgos nuevos (2.ª vuelta)

### R9-07 · Media · Un envío que no puede ir a cola muerta corta el lote y las particiones, y quema los intentos de los sanos
- Dónde: `CU83DespacharLote.java:130-134` y `:141-146` (las ramas «al tope» y «sin proveedor» llaman `aColaMuerta`
  **sin** el `try` que sí protege la marca); `DespachoDeLaCola.java:45` (el `for` de particiones sin aislamiento);
  el savepoint de `EnvioRepositorio.java:183-193` solo cubre el `UPDATE` de `envio_notificacion`, no el `INSERT` en
  `cola_muerta` ni el `DELETE` de `cola_envio` ni el outbox.
- Reproducción: `r9b-cu83-adversario.txt` (F, G): la excepción sale de `ejecutar()`; TRANSACCIONAL y MASIVO no salen
  en esa vuelta; el envío sano tomado en el mismo lote no se envía y su `intentos` sube a 5 con `max_intentos` 3, así
  que en la próxima toma irá a cola muerta **sin haber salido nunca**. En producción ocurre una vez por vencimiento de
  la reserva (PT2M) mientras el veneno exista.
- Corrección: envolver cada ítem (todas las ramas de `despacharUno`) en el mismo `try` por envío; en `despachar()`,
  aislar cada partición; no contar el intento de los ítems que no llegaron a intentarse (reservar por ítem, o liberar
  sin `+1` los no procesados). Condición de disparo: que falle la escritura en cola muerta para ese envío (menos
  frecuente que el veneno de R9-02, por eso Media).

### R9-08 · Media · La historia del puntaje ya no se borra, pero se puede reescribir
- Dónde: `sql/00_base/03_permisos.sql` (`svc_transparencia` conserva `UPDATE` en `puntaje_reputacion` y
  `componente_score`); la política de fila deja escribir a `BACKOFFICE`/`sistema`.
- Reproducción: §2.1 (puntaje cerrado `BASICO/v1 → EN_OBSERVACION/v9`, `valor_crudo 12 → 99`, confirmado).
  `tg_puntaje_cuadra` no lo impide (no cambia `puntaje` ni `contribucion`).
- Corrección: el código solo hace `INSERT` en `componente_score` (`ReputacionRepositorio.java:254`) → agregarla a
  `APPEND_ONLY`; en `puntaje_reputacion`, disparador que rechace `UPDATE` cuando `OLD.vigente_hasta IS NOT NULL` y que,
  sobre el vigente, solo permita fijar `vigente_hasta` (lo único que hace `cerrarVigencia`). Es el mismo argumento
  de R9-04 aplicado a la historia que R9-01 decidió conservar.

### R9-09 · Media · La reserva fija (PT2M) no acota la duración del lote: si vence mientras se envía, se envía dos veces
- Dónde: `application.yml` `aportaya.envios.reserva: PT2M`, `tanda: 50`; `CU83DespacharLote.ejecutar` reserva todo el
  lote al tomarlo y envía en serie; `AdaptadorMensajeria.enviar` no tiene tiempo máximo en su contrato;
  `@SchedulerLock(lockAtMostFor = "PT5M")`.
- Reproducción: (E) reserva 1 s, proveedor 700 ms: 9 salidas para 5 envíos. En producción hace falta que una vuelta
  dure más que `lockAtMostFor` (4 particiones × 50 × latencia del proveedor; con 1,5 s por envío son 300 s) para que
  otra réplica entre; hoy la única defensa es que el proveedor respete la clave.
- Corrección: tiempo máximo obligatorio en el adaptador y validación al arrancar de
  `reserva ≥ tanda × timeout` y `lockAtMostFor ≥ 4 × tanda × timeout` (o reservar por ítem justo antes de enviarlo).

## No cubierto (2.ª vuelta)
- Recálculo concurrente de CU-71 con el único parcial (dos recálculos a la vez): no ejercitado.
- Deduplicación real por `clave_idempotencia` en un proveedor: no existe adaptador real.
- `DespachoDeLaCola` encendido dentro del servicio levantado (Spring + ShedLock reales): no ejercitado; solo invocado
  directamente en pruebas.

---

# Tercera pasada — ejec9 @ `fd5b6edc` (código `91442aad`, desde `86e6e903`)

> **VEREDICTO 3.ª PASADA: APROBADO.** R9-07, R9-08 y R9-09 cerrados con mis propias pruebas adversarias re-ejecutadas
> contra el código nuevo. No queda nada Media o superior. Quedan 3 observaciones **Baja** (no bloquean).

Worktree aparte (`../rev9-wt`, detached en `fd5b6edc`). Pruebas adversarias de la 2.ª vuelta adaptadas a los
constructores nuevos (más un caso H) en `evidencia/r9c-CU83Rev9AdversarioTest.java.txt` (temporal, retirada).

| Ítem | Veredicto | Evidencia |
|---|---|---|
| R9-08 historia del puntaje inmutable | **PASS** | `r9c-historia-puntaje-psql.txt` |
| R9-07 INSERT en cola muerta fallido (B, F, G) | **PASS** | `r9c-cu83-adversario.txt` |
| R9-09 proveedor lento con reserva vencida (E) | **PASS** — 5 salidas para 5 envíos | ídem |
| No regresión de A (veneno) y D (concurrencia) | **PASS** | ídem |
| Aplicar ×2: base `dev` acumulada, base `86e6e903`, base nueva; deriva | **PASS** (una corrida falló por datos míos, ver abajo) | `r9c-aplicar-x2.txt` |
| `ci_pasos.sh` | **PASS** — `FALLOS: ninguno`, 15/15 `exit=0` | `r9c-ci-pasos.txt` |
| Regresión 4 módulos `--rerun-tasks`, en serie | **PASS** — 1.117 tests, 0 fallos, 0 saltados | `r9c-regresion.txt` |

## §3.1 R9-08 (`r9c-historia-puntaje-psql.txt`)

```text
==== svc_transparencia con app.rol=BACKOFFICE   (idéntico con sistema y CUMPLIMIENTO)
-- a) UPDATE del puntaje CERRADO (nivel, modelo_version)
ERROR:  R-REP-02: el puntaje dddddddd-… ya cerró su vigencia; la historia no se reescribe
-- b) UPDATE del valor_crudo del componente (12 -> 99)
ERROR:  permission denied for table componente_score
-- c) UPDATE del VIGENTE: cambiar nivel
ERROR:  R-REP-02: del puntaje vigente eeeeeeee-… solo se puede cerrar la vigencia
-- d) UPDATE del VIGENTE: solo cerrar vigencia (lo que hace CU-71) -> debe pasar
UPDATE 1
-- e) DELETE del puntaje cerrado
ERROR:  permission denied for table puntaje_reputacion
==== dueño de la base (sin rol de app): el disparador también lo frena
ERROR:  R-REP-02: el puntaje dddddddd-… ya cerró su vigencia; la historia no se reescribe
ERROR:  R-AUD-01: componente_score es append-only; corrija con el movimiento inverso
-- estado final: BASICO | v1 | 12.0000   (sin cambios)
```
El único `UPDATE` del código sobre la tabla es `cerrarVigencia` (`ReputacionRepositorio.java:203`), que es el caso (d).

## §3.2 R9-07 / R9-09 (`r9c-cu83-adversario.txt`)

```text
B) veneno (1 intento, rechazado, cola_muerta no lo acepta) + bueno:
REV9B vuelta 1..5: el veneno queda en ERROR_AL_REGISTRAR, sin excepción hacia afuera
REV9B bueno1: salidas=1 estadoEnvio=ENVIADO
F) mismo veneno en OBLIGATORIO, trabajo de 4 particiones:
REV9F vuelta 1..4: ok
REV9F transaccional: salidas=1 ENVIADO · REV9F masivo: salidas=1 ENVIADO
G) envío sano en el MISMO lote, detrás del veneno:
REV9G sano: salidas=1 intentosCola=null estadoEnvio=ENVIADO       (antes: salidas=0, intentos=5)
E) reserva 1 s, proveedor 700 ms (tiempo máximo 800 ms), segundo despacho 1,6 s después:
REV9E tomados: lote1=5 lote2=2 · total de salidas=5 para 5 envios   (antes: 9)
A) veneno primero + 2 buenos: veneno salidas=3 (una clave) → colaMuerta=1; buenos 1 y 1
D) dos despachos concurrentes: hilo1=0 hilo2=6, cada envío salidas=1
H) proveedor MÁS LENTO que el tiempo máximo (2,5 s > 2 s):
REV9H vuelta 1..2: EN_COLA (TIEMPO_AGOTADO) · vuelta 3: COLA_MUERTA
REV9H final: salidas=3 claves=[una sola] colaMuerta=1 estadoEnvio=FALLIDO
```
Mecanismo verificado en el código: el intento se cuenta al **reclamar** cada envío con la marca del lote
(`EnvioRepositorio.reclamar`, condición `bloqueada_hasta = reservaDelLote` en el `UPDATE`); cada envío y cada partición
van en su propio `try` (`CU83DespacharLote.ejecutar`, `DespachoDeLaCola.despachar`); el proveedor se corta a
`tiempo-maximo-del-proveedor: PT2S`; el arranque falla si `reserva ≤ tiempo máximo`, si `4 × tanda × tiempo máximo >
PT5M` o si `tanda × tiempo máximo > reserva` (`tanda: 30` → 240 s y 60 s).
El caso C de la 2.ª vuelta (muerte del proceso con un `Error` en el adaptador) ya no simula una muerte: ahora el
`Error` ocurre en el hilo de la llamada y vuelve como `ExecutionException` (rechazo). La muerte real queda cubierta por
la reserva propia del reclamo (PT2M > PT2S) y la misma clave al retomarlo; no la ejercité de nuevo.

## §3.3 Aplicación ×2 (`r9c-aplicar-x2.txt`)

Base `r9_dev` (dev + 711afde2 + 86e6e903 aplicados encima) y base nueva: 2 × EXIT=0 cada una. Base `r9b_n2`
(86e6e903): la primera corrida dio `EXIT=3` por `fk_puntaje_reputacion_modelo_id`. Causa: **datos míos** — la fixture
de la 2.ª vuelta insertada con `session_replication_role=replica` y un `modelo_id` inexistente (clase DATA, no producto).
Borrada la fixture, 2 × EXIT=0. En las tres: `componente_score` sin UPDATE, `tg_puntaje_historia_inmutable` y
`tg_componente_score_append_only` presentes, DELETE de `svc_*` solo en `borrador_onboarding`, `rol_permiso`,
`cola_envio`. Regenerar: `EXIT=0 cambios=0`.

## §3.4 Regresión (`r9c-regresion.txt`)

```text
notificaciones test 27 · integrationTest 88    identidad test 155 · integrationTest 312
transparencia  test 27 · integrationTest 156   cumplimiento test 16 · integrationTest 336
TOTAL tests=1117 fallos=0 saltados=0   (cada módulo --rerun-tasks EXIT=0, en serie)
  CU83VenenoRolRealTest 6/6 · CU83DespachoDeLaColaTest 2/2 · CU71RecalcularRolRealTest 5/5 · CU71RechazosTest 4/4
```

## Observaciones Baja (no bloquean el APROBADO)

- **R9-10 · Baja · Un envío que nunca entra en cola muerta queda en `cola_envio` para siempre.** (B/G: `intentos`
  sube sin tope —5, 6— y cada vuelta lo reintenta registrar). Ya no envía ni perjudica a otros, pero solo deja un
  `LOG.warn`; no hay alarma. Sugerencia: métrica o alerta sobre `cola_envio.intentos > max_intentos`.
- **R9-11 · Baja · Tiempo agotado ≠ no enviado.** (H) `llamada.cancel(true)` no detiene la llamada en curso
  (`CompletableFuture` no interrumpe la tarea); el proveedor recibió el mensaje 3 veces (misma clave) y el envío
  terminó `FALLIDO` en cola muerta aunque el proveedor pudo haberlo entregado. Correcto **solo si** el proveedor
  deduplica por clave; documentarlo como requisito del adaptador real.
- **R9-12 · Baja · `tg_puntaje_historia_inmutable` también bloquea el `ON UPDATE CASCADE`** de
  `fk_puntaje_reputacion_modelo_id`/`usuario_id` (`sql/20_claves/06_transparencia_reputacion.sql:90,95`). Hoy
  nadie cambia esos UUID; si algún día se hace, fallará. Dejarlo dicho en la restricción.

## No cubierto (3.ª pasada)
- Muerte real del proceso entre envío y marca (ver §3.2); `DespachoDeLaCola` encendido con Spring + ShedLock reales;
  la validación de arranque se leyó y la cubre `CU83DespachoDeLaColaTest`, no la ejercité aparte.

---

# Cuarta pasada — ejec9 @ `3c74ee5c` (código `c10d8cde`, desde `fd5b6edc`)

> **VEREDICTO 4.ª PASADA: APROBADO, sin observaciones abiertas.** R9-10, R9-11 y R9-12 cerrados.

| Ítem | Veredicto | Evidencia |
|---|---|---|
| R9-10 ¿el log o la métrica filtran datos personales? | **PASS** — no | lectura (abajo) |
| R9-10 la métrica vale 1 con el veneno | **PASS** — `CU83VenenoRolRealTest` 6/6 (aserción `envios_atascados == 1.0`) | `r9d-regresion.txt` |
| R9-11 contrato del puerto | **PASS** — documentado en `AdaptadorMensajeria` (TIEMPO_AGOTADO = desconocido; el adaptador real debe mandar la clave y solo se integra un proveedor que deduplique) | lectura |
| R9-12 ¿el test falla si alguien cambia un id? | **PASS** — mutación: sin el trigger, rojo | `r9d-mutacion-r9-12.txt` |
| `ci_pasos.sh` | **PASS** — `FALLOS: ninguno`, 15/15 | `r9d-ci-pasos.txt` |
| Regresión notificaciones + transparencia `--rerun-tasks` | **PASS** — 299 tests, 0 fallos | `r9d-regresion.txt` |

**R9-10, datos personales.** `DespachoDeLaCola` registra el gauge `aportaya.notificaciones.envios_atascados` con un
`AtomicInteger` (un número, sin etiquetas) y emite `LOG.error("CU-83: {} envio(s) atascados …", ahora)` con **solo el
conteo**; el `LOG.warn` del fallo de conteo pasa la excepción de la consulta `contarAtascados`, que es un
`SELECT count` sin parámetros de persona. `contarAtascados` (`EnvioRepositorio`) no lee `destinatario` ni contenido.
Nada de destinatario, contenido, `usuario_id` ni clave en log o métrica (regla 90.2.1).

**R9-12, mutación** (`r9d-mutacion-r9-12.txt`):
```text
--- 1) sql sin cambios                                   EXIT=0
--- 2) MUTACIÓN: se comenta CREATE TRIGGER tg_puntaje_historia_inmutable en sql/40_reglas/restricciones.sql
EXIT=1
motivo del rojo con la mutación: java.lang.AssertionError: Expecting actual: "" to contain: "R-REP-02"
--- 3) restaurado: 0 cambios                             EXIT=0
```
Sin el disparador, la base acepta el cambio de id del modelo (la cascada reescribe `modelo_id` de la historia) y el
test lo detecta. El test cubre `modelo_scoring.id`; el caso `usuario.id` lo frena el mismo disparador pero no tiene
test propio (no cubierto, sin impacto: ningún código cambia ids).

## No cubierto (4.ª pasada)
- La alerta sobre la métrica en el monitoreo real (no existe en el repo una regla de alerta que la consuma).
