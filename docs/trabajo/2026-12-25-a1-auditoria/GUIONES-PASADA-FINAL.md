# Guiones de la pasada final — Dinero (D1–D13)

Pedido de la orquestadora: dejar listos, para la pasada final, guiones que **se corren con un comando
sobre una base nueva**, **uno por flujo de Dinero** de `MATRIZ.md`, cada uno con sus **tres escenarios**
(feliz, peor, límite), salida **PASA/NO PASA** y el **cuadre al final**; **sin tocar tablas salvo adelantar
relojes**, y declarado. Coordinado con T2 para usar el mismo ambiente y no repetir.

Los guiones viven **fuera del repo** (scratchpad), por ser repo público y contener el método de prueba
(regla 00.2/90.2). Acá queda el **contrato** y el **mapeo**; el REPORTE enlaza la salida PASA/NO PASA.

## Contrato del harness común (un solo runner)

1. **Un comando por flujo:** `guion_<flujo>.py <TMP>`. **Base VIVA con prefijo propio por corrida**
   (política de la orquestadora): cada flujo crea sus personas con su prefijo y no depende de otros ni del
   orden. **La base nueva se levanta UNA sola vez al empezar la corrida final** (no por flujo).
2. **Cuadre ANTES y DESPUÉS de cada flujo** (no solo al final): se pega el cuadre de entrada y de salida;
   el flujo es responsable solo de su delta.
3. **Tres escenarios por flujo, obligatorios:** `feliz`, `peor`, `limite` (partición de equivalencia +
   valores límite + adversario). Cada uno imprime `PASA`/`NO PASA` con el comando/observación que lo sostiene.
   Un flujo con cuadre que cambia (descuadrados≠0 o negativos≠0) es `NO PASA` aunque los escenarios pasen.
4. **Prohibido tocar tablas** salvo **adelantar relojes** (enfriamientos, plazos, ventanas), declarado
   en la salida como perturbación sintética reversible. Nada de `UPDATE` sobre el mayor ni sobre estados.
5. **Aislamiento:** personas y prefijo propios (`p1-`); no leer ni pisar lo de otra sesión.
6. **Salida final del runner:** `RESULTADO <flujo>: {feliz: PASA/NO PASA, peor: …, limite: …, cuadre: 0/0}`.

## Mapeo por flujo — dueña y reutilización

A1 ya tiene lógica HTTP verificada para varios; T2 tiene los suyos. «Nuevo» = falta escribir el guion.

