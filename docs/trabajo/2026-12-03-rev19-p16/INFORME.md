VEREDICTO: PASS — 0 Alta · 0 Media · 6 Baja

# REV-19 · Tercera pasada — EJEC-19c (R19-07 y R19-02r)

> **AVANCE de la revisión: 6 / 6 microtareas — 100 %** ([plan](tercera-pasada/PLAN.md)). Peldaño que esta revisión le
> reconoce a P-16: **TESTED** en `aportes` y `garantia` (contra doble del titular). **No VERIFIED**: sin stack con Kafka ni
> `grupos` real.

- Fecha: 2026-12-03 · Revisora: REV-19 (no escribió el código revisado) · Modo nube, sin interacción.
- Revisado: `origin/claude/mvp-ejec19-p16-periodo-con-impagas` @ `14573ba61` (re-fetch al cierre: sin commits nuevos). La
  rama revisada **no se modificó**; no se tocaron `dev`/`test`/`main`/nice-mayer; sin PR.
- Pruebas propias en `tercera-pasada/pruebas/` (copiadas a un worktree local de `14573ba61` para correrlas, sin commitear
  allí). Una segunda sesión de esta misma revisión trabajó en paralelo y dejó su evidencia en `tercera-pasada/sesion-b/`;
  sus resultados se consolidan acá y coinciden con los míos.

## Resumen para quien no vio la sesión

**R19-07 (Media) quedó cerrada.** Ya no hay ningún camino que escriba `EN_MORA` sin publicar `aportes.cuota_en_mora`: los
cuatro movimientos de saldo (pago parcial CU-21, reversa CU-14, reembolso CU-19, compensación CU-21) escriben un estado
«sin mora» y llaman a `MoraDeCuotasVencidas.alMoverElSaldo`, que hace la transición con el mismo `UPDATE` con precondición
que usan el trabajo diario y la apertura, deja el rastro y publica el aviso por outbox **en la misma transacción**. Un aviso
por cuota lo garantiza una marca con clave primaria real (`aportes.evento_consumido`, `ON CONFLICT DO NOTHING`).
Lo intenté romper contra Postgres 16 real con el rol `svc_aportes`: carreras de dos y tres transacciones sobre la misma
cuota en los dos órdenes de candado, publicación rota en compensación y reembolso, salir y volver a entrar en mora,
inventario de funciones/triggers de la base. **No se rompió.** R19-01 y R19-02 siguen cerradas (sus pruebas, verdes), y
**R19-02r** también: el listener de `garantia` arranca en `earliest`.

Queda solo deuda **Baja**, toda declarada por el ejecutor o de otro servicio: las cuotas que el código actual de `dev`/`main`
ya dejó `EN_MORA` sin aviso no lo reciben retroactivamente (R19-10), y dos supuestos de alcance para que Pablo confirme
(R19-11: «un aviso por cuota en su vida» y `RECARGO_MORA` sin aviso ni rastro).

## Estado de los hallazgos

| ID | 2.ª pasada | 3.ª pasada | Evidencia |
|---|---|---|---|
| R19-01 | Cerrada | **Sigue cerrada** | `CU21R19RevisionP16Test` 5/5, `CU21R19SegundaPasadaMoraTest` 4/4 (mía, adaptada a la firma nueva) |
| R19-02 | Baja residual | Baja residual (sin cambio) | `CU25ExpedienteAutomaticoTest` 6/6, `CU25R19SegundaPasadaTest` 1/1; sigue apagado hasta que `grupos` exponga participante → usuario |
| R19-02r | Baja | **Cerrada** | `ConsumidorDeCuotasEnMoraKafka.java`: `properties = "auto.offset.reset=earliest"`; `ConsumidorDeCuotasEnMoraKafkaTest` 13/13. Lo ya vencido de la retención del tópico sigue exigiendo re-emisión (declarado) |
| R19-04 | Baja | Baja (de `grupos`, sin cambio) | — |
| **R19-07** | **Media** | **Cerrada** | Ver abajo. Mi caracterización de la 2.ª pasada (`CU21R19SegundaPasadaOtrosCaminosTest`, afirmaba 0 avisos) ahora **falla** en `:42` y `:58`: hay 1 aviso por camino |
| R19-08 | Baja | Baja (DECISION_REQUIRED, sin cambio) | — |
| R19-09 | Baja | Baja (deuda declarada, sin cambio) | — |
| R19-10 | — | **Baja (nueva, declarada)** | Ver abajo |
| R19-11 | — | **Baja (nueva, supuestos A7/A8)** | Ver abajo |

