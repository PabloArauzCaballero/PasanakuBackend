VEREDICTO: FAIL — 1 Alta · 1 Media · 4 Baja

# REV-19 · Revisión independiente de EJEC-19 (P-16: abrir el periodo N con cuotas del N-1 impagas)

- Fecha: 2026-12-03 · Revisora: REV-19 (no escribió el código revisado) · Modo nube, sin interacción.
- Revisado: `origin/claude/mvp-ejec19-p16-periodo-con-impagas` @ `edc9cc92e` contra `origin/claude/nice-mayer-29szbv`.
- Rama de esta revisión: `claude/mvp-rev19-p16` (= `edc9cc92e` + este informe + `CU21R19RevisionP16Test`). La rama revisada
  **no se modificó**; no se tocaron `dev`/`test`/`main`/nice-mayer; sin PR.
- Decisión de origen: P-16 (Pablo) «se puede abrir el periodo N con cuotas del N-1 impagas; la cuota impaga pasa a
  EN_MORA y sigue el debido proceso».
- Peldaño que esta revisión le reconoce al trabajo: **TESTED** sobre su fixture; el resultado observable de P-16 **falla
  en el calendario real** (R19-01), así que no hay base para declararlo `VERIFIED` ni `HECHO`.

## Resumen para quien no vio la sesión

La mecánica de la escritura está bien hecha: precondición en el `UPDATE`, todo en la transacción del evento, idempotente
ante reintento, reapertura y aperturas concurrentes, no toca importes ni el mayor, y no sanciona sola. Lo probé con
ejecución propia contra Postgres real, incluido un fallo inyectado después del `UPDATE` y un pago que compite por la
misma cuota. **Pero el disparador está mal ubicado**: con el calendario que genera `grupos` (gracia de 3 días fija), el
periodo N se abre el día siguiente al vencimiento del N-1, cuando la gracia del N-1 todavía no terminó. Resultado: la
cuota impaga **no** pasa a `EN_MORA` al abrir N; pasa recién al abrir N+1 (un periodo tarde) y la del **último periodo
nunca**. Los tests del ejecutor no lo ven porque abren el periodo 2 con el reloj 11 días después de su fecha de inicio.
Además, la mitad «sigue el debido proceso» de P-16 no está conectada (no se abre el expediente CU-25) y está rotulada como
decisión de negocio pendiente cuando CU-25 ya la define.

## Hallazgos

| ID | Sev. | Título |
|---|---|---|
| R19-01 | **Alta** | Con el calendario real, la apertura de N nunca encuentra vencida la cuota del N-1: la mora llega un periodo tarde, y la del último periodo nunca |
| R19-02 | **Media** | La mitad «sigue el debido proceso» de P-16 no está alimentada, y A1 no es una decisión de negocio abierta (CU-25 ya la define) |
| R19-03 | Baja | Deadlock posible entre la mora al abrir (`FOR UPDATE`) y el trabajo de recargos (`KEY SHARE` por la FK); recuperable por reintento |
| R19-04 | Baja | Grupo `CONFORMADO` sin turnos: también recibe mora (grupos abre sus periodos); alcance declarado, depende de REV-8 pregunta 2 |
| R19-05 | Baja | `aportes.cuota_en_mora` sale sin esquema ni pacto del payload (solo una fila en el README) |
| R19-06 | Baja | `POST /aportes/periodos/{id}/obligaciones` genera cuotas de N sin aplicar la mora (declarado en No cubierto) |

### R19-01 · Alta — la mora llega un periodo tarde con el calendario real

**Hecho (lectura, con ruta):**
- `servicios/grupos/.../CreacionRepositorio.java:119` crea todo grupo con `DIAS_GRACIA = 3`.
- `servicios/grupos/.../CalendarioDelGrupoRepositorio.java:42-44`: periodo n → `desde = inicio + (n-1)·p`,
  `limite = inicio + n·p − 1 día`, `finGracia = limite + gracia`. Entonces `fecha_inicio(N) = limite(N-1) + 1`.
- `AperturaDePeriodos` (`CalendarioDelGrupoRepositorio.java:95-101`) abre los `PROGRAMADO` con `fecha_inicio <= hoy`: el
  trabajo diario abre N **el día** `limite(N-1) + 1`.
- `MoraAlAbrirRepositorio.java` exige `fecha_fin_gracia < hoy`. Ese día: `fin_gracia(N-1) = limite(N-1) + 3` y
  `hoy = limite(N-1) + 1` → la condición es falsa para toda gracia ≥ 1.
- El único disparador es el evento `grupos.periodo_abierto` (la reconciliación R8-18 re-emite solo si
  `cuotas_confirmadas` difiere de los cupos, no periódicamente). No hay trabajo diario que pase a `EN_MORA`
  (`generarRecargos` no cambia el estado).