| Flujo | Dueña (matriz) | Escenarios a cubrir (resumen) | Reutiliza | Estado |
|---|---|---|---|---|
| D1 · Cargar saldo | A1 | 8 pagos a la vez + matar núcleo + ajena; 0,00/0,01/1,005/−5/USD/tope/vencida | `umbral_http.py`, `carga_qr_cuota` | lógica base lista; falta harness + concurrencia/boundary |
| D2 · Pagar QR a negocio | **T2** | 6 toques, red cortada, negocio suspendido, QR usado; exacto/+0,01/vencido/ajeno | — | de T2 |
| D3 · Retirar | **T2** | matar núcleo, banco no responde/rechaza, cambio+retiro, ajena; costos/espera 24h | `retiro_uif.py` (A1 lo tiene) | coordinar: A1 ya cubrió suma/rechazo/reversa/concurrente |
| D4 · Transferir | A1 | 10 a la vez, 40 cruzadas, matar núcleo, mover cuenta ajena; boundaries/concepto | `grupo_umbral` transferencia, `retiro_uif` concurrente | lógica base lista; falta harness |
| D5 · Segunda confirmación (MFA) | A1 | 5 ops piden código; confirmación cruzada/reuso; vencido/intentos/reloj | step-up de `retiro_uif`/`transferir` | **VERIFIED (núcleo de seguridad)** · guion `grupo_umbral.py` caso `d5_segundo_factor`, cuadre 0/0: step-up válido confirma 0,01 y 5,00 (201); monto distinto (ligadura 10→1000) `422 AP-CU12-16`; doble uso de la evidencia `422 AP-CU12-16`; cruce de propósito (COMPRA→transferencia) `422 AP-CU12-16`; sin segundo factor `422 AP-CU12-15` (interruptor TRANSFERENCIA en true aun en TEST); TOTP inválido `422 AP-CU04-04`; saldo gastó solo lo confirmado (5,01), nada de las rechazadas. **Cierre de seguridad (`d5_mas`), cuadre 0/0:** evidencia de una persona usada por OTRA (cross-sesión) `422 AP-CU12-16`; destinatario cambiado `422 AP-CU12-16`; dos pedidos simultáneos con la misma evidencia → un solo efecto (débito exactamente 15,00, no 30). **Variante P0 (`d5_jti`):** misma evidencia, claves de idempotencia DISTINTAS, a la vez → solo una pasa (kA `201`, kB `422 AP-CU12-16`), débito 20,00, **sin doble gasto** (la evidencia está ligada a su clave; con el jti de un solo uso y la idempotencia, no pasan dos). **No cubierto (bordes de reloj, citados a test con reloj inyectado):** evidencia vencida (ventana 5 min, `CU04StepUp`); bloqueo por 5º/6º intento y reloj del TOTP (+2 min, cambio de autenticador 23h59m). |
| D6 · Pagar cuota | **T2** | doble toque, saldo+QR a la vez, webhook repetido/tarde/firma falsa | `cuota`/`carga_qr_cuota` (A1) | coordinar con T2 |
| D7 · Entrega de la bolsa | **T2** | uno no pagó, matar entregas, banco 2 veces, asientos apagados | `entrega`/`ciclo`/`salida_automatica`/`crash_desembolso` (A1) | A1 ya cubrió entrega+retenida+crash; pasar a T2 |
| D8 · Mora y recargo | A1 | reverso antes del recargo, recargo 2 veces, job 2 veces; calendario/feriado/tope | — | **DISCOVERED + hallazgo**: `politica_mora` por grupo (gracia/tope/severidad); mora la aplican 3 jobs cron La Paz (`PagoAutomaticoDiario` 00:30, `MoraPorVencimientoDiaria` 01:15, `RecargosDeMoraDiarios` 01:30), SIN endpoint que los dispare y sin reloj ajustable por env. las 3 cron SON overridables por propiedad (`aportaya.aportes.trabajos.{pago-automatico,mora,recargos}.cron`). **VERIFIED (núcleo)** con opción (c).1: relancé aportes local con esas cron a "cada minuto" (staggered pago sec0 < mora sec20 < recargos sec40), declarado; `grupo_umbral.py` caso `d8_mora`. Cuota impaga SIN saldo (pago-automático no puede pagarla) con vencimiento adelantado por SQL (solo reloj) → pasó a **EN_MORA**; recargo creado **una sola vez** = 83,52 (2% de 4.176, bajo tope 100), obligación encadenada; el job repetido **no duplicó**; cuadre 0/0. Restauré aportes a su cron por defecto (recreado por compose, healthy). **No cubierto por black-box** (queda para los tests con reloj inyectado, citados): plazo de 5 días hábiles de descargo, pago al límite 23:59 La Paz, suspendido sin mora, reverso antes del recargo, bordes de calendario/feriado — `CU21RecargosDiariosTest`, `CU21CalendarioConciliacionTest`, `CU21ZonaHorariaTest`, `CU29ReversoAntesDelRecargoTest`. |
| D9 · Fondo de garantía y disolución | A1 | 2 coberturas con fondo para 1, disolver con entrega en curso, dueño caído | — | **DISCOVERED + hallazgo**: la cobertura exige un expediente de INCUMPLIMIENTO (debido proceso: `registro_incumplimiento`→descargo→FIRME), y la política por defecto pone `dias_para_incumplimiento=30` + plazo de descargo — es una saga aportes→garantia de ~30 días. ⇒ la cobertura/subrogación automática es profundamente dependiente de reloj y multi-servicio: **se cubre por los tests con reloj inyectado** que cita la matriz (`CUCoberturaAutomaticaTest`, `CUSubrogacionTest`). **D9 corto para TEST — VERIFIED** (`grupo_umbral.py` caso `d9_fondo_apagado`): el fondo y la disolución (Modelo A) están APAGADOS y se probó que lo están de verdad — `MODELO_A_HABILITADO=false` (los beans de aporte/cobertura/cierre/solvencia no se cargan), 0 coberturas vivas hoy (la única es demo sembrada del 22-dic), 0 devoluciones; un incumplimiento de una cuota EN_MORA viva queda **VISIBLE** (`GET /incumplimientos/{id}` → 200, estado NOTIFICADO) en vez de trabado (EXPEDIENTE_AUTOMATICO_HABILITADO=true); el intento directo `POST /garantia/grupos/{id}/disolucion` no movió nada (403 por rol, disoluciones 0→0); cuadre 0/0. **Cobertura/subrogación/residuo** quedan citados a `CUCoberturaAutomaticaTest`, `CUSubrogacionTest`, `ResiduoDeRedondeoTest`. **Corrección sobre la disolución** (`d9_disolucion_permiso`): la disolución y el reemplazo **NO están apagados** por `MODELO_A` — `CU67DisolverGrupo`/`DisolucionPorAcuerdo`/`GarantiaController` sin `@ConditionalOnProperty`, siempre cargados, gated solo por `GRUPO_ADMINISTRAR` + admin del grupo. No ejecutada (persona-organizadora → 403; falta habilitación de organizador). Reportado como hallazgo de diseño (falta interruptor aparte si en TEST no debe disolverse). |
| D10 · Reversos | A1 | mismo operador, doble autorización, ya reversado, ana llama; plata gastada/período cerrado | `retiro_uif` reversa (CU-14) | lógica base lista; falta harness |
| D11 · Libro y control de asientos | A1 | operación sin asiento (alarma), asiento tarde, rol Sistemas directo; 0/1/100k, CSV `=` | `d11_libro` | **Partes 1/4/5 VERIFIED, cuadre 0/0**: **(1) op→asiento→vuelta**: una recarga (1.500) → su asiento (`origen_id`=la transacción), debe=haber=1.500, y `GET /contabilidad/asientos?origenId=` lo devuelve (CU-24). **(4) rechazo por API directa sin el cargo**: persona sin rol → 403 AP-SEG-01; con CONTABILIDAD → 200. **(5) inmutabilidad del asiento**: el rol del servicio `svc_nucleo_financiero` tiene 0 grants UPDATE/DELETE sobre `asiento_contable` (UPDATE → *permission denied*), y aun el owner es bloqueado por el trigger `tg_asiento_contable_append_only` (`R-AUD-01: append-only; corrija con el movimiento inverso`), igual en DELETE. **(3) exportación/inyección-CSV = «espera PR»**: el export del libro (CU-193) NO está en dev (sin endpoint ni clase en núcleo; la matriz lo marca «rama»); la exportación de auditoria (CU-58 reportes/exportaciones) es otro mecanismo (reportes definidos), no el libro. Se ejercita cuando entre CU-193 (totales=pantalla=libro, texto `= + - @` neutralizado, acentos/decimales; `CsvDelLibroTest`). **(2) operación-sin-asiento: pendiente** (apagar el consumidor asíncrono que asienta por evento —candidatos: factura de anuncio, factura de proveedor/cobro ERP, entrega con comisión, compra a aliado—; la alarma llega con #1123 «espera PR», pero que al volver se asiente sola una vez sí se prueba). |
| D12 · Inversiones | A1 | **cerrado al público**: probar que está CERRADO (no se puede invertir) y que lo que YA existía se ve y no se pierde | `d12_inversiones_cerrado` | **VERIFIED (alcance recortado), cuadre 0/0**: `INVERSIONES_ORDENES_HABILITADAS=false` y `INVERSIONES_ALIADO_MODO=deshabilitado`; `POST /inversiones/ordenes` → 422 (rechazado: sin catálogo del aliado apagado; no 201), órdenes 0→0 y posiciones 0→0 (nada creado ni perdido); `GET /inversiones/productos` y `/inversiones/posiciones` → 200 (lo existente se ve). Rescate de una posición ya existente citado a `CU125Test` (el aliado simulado no crea posiciones con las órdenes apagadas). |
| G4 · Reembolso de un aporte | **T2** (Dinero) | — | — | de T2 (conoce la 172); no es de A1 |
| D13 · Extracto, bloqueo y cierre | A1 | bloquear durante retiro, cerrar con plata, extracto ajeno; sin movimientos/5000/parcial | — | **VERIFIED (black-box), cuadre 0/0** (`d13_extracto`): el extracto se **niega a emitir sin cierre diario** (422 AP-CU15-01 PERIODO_SIN_CIERRES — la barrera "si no cuadra con el cierre, no se emite"); movimientos propios 200; **IDOR**: extracto y movimientos AJENOS (beto→cuenta de ana) rechazados (422 AP-CU15-03 / AP-CU13-01); **no se cierra** la billetera con grupo activo (422 AP-CU16-02 GRUPO_ACTIVO). **Camino feliz (`d13_feliz`), cuadre 0/0:** **bloqueo por autoridad** con operador CONTABILIDAD/OFICIAL_CUMPLIMIENTO (BLOQUEO_AUTORIDAD_REGISTRAR) → `POST /billetera/bloqueos` (JUZGADO/CONGELAMIENTO/TOTAL) 201; **la operación tras el bloqueo queda impedida** (transferencia 422 AP-CU12-01 — el bloqueo gana); el extracto **no inventa** un período incompleto (422 AP-CU15-01). **Extracto POSITIVO con movimientos conciliado al centavo: BLOQUEADO por el entorno** (no un rol): ninguna cuenta tiene movimientos en un día CERRADO — el único cierre (24-dic) no tiene `movimiento_billetera`, hoy no se puede cerrar (día en curso, AP-CU51-06) y una cuenta nueva no tiene cobertura del día cerrado; libfaketime en núcleo es inseguro (rompería `nbf/exp` de los JWT). Citado a `CU15Test`; se ejercita con fecha/cuenta controladas o cuando el día de las operaciones ya esté cerrado. El día-sin-cierre que E15 #1075 deja emitir con leyenda: «espera PR». |

## Orden propuesto por A1 (sujeto a lo que diga T2)

1. Harness común + D1 (ya tengo la lógica; es el exemplar). 2. D4, D10 (lógica lista, solo harness).
3. D5 (consolidar MFA). 4. D8, D9, D11, D12, D13 (nuevos). D2/D3/D6/D7 los cierra/coordina T2.

## Siembra dedicada para el extracto-positivo (D13), hecha HOY 2026-12-25

Cuenta DEDICADA sembrada con movimientos de hoy para conciliar el extracto al centavo cuando el día cierre
(tras 04:00 UTC, medianoche de Bolivia). Guion `grupo_umbral.py` caso `d13_seed` (fuera del repo). Cuadre 0/0.
- Cuenta sintética: `31978f9a-6a0f-4196-89af-e5746a2e5165` (usuario `8a5a19d5-…`, grupo `d9765dea-…`). Son uuids sintéticos, no PII.
- Tipos sembrados: **carga, cuota (APORTE_A_GRUPO), transferencia enviada, transferencia recibida, reverso (CU-14, 4 ojos riesgos1/riesgos2)**. Movimientos: CREDITO 6.900 (carga) + 250 (recibida); DEBITO 4.176 (cuota) + 300 (enviada); + el contra-asiento del reverso.
- **No sembrados:** retiro (falló por el flujo de cuenta: la cuenta de cobro de entregas no sirve como instrumento de retiro de núcleo — AP-VAL-02; se arma aparte con el flujo CU-11 correcto), turno cobrado (depende del sorteo; se monta aparte), compra (marketplace, dominio P2/T2).
- **Respaldo:** `pg_dump -Fc` de la base en `scratchpad/ciclo_central/d13-seed-backup.dump` (5,4 MB) + ids en `scratchpad/ciclo_central/d13-seed.txt`. **No se suben al repo** (público; el dump y el guion runnable quedan fuera por la restricción del usuario). Si el entorno se recicla y el scratchpad se pierde, el recovery es **re-correr `d13_seed`** (crea otra cuenta dedicada) antes del cierre.
- **Recordatorio** `send_later` para 04:15 UTC (trigger `trig_01DuXaeonZ9LhoqJoX6VmAa2`): correr `POST /contabilidad/cierres-diarios {fecha:2026-12-25}` (op CONTABILIDAD), emitir el extracto de la cuenta dedicada y conciliar al centavo.

## Coordinación con T2 (pendiente)

T2 = `session_017i5ct9NfrEwf4crjoW9RQS` (lo dio la orquestadora). Antes de escribir D3/D6/D7 (que la matriz
le da a T2 y A1 ya tocó) y G4, le pregunto a T2 qué ya tiene con guion para no duplicar y fijar el **mismo
ambiente** (contenedor y prefijo). Mensaje a T2: enviado.

## Caveat

Todo corre sobre base viva con prefijo propio y cuadre antes/después; la base nueva se levanta una sola vez
al empezar la corrida final (no por flujo). Nada se declara `HECHO` sin la salida PASA/NO PASA + cuadre pegada (regla 30/40).
