# Plan — B-08: DELETE legítimo sin GRANT en los roles `svc_*`

- Fecha: 2026-12-02 · Repos afectados: PasanakuBackend · Rama: `claude/mvp-ejec9-grant-delete` (base `dev` da44e755)
- Predecesores: `claude/mvp-ejec2-seguridad-rls` (`evidencia/b04-delete-sin-grant.txt`),
  `claude/mvp-ejec6-rls-otros-servicios` (`evidencia/grant-delete-faltante.txt`).
- Resultado observable: con el rol real del servicio (`SET LOCAL ROLE svc_*`), los casos de uso que borran
  filas de tablas **no** append-only dejan de morir con `42501`; los que borrarían un registro que la ley obliga a
  conservar siguen rechazados por la base y quedan registrados para rediseño.
- Kill-test: `BEGIN; SET LOCAL ROLE svc_notificaciones; DELETE FROM notificaciones.cola_envio WHERE false;` sigue
  dando `permission denied` después de aplicar `sql/aplicar.sql` regenerado.

## Alcance
- IN: sección de permisos de `scripts/generar_ddl.py` (`escribir_permisos_finales` y una constante a su lado);
  `sql/00_base/03_permisos.sql` regenerado; tests de integración NUEVOS con rol real en notificaciones, identidad,
  transparencia y cumplimiento; este directorio.
- OUT: lógica de producto de los servicios (otras sesiones tienen ramas abiertas), `apps/**`, columnas/tablas en
  `generar_ddl.py`, `scripts/modelo.py`, `verificar_seguridad.py`.
- Ambigüedades registradas:
  1. `cumplimiento.beneficiario_final` (CU-03): ¿se puede borrar la declaración anterior? Supuesto: **NO** —
     R-AUD-08 (`docs/Restricciones.md:81`, Ley 393, 10 años) prohíbe depurar antes de la fecha de conservación, y
     la declaración de beneficiario final es documentación de debida diligencia. Rediseño con vigencia.
     Confirmar con Pablo / oficial de cumplimiento (`DECISION_REQUIRED`).
  2. `identidad.rol_permiso` (CU-135): ejec2 lo dejó `DECISION_REQUIRED` (DELETE o vigencia). Supuesto: es tabla
     de enlace sin datos propios; el rastro del cambio vive en la solicitud a cuatro ojos y en la bitácora →
     GRANT DELETE. Confirmar con Pablo.
  3. `identidad.factor_mfa` (CU-04): el DELETE de `FactorTotpRepositorio.java:60` lo elimina ejec2 (H2.S1.M5,
     UPDATE de la fila pendiente). Supuesto: mínimo privilegio, **sin** GRANT; queda roto en `dev` hasta el merge
     de ejec2.

## Criterio de decisión por tabla
| Clase | Ejemplo | Decisión |
|---|---|---|
| Append-only (`modelo.APPEND_ONLY`) o auditoría (91.1.3) | asiento, bitácora | NUNCA DELETE; rediseño |
| Documento con obligación de conservación (R-AUD-08) | declaraciones KYC | NUNCA DELETE; rediseño con vigencia |
| Cola técnica | `cola_envio` | GRANT DELETE (el rastro queda en `envio_notificacion`/`cola_muerta`) |
| Tabla de enlace sin datos propios | `rol_permiso` | GRANT DELETE |
| Proyección recalculable desde un libro append-only | `puntaje_reputacion`, `componente_score` | GRANT DELETE |
| Tabla de seguridad cuyo DELETE ya se elimina por código en otra rama | `factor_mfa` | sin GRANT |

## H1 — Los `svc_*` pueden borrar lo que el código borra legítimamente, y nada más
**CA:** Dado el esquema regenerado, cuando cada caso de uso inventariado corre con su rol real, entonces los de
tablas borrables completan y los de tablas protegidas siguen rechazados con `42501`.
**DoD:** inventario pegado · `generar_ddl.py` exit 0 · aplicar ×2 exit 0 · deriva 0 · tests dirigidos con rol
real antes/después · `verificar_boveda.py` y `verificar_seguridad.py` exit 0.
**Estado:** HECHO (decisiones abiertas en REPORTE.md)

