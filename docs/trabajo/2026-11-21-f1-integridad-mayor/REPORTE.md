> **AVANCE: 15 / 16 — 93,8 %.** (con H1.S4.M3 de la sesión 2026-12-08; cierre de sueltos 2026-12-08; `python3 .claude/hooks/plan_status.py --path docs/trabajo/2026-11-21-f1-integridad-mayor/PLAN.md`)

# Reporte — F1.S1: el mayor y los importes, garantizados por la base

> Nada en rojo. La integración Java contra la base no se corrió en la sesión de H1.S4.M3 (sin Docker).

- Fecha: 2026-11-21 · Plan: [PLAN.md](./PLAN.md) · Rama: `correcciones/f1-integridad-mayor-2026-11-21` (base `origin/dev` 850e0f51)
- PR: https://github.com/PabloArauzCaballero/PasanakuBackend/pull/411 (hacia `dev`, sin mergear)
- Peldaño de evidencia alcanzado:
  - Esquema (M1, M3): `TESTED` contra PostgreSQL 16 real con el rol de la aplicación (`SET ROLE svc_*`), en
    tres niveles, con regresión del esquema en verde. **No** `VERIFIED`: el camino de punta a punta por la API
    no se ejercitó, y las pruebas de integración Java (Testcontainers) no corren sin Docker.
  - M2 y M4a: `TESTED` (ya resueltos en `dev`, demostrado con guion y control negativo).
- Hallazgos de origen: L5 `TYA-DINERO-001` (S1, reproducido acá en `dev` y cerrado en la base), L1
  `ANF-DINERO-001` (S1, parte base), L1 `ANF-DINERO-004` (S2).

## Cierre 2026-12-08 (rama `claude/impl2-mayor-integridad-20261208`)

- **H1.S4.M3 — HECHO.** `CHECK >= 0` en 8 importes de `grupos` desde el modelo (`docs/entidades/02_grupos_turnos.puml` + `CK_AMPLIADOS` en `scripts/modelo.py` → `sql/`), rehecho de lo útil del PR rechazado #770 **sin** tocar `CanalPago` ni `ck_pago_canal` (sigue con los 7 canales). Evidencia: `evidencia/M6-importes-grupos.txt` — `-0.01` rechazado `23514` con `svc_grupos` en `periodo` (2) y `turno`; en las 5 columnas de tablas sin filas (`traspaso_cupo`, `postulacion_emparejamiento`, `propuesta_grupo`) se probó una copia con los CHECK (la tabla real no se ejercitó); `0.00` y `0.01` aceptados; re-aplicado sobre una base de `origin/dev` (0 → CHECK presentes, 3 corridas `exit=0`); regresión: humo `OK=165 FALLA=0`, verificaciones 0 filas. Peldaño `TESTED` (esquema, PostgreSQL 16 local). Falta la deriva contra el ORM y la integración Java.
- **H1.S4.M2 — DESCARTADO**: superada por F1.L1.M01. `./gradlew :servicios:aportes:webTest --tests '*PagosControllerWebTest'` → `BUILD SUCCESSFUL`, 13 tests, 0 fallos (`evidencia/M6b-webtest-pagos.txt`): `-50.00` → 400 en `monto`; `0.00` → 422 `AP-CU19-02`. Superada; confirmar con Pablo (el CA decía 422, el contrato responde 400 en el borde).
- **H1.S5.M2 — DESCARTADO**: superada (`evidencia/M7-idempotencia-seis-tablas.txt`): 5 de 6 tablas tienen columna + `UNIQUE` nombrado; `retencion_saldo` usa `RegistroDeIdempotencia`. Ojo: las columnas son anulables y `abono_recuperacion`/`deduccion_entrega` no tienen escritor Java; confirmar con Pablo.
- Operaciones de dinero sin asiento: plan nuevo [`2026-12-08-mayor-otras-operaciones`](../2026-12-08-mayor-otras-operaciones/REPORTE.md).
- Entorno: sin Docker; la base fue un PostgreSQL 16 local desechable (puerto 5433, ya apagado al cerrar).

## Completado