**Ejecución propia (Postgres 16 real, rol `svc_aportes`)** — `CU21R19RevisionP16Test.calendarioRealLaMoraLlegaUnPeriodoTarde`,
calendario MENSUAL desde 2026-06-01 con gracia 3, exactamente como lo escribe `grupos`:
- Apertura del periodo 2 el 2026-07-01 (su `fecha_inicio`): `enMora = 0`, la cuota del 1 sigue `PENDIENTE`, 0 avisos.
- Apertura del periodo 3 el 2026-08-01: recién ahí `enMora = 1`, `EN_MORA`, y el aviso sale con `diasMora = 29`.
- La prueba pasa **afirmando el defecto** (caracterización): evidencia en `evidencia/r19-pruebas-propias.txt`.

**Consecuencias:**
1. P-16 «la cuota impaga pasa a EN_MORA» no ocurre cuando se abre N, que es exactamente lo que P-16 regula.
2. La cuota del **último periodo** nunca pasa a `EN_MORA` (no hay apertura posterior) — por lectura del único disparador.
3. Un grupo SEMANAL con gracia ≥ 7, o cualquiera con gracia ≥ largo del periodo, puede no pasar nunca a mora.
4. El expediente (cuando exista el consumidor) arranca con 29+ días de atraso: el plazo de descargo de CU-25 corre tarde.
5. El REPORTE lo lista como «riesgo residual» de borde («si la gracia vence después de abrir N»), pero es **el camino
   principal** de todo grupo creado por la aplicación; afirmar el comportamiento P-16 como TESTED es sobre-afirmación
   (regla 30): los dirigidos usan `HOY = 2026-07-01` con el periodo 2 iniciado el 2026-06-20 y la gracia del 1 al 06-15.

**Qué haría falta (no se implementó, es de la ejecución):** disparar la misma transición al **vencer la gracia**, no solo
al abrir N — p. ej., un trabajo diario idempotente (ShedLock, como recargos) que llame a `MoraDeCuotasVencidas` por grupo
con `fecha_fin_gracia < hoy`, manteniendo el gancho de la apertura; y reescribir los dirigidos con el calendario que genera
`grupos` (fecha de apertura = `limite(N-1)+1`, gracia 3), más el caso del último periodo.

### R19-02 · Media — el debido proceso de P-16 no está alimentado; A1 está mal rotulado

**Hecho:** el cambio emite `aportes.cuota_en_mora` por outbox, pero no hay consumidor (grep en `servicios/garantia`:
solo `ConsumidorDeAportesAplicadosKafka` y `ConsumidorDeReversosKafka`). El REPORTE declara el consumidor como
`DECISION_REQUIRED` (A1: «¿el expediente se abre solo o lo declara el organizador?»).

**Por qué no es una decisión abierta:** `docs/CasosDeUso/CU-25 Declarar el incumplimiento con descargo y evidencia.md`
§«Actores y disparador» ya dice: *«Actor principal: el sistema, que detecta; quien decide es el grupo o el organizador
según politica_sancion. Disparadores: vencido el plazo de gracia de una obligacion_aporte»*, y el flujo crea el registro
en `PRESUNTO` (no es sanción). El esquema ya admite `origen_deteccion = 'AUTOMATICO_VENCIMIENTO'`
(`sql/10_tablas/08_garantia_incumplimiento/registro_incumplimiento.sql:41`). Y P-16 pide literalmente «sigue el debido
proceso». Con el contrato nombrable (evento + `CU25DeclararIncumplimiento`), la regla 65 exige simular y cerrar, no
estacionarlo como decisión.

**Por qué Media y no Alta:** verifiqué que `EN_MORA` **no ejecuta ninguna sanción sola** (regla 91.4 se cumple por
omisión): no genera recargo nuevo (el trabajo de recargos ya incluía `PENDIENTE`/`PAGADO_PARCIAL`/`EN_MORA`), no cambia
lo que reciben `entregas`/`garantia` (`RecaudoRepositorio` solo excluye `ANULADO`), no toca `grupos.participante.estado`, y en
`nucleo-financiero` solo cambia la presentación de `deudaVigente`/`porAportar`. **Un efecto sí existe y hay que nombrarlo**:
`alDia` de `aportes` (= `obligaciones_en_mora == 0`) pasa a `false`, y `grupos` lo usa para negar permuta
(`TurnosController.java:67-68` → `PermutaPosible` «Ponete al día antes de permutar»), traspaso (`GruposController.java:250`,
CU-64) y subasta del cupo (`RutasDeSubastaDelCupo.java:77`). No lo clasifico como sanción sin debido proceso: es la
precondición ya vigente de esos casos de uso («primero se pone al día»), aplicada a una deuda vencida real, se revierte sola
al pagar, y P-16 ordena expresamente el estado `EN_MORA`. Antes del cambio, quien tenía una cuota vencida e impaga en
`PENDIENTE` figuraba «al día»: el cambio corrige eso. Lo que falta es que el proceso **arranque**. Como alcance declarado
no es aceptable por el motivo de arriba, pero no causa daño patrimonial hoy.