## R19-07 · lo que se verificó (PASS)

| Qué | Cómo (ejecución propia, Postgres 16 real, rol `svc_aportes`, datos sintéticos) | Resultado |
|---|---|---|
| Ningún otro camino escribe `EN_MORA` en código | `grep` de `EN_MORA`, `estadoSegunSaldo`, `.set("estado"…)`, `UPDATE aportes.obligacion_aporte` en `servicios/*/src/main` y `sql/` | Las únicas escrituras de `estado` en `obligacion_aporte` son `ObligacionRepositorio.acreditar`/`revertirPago` y `ReversaDePagoRepositorio.revertirPagoSiSigue` (reciben siempre `estadoSinMora`) y los tres `UPDATE` de `MoraAlAbrirRepositorio`. `estadoSegunSaldo(…, true)` ya no se llama. El alta (`CalendarioDeObligacionesRepositorio.crear`) inserta `PENDIENTE`. Ningún otro servicio escribe la tabla. `EN_MORA` en `sql/` solo en CHECK y semillas de otras tablas |
| …ni en la base | `sinOtraViaEnLaBase`: `pg_proc.prosrc ILIKE '%EN_MORA%'`, `pg_trigger` sobre `obligacion_aporte`, grants de escritura de `svc_aportes` fuera de `aportes`/`comun` | `funciones=[] · triggers=[] · escrituras ajenas=[]` |
| Cada camino avisa una vez | Pruebas del ejecutor `CU21R19MoraPorOtrosCaminosTest` 8/8 (re-ejecutadas) | PASS |
| Concurrencia: pago parcial con la fila tomada (ya `EN_MORA` + aviso, sin commit) y vencimiento diario esperando el candado | `parcialPrimeroVencimientoDespues` (espera por condición en `pg_stat_activity`) | `estado=EN_MORA avisos=1 marcas=1 rastros=1` |
| Concurrencia en el orden inverso: vencimiento con la fila, pago parcial esperando | `vencimientoPrimeroParcialDespues` | `pago=EN_MORA pagado=200.00 pagos=1 avisos=1 marcas=1` |
| Carreras repetidas (sesión B) | parcial+vencimiento ×3, 2 parciales+vencimiento ×5, reversa+vencimiento ×3 | siempre `avisos=1 marcas=1 rastros=1`; lo pagado = los cobros confirmados (250.00, 2 pagos) |
| Rollback si falla la publicación (outbox en la misma transacción) | Mía: compensación con el outbox de la mora apuntando a un esquema inexistente (el `INSERT` revienta en Postgres). Sesión B: reembolso y marca rota en el vencimiento. Ejecutor: reversa y parcial | Tras el fallo: cuota `PAGADO`, pago `ACREDITADO`, 500.00, 0 marcas, 0 rastros, 0 avisos; el reintento sano deja `EN_MORA` con 1 aviso |
| Salir de la mora y volver a entrar | `reentradaPorReembolsoSinSegundoAviso`: vencimiento → aviso; pago total → `PAGADO`; compensación → `EN_MORA` | 1 aviso (decisión A7, ver R19-11) |
| No toca importes ni el mayor; no sanciona (91.4) | `moraPorMovimientoNoTocaImportes` + sesión B (conteo real de filas de todas las tablas fuera de `aportes`/`comun`, antes = después = 21 en su corrida) | `[500.00, 200.00, 0.00, 0.00, 0.00, 300.00, EN_MORA]`; sin `RECARGO_MORA`; aviso `montoPendiente=300.00` = saldo; eventos de la cuota: solo `aporte_cobrado` y `cuota_en_mora`. `garantia` sigue sin `@Scheduled`, el expediente nace `NOTIFICADO` sin sanción |
| Regresión | `./gradlew --continue --rerun-tasks :servicios:{aportes,garantia}:{test,integrationTest,webTest,testBarrido,check}` | `BUILD SUCCESSFUL`; aportes 95 · 267 · 121 · 4; garantia 54 · 115 · 55 · 2; 0 fallos, 0 skipped (incluye mis 11) |
| Esquema ×2 | `psql -v ON_ERROR_STOP=1 -f sql/aplicar.sql` ×2, misma base | `exit=0` ×2, `ERROR: 0` |
| `ci_pasos.sh` | Worktree limpio de `14573ba61` | 15 × `exit=0`, `FALLOS: ninguno` |

