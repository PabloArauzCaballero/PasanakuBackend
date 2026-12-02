# Informe de revisión — `claude/mvp-ejec9-grant-delete` (B-08, cabeza `711afde2`) vs `origin/dev`

> **VEREDICTO GLOBAL: CAMBIOS REQUERIDOS.** 0 Bloqueante · 2 Alta · 2 Media · 2 Baja.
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