**Qué haría falta:** consumidor de `aportaya.aportes.cuota_en_mora` en `garantia` que llame a
`CU25DeclararIncumplimiento` con origen `AUTOMATICO_VENCIMIENTO` (respetando la precondición 3 de CU-25: avisos de CU-81
agotados), su pacto en `contratos/pactos/`, y prueba de duplicado (98.8.3). Lo que sí sería decisión de Pablo es solo si
la política de sanción se aplica automáticamente después de `CONFIRMADO`; eso ya lo cubre CU-25.

### R19-03 · Baja — deadlock posible con el trabajo de recargos

`MoraAlAbrirRepositorio` toma `FOR UPDATE` (bloqueo fuerte) en orden de id. `generarRecargos` inserta un
`RECARGO_MORA` por cuota con FK `obligacion_origen_id → obligacion_aporte(id)` (`sql/20_claves/03_aportes_pagos_qr.sql:170`),
que toma `FOR KEY SHARE` sobre el origen, en el orden de `vencidasSinRecargo` (sin `ORDER BY`). `FOR UPDATE` choca con
`FOR KEY SHARE`; con órdenes cruzados hay ciclo. Reproducción mínima con el mismo SQL en una base descartable:
`ERROR: deadlock detected` y la víctima fue la mora; con `FOR NO KEY UPDATE` (suficiente: solo cambia `estado` y
`version`) el mismo intercalado termina sin error (`evidencia/r19-deadlock-recargos.txt`). Recuperable: la transacción
del consumidor se revierte entera (probado en R19 «fallo inyectado») y `DefaultErrorHandler` reintenta con backoff
exponencial (`plataforma/comun-mensajeria/.../ConfiguracionMensajeria.java:62-64`). Sugerencia: `FOR NO KEY UPDATE`.

### R19-04 · Baja — grupo CONFORMADO sin turnos

`AperturaDePeriodos` abre periodos de grupos `CONFORMADO` (`CalendarioDelGrupoRepositorio.java:98`), así que un grupo
sin sorteo también recibe mora. El ejecutor lo dejó probado (`grupoConformadoSinTurnos`) y declarado como de `grupos`
(REV-8 pregunta 2). `aportes` no ve el estado del grupo: **alcance declarado aceptable**; queda abierto para Pablo.

### R19-05 · Baja — evento sin contrato del payload

`aportes.cuota_en_mora` lleva 10 campos (incluye `participanteId` y `montoPendiente`) y solo está descrito en
`servicios/aportes/README.md` y CU-21. Sin consumidor no hay pacto que correr (98.1.4), pero el contrato debería nacer
con R19-02. El tópico sí queda provisionado: `python3 -I scripts/listar_topicos.py` lista `aportaya.aportes.cuota_en_mora`
(importante porque el broker tiene `KAFKA_AUTO_CREATE_TOPICS_ENABLE=false`).

### R19-06 · Baja — el endpoint operativo no aplica mora

`POST /aportes/periodos/{id}/obligaciones` genera cuotas sin pasar por `MoraDeCuotasVencidas`. Declarado en el REPORTE
(No cubierto). Queda como inconsistencia entre los dos caminos de generación; se vuelve irrelevante si R19-01 se resuelve
con un trabajo diario.

## Lo que se verificó y resiste (PASS)