## Hallazgos que quedan (todos Baja)

### R19-10 · Baja — `EN_MORA` históricas sin aviso
`dev` y `main` **ya** escriben `EN_MORA` sin aviso por los cuatro caminos (`git grep "estadoSegunSaldo(saldoDespues, vencida)"`
en `origin/dev`: CU-14, CU-19, CU-21 cobro y compensación). Al desplegar esta rama, esas cuotas no reciben aviso: el
vencimiento diario no las ve (precondición `PENDIENTE`/`PAGADO_PARCIAL`) — caracterizado por la sesión B
(`HISTORICA EN_MORA sin marca: tras el vencimiento diario avisos=0`). Solo lo reciben si un movimiento posterior las saca
y vuelve a meter. Declarado en el REPORTE del ejecutor como decisión operativa. Recomendación: re-emisión por lote en el
despliegue (consulta de `EN_MORA` sin marca → `alMoverElSaldo`-equivalente), o confirmar que ningún entorno con datos
reales tiene esas filas.

### R19-11 · Baja — dos supuestos de alcance sin confirmar (A7, A8)
1. **«Un aviso por cuota en toda su vida» (A7).** Si el expediente de una cuota se cerró `SUBSANADO` (descargo aceptado) y
   después la cuota vuelve a la mora (pago revertido), queda `EN_MORA` sin debido proceso nuevo. Coherente con la unicidad
   de `garantia` por obligación, pero P-16 dice «sigue el debido proceso». Decisión de Pablo.
2. **`RECARGO_MORA` (A8).** Un recargo vencido con pago parcial queda `EN_MORA` sin aviso **ni rastro** de la transición
   (sesión B: `avisos=0 marcas=0 rastros=0`). Igual que antes de P-16, pero la regla 90.2.7 pide rastro de los cambios de
   estado sobre una deuda. Confirmar alcance; al menos el rastro debería salir siempre.

### Arrastradas sin cambio
R19-02 (residual, contra doble), R19-04 (`grupos`), R19-08 (DECISION_REQUIRED), R19-09 (deuda: una transacción global y
error tragado en el vencimiento diario).

## Observaciones fuera de alcance (anotadas, no son hallazgos de P-16)
- `RecargosDeMoraDiarios` (01:30, preexistente desde `8e5ffdfeb`) genera `RECARGO_MORA` automáticamente sobre cuotas
  `PENDIENTE`/`PAGADO_PARCIAL`/`EN_MORA` vencidas según la política del grupo. **No depende** de la transición a
  `EN_MORA` de P-16 (también toma `PENDIENTE`), así que P-16 no lo agrava; pero conviene que quien custodie la regla 91.4
  confirme que un recargo pactado en la política no cuenta como sanción sin expediente.
- `saldo_pendiente` (base) incluye `monto_recargo`; `SaldoDeLaObligacion.pendiente()` (Java) no. Hoy `monto_recargo` de un
  aporte es 0 (el recargo va en otra obligación), así que no diverge; es una doble definición frágil.

## Completado / A medias / Pendiente (de esta revisión)
- **Completado**: H1.M1–M6 del [plan](tercera-pasada/PLAN.md), con salida en `tercera-pasada/`.
- **A medias**: ninguna.
- **Pendiente**: ninguna de la revisión. Del producto: lo listado arriba (Bajas) y H2.S2.M4 del ejecutor (titular real).

## Evidencia (en `tercera-pasada/`)
- `pruebas-propias.txt` — 6/6 de `CU21R19TerceraPasadaTest` con salidas, y la caracterización R19-07 de la 2.ª pasada
  re-ejecutada (2 fallos esperados: ahora hay aviso).
- `regresion.txt` — regresión con conteos por tarea y suites dirigidas R19-01/02/07.
- `esquema-x2.txt`, `ci-pasos.txt`.
- `pruebas/` — `CU21R19TerceraPasadaTest.java`, `CU21R19SegundaPasadaMoraTest.java` (adaptada), `CU25R19SegundaPasadaTest.java`.
- `sesion-b/` — evidencia de la sesión paralela (`dirigidas.txt`, `esquema-x2.txt`, `pruebas/CU21R19TerceraPasadaCandadoTest.java`).