| ID | Qué se logró (observable) | Comando de verificación | Resultado |
|---|---|---|---|
| H1.S1.M1 | Reproducción en `origin/dev` de los 5 casos de TYA-DINERO-001 más uno nuevo (`SET CONSTRAINTS ALL IMMEDIATE` + línea descuadrante) | `psql -f evidencia/repro_tya_dinero_001.sql` y `repro_set_constraints.sql` | Entran 5 asientos anómalos — `evidencia/M0a-*.txt` |
| H1.S1.M2 | Línea base de regresión del esquema en `dev` | `evidencia/regresion.sh reg_base` | humo `OK=165 FALLA=0`, verificaciones 0 filas — `evidencia/M0b-linea-base.txt` |
| H1.S2.M1 | La base rechaza una línea del mayor negativa, con dos lados o en cero (R-AUD-13, `ck_movimiento_contable_un_lado`) | `psql -f evidencia/repro_tya_dinero_001.sql` como `svc_nucleo_financiero` | PASS: `23514 ck_movimiento_contable_un_lado` — `evidencia/M1-mayor-despues.txt` |
| H1.S2.M2 | Una línea solo entra a un asiento en firme creado en la misma transacción (R-AUD-14); los savepoints siguen funcionando | ídem + `verificar_mayor_valido.sql` | PASS: línea y par tardíos → `R-AUD-14`; asiento, contra-asiento y savepoint aceptados |
| H1.S2.M3 | Asiento en firme sin líneas → rechazado; el cuadre se revalida desde cada línea | ídem + `repro_set_constraints.sql` | PASS: `R-AUD-05 ... 0 lineas` y `R-AUD-05 descuadrado (debe=1099.00, haber=100.00)` |
| H1.S2.M4 | `verificaciones.sql` encuentra los asientos anómalos que hayan entrado antes | `psql -f sql/50_verificacion/verificaciones.sql` | PASS: 5 filas sobre la base de `dev` con las anomalías; 0 sobre el esquema nuevo — `evidencia/M1d-verificaciones.txt` |
| H1.S3.M1 | `UPDATE` y `DELETE` dan `permission denied` en las 97 tablas append-only (47 + 50 particiones) con cada rol de aplicación que escribe en ellas | `psql -f evidencia/verificar_append_only.sql` | PASS: 1650 intentos, 0 permitidos; control negativo (un `GRANT UPDATE` a propósito) detectado — `evidencia/M2-*.txt` |
| H1.S3.M2 | Las 6 categorías de la regla 91.1.3 están selladas | mismo guion | PASS: 6/6 |
| H1.S4.M1 | Importes de aporte, pago, reembolso y disputa nunca negativos (9 columnas), también al re-aplicar sobre una base existente | `psql -f evidencia/verificar_importes.sql` como `svc_aportes` | Antes 18/29 (11 negativos aceptados); después 29/29 — `evidencia/M3-importes-*.txt` |
| H1.S5.M1 | Las 33 columnas `clave_idempotencia` tienen índice `UNIQUE` nombrado; la clave repetida se rechaza con `23505` por ese índice | `psql -f evidencia/verificar_idempotencia.sql` | PASS: 0 sin `UNIQUE`; 10/10 tablas ejercitadas rechazadas — `evidencia/M4a-idempotencia.txt` |
| H1.S6.M1 | Sin deriva modelo → `sql/` → base; regeneración idempotente | `python3 -I evidencia/verificar_deriva.py` + `generar_ddl.py` dos veces | PASS: 0 problemas en 7 tablas; control negativo con 3 defectos sembrados detectado; segunda corrida sin diff — `evidencia/M5a-deriva.txt` |
| H1.S6.M2 | Regresión del esquema completo | `evidencia/regresion.sh reg_final` | PASS: humo idéntico a `dev` (`OK=165 FALLA=0`), semillas dev cargan, verificaciones 0 filas — `evidencia/M5b-regresion.txt` |
| H1.S6.M3 | Las suites `test` de `nucleo-financiero` y `aportes` siguen en verde, con jOOQ regenerado desde la base nueva | `./gradlew :servicios:nucleo-financiero:test` y `:servicios:aportes:test` (`--max-workers=1`) | PASS: `BUILD SUCCESSFUL`, 94/94 y 53/53, 0 fallos, 0 saltadas — `evidencia/M5c-*.txt` |