### H1.S1 — Inventario
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Cruzar todo `DELETE`/`deleteFrom` de `servicios/**/src/main` y `plataforma/**` con `has_table_privilege` del `svc_*` dueño | Tabla con cada sitio, privilegio actual y decisión | `python3 evidencia/inventario.py` contra la base local → tabla pegada | HECHO — evidencia/h1s1m1-inventario-antes.txt (8 sitios, 6 tablas) |
| H1.S1.M2 | Cruzar los `ON CONFLICT … DO UPDATE` con UPDATE por columna y APPEND_ONLY | Lista con 0 casos sin privilegio o 0 casos documentados | consulta `has_column_privilege` pegada | HECHO — evidencia/h1s1m2-on-conflict-do-update.txt (8 casos, 0 problemas) |

### H1.S2 — Fuente única de permisos
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | `BORRABLES` en la sección de permisos de `generar_ddl.py` + GRANT DELETE emitido; el generador falla si una tabla borrable es append-only o no existe | `03_permisos.sql` contiene exactamente 4 `GRANT DELETE`; un borrable append-only aborta | `python3 scripts/generar_ddl.py; echo $?` → 0 · `git diff --stat sql` solo `03_permisos.sql` · prueba negativa del guardián | HECHO — evidencia/h1s2m1-generar.txt · h1s2m1-guardian.txt |
| H1.S2.M2 | Aplicar ×2 sobre base existente y sobre base nueva; deriva 0 | Ambas aplicaciones exit 0; regenerar no cambia nada; privilegios esperados | `psql -f sql/aplicar.sql` ×2 · `generar_ddl.py && git status --porcelain sql` vacío · consulta de privilegios | HECHO — evidencia/h1s2m2-aplicar-x2.txt |

### H1.S3 — Tests de integración con rol real (archivos nuevos)
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S3.M1 | notificaciones: CU-83 envía, saca de la cola y no reenvía (rol real) | 1 envío al proveedor en 2 lotes; cola vacía; `ENVIADO` | `gradlew :servicios:notificaciones:test --tests '*RolReal*'` rojo antes / verde después | HECHO — evidencia/h1s3m1-cu83-rol-real.txt (antes 3 rojos 42501, después 4/4) |
| H1.S3.M2 | identidad: CU-135 quitar permisos a un rol (rol real) | el permiso quitado desaparece de `rol_permiso` | `gradlew :servicios:identidad:test --tests '*RolReal*'` rojo/verde | HECHO — evidencia/h1s3m2-cu135-rol-real.txt (antes 2 rojos, después 2/2) |
| H1.S3.M3 | transparencia: CU-71 recalcular el puntaje dos veces (rol real) | 1 puntaje vigente, componentes del último cálculo | `gradlew :servicios:transparencia:test --tests '*RolReal*'` rojo/verde | HECHO — evidencia/h1s3m3-cu71-rol-real.txt (antes 2 rojos: falla hasta el primer cálculo; después 2/2) |
| H1.S3.M4 | cumplimiento: CU-03 re-declarar beneficiarios — la base SIGUE rechazando el borrado (protección R-AUD-08) | `42501` antes y después; la declaración previa sigue en la tabla | `gradlew :servicios:cumplimiento:test --tests '*RolReal*'` verde antes y después | HECHO — evidencia/h1s3m4-cu03-rol-real.txt (protección verde antes y después; CU-03 sigue roto con rol real → DECISION_REQUIRED) |

### H1.S3b — Ampliación pedida por la orquestadora (2026-12-02 00:34/00:43): política de lectura del titular
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S3.M5 | `snapshot_reputacion` en `lectura_por_titular` (`docs/Restricciones.md` R-SEG-03 → `extraer_sql.py`): el titular ve su foto, otro usuario no, y el titular no la escribe | con `svc_transparencia` y sesión PARTICIPANTE: titular 1 fila, otro 0, INSERT del titular rechazado | `gradlew :servicios:transparencia:integrationTest --rerun --tests '*CU71SnapshotTitularRolRealTest'` rojo antes / verde después | HECHO — evidencia/h1s3m5-snapshot-titular-rol-real.txt (antes: titular 0 filas; después 3/3) · h1s3m5-aplicar-deriva-gates.txt |

### H1.S4 — cola_envio: orden envío/commit (96.3.4)
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S4.M1 | Demostrar si el envío ocurre antes del commit y qué pasa si el commit falla | Hallazgo con archivo:línea y reproducción | test/consulta pegada; registro en REPORTE (cambio de lógica fuera de alcance) | HECHO — evidencia/h1s4m1-cola-envio-orden.txt (envío antes del commit: registrado, cambio de lógica fuera de alcance) |