## Adenda de la sesión B (no cambia el veredicto)

Sesión paralela de esta misma revisión (`Claude-Session …N91n6kTef6Pmv9hnq`); evidencia en `tercera-pasada/sesion-b/`.
Coincide con lo de arriba y agrega:

- **Base, verificado por separado** (`sesion-b/base.txt`, base con `sql/aplicar.sql` de `14573ba61`): ninguna función,
  trigger, vista ni regla con `EN_MORA`; extensiones `plpgsql`, `pgcrypto`, `btree_gist` (sin `pg_cron`: no hay jobs en la
  base); solo `svc_aportes` y el dueño escriben `aportes.obligacion_aporte`. Semillas `sql/61_dev`/`62_volumen` no insertan
  obligaciones `EN_MORA`; `despliegue/ensayos/alarmas/ensayo_alarmas.sh:105` sí, pero es un ensayo de alarmas, no un camino
  del producto.
- **Rollback con la falla dentro de Postgres** (trigger `BEFORE INSERT` que lanza excepción, no un doble de Java): para el
  `INSERT` del aviso en compensación y reembolso CU-19, y para el `INSERT` de la **marca** en el vencimiento diario. En los
  tres no queda nada; el reintento sano deja 1 aviso.
- **Carrera por candado real** con los dos órdenes observados (`vencimiento=0` y `=1` en `CANDADO parcial+vencimiento`).
- **Regresión limpia** (sin ningún archivo de la revisora, `git status` vacío): `BUILD SUCCESSFUL`; aportes 95 · 257 · 121 · 4;
  garantia 54 · 114 · 55 · 2; 0 fallos (`sesion-b/regresion.txt`). Con mis pruebas agregadas, la integración también da 0
  fallos (270 / 115); `testBarrido` y `spotless` quedan rojos **por mi archivo de prueba** (400 líneas, formato), no por el
  código revisado. `ci_pasos.sh` 15/15 también en esta sesión (`sesion-b/ci-pasos.txt`).
- **Precisión sobre R19-11.1 (reentrada)**: además de no avisar, la reentrada **no deja rastro** de la transición de la
  cuota a `EN_MORA` en `comun.bitacora_evento`: `registrar` hace `continue` antes de `auditoria.registrar` cuando la marca
  ya existe (`MoraDeCuotasVencidas.java`, bucle de `registrar`). Queda el rastro del pago revertido, no el de la cuota. Mismo
  remedio que para `RECARGO_MORA`: el rastro debería salir siempre, se avise o no.
- Mi primera corrida tuvo un rojo de arnés (**TEST_BUG**: esperé que el vencimiento tomara el candado de una cuota `PAGADO`,
  que no es candidata); está en `sesion-b/dirigidas.txt` con su clasificación.

## No cubierto
- Stack real con Kafka, relevo del outbox y `@Scheduled`/ShedLock disparado por reloj (se ejercitó la misma llamada).
- `grupos` real como titular; caída del dependido (98.8.4) y traza cruzada (98.8.5).
- El encendido real del expediente automático con mensajes retenidos en el tópico (`earliest` verificado por lectura y por
  la prueba del ejecutor, no con un broker con historial).
- Re-emisión de las `EN_MORA` históricas (no existe; R19-10).

---


# REV-19 · Segunda pasada — EJEC-19b (correcciones de P-16)

Veredicto de la segunda pasada: FAIL — 0 Alta · 1 Media · 4 Baja

- Fecha: 2026-12-03 · Revisora: REV-19 (no escribió el código revisado) · Modo nube, sin interacción.
- Revisado: `origin/claude/mvp-ejec19-p16-periodo-con-impagas` @ `2b5f21e56` (último commit sin `WIP:`; re-fetch al
  cierre: sin commits nuevos). La rama revisada **no se modificó**; no se tocaron `dev`/`test`/`main`/nice-mayer; sin PR.
- Las pruebas de esta pasada viven en `segunda-pasada/pruebas/` (copias; se ejecutaron dentro de un worktree local de
  `2b5f21e56`, sin commitear allí). Evidencia en `segunda-pasada/`.