## A medias

### H1.S4.M2 — Respuesta 422 de la API ante un reembolso negativo
- Qué anda: la base rechaza el reembolso negativo (`ck_reembolso_monto`, demostrado con `svc_aportes`).
- Qué no anda: la API no se probó; un monto negativo que pase el contrato llegaría a la base y el error
  `23514` no está mapeado a 422 (no se verificó qué devuelve hoy).
- Qué falta exactamente: el esquema `Importe` en el OpenAPI de `aportes`/`nucleo-financiero`, el tipo
  `Importe` en `comun-dominio` y la prueba web de `PagosController` con monto negativo → 400/422. Es
  F1.L1.M01 partes (1) y (2), del carril L1 (`servicios/aportes`, fuera del alcance de archivos de esta sesión).
- Dónde quedó: no se tocó código Java. La parte base está en esta rama.

### H1.S5.M2 — `clave_idempotencia` en las tablas de dinero que no la tienen, y captura como 200 con el mismo `id`
- Qué anda: toda tabla que ya tiene la columna tiene su `UNIQUE` y rechaza el duplicado (M4a).
- Qué no anda: `aportes.reembolso`, `garantia.movimiento_fondo`, `garantia.abono_recuperacion`,
  `nucleo_financiero.retencion_saldo`, `tarifas.devengo`/`devolucion_comision` y `entregas.deduccion_entrega`
  no tienen la columna; la violación de unicidad no se captura como respuesta idempotente en los casos de uso.
- Qué falta exactamente: agregar la columna `NOT NULL` con su `UNIQUE` nombrado exige que el caso de uso la
  reciba (hoy `PagosController` descarta el `Idempotency-Key`): cambio de contrato y de caso de uso por
  servicio. Está asignado en los anexos: F1.L1.M09 (reembolso, depende de F1.L1.M08), F1.L5.M07 y F1.L2.M11
  (garantía, depende de F2). Agregar solo la columna desde acá rompería los `INSERT` de jOOQ o quedaría
  anulable y sin efecto.
- Dónde quedó: sin cambios para esta parte.


## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| Pruebas de integración Java contra la base (Testcontainers) de `nucleo-financiero` y `aportes` | TODO — `NO COMPROBADO — requiere Docker (máquina de Pablo)` | Correr en la máquina de Pablo, con Docker activo y en esta rama: `./gradlew :servicios:nucleo-financiero:integrationTest :servicios:aportes:integrationTest --max-workers=1`. Las más sensibles al cambio: `CU24Test`, `CU24RechazosTest`, `CU24MonedaTest`, `CU10RechazosTest`, `CU12RechazosTest`, `CU51Test`, `AppendOnlyTest`, `CU19Test`, `CU19RechazosTest`, `CU21Test` y, en `erp`, `CU100Test` (inserta en el mayor) |
| Prueba de integración Java que reproduzca TYA-DINERO-001 con el rol `svc_nucleo_financiero` (F1.L5.M06 DoD) | TODO | Se escribe en `servicios/nucleo-financiero/src/test` (carril L1/L5) sobre `BaseDeCU24.rechazaLaBase`; hoy cubierto con `psql` |

## Evidencia

Todo en [`evidencia/`](./evidencia/). Base: PostgreSQL 16 local (puerto 5433), esquema aplicado con
`sql/aplicar.sql`, semillas `60_semillas/sembrar.sql` y `61_dev/sembrar_dev.sql`. Datos sintéticos (UUID fijos
`00000000-…-a1` y similares); ningún dato de personas.