### H1.S5 — Gates
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S5.M1 | Verificadores del repo | exit 0 | `python3 scripts/verificar_boveda.py` · `python3 scripts/verificar_seguridad.py` | HECHO — evidencia/h1s5m1-verificadores.txt (EXIT=0 ambos; 7 avisos preexistentes, iguales en dev) |
| H1.S5.M2 | Regresión de los 4 módulos tocados por tests | suites en verde (o fallos preexistentes clasificados contra `dev`) | `gradlew :servicios:<x>:test` uno por vez | HECHO — evidencia/h1s5m2-regresion.txt (1102 tests, 0 fallos) + re-corrida de transparencia tras ATQ-7 |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Docker Hub limita la descarga (429) para Testcontainers | sin tests de integración | reintento; imagen `postgres:16` ya descargada |
| Otra rama cambia `generar_ddl.py` | conflicto de merge | tocar solo `escribir_permisos_finales` y una constante contigua |
| GRANT DELETE abre borrado de filas ajenas | IDOR a nivel de base | RLS sigue mandando en `puntaje_reputacion`; tablas sin RLS se borran por id/rol del caso de uso (registrado) |

---

## H2 — Correcciones de la revisión REV-9 (rama `claude/mvp-rev9-grant-delete`, `INFORME.md`)
Pedidas por la orquestadora el 2026-12-02 01:24, con el alcance ampliado a la LÓGICA de `servicios/transparencia`
(CU-71) y `servicios/notificaciones` (CU-83). Se reabre la decisión de H1.S2.M1/H1.S3.M3 sobre el puntaje.

**CA:** Dado el esquema y el código corregidos, cuando CU-71 recalcula dos veces con el rol real, entonces queda un
solo puntaje vigente y el anterior se conserva con su `modelo_id` y sus componentes, sin DELETE; y cuando CU-83
despacha un lote con un ítem «veneno», el mensaje bueno sale una sola vez y el veneno termina en cola muerta.
**DoD:** tests con el rol real en rojo antes y en verde después · aplicar ×2 · deriva 0 · verificadores ·
regresión de transparencia y notificaciones con `--rerun-tasks`.
**Estado:** HECHO — `evidencia/h2-gates-regresion.txt` (1.111 tests, 0 fallos) · `evidencia/h2-ci-pasos.txt` (FALLOS: ninguno)

### H2.S1 — R9-01: historizar el puntaje (CU-71)
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Fuente: `usuario_id` de `puntaje_reputacion` pasa de `<<FK, UQ>>` a `<<FK, IDX>>` en el `.puml`; R-REP-02 suma el único parcial nombrado `uq_puntaje_reputacion_vigente … WHERE vigente_hasta IS NULL` y quita el único viejo; `puntaje_reputacion`/`componente_score` salen de BORRABLES | `03_permisos.sql` sin DELETE para ellas; índice parcial presente; el único viejo ausente, también en una base existente | `generar_ddl.py` exit 0 + aplicar ×2 (base existente y nueva) + `\d` del índice | HECHO — evidencia/h2s1m1-aplicar.txt (existente y nueva convergen; deriva 0) |
| H2.S1.M2 | CU-71 cierra la vigencia del anterior con UPDATE e inserta el nuevo; las lecturas del «vigente» filtran `vigente_hasta IS NULL` | recalcular ×2 → 1 vigente + 1 histórico con sus componentes | `CU71RecalcularRolRealTest` (reescrito, R9-05) rojo con el código viejo y el sql nuevo / verde después | HECHO — evidencia/h2s1m2-cu71-historiza.txt (antes 2 rojos 42501, después 3/3) |
| H2.S1.M3 | Tests existentes de CU-71 que contaban «todas las filas del usuario» pasan a contar el vigente; R-REP-02 se prueba contra el índice nuevo | suite de transparencia verde | `gradlew :servicios:transparencia:integrationTest --rerun-tasks` | HECHO — misma evidencia: transparencia test 27 + integrationTest 153, 0 fallos |
| H2.S1.M4 | (pedido de la orquestadora 02:02, para EJEC-11) `ReputacionRepositorio.puntajeDe` devuelve solo el vigente, fijado por un test con dos recálculos | `puntajeDe` tras dos recálculos devuelve el id del segundo | `… --rerun --tests '*CU71RecalcularRolRealTest'` rojo sin el filtro / verde con él | HECHO — evidencia/h2-puntajede-vigente.txt (sin filtro: TooManyRowsException; con filtro 4/4) |