- El REPORTE de EJEC-19b declara **R19-01 corregido** y **R19-02 «a medias»** (expediente automático construido, probado
  contra un doble del titular y **apagado por omisión** hasta que `grupos` exponga participante → usuario). No se esperó
  más: la ejecución terminó (commit final sin `WIP:`) y lo que falta depende de otro servicio.
- Peldaño que esta revisión le reconoce: **TESTED** en `aportes` y en `garantia` (contra doble). Nada en `VERIFIED`: no
  hubo stack con Kafka ni `grupos` real.

## Resumen para quien no vio la sesión

**R19-01 (Alta) quedó cerrada.** Hay un trabajo diario (`MoraPorVencimientoDiaria`, 01:15 La Paz, ShedLock) que pasa a
`EN_MORA` toda cuota `APORTE_PERIODICO` con la gracia vencida e impaga, sin esperar otra apertura; la del último periodo
también. Lo ejercité contra Postgres real con el rol `svc_aportes`: calendario real de `grupos`, último periodo, dos
réplicas a la vez, un pago que tiene la fila tomada, fallo inyectado después de escribir todo, `PAGADO_PARCIAL` sin tocar
importes y tipos/estados que no deben tocarse. Todo resiste. `R19-03`, `R19-05` y `R19-06` también quedan resueltas.

**R19-02 bajó de Media a Baja** (cerrada contra un doble, regla 65, con la integración real pendiente de `grupos`), **pero
apareció un hueco nuevo, Media (R19-07):** el aviso `aportes.cuota_en_mora` —lo único que arranca el debido proceso— solo lo
emite el camino nuevo. Hay otros cuatro caminos que ya escribían `EN_MORA` directamente (cobro parcial, reversa CU-14,
reembolso CU-19, compensación) y no avisan; como la cuota ya está `EN_MORA`, el trabajo diario tampoco la ve nunca. Lo
reproduje para la reversa y el pago parcial. Una cuota impaga por reversa de su pago después de la gracia queda en mora
**para siempre sin expediente**, y el pacto nuevo promete lo contrario.

## Estado de los hallazgos de la primera pasada

| ID | 1.ª pasada | 2.ª pasada | Evidencia |
|---|---|---|---|
| R19-01 | Alta | **Cerrada** | `calendarioRealLaMoraLlegaAlVencerLaGracia`, `ultimoPeriodoTambienPasaAMora`, `dosVencimientosALaVez` (adoptadas por el ejecutor) + `CU21R19SegundaPasadaMoraTest` (4) — todas verdes contra Postgres real |
| R19-02 | Media | **Baja residual** (ver abajo) | `CU25ExpedienteAutomaticoTest` 6/6 + `CU25R19SegundaPasadaTest` (fallo inyectado) 1/1 |
| R19-03 | Baja | Cerrada | `FOR NO KEY UPDATE` en el CTE compartido (`MoraAlAbrirRepositorio.java`, constante `CANDIDATAS`) |
| R19-04 | Baja | Sigue (Baja, de `grupos`) | Sin cambio; REV-8 pregunta 2 abierta |
| R19-05 | Baja | Cerrada | `contratos/pactos/aportes-garantia-cuota-en-mora.json` + prueba de productor y consumidor |
| R19-06 | Baja | Cerrada | El trabajo diario barre toda cuota vencida, nazca por donde nazca |

## Hallazgos de la segunda pasada

| ID | Sev. | Título |
|---|---|---|
| R19-07 | **Media** | Cuatro caminos escriben `EN_MORA` sin `aportes.cuota_en_mora`: esas cuotas nunca arrancan el debido proceso |
| R19-02r | Baja | El expediente automático está apagado y, al encenderlo, el consumidor arranca en `latest`: lo ocurrido mientras estuvo apagado se pierde |
| R19-04 | Baja | Grupo `CONFORMADO` sin turnos recibe mora (sin cambio; de `grupos`) |
| R19-08 | Baja | CU-25 precondición 3 (avisos de CU-81 agotados) no se verifica antes del expediente automático |
| R19-09 | Baja | El vencimiento diario corre en UNA transacción para todos los grupos y traga el error sin visibilidad del último éxito |

### R19-07 · Media — `EN_MORA` sin aviso por otros caminos