| Qué | Cómo (ejecución propia) | Resultado |
|---|---|---|
| Atomicidad | `falloDentroDeLaMoraRevierteTodo`: excepción inyectada **después** del `UPDATE`, la bitácora y el outbox | PASS: 0 marca de evento, 0 cuotas de N, cuotas siguen `PENDIENTE`, 0 rastros, 0 avisos; el reintento del mismo evento hace todo una vez (2 creadas, 2 a mora, 1 aviso por cuota) |
| Pago y apertura a la vez | `pagoYAperturaALaVez`: un pago tiene la fila; la apertura espera por candado (condición sobre `pg_stat_activity`), el pago confirma | PASS: la apertura ve `PAGADO`, `enMora = 0`, 0 avisos, 0 rastros |
| Idempotencia: reintento, reapertura con otro id, dos aperturas concurrentes | Tests del ejecutor re-ejecutados con `--rerun-tasks` contra Postgres real | PASS (incluidos en integrationTest 243/243) |
| Precondición en la escritura | Lectura de `MoraAlAbrirRepositorio`: el `WHERE` del `UPDATE` y el del CTE `FOR UPDATE` (re-evaluado bajo EPQ) llevan estado, gracia y saldo | Correcto; probado por concurrencia arriba |
| No toca importes ni el mayor | `SET estado = 'EN_MORA', version = version + 1` es lo único que escribe; sin cambios en `sql/`, `nucleo-financiero`, `garantia`, `grupos`, `contratos/` | PASS (`evidencia/r19-lecturas-y-alcance.txt`); el test del ejecutor `parcialPasaAMoraSinTocarImportes` verde |
| No sanciona sola (91.4) | Recorrido de consumidores de `EN_MORA` y de `alDia` (ver R19-02) | PASS por lectura: sin recargo nuevo, sin deducción, sin expediente ni reputación; sí niega permuta/traspaso/subasta por la precondición ya vigente «al día» |
| `EN_MORA` sigue pagable | `CU21CobrarAporte` solo rechaza `PAGADO`/`ANULADO` (AP-CU21-01); abrir N no cierra N-1 (`ConsultasRepositorio.java:264`) | Por lectura (no ejercitado de punta a punta) |
| Regresión `aportes` | `./gradlew --continue --rerun-tasks :servicios:aportes:{test,integrationTest,webTest,testBarrido,check}` | `BUILD SUCCESSFUL`; test 95 · integrationTest 243 (240 + 3 de REV-19) · webTest 121 · testBarrido 4 · 0 fallos |
| Esquema ×2 | `psql -v ON_ERROR_STOP=1 -f sql/aplicar.sql` dos veces en la misma base | `exit=0` ×2 |
| `ci_pasos.sh` | Sobre un worktree de `edc9cc92e` | 15 × `exit=0`, `FALLOS: ninguno` |

## Evidencia (en `evidencia/`)

```text
$ ./gradlew :servicios:aportes:integrationTest --tests '*CU21R19*'
BUILD SUCCESSFUL in 35s
name="bo.aportaya.aportes.CU21R19RevisionP16Test" tests="3" skipped="0" failures="0" errors="0"     (r19-pruebas-propias.txt)

$ ./gradlew --continue --rerun-tasks :servicios:aportes:{test,integrationTest,webTest,testBarrido,check}
BUILD SUCCESSFUL in 2m 1s
test 95 · integrationTest 243 · webTest 121 · testBarrido 4 · 0 fallos                              (regresion-aportes.txt)

$ psql -v ON_ERROR_STOP=1 -f sql/aplicar.sql   ×2
exit=0 · exit=0                                                                                      (esquema-x2.txt)

$ bash docs/trabajo/2026-12-01-ejec8-apertura-periodo/evidencia/ci_pasos.sh     (worktree @ edc9cc92e)
15 × exit=0 · FALLOS: ninguno                                                                        (ci-pasos-edc9cc92e.txt)

Reproduccion del deadlock (FOR UPDATE vs KEY SHARE):
B: ERROR:  deadlock detected ... while locking tuple (0,2) in relation "o"                           (r19-deadlock-recargos.txt)
Con FOR NO KEY UPDATE: B devuelve 1, 2 y A confirma; sin error.
```

Entorno: `dockerd` levantado en el contenedor; Postgres 16 desde `mirror.gcr.io/library/postgres:16` (re-etiquetada
`postgres:16`) para Testcontainers y para `generateJooq` en el puerto 5433. Datos 100 % sintéticos; ninguna salida
contiene datos de personas.

## No cubierto

- Stack real con Kafka (listener + relevo del outbox) — tampoco lo hizo el ejecutor.
- El pago de punta a punta (`CU21CobrarAporte` con HTTP a `grupos`) de una cuota `EN_MORA`: solo por lectura.
- Que la cuota del último periodo nunca pase a mora: deducido del único disparador, no ejercitado con un grupo de N periodos.
- Prueba de caída del dependido / traza con `correlationId` (98.8): no aplican sin consumidor.
- `verificar_criterios.py` falla **en esta rama de revisión** por las 3 pruebas de REV-19 sin criterio en la bóveda
  (es esperado: la rama no se integra; si el ejecutor adopta las pruebas, debe agregar los criterios en CU-21). El
  `ci_pasos.sh` de la rama **revisada** pasa 15/15.

## Procesos que quedan corriendo

Ninguno: contenedor `rev19-pg` eliminado (`docker ps -aq` vacío), `dockerd` detenido, daemon de Gradle detenido
(`./gradlew --stop`). Worktree temporal de `edc9cc92e` eliminado.