```text
$ psql -f evidencia/repro_tya_dinero_001.sql   # origin/dev
 00000000-0000-0000-0000-0000000000a1 | CONFIRMADO |      5 | 180.00 | 130.00
 00000000-0000-0000-0000-0000000000a2 | CONFIRMADO |      2 | -10.00 | -10.00
 00000000-0000-0000-0000-0000000000a3 | CONFIRMADO |      1 |  20.00 |  20.00
 00000000-0000-0000-0000-0000000000a4 | CONFIRMADO |      0 |      0 |      0

$ psql -f evidencia/repro_tya_dinero_001.sql   # esquema de la rama
ERROR:  R-AUD-14: el asiento 00000000-0000-0000-0000-0000000000a1 ya esta en firme; una linea nueva no entra (corrija con un contra-asiento)
ERROR:  R-AUD-14: el asiento 00000000-0000-0000-0000-0000000000a1 ya esta en firme; una linea nueva no entra (corrija con un contra-asiento)
ERROR:  new row for relation "movimiento_contable" violates check constraint "ck_movimiento_contable_un_lado"
ERROR:  new row for relation "movimiento_contable" violates check constraint "ck_movimiento_contable_un_lado"
ERROR:  R-AUD-05: asiento 00000000-0000-0000-0000-0000000000a4 en firme con 0 lineas; necesita al menos dos
 00000000-0000-0000-0000-0000000000a1 | CONFIRMADO |      2 | 100.00 | 100.00

$ psql -f evidencia/repro_set_constraints.sql   # esquema de la rama
ERROR:  R-AUD-05: asiento 00000000-0000-0000-0000-0000000000b1 descuadrado (debe=1099.00, haber=100.00)

$ psql -f evidencia/verificar_append_only.sql
 permission denied | DELETE |      825 |     97
 permission denied | UPDATE |      825 |     97
--- combinaciones PERMITIDAS (esperado: 0 filas)
(0 rows)

$ psql -f evidencia/verificar_importes.sql   # antes / después
   18 |   11
   29 |    0

$ psql -f evidencia/verificar_idempotencia.sql
 columnas_sin_unique = 0 ; 10 tablas → RECHAZADO 23505 <índice de la clave>

$ python3 -I evidencia/verificar_deriva.py
deriva: 0 problema(s)   (control negativo: 3 problema(s), exit=1)

$ evidencia/regresion.sh reg_final
humo: OK=165 FALLA=0 ERROR=1   (el ERROR es el rechazo esperado de R-BIL-01, igual que en dev)
verificaciones: lineas_no_vacias=0
```

```text
$ ./gradlew :servicios:nucleo-financiero:test --console=plain --max-workers=1 -Dorg.gradle.parallel=false
> Task :servicios:nucleo-financiero:compileJava        (generateJooq introspecta la base con el esquema nuevo)
> Task :servicios:nucleo-financiero:test
BUILD SUCCESSFUL in 2m 51s
nucleo-financiero: clases=19 tests=94 failures=0 errors=0 skipped=0

$ ./gradlew :servicios:aportes:test --console=plain --max-workers=1 -Dorg.gradle.parallel=false
BUILD SUCCESSFUL in 24s
aportes: clases=11 tests=53 failures=0 errors=0 skipped=0
```
Las dos primeras corridas de `nucleo-financiero` fallaron en `:buildSrc:compilePluginsBlocks` por `429 Too Many
Requests` de Maven Central (clasificación `EXTERNAL`); la tercera, con `--max-workers=1`, resolvió y pasó. El
corredor `test` excluye por diseño (`buildSrc/.../aportaya.base.gradle.kts`) `CU*Test`, `*RepositorioTest`,
`AppendOnlyTest`, `Libro*Test` y demás que necesitan Testcontainers: esas corren en `integrationTest`.

Como sustituto parcial (no reemplaza correrlas), se reprodujeron en `psql` los dos escenarios de rechazo de las
pruebas de integración que más dependen del orden de los triggers diferidos, para confirmar que el primer error
al `COMMIT` sigue siendo el que esperan (`evidencia/M5c-mensajes-pruebas-java.txt`):

```text
$ psql -d reg_final -f evidencia/verificar_mensajes_pruebas_java.sql
ERROR:  R-AUD-12: el asiento 00000000-0000-0000-0000-0000000000e1 mezcla 2 monedas          <- CU24MonedaTest espera "R-AUD-12"
ERROR:  R-AUD-05: asiento 00000000-0000-0000-0000-0000000000e2 en firme con 1 lineas; necesita al menos dos   <- CU10/CU12/CU24RechazosTest esperan "R-AUD-05"
```
El texto del segundo cambió (antes decía «descuadrado»); las pruebas solo verifican que contenga `R-AUD-05`.