**Hecho (lectura):** `SaldoDeLaObligacion.estadoSegunSaldo` (`servicios/aportes/.../dominio/SaldoDeLaObligacion.java:41-49`)
devuelve `EN_MORA` cuando la cuota está vencida y no saldada. Lo usan, escribiendo el estado directamente y **sin**
`MoraDeCuotasVencidas`:
`CU21CobrarAporte.java:124-125` (pago parcial), `CU14RevertirAporte.java:166-167` (reversa del pago),
`CU19ReembolsarPago.java:211-213` (reembolso) y `CU21CompensarAporte.java:132-134` (aporte no aplicado). La precondición
del trabajo diario es `estado IN ('PENDIENTE','PAGADO_PARCIAL')` (`MoraAlAbrirRepositorio`, `CANDIDATAS`): una cuota que ya
está `EN_MORA` no vuelve a pasar, así que nunca se emite su `cuota_en_mora`.

**Ejecución propia (Postgres 16 real)** — `CU21R19SegundaPasadaOtrosCaminosTest` (caracterización, pasa afirmando el defecto):
```text
REV19b REVERSA | cuota PAGADO -> EN_MORA | avisos cuota_en_mora=0 | vencimiento diario la ve: no
REV19b PARCIAL | cuota PENDIENTE vencida + pago 200 -> EN_MORA | avisos cuota_en_mora=0
control: cuota vencida e impaga sin otro movimiento -> EN_MORA con 1 aviso (verde)
```
Los caminos de CU-19 y de compensación son el mismo código (por lectura, no ejercitados).

**Por qué importa:** P-16 dice «la cuota impaga pasa a EN_MORA **y sigue el debido proceso**», y el pacto nuevo garantiza
«cada cuota … pasa a EN_MORA UNA vez y aportes publica `aportes.cuota_en_mora`». La reversa es el caso realista: un pago
acreditado que el núcleo revierte después de la gracia deja la cuota impaga y en mora, sin expediente, sin plazo de
descargo y sin que nadie se entere por este camino. El pago parcial abre una ventana menor (entre el fin de la gracia y la
corrida de las 01:15, o cualquier día que el trabajo falle). No es Alta: no mueve plata, no sanciona, y el expediente
automático está apagado hoy; pero deja la mitad «sigue el debido proceso» de P-16 incompleta y el pacto falso.

**Qué haría falta (no implementado, es de la ejecución):** que toda transición a `EN_MORA` pase por la misma pieza que
deja el rastro y emite el aviso — p. ej., que esos cuatro casos de uso escriban el estado «no-mora» (`PENDIENTE`/
`PAGADO_PARCIAL`) y dejen la transición al trabajo diario/`MoraDeCuotasVencidas`, o que llamen a una variante de
`MoraDeCuotasVencidas` para esa obligación en su misma transacción —, con prueba por camino (reversa, parcial, reembolso,
compensación) y la del duplicado.

### R19-02r · Baja — cerrada contra doble; riesgo al encender

Verificado: consumidor, caso de uso por el camino existente de CU-25, pacto, idempotencia por `event_id` y por obligación
(`uq_registro_incumplimiento_obligacion_id`), concurrencia (prueba del ejecutor) y **atomicidad** (mía: fallo inyectado
después de `declarar` → 0 marcas, 0 expedientes; el reintento del mismo `event_id` abre UNO). `grupos` realmente no expone
participante → usuario (busqué en `servicios/grupos/.../web/RutasAOtrosServicios.java` y el resto de rutas): el bloqueo
es de otro servicio y está declarado con su contrato, como pide la regla 65. Riesgo que queda: el `@KafkaListener` no fija
`auto-offset-reset` y no hay configuración global (grep en `plataforma/` y `servicios/garantia/src/main/resources`), así
que el grupo nuevo `garantia-cuotas-en-mora` arrancará en `latest` (por omisión de Kafka) y **las cuotas que pasen a mora
mientras está apagado no tendrán expediente** salvo re-emisión manual. El REPORTE lo menciona como paso manual; debería ser
`earliest` en ese listener o una re-emisión desde `aportes.evento_dominio`.

### R19-08 · Baja — precondición 3 de CU-25

El expediente automático nace el día siguiente a la gracia sin verificar que la escalera de avisos de CU-81 terminó.
Declarado por el ejecutor (A6 / No cubierto). No es sanción (nace `NOTIFICADO` con plazo de descargo), pero contradice el
CU tal como está escrito. Decisión de Pablo si se relaja la precondición o se espera el último aviso.