### H2.S2 — R9-02 / B-24 y B-25: despacho de CU-83 sin reenvío infinito
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H2.S2.M1 | Tomar-enviar-marcar: reservar el lote (intentos+1, `bloqueada_hasta`) en una transacción corta; enviar FUERA de la base con `envioId` como clave de idempotencia; marcar cada ítem en su propia transacción; si falla la marca, se libera el ítem sin tocar `envio_notificacion`; al tope de intentos, cola muerta (el estado FALLIDO del envío dentro de un savepoint) | con un ítem veneno: el bueno sale 1 vez, el veneno termina en cola muerta | `CU83VenenoRolRealTest` rojo antes / verde después | HECHO — evidencia/h2s2m1-cu83-veneno.txt (antes: 3 lotes deshechos, 3 reenvíos, veneno sin cola muerta; después 2/2) |
| H2.S2.M2 | B-25: trabajo programado con ShedLock que llama a `ejecutar()` | el bean existe con `@Scheduled` + `@SchedulerLock`, apagado por propiedad | test que arranca el contexto o verificación del bean + grep de llamadores | HECHO — DespachoDeLaCola + CU83DespachoDeLaColaTest 2/2 (misma evidencia) |
| H2.S2.M3 | Tests existentes de CU-83 siguen en verde | suite de notificaciones verde | `gradlew :servicios:notificaciones:integrationTest --rerun-tasks` | HECHO — notificaciones test 27 + integrationTest 84, 0 fallos |

### H2.S3 — Media/Baja
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H2.S3.M1 | R9-03: `NO_BORRABLES` (retención/inmutables) verificado por el mismo guardia | `beneficiario_final`, `snapshot_reputacion`, `factor_mfa`, `puntaje_reputacion`, `componente_score` en BORRABLES abortan | guardia parcheado en memoria → 5 abortos | HECHO — evidencia/h2s3m1-guardia-no-borrables.txt (6/6 abortan + tabla inexistente) |
| H2.S3.M2 | R9-04: `snapshot_reputacion` append-only (sin UPDATE/DELETE para nadie de la app) | sistema y BACKOFFICE con `svc_transparencia` no pueden actualizar una foto | test con rol real rojo antes / verde después | HECHO — evidencia/h2s3m2-snapshot-append-only.txt (antes UPDATE aceptado, después rechazado) |
| H2.S3.M3 | R9-06: evaluar RLS de `rol_permiso` y `cola_envio` | decisión registrada con motivo | REPORTE | HECHO — REPORTE.md, Decisiones punto 5 (sin RLS: no hay datos de personas; acotado por WHERE por id y por el rol del caso de uso) |
| H2.S3.M4 | Corregir las frases falsas del REPORTE (puntaje «recalculable», «el GRANT elimina el bucle») | REPORTE sin esas afirmaciones | grep | HECHO — grep sin coincidencias en afirmaciones de estado (la única es la fila que describe el comando) |

---

## H3 — Segunda vuelta de REV-9 (`claude/mvp-rev9-grant-delete` @ bb45b099): R9-07, R9-08, R9-09
Pedido de la orquestadora del 2026-12-02 02:03.