### Regla 91.6 (cambio que toca importes)
1. **Asientos generados:** este cambio no genera asientos; restringe los que se pueden escribir. Asiento y
   contra-asiento sintéticos aceptados: `c1` (debe 100.00 / haber 100.00, `CONFIRMADO`) y `c2` (debe 100.00 /
   haber 100.00, `REVERSADO` → `c1`) — `evidencia/M1-mayor-despues.txt`.
2. **Idempotencia:** el segundo `INSERT` con la misma clave se rechaza con `23505` en 10 tablas de dinero
   (M4a). El reintento del propio esquema: `aplicar.sql` re-aplicado sobre una base existente con datos dev
   termina `exit=0` (`evidencia/M3-importes-despues.txt`) y la regeneración no deja diff.
3. **Cuadre:** consulta nueva de `verificaciones.sql` (asientos en firme con < 2 líneas, descuadrados o con
   líneas inválidas): 0 filas sobre el esquema nuevo, 5 sobre `dev` con las anomalías.
4. **Reversa:** el contra-asiento `REVERSADO` de `c1` se acepta; corregir con una línea más se rechaza con R-AUD-14.
5. **Redondeo:** no aplica; no se calcula ni se divide ningún importe.

## No cubierto
- **Integración Java contra la base** (Testcontainers): `CU24*`, `CU10/12/14/51*`, `AppendOnlyTest`,
  `CU19*`, `CU21*` y demás que usan `BaseDePrueba`. Se revisó por lectura que los fixtures insertan cabecera y
  líneas en la misma transacción y que `Partida` ya exige lo mismo que R-AUD-13, pero **no se ejecutó**.
- **La API**: ningún endpoint se ejercitó; no se sabe qué código HTTP devuelve hoy una violación de estos
  `CHECK` (probablemente 500 si no está mapeada).
- `entregas.fondeo_entrega` y `erp.pago_a_proveedor`: el `UNIQUE` existe pero no hay filas con clave en las
  semillas, así que el duplicado no se ejercitó.
- Asientos en estado `BORRADOR`: R-AUD-14 no les impide recibir líneas en otra transacción (el CA habla de
  asientos confirmados). Como un `BORRADOR` no puede pasar a `CONFIRMADO` (append-only), esas líneas igual
  mueven `cuenta_contable.saldo` vía `tg_movimiento_contable_sincroniza_saldo`. Ver riesgos.
- Sin Docker no se corrió `./gradlew bd:humo` (usa el contenedor); se corrió el mismo `prueba_humo.sql` con
  `psql` sobre una base desechable.

## Desvíos del plan
- **Un PR para F1.S1.M1–M4 en vez de uno por microtarea**: esta sesión tiene una sola rama autorizada. Las
  microtareas comparten causa (la base no garantizaba el mayor) y van en commits separados, uno por microtarea.
- **M1**: además del alcance del anexo, se cerró una variante nueva no reportada por la auditoría
  (`SET CONSTRAINTS ALL IMMEDIATE` dentro de la misma transacción), reproducida en `dev`.
- **M1**: el anexo L5 proponía rechazar «líneas de asientos no creados en la misma transacción»; se
  implementó con el `xmin` del encabezado y `pg_xact_status`. La primera versión rechazaba líneas legítimas
  insertadas tras un `SAVEPOINT` (el xid de una subtransacción es mayor que el de la principal); se detectó con
  `verificar_mayor_valido.sql` y se corrigió antes del commit.
- **M3**: los `CHECK` se registran también en `CK_AMPLIADOS` (`scripts/modelo.py`): sin eso, `CREATE TABLE IF
  NOT EXISTS` no los lleva a una base ya aplicada como TEST. El comentario que emite el generador dice «CHECK
  ampliado» aunque estos son nuevos; se dejó así para no tocar el generador.
- **M3**: no se agregó `moneda` a `reembolso` ni a `disputa_pago` (lo pide el plan maestro: «con su moneda al
  lado»): es F1.L1.M12 del carril L1 y exige cambiar el caso de uso que inserta.

## Riesgos residuales y deuda
- **Datos previos en TEST**: si TEST ya tiene una línea negativa o de dos lados, o un importe negativo en las 9
  columnas, `aplicar.sql` fallará al re-aplicar en el `ADD CONSTRAINT` correspondiente (los `CHECK` se validan
  sobre las filas existentes). Antes de desplegar: correr `sql/50_verificacion/verificaciones.sql` y estas
  consultas sobre TEST. Las filas del mayor no se pueden borrar (append-only): la salida sería un contra-asiento
  y, para la fila inválida en sí, una decisión de Pablo (ver ambigüedades).
