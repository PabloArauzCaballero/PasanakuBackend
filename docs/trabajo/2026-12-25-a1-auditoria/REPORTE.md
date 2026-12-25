# Reporte — A1: auditoría del pedido original y pasada final

> **AVANCE: 18 / 22 — 81,8 % de las microtareas de A1** (el total calculado no cuenta `H4.S3.M1b`, de id no estándar, también cerrada). Auditoría y matriz entregadas; celdas de mayor daño ejecutadas contra `dev`; **vuelta P1 dinero** sobre banco `dev` + pilas aprobadas. **No es la pasada final.** Cuota verificada; retiro parcial (comisión 0 confirmada); hallazgo del tope de saldo por nivel. **Umbral UIF de E18 VERIFICADO por HTTP antes/después y el CORTE operación/registro de la 2ª entrega** (`958cae3c`): la carga que cruza el umbral acredita y registra una sola vez; apagando el servicio de registro la operación se completa igual y al volver el registro ni falta ni se duplica (dependido roto a propósito, regla 98.8). **Condición 106 de E1 (#1081) cerrada**: la elevación de nivel por CU-02 sube la cuenta y habilita la carga antes bloqueada. **Queda A MEDIAS** el barrido del resto de operaciones cruzando el umbral (retiro/aporte/transferencia/turno/pago a negocio/devolución), las simultáneas de R6 y la carga sin tipo de cambio.

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/a1-auditoria-20261225`
- Peldaño de evidencia: la auditoría es `DISCOVERED` (lectura de código); las celdas ejecutadas son `VERIFIED` por observación en runtime. Primera tanda contra `dev d3d7f9ca5`; vuelta P1 dinero contra el banco `dev 6bbe43ddd` + pila (#993/#1053/#1007), worktree `wip/a1-banco-p1-20261225`, 17 servicios + Kong + NGINX reales (almacén S3 y correo, dobles; datos sintéticos).

## Completado
| ID | Qué se logró | Comando de verificación | Resultado |
|---|---|---|---|
| H1.S1.M1 | Huecos sin dueño avisados a la orquestadora | `send_message` | PASS: dos mensajes entregados |
| H1.S1.M2 | `AUDITORIA.md`: cada frase del pedido y las 70 brechas con veredicto y evidencia | `evidencia/ids-inventario.txt` | PASS: 70 IDs, 0 faltantes |
| H2.S1.M1 | `MATRIZ.md`: 39 flujos × 3 escenarios | `evidencia/matriz-completa.txt` | PASS: 117 celdas, 0 vacías |
| H2.S1.M2 | Reparto en tres sesiones sin pisarse | mismo archivo | PASS: 39 flujos, 0 repetidos |
| H3.S1.M1 | 17 servicios de `dev` arriba y sanos | readiness de cada uno | PASS |
| H3.S1.M2 | Celdas de mayor daño de dinero, acceso y grupo ejecutadas | `evidencia/celdas-dev.md` | PASS con hallazgos; cuadre final 0 descuadrados, 0 personas negativas |
| H4.S1 | Banco dev 6bbe43ddd + pila armado y stack UP | `git log` worktree + salud | PASS: merge limpio de 2bbc3f7f8; 22/23 healthy |
| H4.S2.M3 | Pagar cuota — comportamiento correcto | `evidencia/p1-dinero/cuota.log` + SQL | PASS: idempotencia 1 cobro; centavo→422; inválidos 400/410/422; cuadre 0/0 |
| H4.S3.M1 | Umbral acumulado por HTTP (recarga/transferencia) | `pruebas_umbral.py` (fuera del repo) | PASS: rechazo limpio sin plata a medias; detalle a orquestadora+E18 |
| H4.S3.M4 | 2ª entrega UIF E18 (`958cae3c`): carga cruzando el umbral + CORTE operación/registro (dos lados) | `umbral_http.py`, `corte_uif.py`, `corte_outbox.py` (fuera del repo) | PASS (VERIFIED): carga debajo acredita sin registro; la que cruza 200 + 1 registro; reintento no duplica. CORTE consumidor (apagar cumplimiento) y CORTE productor (pausar núcleo con el evento sin publicar en el outbox, kill+start): la operación se completa igual y al volver el registro ni falta ni se duplica; cuadre 0/0 en todo |
| H4.S3.M5 | 2ª entrega UIF E18 (`958cae3c`): carga SIN tipo de cambio | `sin_tc.py` (fuera del repo; perturbación reversible declarada de `catalogo.tipo_cambio`) | PASS (VERIFIED): con BOB→USD ausente la carga ACREDITA igual (tope BOB) y queda `PENDIENTE_TIPO_CAMBIO` sin registro; restaurada la cotización, la puesta al día (PT2M) la mide y registra (EVALUADA, registro=1); TC restaurado exacto; cuadre 0/0 |
| H4.S3.M6 | 2ª entrega UIF E18 (`958cae3c`): SIMULTÁNEAS (caso (b) de R6) | `simultaneas.py` y `simult_a_sintope.py` (fuera del repo) | PASS (VERIFIED): 10×250 USD a la vez → 2 registros; 4×6.970 BOB (1.001 USD) a la vez en REFORZADA → 4 registros, **sin tocar topes** (por indicación de R6; tope OPERACION intacto en 7.000); coinciden con lo esperado por R6; el lock por persona midió sin perder ni duplicar; cuadre 0/0 |
| H4.S3.M7 | RETIRO cruzando el umbral UIF (CU-11) sobre `eeabc58c`(#1081)+#1095 | `retiro_uif.py` (fuera del repo; receta de T2) | PASS (VERIFIED), cuadre 0/0 en todos: **suma** carga 900 USD (0 reg)+retiro 150 USD→1 registro al RETIRO_BILLETERA (comparten PCC-01 i); **rechazo** retiro sin 2º factor→422, no asienta→0 registros; **reversa** retiro PAGADA cruza→registro 1, reverso CU-14 (doble control riesgos)→REVERSADA, dinero devuelto, registro QUEDA=1 (append-only); **concurrente** carga+retiro a la vez→acumulado cruza→1 registro. El registro se crea al asentarse (desembolso PAGADO) |
| H4.S3.M8 | Topes de retiro #1095 (cupo): idempotencia / rechazo / reversa | `retiro_uif.py` idem/rechazo_cupo/reversa_cupo (fuera del repo) | PASS (VERIFIED), cuadre 0/0: misma Idempotency-Key → misma orden y cupo gastado una vez; desembolso RECHAZADO → orden RECHAZADA → cupo vuelve, retira de nuevo; reverso CU-14 → REVERSADA → cupo vuelve. Cupo observado como órdenes activas de `orden_retiro`. (Cantidad/día: T2; borde 00:00: cubierto por `CU40HoraDeLaPazTest` de #1095, reloj inyectado) |
| H4.S3.M9 | TRANSFERENCIA cruzando su umbral (ROG-03 g) con grupo montado | `grupo_umbral.py` (fuera del repo; guion reutilizable) | PASS (VERIFIED), cuadre 0/0: grupo creado + receptor unido (el alias del participante es su NOMBRE); 2 transferencias de 503 USD → acumulado 1.006 USD cruza TRANSFERENCIA_BILLETERA ROG-03 g (ventana propia) → 1 registro de transferencia (+1 de carga por el fondeo, en otra ventana) |
| H4.S3.M10 | SEGURIDAD del destino-por-nombre (P0 de la orquestadora) | `grupo_umbral.py` caso `nombres` (fuera del repo) | PASS (VERIFIED) — **NO HAY P0**, cuadre 0/0: con 2 participantes ACTIVO del mismo nombre, el ambiguo RECHAZA (destino None, nunca elige uno); ajeno de otro grupo RECHAZA (solo compañeros); resolver+tocayo→transferencia rechazada, dinero a nadie. Hallazgo menor: código AP-CU12-02 ("no existe") en vez de AP-CU12-20 ("más de una"); el emisor solo ve cuenta enmascarada (sin nombre) para distinguir |

## A medias
### H4.S3.M11 — Ciclo de grupo iniciado (aporte+transfer suman / cuota por QR / entrega del pozo)
- **Qué anda:** (1) aporte de cuota 600 USD (pago-con-saldo, `APORTE_A_GRUPO`) no registra solo (debajo) y, sumado a una transferencia de 450 USD, cruza → 1 registro `TRANSFERENCIA_BILLETERA` (misma ventana ROG-03 g); VERIFIED, cuadre 0/0. (3) la entrega del periodo se crea con el **pozo COMPLETO**: `bolsa_bruto=12.528,00 = neto`, `deducciones=0`, sin comisión del organizador (RN-18); integridad VERIFIED, cuadre 0/0.
- **Desembolso de la entrega — VERIFIED (con cuenta de cobro del beneficiario):** PROGRAMADA→AUTORIZADA→ENTREGADA; `orden_desembolso` = 1, ACREDITADA, monto 12.528,00 (= pozo, sin comisión), referencia ACH-SIM; la plata llegó al banco del beneficiario (simulado TEST) una sola vez, cuadre 0/0. SIN cuenta de cobro: queda PROGRAMADA (retenida, sin plata a medias). El corazón del producto se vio terminar.
- **Entrega retenida por falta de cuenta (pedido (C) de la orquestadora) — 3 sub-chequeos** (corrección: el frontend SÍ está en este repo, bajo `apps/`):
  - (a) **¿Se entera el beneficiario y puede actuar? PANTALLA sí (bien resuelta); AVISO proactivo no.** La app Flutter tiene "Cobrar mi turno" (`apps/movil/lib/pantallas/pasanaku/cobro/`) con estado vacío orientador — `'Todavía no tenés una cuenta para cobrar'` / `'Registrá una cuenta a tu nombre. Te depositamos ahí el pozo de tu turno.'` — formulario CU-18 (`formulario_de_cuenta.dart`, conserva lo escrito ante rechazo y bloquea doble envío), estados pendiente/en-revisión/rechazada y **"Espera de seguridad"** con su explicación del enfriamiento y "Va a poder recibir desde"; entrada también desde el perfil ("Mi cuenta de cobro"). Cumple reglas 95.2/95.3 (DISCOVERED por lectura del front). **Lo que falta** (VERIFIED por consulta a la base del backend): el catálogo cerrado de tipos notificables (40) **no** tiene un evento que dispare en el momento en que la entrega queda retenida por falta de cuenta verificada — hay `SORTEO_REALIZADO` y `TURNO_PROXIMO` (le avisan que el turno llega) y `ENTREGA_ACREDITADA` (después de pagar), pero `DesembolsoAutomatico` devuelve `ESPERA_DESTINO` **en silencio** (leído); el beneficiario realmente retenido en la base lleva **11 h** en PROGRAMADA sin un aviso específico de "tu pozo está listo pero te falta la cuenta". Los avisos llevan `ruta` (deeplink), así que el empujón, si se creara, podría abrir la pantalla directamente. → **el "no" a avisar es el empujón proactivo, no la pantalla.**
  - (b) **¿Lo ve la empresa? SÍ.** Backoffice `mesa-de-entrega` (`apps/backoffice/.../operacion/entregas`) + dos indicadores de tablero: `ENTREGAS_PENDIENTES` ("Entregas pendientes") y `TIEMPO_TURNO_DESEMBOLSO` ("Días del turno al desembolso" = antigüedad), grupo "Turnos y entregas" (`catalogo-de-tableros.ts`). En backend `ConsultarEntregas` lista `PROGRAMADA` (filtro `POR_AUTORIZAR`) e `IndicadoresDeEntregas` publica ambos; la base da `now()-fecha_programada`. DISCOVERED (front+backend) + base.
  - (c) **¿Sale sola al cargar la cuenta + pasar el enfriamiento? VERIFIED por HTTP+base** (guion `grupo_umbral.py` caso `salida_automatica`, grupo 4783aa8f, pozo neto 12.528,00; barrido `BarridoDeEntregaAutomatica` cada PT1M con `@SchedulerLock`). Recaudé el periodo con el beneficiario SIN cuenta de cobro y observé la secuencia completa: **(1)** sin cuenta, tras 80 s (>1 barrido) la entrega queda **PROGRAMADA, `orden_desembolso`=0** (retenida en silencio, `ESPERA_DESTINO`); **(2)** con cuenta A verificada pero el enfriamiento aún corriendo, tras 80 s sigue **PROGRAMADA/0** (el enfriamiento sostiene); **(3)(i) cambio de cuenta estando retenida**: la cuenta B pasa a principal con su propio enfriamiento, tras 80 s sigue **PROGRAMADA/0** → **cambiar la cuenta re-espera**; **(4)** al pasar el enfriamiento de B el barrido la toma y entrega: **ENTREGADA, `orden_desembolso`=1, ACREDITADA, monto 12.528,00 = neto**, una sola vez; cuadre descuadrados=0, negativos=0. **Doble desembolso (ii):** no forcé dos barridos literalmente simultáneos (el `@SchedulerLock` lo impide por diseño con una sola instancia); observé que a lo largo de 4+ ciclos de barrido se creó **exactamente 1** `orden_desembolso` (garantía por `@SchedulerLock` + índice único `uq_orden_desembolso_viva_por_entrega`). La DURACIÓN del enfriamiento se aceleró por SQL declarado (futuro para observar el gate, pasado para observar la salida); su EXISTENCIA y su gate (retiene mientras es futuro, libera al pasar) son del producto.
- **Cargar billetera por QR → pagar cuota con ese saldo (pedido (A) de la orquestadora) — VERIFIED, cuadre 0/0:** persona REFORZADA carga 4.176 BOB (600 USD) por `medio:QR` (`/billetera/recargas` + webhook `/recargas-de-prueba/{id}/pago`), orden ACREDITADA; **re-disparo del mismo webhook con la misma clave (UUID) = HTTP 200 idempotente, saldo quedó 4.176 (no 8.352)**. Luego `pago-con-saldo` de la cuota → saldo final 0,00. En el libro UIF (`cumplimiento.operacion_evaluada_uif`) la persona queda con **exactamente dos filas: `CARGA_BILLETERA/RECARGA/EVALUADA` (la carga, 1 vez) y `TRANSFERENCIA_BILLETERA/APORTE_A_GRUPO/EVALUADA` (el aporte, 1 vez)** — sin fuga ni doble conteo; cuadre descuadrados=0, negativos=0. Guion `grupo_umbral.py` caso `carga_qr_cuota` (fuera del repo).
- **Qué falta exactamente:** solo la **cuota por QR externo** (caso 2), **DISCOVERED** con hallazgo de runtime: tras iniciar el grupo las cuotas NO tienen `aportes.orden_cobro` (=0), así que el banco de prueba `POST /qr/simulador/grupos/{gid}/avisos-de-pago {alcance:TODOS}` responde 200 con `resultados:[]` (nada que avisar). Para pagar una cuota por QR hay que GENERAR primero su orden de cobro (la persona elige pagar por QR); no localicé esa ruta (`cobroDeCuotaRetirado` CU-21 retirado→410; `enrutarCobro` CU-99 enruta una orden ya existente). Por código, el webhook CU-100 salda la orden sin débito en la billetera del pagador → no hay `APORTE_A_GRUPO` del pagador. «No acumula para el pagador» se lo lleva la orquestadora a Cumplimiento.
- **Dónde quedó:** guion reutilizable `grupo_umbral.py` caso `ciclo` (fuera del repo, por repo público/método explotable). Reportado a la orquestadora; escalado el pedido de "dejar el guion en la rama" por el conflicto con el repo público.

### H3.S1.M2 — Pasada final sobre `dev` completo
- **Qué anda:** A1 ejecutó dinero (recarga, transferencia, concurrencia, un servicio caído a mitad, cada dependencia en pausa), acceso (alta, ingreso, sesión, segundo factor) y el ciclo de grupo entero (alta → cuota → sorteo → entrega → reversa → 2.º período). El mayor cuadra en todo: 300,00 = contrato = pozo; 0 asientos descuadrados; 0 billeteras de personas en negativo. El detalle por celda está en `evidencia/celdas-dev.md`.
- **Qué no anda / qué falta exactamente:** las celdas de marketplace, proveedores (KYP), publicidad, links (P2) y soporte, avisos, autenticador, operación (P3) no las ejecutó A1 — van a las sesiones probadoras P2 y P3, que no deben probar lo que escribieron. La `MATRIZ.md` las deja listas.
- **Dónde quedó:** la rama `claude/a1-auditoria-20261225`, con documentos. Los guiones y las salidas con pasos NO están en el repositorio (decisión de la orquestadora por tratarse de un repo público): viven fuera y se pasaron por mensaje a las dueñas.

### H4.S2.M1 — Retirar (vuelta P1)
- **Qué anda:** la cotización de retiro responde y los controles negativos frenan: sin cuenta de cobro registrada → `422 AP-CU11-04`, saldo intacto; cuadre del mayor 0/0. La cotización de 100,00 devuelve `comision=0,00 · gratuita=true`.
- **Qué no anda:** el retiro no cobra comisión (sale gratuita) — hallazgo de dinero, coincide con la pista de T2 (la rama no alinea el concepto de tarifa del retiro). No es descuadre; es comisión no cobrada.
- **Qué falta exactamente:** el camino feliz y la idempotencia en vuelo (incl. repetir con orden `EN_PROCESO`) exigen la evidencia step-up (JWT de `identidad`, un solo uso, ligado a cuenta+destino+monto); los cubre T2 con `CU11…Test`. Faltan además los casos cuenta-sin-verificar y cuenta-ajena (la fuente del documento del usuario está en el expediente KYC, no en `identidad.usuario`).
- **Dónde quedó:** `evidencia/p1-dinero/retiro.log` y `resumen.md`; guion `pruebas_retiro.py` fuera del repo. El hallazgo de comisión 0 se avisa a tarifas/E1 y a la orquestadora.

### H4.S2.M2 — Pagar a negocio (vuelta P1)
- **Qué anda:** nada ejecutado todavía; el contrato está localizado.
- **Qué no anda / falta:** `POST /publicidad/compras` exige `publicacionId` de una oferta de tienda y **no hay ninguna sembrada** (0); el stack no trae un aliado con catálogo. Hay que armar el lado del aliado (negocio + publicación) para comprar.
- **Qué falta exactamente:** crear/sembrar un aliado con una publicación, luego comprar (`RETENIDA`), confirmar entrega (`PAGADA`) y liberar; el tope aplicable es el del concepto `TRANSFERENCIA`. La orquestadora pidió armarlo sobre la punta de E3 (#977, `ae0f18540`+) como guion reutilizable, en 3 escenarios (feliz; límite: última unidad / dos compradores a la vez / saldo justo; peor: negocio suspendido en el medio / servicio caído / código vencido).
- **Dónde quedó:** sin código propio; contrato nombrado en `evidencia/p1-dinero/resumen.md`. A la espera de la guía de E3 (`session_017i5ctBURBSwpPCPX8k6REh`) y de decidir si el banco se rebasa a la punta #977. T2 está con los retiros.

### H4.S3.M2 — Umbral UIF real de E18 (corrección) — cerrada contra un DOBLE (regla 65)
- **Qué anda:** nombré el contrato (1.000 USD acumulados / 3 días por persona y concepto; TC sintético 0,143678; sin arreglo → rechazo entero; con arreglo → completa + 1 registro PCC-01 en carga/retiro o ROG-03 en transf/aporte; respuesta a la persona igual que cualquier operación) y lo **simulé en los tres niveles** contra un doble declarado: `guiones/doble_umbral_uif.py` → 10/10 OK (ACEPTADO 999,99; LÍMITE 1.000,00; INVÁLIDO 1.000,01 / 9.000 / moneda cruzada BOB→USD), con y sin el arreglo. El tipo de cambio `catalogo.tipo_cambio` está sembrado; el camino de elevación de nivel por KYC está localizado (`/usuarios/{id}/kyc`, `/kyc/diligencias-reforzadas/comprobacion`).
- **Mecanismo real localizado y leído en #977:** trigger `nucleo_financiero.movimiento_billetera → tg_movimiento_umbrales_uif` (AFTER INSERT) → `aportes.fn_uif_registrar_operacion`; umbral `catalogo.umbral_reporte_uif` CARGA_BILLETERA = 1.000 USD acumulado; TC 0,143678 (6.960 BOB = 1.000 USD). **Hallazgo (por lectura de código): la función SOLO REGISTRA (INSERT en `registro_operacion_relevante`, sin `RAISE`) → en #977 la operación que cruza el umbral se COMPLETA y queda el registro; NO se rechaza.** El bug de «rechazo entero» que E18 reprodujo en dev 37de3ef7 no está en esta punta (parece corregido vía #1021/#1024/#1027 que #977 integra). Preguntado a E18 para confirmar.
- **Qué falta exactamente:** confirmar ese comportamiento por HTTP (regla 80.5.10: el doble y la lectura no reemplazan el runtime). Hay cuentas semilla de nivel alto (REFORZADA 12, AMPLIADA 1, ESTANDAR 6) reusables para cruzar 6.960 BOB sin que el tope de núcleo SIMPLIFICADA (6.000/mes) corte; falta poder autenticarse como una (credenciales semilla) o el flujo real de elevación de nivel por kyc. Mi hueco: **carga por webhook + retiro + aporte por HTTP**.
- **EJECUTADO por HTTP (antes, carga) en #977:** cuenta sembrada REFORZADA (preparación declarada), TC 0,143678. 1ª carga 4.200 BOB (603 USD, debajo)→201 ACREDITADA sin registro; 2ª carga 2.800 (acum 1.006 USD, cruza)→**409 R-UIF-03**, orden PENDIENTE, saldo intacto, cuadre 0/0. **Confirma por runtime el bug: la operación que cruza el umbral se rechaza entera, y la persona ve un 409 que expone el código UIF (debería ser respuesta normal).** Con el pago de prueba no hay plata a medias.
- **EJECUTADO el «DESPUÉS» por HTTP** sobre la pila E1(#1081)+E18(`0a00ab02`), flujo realista (nivel elevado por CU-02): 1ª carga debajo→201 sin registro; 2ª carga cruza→**200 ACREDITADA, registros UIF 0→1, cuadre 0/0**. Antes/después confirmado (ANTES 409 R-UIF-03 sin mover saldo; DESPUÉS 200 + 1 registro, respuesta normal). Reintento idempotente (pago repetido + `/acreditacion` Tesorería): no duplica saldo/movimientos/registro.
- **EJECUTADO el CORTE operación/registro de la 2ª entrega** (`958cae3c`, mecanismo Kafka `transaccion_aplicada`→`ConsumidorDeOperacionesKafka`→`RecibirOperacionUif`, dedup por `eventoId`): con `aportaya-cumplimiento` APAGADO la carga que cruza acredita igual (200, registro=0 mientras está caído) → desacople op/registro; al volver (healthy 12 s) registro=**1 (NO FALTA)**; +20 s sigue **1 (NO DUPLICA)**; cuadre 0/0. Peldaño VERIFIED (regla 98.8: dependido roto apagando el contenedor).
- **Dónde quedó:** bancos UP (pila `958cae3c`+#1095 para el corte; pila E1+E18 para antes/después); evidencia fuera del repo (datos sintéticos); reportado a orquestadora y E18. Caso de CARGA del umbral CERRADO en sus seis variantes (debajo/cruza/reintento, corte consumidor, corte productor/outbox, sin-TC, simultáneas). PENDIENTE: el resto de operaciones cruzando el umbral — RETIRO (ver M7, flujo mapeado), aporte, transferencia, cobro de turno, pago a negocio, devolución; y el webhook real `/acreditacion` para el caso plata-a-medias del proveedor.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| Desembolso efectivo de la entrega + cuota por QR externo | TODO | De M11 (A MEDIAS): el pozo se entrega COMPLETO (integridad VERIFIED) pero el desembolso ACH al beneficiario quedó PROGRAMADA (requiere su cuenta de cobro verificada + la saga de ejecución). La cuota por QR externo (caso 2) quedó DISCOVERED (necesita el flujo enrutarCobro+pasarela CU-99/100). Para la pasada final |
| Topes de retiro #1095: cantidad/día | TODO | Lo toma T2 (4º de SIMPLIFICADA→AP-CU40-03). El borde 00:00:00 La Paz ya está cubierto por `CU40HoraDeLaPazTest` de #1095 (reloj inyectado). El cupo (idem/rechazo/reversa) verificado en M8 |
| Ejecución de P2 y P3 | TODO | Las sesiones probadoras que la orquestadora asigne |
| Segunda vuelta tras corregir los hallazgos | TODO | Que las dueñas corrijan (E17, E6+E15, E10+E6, E1, aportes) |

## Hallazgos
El detalle de cada uno (qué se observó, con qué datos y qué control falta) se pasó por `send_message` a la orquestadora y de ahí a cada dueña; no se escribe acá por ser un repositorio público. Resumen por prioridad y dueña:

| Prio | Área | Dueña asignada |
|---|---|---|
| P0 | Recuperación de acceso de una persona | E17 + E2 |
| P1 | Validación de los datos del alta en el servidor | E17 |
| P1 | Freno por intentos fallidos de ingreso | E17 |
| P1 | Alarma de operación sin asiento (leído) | E6 + E15 |
| P2 | Disponibilidad tras reiniciar un servicio | E10 + E6 |
| P2 | Mensaje cuando no se puede comprobar el destino de una transferencia | E1 |
| P2 | Transferencia a la propia cuenta | E1 |
| P1 | Comisión del retiro sale 0,00 (concepto de tarifa desalineado en la rama) | tarifas / E1 |
| P1 (TEST) | Verificar la identidad NO sube el nivel de la cuenta: queda SIMPLIFICADA (tope más bajo). Falta el evento identidad→núcleo que eleve `nivel_debida_diligencia`; no existe | identidad + núcleo-financiero |
| P2 | Tope de saldo por nivel de debida diligencia no se aplica en la recarga | núcleo-financiero + cumplimiento |
| ~~A confirmar~~ RETRACTADO | `pago-con-saldo` con saldo insuficiente: **se comporta bien** (422 AP-CU21-03, cuota PENDIENTE). Mi hallazgo previo del centavo era falso | — |
| P3 | Error genérico ante importe cero o dato inválido | E1 |
| P2 | Entrega retenida por falta de cuenta de cobro: la **pantalla** "Cobrar mi turno" (app) y el backoffice (entregas pendientes + antigüedad) SÍ están bien resueltos; lo que falta es un **aviso proactivo** que dispare cuando el pozo queda retenido por cuenta faltante/no verificada (el catálogo de avisos no lo tiene; la entrega espera en silencio). | notificaciones + entregas |

Ninguno de estos hallazgos implicó pérdida de dinero, descuadre del mayor ni billetera de persona en negativo: el cuadre final quedó en 0 y 0.

## Evidencia
```text
AUDITORIA.md              70 IDs del inventario, 0 faltantes
MATRIZ.md                 117 celdas, 0 vacías; 39 flujos, 0 repetidos
celdas-dev.md             resultado por celda (sin pasos), cuadre final 0 | 0
p1-dinero/cuota.log       pago de cuota: idempotencia, centavo 422, inválidos; cuadre 0/0
p1-dinero/retiro.log      cotización (comisión 0) + controles negativos; saldo intacto
p1-dinero/resumen.md      resumen por operación + no cubierto
```
- Capturas: ninguna; A1 no cambió pantallas.
- Guiones (`pruebas_cuota.py`, `pruebas_umbral.py`, `pruebas_retiro.py`) y el detalle del umbral: fuera del repositorio; el umbral se pasó por mensaje a la orquestadora y a E18.

## No cubierto
- Marketplace, KYP, publicidad, links, soporte, avisos, autenticador y operación: repartidos a P2 y P3.
- Un teléfono real, la cámara, el servidor de TEST y el correo real: todo fue por HTTP contra el stack local.
- El contenido de las pruebas automáticas citadas en la matriz: verificadas por nombre de archivo, no auditadas por dentro.

## Desvíos del plan
- Se movieron cuota, entrega, mora y garantía al lote de Dinero porque comparten el mayor.
- A pedido de la orquestadora, los guiones y sus salidas se sacaron de la rama tras un primer push; siguen en el historial de git, que no se reescribe por decisión de la casa.

## Riesgos residuales
- Un commit anterior de esta rama conserva los guiones y las salidas con pasos. Si importa que no queden en un repositorio público, hay que reescribir el historial de la rama, y eso lo decide quien corresponda.

## Decisiones y ambigüedades
- «Necesito un grafana y…»: la frase del pedido quedó cortada. A confirmar con el usuario qué seguía.
- «PIN, huella o código»: solo hay código (autenticador y correo). A confirmar si alcanza o si falta PIN/huella.
- Supuesto: la cuenta de retiro es la misma que la de cobro (confirmado por el usuario según `REGLAS-SESIONES.md`).