**CA:** Dado el código y el esquema corregidos, cuando (a) se intenta reescribir un puntaje cerrado o un componente con
el rol real (sistema y soporte), la base lo rechaza; (b) un envío no puede ir a cola muerta, los demás envíos del lote y
las demás particiones siguen y ningún envío sano gasta intentos sin salir; (c) el proveedor es lento y la reserva vence
durante el lote, cada mensaje sale una sola vez.
**DoD:** tests con rol real rojo antes / verde después · aplicar ×2 + deriva · `ci_pasos.sh` «FALLOS: ninguno» ·
regresión con `--rerun-tasks`, módulo por módulo, en serie.
**Estado:** HECHO — evidencia/h3-*.txt

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | R9-08 fuente: `componente_score` a `APPEND_ONLY`; disparador en R-REP-02 que rechaza UPDATE/DELETE de un puntaje cerrado y, en el vigente, todo cambio que no sea fijar `vigente_hasta` | `generar_ddl` exit 0; aplicar ×2; disparador presente | salida pegada | HECHO — evidencia/h3s1-historia-puntaje.txt (aplicar ×2 en dos bases, deriva 0) |
| H3.S1.M2 | R9-08 tests: con `svc_transparencia` en contexto de sistema y de BACKOFFICE, reescribir el puntaje cerrado, el vigente o un `valor_crudo` se rechaza; cerrar la vigencia sigue funcionando; `CU71RechazosTest` ajustado (R-REP-03 por INSERT, HUECO H-3 cerrado) | rojo con el sql anterior / verde | `… --rerun --tests '*CU71*'` | HECHO — evidencia/h3s1-historia-puntaje.txt (antes 2 rojos, después 5/5 + 4/4) |
| H3.S2.M1 | R9-07/R9-09 código: reclamo por envío justo antes de enviar (condicional a la reserva del lote: si otra réplica lo retomó, no se envía), cada envío aislado en su `try` (todas las ramas), cada partición aislada en `DespachoDeLaCola`, tiempo máximo del adaptador, validación al arrancar de reserva ≥ tiempo máximo y lock ≥ 4 × tanda × tiempo máximo | compila | `gradlew :servicios:notificaciones:compileJava` | HECHO — evidencia/h3s2-cu83-aislado-y-reserva.txt |
| H3.S2.M2 | R9-07 test: envío que no entra a cola muerta + sano detrás + otra partición → el sano sale 1 vez y gasta 1 intento, la otra partición sale | rojo con el código anterior / verde | `… --rerun --tests '*CU83VenenoRolRealTest'` | HECHO — ídem (antes el sano 0 veces, después 1) |
| H3.S2.M3 | R9-09 test: proveedor lento con reserva corta y dos despachos solapados → cada mensaje sale una vez; proveedor que excede el tiempo máximo → no aceptado y reprogramado | rojo con el código anterior / verde | ídem | HECHO — ídem (antes 2 envíos de un mensaje, después 1; estable ×3) |
| H3.S3.M1 | Gates: `ci_pasos.sh`, regresión `--rerun-tasks` de transparencia y notificaciones en serie | FALLOS: ninguno · 0 fallos | salidas pegadas | HECHO — evidencia/h3-ci-pasos.txt (FALLOS: ninguno) · h3-gates-regresion.txt (27+156, 27+88, 0 fallos) |

---

## H4 — Observaciones Baja de REV-9 (3.ª pasada, APROBADO): R9-10, R9-11, R9-12
Pedido de la orquestadora del 2026-12-02 02:31.

**CA:** un envío que no logra entrar en cola muerta se ve en una métrica y en el log de error; el requisito de
deduplicación por clave del proveedor real queda escrito en el puerto y registrado como dependencia; la interacción
del disparador de historia con `ON UPDATE CASCADE` queda confirmada, documentada y fijada por test.
**DoD:** tests dirigidos · `ci_pasos.sh` «FALLOS: ninguno» · regresión `--rerun-tasks` en serie.
**Estado:** HECHO — evidencia/h4-*.txt

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H4.S1.M1 | R9-10: `CU83DespacharLote.contarAtascados` (`cola_envio.intentos > envio_notificacion.max_intentos`, contexto de sistema) + gauge `aportaya.notificaciones.envios_atascados` y `LOG.error` en cada vuelta de `DespachoDeLaCola` | con el veneno de R9-07, tras 3 vueltas el gauge vale 1 | `… --rerun --tests '*CU83VenenoRolRealTest'` | HECHO — evidencia/h4-bajas.txt (gauge = 1 con el veneno de R9-07) |
| H4.S1.M2 | R9-11: el puerto `AdaptadorMensajeria` documenta que `TIEMPO_AGOTADO` es «resultado desconocido» y que el adaptador real DEBE pasar la clave al proveedor y el proveedor deduplicar; dependencia registrada en el REPORTE | javadoc + REPORTE | grep | HECHO — evidencia/h4-bajas.txt (javadoc del puerto + REPORTE) |
| H4.S1.M3 | R9-12: confirmar que ningún código cambia ids de `usuario`/`modelo_scoring`/`puntaje_reputacion`; documentarlo en R-REP-02; test: cambiar el id de un modelo con historia se rechaza por R-REP-02 | grep vacío; test verde | `… --rerun --tests '*CU71RechazosTest'` | HECHO — evidencia/h4-bajas.txt (grep vacío; CU71RechazosTest 5/5) |
| H4.S2.M1 | Gates | FALLOS: ninguno · 0 fallos | salidas pegadas | HECHO — evidencia/h4-ci-pasos.txt (FALLOS: ninguno) · h4-gates-regresion.txt (27+157, 27+88) |