- **`BORRADOR`**: ver «No cubierto». Ningún caso de uso de `src/main` crea asientos `BORRADOR` (solo
  `CierreDiarioRepositorio` los consulta y los fixtures de prueba los crean).
- R-AUD-14 depende de `pg_current_xact_id()` y `pg_xact_status()` (PostgreSQL ≥ 13). El proyecto exige 15+.
- `aportes.movimiento_bancario.monto` sigue sin `CHECK` (no hay columna de sentido).
- Importes de billetera (`orden_recarga.monto_acreditado`, `costo_proveedor`, `orden_retiro.monto_neto`,
  `costo_retiro`, `reverso_transaccion.monto_reversado`, `bloqueo_saldo.monto_bloqueado`) y de garantía siguen
  sin `CHECK >= 0`: fuera del alcance de F1.S1.M3 (garantía es F1.L2.M11).

## Decisiones y ambigüedades
- `DECISION_REQUIRED` — Qué hacer si TEST ya tiene filas que violan los `CHECK` nuevos del mayor
  (`movimiento_contable` es append-only: no se pueden corregir ni borrar). Opciones técnicas: reconstruir TEST
  (P-14: no hay dinero real) o crear la restricción `NOT VALID`. A confirmar con Pablo antes del despliegue.
- Ambigüedad — `aportes.movimiento_bancario.monto`: ¿un débito del extracto viene con signo? Supuesto: sin
  `CHECK`. Confirmar con quien diseñe la conciliación (carril L1).
- Ambigüedad — F1.L5.M07 propone `UNIQUE (origen_tipo, origen_id)` en `asiento_contable`, pero el flujo de
  corrección (`AsientoRepositorio.originalSinReversar`) admite varios asientos `CONFIRMADO` del mismo origen
  (original y reemplazo). No se agregó; se anota para el carril L5.
- Decisión técnica — `orden_cobro.monto_exacto` y los importes de `obligacion_aporte` con `>= 0` (no `> 0`):
  la regla 91.2.2 exige «nunca negativo»; si una orden de cobro de 0 debe prohibirse es una decisión del flujo
  de cobro (F3), no se tomó acá. `reembolso.monto > 0` sigue al anexo F1.L1.M01.
- Pruebas con el rol de la aplicación: `SET ROLE svc_<servicio>` desde el superusuario local. Los privilegios
  efectivos son los de ese rol, que es con el que conecta cada servicio (`application.yml`).

## Fuera de alcance encontrado (anotado, no arreglado)
- `sql/README.md` dice «Disparadores 18 + 19 de sellado append-only»: hoy son 97 tablas selladas (47 + 50
  particiones). Documento desactualizado.
- Las tablas append-only que piden otros anexos (`deduccion_entrega`, `fondeo_entrega`, `historial_estado_grupo`,
  hechos de `aportes`, bitácoras de identidad/cumplimiento) siguen fuera de la lista: F4.L2.M09, L3, F1.L1.M08,
  F1.L4.M24.

## Procesos al cerrar
PostgreSQL local apagado con `pg_ctl stop` (ver la salida al final de la sesión). Gradle: el daemon queda vivo (es el comportamiento normal de `./gradlew`); se detiene con `./gradlew --stop`.

## Candado `blocker_gate` al cerrar
Al cerrar el turno, `blocker_gate.py` señaló 9 microtareas en `BLOQUEADO`/`EN CURSO` de planes **viejos** y ajenos
a este carril (2026-10-03, 10-14, 10-16, 10-27, 10-28 y 10-30). Este plan no tiene ninguna en esos estados.
Pablo ya decidió qué hacer con esas 9 (DECISIONES.md, P-20): marcarlas `DESCARTADO` con el motivo «reemplazadas
por el plan de correcciones del 2026-11-21», en su propio PR. Es la microtarea **F0.M1** de otra sesión. No se
tocaron desde acá, porque están fuera del alcance de archivos de este carril (regla 00 §3).
Resuelto en `dev` con el PR #401 (F0.M1); la rama ya incorpora `origin/dev` fd441fbe.