### R19-09 · Baja — una transacción global y error tragado

`MoraPorVencimiento.correr` pasa a mora todas las cuotas vencidas de **todos** los grupos en una sola transacción (el
primer día tras el despliegue serán todas las históricas); un fallo de una revierte todas (probado: correcto, pero sin
progreso parcial). `MoraPorVencimientoDiaria` captura `RuntimeException` y solo deja un `WARN` con el nombre de la clase:
no hay métrica ni registro del último éxito (regla 96.7.4). Sugerencia: lotes por grupo o con tope, y el último éxito visible.

## Lo que se verificó en esta pasada y resiste (PASS)

| Qué | Cómo (ejecución propia, Postgres 16 real, roles de producción) | Resultado |
|---|---|---|
| Calendario real / último periodo / dos réplicas | Pruebas de la 1.ª pasada adoptadas y reescritas como criterio, re-ejecutadas | PASS 5/5 |
| Fallo inyectado en el vencimiento diario | `falloEnElVencimientoRevierteTodo`: excepción después del `UPDATE`, la bitácora y el outbox | PASS: 2 cuotas siguen `PENDIENTE`, 0 rastros, 0 avisos; la corrida siguiente: `EN_MORA` ×2, 1 rastro y 1 aviso c/u |
| Pago concurrente con el vencimiento | `pagoYVencimientoALaVez`: el pago tiene la fila; el vencimiento espera por candado (condición sobre `pg_stat_activity`) | PASS: `enMora=0`, `PAGADO`, 0 avisos, 0 rastros |
| No toca importes | `parcialSinTocarImportesYOtrosTiposNo` | PASS: `[500.00, 200.00, 0.00, 300.00]` antes = después; `RECARGO_MORA` y `ANULADO` intactas; aviso con `montoPendiente` = saldo |
| No toca el mayor ni otros esquemas | `soloEscribeLoSuyo` (contadores de `pg_stat_user_tables` fuera de `aportes`/`comun`) | 0 escrituras — evidencia débil (estadísticas asíncronas); por lectura el `UPDATE` solo escribe `estado`/`version`, y no hay cambios en `sql/` ni `nucleo-financiero` |
| No sanciona sola (91.4) | Grep: `garantia` no tiene `@Scheduled`; nadie consume `garantia.incumplimiento_declarado`; el expediente nace `NOTIFICADO` sin sanción/restricción/cobertura (prueba del ejecutor verde) | PASS |
| Atomicidad en `garantia` | `CU25R19SegundaPasadaTest` | PASS (ver R19-02r) |
| Regresión `aportes` y `garantia` | `./gradlew --continue --rerun-tasks :servicios:{aportes,garantia}:{test,integrationTest,webTest,testBarrido,check}` | `BUILD SUCCESSFUL`; aportes 95 · 254 · 121 · 4; garantia 53 · 115 · 55 · 2; 0 fallos, 0 skipped (incluye mis 8) |
| Esquema ×2 | `psql -v ON_ERROR_STOP=1 -f sql/aplicar.sql` ×2, misma base | `exit=0` ×2 |
| `ci_pasos.sh` | Worktree limpio de `2b5f21e56` | 15 × `exit=0`, `FALLOS: ninguno` |

## Evidencia (en `segunda-pasada/`)

- `regresion-y-pruebas.txt` — regresión con conteos por tarea, suites y casos de la revisora, salidas literales.
- `esquema-x2.txt` — las dos corridas del esquema.
- `ci-pasos.txt` — salida completa de `ci_pasos.sh`.
- `pruebas/` — `CU21R19SegundaPasadaMoraTest.java`, `CU21R19SegundaPasadaOtrosCaminosTest.java`, `CU25R19SegundaPasadaTest.java`.

## No cubierto

- Stack real con Kafka, relevo del outbox y `@Scheduled`/ShedLock disparado por reloj (se ejercitó la misma llamada).
- `grupos` real como titular (no existe la operación); caída del dependido (98.8.4) y traza cruzada (98.8.5).
- R19-07 por CU-19 y compensación: solo por lectura.
- La prueba de «no toca otros esquemas» por `pg_stat` es débil; la afirmación descansa también en lectura del SQL.

---

# Primera pasada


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