## CI del PR #411 (primera corrida en rojo)
La rama se actualizó con `origin/dev` por merge (sin force-push). Causa de cada falla, verificada contra el log o
reproducida localmente:

| Job | Causa | Corrección | Verificación local |
|---|---|---|---|
| «La boveda y el esquema no divergen» y «Bóveda, seguridad, carriles y despliegue» | `verificar_boveda`: R-AUD-13 y R-AUD-14 no estaban citadas por ningún caso de uso, y 3 planes decían «175 restricciones» (son 177). `verificar_seguridad`: `docs/Seguridad.md` decía 175. **Causa: este PR.** | CU-24 cita R-AUD-13/14 en su flujo y en su lista de restricciones; las cifras pasan a 177 | `evidencia/CI-verificadores.txt`: los 6 verificadores con `exit=0` y `generar_ddl` + `generar_semillas` sin diff |
| (sin job propio) `erroresCatalogo` | `generar_errores.py` asigna la regla a la última línea de comentario que **empieza** con `R-…`: mis comentarios mapeaban `ck_movimiento_contable_un_lado` a R-AUD-05 y dejaban los triggers nuevos sin regla. **Causa: este PR**; el CI no lo marcaba en rojo. | Comentarios reordenados en `docs/Restricciones.md`; solo cambian comentarios del SQL | `un_lado=R-AUD-13`, `asiento_abierto=R-AUD-14`, `cuadra=R-AUD-14`. Re-verificado el esquema (`evidencia/CI-reverificacion.txt`): humo idéntico, 6 rechazos, 3 caminos legítimos, importes 29/0 |
| «Formato, reglas propias y compilacion» | `spotlessCheck` falla en **10 archivos Java de 7 módulos** que este PR no toca (`comun-datos`, `comun-dominio`, `comun-web`, `aportes`, `entregas`, `identidad`, `nucleo-financiero`), introducidos en `dev` el 2026-11-01 (07956b99, 69b265e9). **Anterior a este PR**: falla igual en cualquier PR hacia `dev`; el CI de push a `dev` no corre este job. | **No se corrigió desde acá.** Esos módulos son los que editan en paralelo los carriles L1, L2 y L4: reformatearlos rompe la regla de lotes disjuntos (70.4.9) y el alcance (00 §3). Necesita un PR propio, que corra `./gradlew spotlessApply` una sola vez y en coordinación con los carriles. | `./gradlew spotlessCheck --continue` reproduce los 10 archivos |

### Segunda corrida del CI: `verificar_criterios.py`
Después de que CU-24 citara R-AUD-13/14, `verificar_criterios.py` exigió una prueba de rechazo por cada una
en `servicios/nucleo-financiero` (**causa: este PR**). Agregué `CU24MayorInviolableTest.java`, en un archivo
nuevo para no tocar `CU24RechazosTest`. Tiene 6 pruebas: línea negativa, línea de dos lados, línea y par tardíos,
adelanto con `SET CONSTRAINTS`, asiento sin líneas y, como camino legítimo, líneas tras un `SAVEPOINT`. Es la prueba
de integración Java que figuraba en PENDIENTE.
Peldaño: `RUNS`. Compila y respeta el formato; `verificar_criterios.py` queda sin divergencias
(`evidencia/CI-prueba-java-mayor.txt`). **No se ejecutó**: corre en `integrationTest` con Testcontainers y
necesita Docker (máquina de Pablo). Los mismos escenarios están demostrados con `psql` en `evidencia/M1-*.txt`.

## Cierre de sueltos 2026-12-08
Estados del PLAN actualizados con evidencia en `evidencia/` (triage contra `origin/dev` ef4874cc8; PostgreSQL 16 local, Flutter 3.44.8, doble de lo externo declarado en cada fila).

### No cubierto (consolidado)
Captura de idempotencia de `movimiento_fondo` y `devolucion_comision` (tests exigen Docker, no corridos); `abono_recuperacion` y `deduccion_entrega` sin escritor en el código; H1.S4.M2 pedía 422 y hoy el negativo es 400 (decisión de F1.L1.M01: confirmar con Pablo).
