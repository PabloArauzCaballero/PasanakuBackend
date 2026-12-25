# Plan — A1: auditoría del pedido original y matriz de tres escenarios

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend (solo documentos) · Predecesor: `docs/trabajo/2026-12-25-brechas-experiencia/` (rama `claude/happy-hopper-tvzma3`)
- Resultado observable: quien orquesta sabe, frase por frase, qué parte del pedido está en `dev`, qué está en una rama, qué falta y quién lo tiene; y tres sesiones pueden ejecutar una matriz de casos sin pisarse.
- Kill-test: buscar en `AUDITORIA.md` una frase del pedido o un ID del inventario que no tenga fila.

## Alcance
- IN: auditar, diseñar la matriz, repartirla, ejecutar contra `dev` las celdas de mayor daño sin prueba.
- OUT: corregir producto, fusionar, abrir PR, tocar TEST o servidores.
- Ambigüedades registradas: «Necesito un grafana y» quedó cortado en el pedido; se audita lo escrito y se pregunta el resto al usuario.

## H1 — Saber qué falta
**CA:** Dado el pedido original, cuando se lee la auditoría, entonces cada frase y cada brecha tiene veredicto, evidencia y camino en pantalla.
**DoD:** todas las filas en HECHO.
**Estado:** EN CURSO

### H1.S1 — Auditoría
**CA:** ninguna frase ni ID sin fila.
**DoD:** el conteo de IDs del inventario coincide con el de la auditoría.
**Estado:** EN CURSO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Mandar los huecos sin dueño a la orquestadora | mensaje entregado | respuesta de `send_message` | HECHO (entregado 05:12 UTC) |
| H1.S1.M2 | `AUDITORIA.md` completa | todos los ID presentes | `evidencia/ids-inventario.txt` → 0 faltantes | HECHO (70 IDs, 0 faltantes) |

## H2 — Saber qué probar
**CA:** Dado un flujo, cuando una probadora abre la matriz, entonces tiene datos, pasos y resultado esperado en tres escenarios.
**DoD:** todas las filas en HECHO.
**Estado:** TODO

### H2.S1 — Matriz y reparto
**CA:** cada flujo con sus tres escenarios y su prueba existente, o «sin prueba».
**DoD:** ninguna celda vacía.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H2.S1.M1 | `MATRIZ.md` | ninguna celda vacía | `evidencia/matriz-completa.txt` → 0 vacías | HECHO (117 celdas, 0 vacías) |
| H2.S1.M2 | Reparto en tres sesiones | cada flujo en una sola sesión | mismo archivo → 0 repetidos | HECHO (39 flujos, 0 repetidos) |

## H3 — Probar lo más dañino en `dev`
**CA:** Dada una celda de alto daño sin prueba, cuando se ejecuta contra servicios y base reales, entonces queda PASS, FAIL o BLOCKED con salida.
**DoD:** todas las filas en HECHO.
**Estado:** TODO

### H3.S1 — Ejecución
**CA:** cada celda elegida tiene salida literal.
**DoD:** archivos en `evidencia/`.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Servicios de `dev` levantados con rol real | salud 200 | `curl /actuator/health` → UP | HECHO |
| H3.S1.M2 | Celdas de mayor daño ejecutadas | cada una con veredicto | `evidencia/celdas-dev.txt` | HECHO |

## H4 — Pruebas P1 dinero (vuelta adelantada)
**CA:** Dada cada operación de dinero sobre `dev 6bbe43ddd` + pila aprobada (#993 95a4a1553, #1053 386df0122, #1007 2bbc3f7f8), cuando se ejerce en los tres escenarios, entonces el saldo iguala al libro, nada se cobra dos veces y queda escrito qué ve la persona.
**DoD:** cada celda del lote de A1 con salida literal en `evidencia/p1-dinero/`; fallos a su dueña y a la orquestadora; conteo final.
**Estado:** EN CURSO
- Nota: NO es la pasada final. **Reparto final con T2 (confirmado 09:15):** T2 toma retirar (con 2.ª confirmación) y pagar a negocio (compra); **A1 toma pagar cuota (hecho) y el umbral acumulado.** El guion del alta de aliado reutilizable para E9 (portal): la orquestadora me lo pidió, pero T2 ya lo tiene armado → a coordinar para no duplicar (regla 70.4.9).
- **Banco rebasado a #977 (ae0f18540)** por orden de la orquestadora (ya contiene 6bbe43ddd + la pila 2bbc3f7f8; es superconjunto). Reconstruyendo el stack (marketplace integrado). La orquestadora habilitó arrancar sin esperar a E18/E3 (nivel de cuenta en el flujo de kyc; alta de aliado en openapi/publicidad.yaml).

### H4.S1 — Banco de pruebas
**CA:** stack local = `dev 6bbe43ddd` + los 3 commits de la pila, 17 servicios UP.
**DoD:** `curl /actuator/health` → UP en los servicios tocados; `git log` del árbol de prueba muestra los 3 commits.
**Estado:** EN CURSO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Armar árbol de prueba (dev + pila) en rama descartable local | los 3 SHAs presentes | `git log --oneline` del árbol → 3 commits | HECHO (worktree `wip/a1-banco-p1-20261225` HEAD 530069f8f; merge de 2bbc3f7f8 limpio; los 3 SHAs ancestros) |
| H4.S1.M2 | Levantar stack real sobre ese árbol | salud UP | `curl /actuator/health` → UP | HECHO (22/23 healthy; el 23º es el doble S3 sin healthcheck; entrada pública NGINX→Kong responde 401 sin token) |

### H4.S3 — Umbral acumulado (prioridad de la orquestadora; E18)
**CA:** Confirmado por HTTP real si la operación que cruza el tope por ventana se rechaza, qué ve la persona y si queda plata a medias, en carga/transferencia/cuota/compra/retiro.
**DoD:** salida literal por operación; resultado SOLO a la orquestadora y a E18 (no al repo).
**Estado:** EN CURSO
- Primer enfoque (tope de núcleo) NO era el caso de E18 — corregido por la orquestadora. Queda como hallazgo aparte el SALDO_MAXIMO por nivel (núcleo+cumplimiento).
- **Caso REAL de E18 (a reproducir por HTTP):** umbral **UIF = 1.000 USD acumulados en 3 días, por persona y por concepto** (trigger de base dentro de la transacción del movimiento). En el banco (sin el arreglo de E18) la operación que ALCANZA el umbral **se rechaza entera** (bug). Con su arreglo se completa y queda UN registro (PCC-01 en carga/retiro, ROG-03 en transferencia/aporte), respuesta a la persona igual que cualquier operación.
- Datos: tipo de cambio sintético 0,143678 → 1000 USD ≈ 6960 BOB; **persona NUEVA por caso** (acumula entre corridas); **cuenta de NIVEL ALTO por el camino real de verificación** (no edición de base), para que el tope de núcleo no corte antes.
- **Mi hueco asignado (lo que E18 NO probó por HTTP): RETIRO y APORTE** cruzando el umbral. Casos: partir de 600 USD movidos; 2.ª operación 399,99 / 400,00 / 400,01 / 9000; dos de 600 a la vez; BOB y USD a la vez. Foco: **carga por webhook** (pasarela ya cobró cuando la base rechaza → plata a medias).

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H4.S3.M1 | Recarga y transferencia acumuladas cruzan el tope | rechazo observado + sin plata a medias | guion `pruebas_umbral.py` | HECHO (recarga OPERACION y acumulado por ventana: rechazo limpio al crear la orden, antes de cobrar, sin plata a medias, mensaje claro; transferencia: pide step-up, saldo intacto; cuadre 0. Detalle fuera del repo → orquestadora + E18) |
| H4.S3.M1b | Revisar tope de saldo por nivel de diligencia | observado si se respeta | lectura + ejecución | HECHO (hallazgo: control por nivel no aplicado en recarga; reportado a orquestadora + E18, sin método en el repo) |
| H4.S3.M3 | ¿Completar la verificación de identidad sube el nivel de la cuenta en núcleo? (camino real, sin tocar la base) | observado por HTTP + causa en código | `guiones/verificar_nivel.py` | HECHO — **P1 CONFIRMADO: NO sube.** Alta → KYC aprobado → usuario ACTIVO, nivel_kyc=BASICO, pero `cuenta_billetera.nivel_debida_diligencia` sigue SIMPLIFICADA (tope más bajo 1.000/op, 6.000/mes). `/kyc/diligencias-reforzadas/comprobacion`→403. Causa: núcleo abre la billetera SIMPLIFICADA con `identidad.usuario_registrado` y NO consume ningún evento de cambio de nivel KYC; identidad no emite uno que núcleo pueda consumir para elevar el nivel. El evento no existe. **Matiz (orquestadora): con verificación básica, SIMPLIFICADA es lo diseñado; el camino que sube es CU-02 (cumplimiento «Aumentá tu límite»).** Probé CU-02 por HTTP: `elevarDiligencia` exige rol ANALISTA_CUMPLIMIENTO (OFICIAL→403), responde 201 OBSERVADA con documentos sintéticos (faltan los válidos de ESTANDAR para llegar a PENDIENTE_2DA; segunda-revisión→422 AP-CU02-06). **Aun completando CU-02, núcleo no tiene consumidor de eventos de cumplimiento → la cuenta no cambiaría.** Precisión (orquestadora): el evento `cumplimiento.diligencia_elevada` SÍ existe (se emite por outbox); lo que falta es que alguien (núcleo) lo escuche para actualizar `cuenta_billetera.nivel_debida_diligencia`. Dueño: E1 (condición 106); le pasé resultado y guion. **«DESPUÉS» VERIFICADO por HTTP sobre la rama de E1 (#1081, 4da3df460), 5/5 PASS** (`guiones/recorrido_106.py`, fuera del repo): (1) SIMPLIFICADA recarga>1.000→422; (2) CU-02 ESTANDAR leyendo faltantes CEDULA/DOMICILIO, 1 analista no-PEP→COMPLETA; (3) nivel→ESTANDAR, `nivel_desde` fechado, bitácora CAMBIO_ESTADO SIMPLIFICADA→ESTANDAR; (4) la recarga de 1.500 pasa (201) y queda ACREDITADA; el consumo del límite vigente ESTANDAR = 2.000,00 en 2 ops tras acreditar (re-medido a pedido de E1; NO es falla — un «500» previo fue error mío de lectura por desempate de ventana_inicio entre el nivel viejo y el nuevo); (5) republicar al arrancar (11 diligencias) NO re-cambia el nivel ni suma bitácora = consumidor IDEMPOTENTE. **El arreglo de E1 cierra la 106.** Reportado a E1 y orquestadora |
| H4.S3.M2 | Caso UIF de E18 por HTTP: carga (webhook), retiro y aporte cruzando 1.000 USD/3d con cuenta de nivel alto | rechazo entero observado (bug) + qué ve la persona + plata a medias | doble + lectura del trigger + HTTP | A MEDIAS — **(a) cerrada CONTRA UN DOBLE del contrato (regla 65)**: `guiones/doble_umbral_uif.py` 10/10 OK en los tres niveles con y sin el arreglo. **(b) MECANISMO REAL localizado y leído en #977**: trigger `nucleo_financiero.movimiento_billetera → tg_movimiento_umbrales_uif` (AFTER INSERT) → `aportes.fn_uif_registrar_operacion`; umbral `catalogo.umbral_reporte_uif` CARGA_BILLETERA=1.000 USD acumulado; TC 0,143678 (6.960 BOB=1.000 USD). **HALLAZGO (por lectura): la función SOLO REGISTRA (INSERT en `registro_operacion_relevante`, sin RAISE) → en #977 la operación que cruza el umbral SE COMPLETA y queda el registro; NO se rechaza.** El bug de «rechazo entero» de E18 (dev 37de3ef7) no está en esta punta (parece corregido vía #1021/#1024/#1027). Preguntado a E18. **(c) Falta confirmar por HTTP**: hay cuentas semilla de nivel alto (REFORZADA/AMPLIADA/ESTANDAR) reusables para cruzar 6.960 BOB sin que el tope de núcleo corte; falta autenticarse como una (credenciales semilla) o el flujo real de elevación de nivel. Mi hueco: carga (webhook) + retiro + aporte por HTTP. **PLAN DE EJECUCIÓN (próximo turno, stack #977 UP):** (1) sembrar una cuenta REFORZADA como preparación declarada (el nivel real no sube; topes REFORZADA OPERACION 7.000 / MES 150.000 / SALDO_MAX 50.000 permiten cruzar). (2) Caso de E18 (CU41, TC 0,143678): CARGA 4.200+2.800 BOB (≈600+400 USD, cruza 1.000); TRANSFERENCIA 9.000×2 cargados + 6.000+4.000. ANTES (en #977, sin rama E18): la 2.ª que alcanza el umbral debe FALLAR (el INSERT viola `ck_operelev_declaracion` [PCC-01] o la FK `operacion_inicio_ventana_id` [ROG-03] → rollback de la transacción del dinero). DESPUÉS (con rama E18 `84bd9edf` unida): pasa + 1 registro. (3) Mi hueco propio es el WEBHOOK real de recarga: `/billetera/recargas/{ordenId}/acreditacion` (y `/operacion`), NO `/recargas-de-prueba/{id}/pago` que usó E18 — ahí la pasarela ya cobró cuando la base rechaza = ver plata a medias, qué responde al proveedor y qué pasa si reintenta. (4) RETIRO (doble `SegundoFactorLocal`, declararlo) y APORTE (grupo con cuota ~2.800 BOB) cruzando el umbral. Verificar siempre: estado de la orden, saldo=libro, registro, cuadre 0/0. **EJECUTADO (antes, carga) por HTTP en #977:** cuenta sembrada REFORZADA, TC 0,143678. 1ª carga 4.200 BOB (603 USD, debajo)→201 ACREDITADA, 0 registros. 2ª carga 2.800 (acum 1.006 USD, cruza)→pago-prueba **409 R-UIF-03**, orden PENDIENTE, saldo intacto, cuadre 0/0. **Confirma el bug por runtime: la que cruza se rechaza entera; la persona ve un 409 que expone el código UIF (debería ser respuesta normal).** Con el pago de prueba NO hay plata a medias. **EJECUTADO el «DESPUÉS» por HTTP sobre la pila E1(#1081)+E18(0a00ab02), flujo REALISTA sin sembrar:** nivel elevado por CU-02 real a REFORZADA (elevarDiligencia leyó faltantes CEDULA/DOMICILIO/INGRESOS/ORIGEN_FONDOS→COMPLETA, un analista); 1ª carga 4.200 (debajo)→201 sin registro; 2ª carga 2.800 (acum ~1.006 USD, cruza)→**200 ACREDITADA, saldo 4.200→7.000, registros UIF 0→1, cuadre 0/0**. Antes/después confirmado: ANTES 409 R-UIF-03 sin mover saldo; DESPUÉS 200 + 1 registro, respuesta normal, sin plata a medias. Los dos arreglos encajan (E1 sube el nivel por el camino real, E18 deja pasar+registrar). **REINTENTO idempotente (mecanismo aclarado por E6: la recarga no usa aviso firmado; el pago de prueba acredita por el camino real, Tesorería fuerza `/acreditacion` sin cuerpo):** pago de prueba repetido + `/acreditacion` por operador TESORERÍA → ambos 200, saldo 9.800→9.800, movimientos 3→3, registros UIF 1→1 = NO DUPLICA, cuadre 0/0. Caso de CARGA del umbral CERRADO (debajo/cruza/reintento). PENDIENTE: retiro (doble SegundoFactorLocal) / aporte (cuota alta) / transferencia (step-up) / cobro de turno / pago a negocio / devolución cruzando el umbral; y SIMULTÁNEAS con la punta corregida de R6 (0a00ab02 aún falla con dos a la vez) |
| H4.S3.M4 | 2ª entrega UIF de E18 (958cae3c): carga cruzando el umbral + CORTE operación/registro (matar el servicio del registro) | carga antes/cruza/reintento + «no falta/no duplica» al caer y volver el dependido | `guiones/umbral_http.py` y `guiones/corte_uif.py` (fuera del repo) | HECHO — **Pila `958cae3c (2ª entrega) + #1095` (sin #1081), nivel sembrado REFORZADA (preparación declarada), por HTTP.** Mecanismo de la 2ª entrega (leído en código): nucleo publica `aportaya.nucleo_financiero.transaccion_aplicada`; cumplimiento lo consume en `ConsumidorDeOperacionesKafka→RecibirOperacionUif` con entrega al-menos-una-vez + dedup transaccional por `eventoId` (`consumidos`) y puesta al día por secuencia de respaldo. **(a) Carga:** 1ª 4.200 BOB (603 USD, debajo)→201 ACREDITADA, 0 registros; 2ª 2.800 (acum ~1.006 USD, cruza)→200 ACREDITADA, saldo 4.200→7.000, registros UIF 0→1, respuesta normal; reintento (pago repetido + `/acreditacion` Tesorería)→no duplica (saldo/movimientos/registros constantes), cuadre 0/0. **(b) CORTE op/registro (regla 98.8, dependido apagado de verdad):** con cumplimiento ARRIBA la 1ª carga debajo no registra; `docker stop aportaya-cumplimiento`; la 2ª carga que CRUZA con el servicio CAÍDO → recarga 201, pago 200, orden ACREDITADA, saldo movido, registros UIF=0 mientras está caído, cuadre 0/0 → **desacople op/registro confirmado**; `docker start` → healthy 12,1 s → registros UIF=**1 (NO FALTA)** consumido al reconectar a Kafka; +20 s → sigue **1 (NO DUPLICA)**, cuadre 0/0. Peldaño VERIFIED. **(c) 2º CORTE — productor/outbox (matar NÚCLEO entre confirmar y publicar, pedido de la orquestadora):** núcleo escribe `transaccion_aplicada` en su outbox `nucleo_financiero.evento_dominio` (`publicado_en` NULL) dentro de la transacción del dinero; relevo PT1S publica tras el commit. Determinista (postgres es otro contenedor): carga que cruza→pago 200/ACREDITADA→PAUSA inmediata de núcleo→el evento quedó con `publicado_en` NULL (ventana atrapada, commit sin publicar), registros UIF=0, cuadre 0/0; `kill`+`start` núcleo (healthy 12 s)→al volver el relevo publica (sin_publicar→0)→cumplimiento consume→registros UIF=**1 (NO FALTA)**; +20 s sigue **1 (NO DUPLICA)**, cuadre 0/0. Peldaño VERIFIED (regla 98.8, productor roto a propósito). Ambos lados (consumidor y productor) cubiertos. Reportado a E18 + R1 + R6 + orquestadora. **No cubierto:** carga SIN tipo de cambio → ver M5; las simultáneas de R6 |
| H4.S3.M5 | 2ª entrega UIF de E18 (958cae3c): carga SIN tipo de cambio (caso (a) de la orquestadora) | acredita igual + queda pendiente sin registro + registra al volver la cotización | `guiones/sin_tc.py` (fuera del repo) | HECHO — **Pila `958cae3c`+#1095 UP, REFORZADA sembrada, por HTTP. Perturbación DECLARADA y REVERSIBLE** (regla 97: no es corrección de dato; stack local descartable, único actor): corrí las filas `BOB→USD` de `catalogo.tipo_cambio` `+3 años` (lookup `fecha<=hoy` queda vacío) y las devolví con el inverso; huella (conteo) y vigentes(<=hoy) 62→0→62 idénticos antes/después; `finally` restaura siempre. **Mecanismo:** `EvaluarOperacionUif` — si `tipoDeCambioAUsd` está vacío → `guardar(PENDIENTE_TIPO_CAMBIO)` sin registrar; `PuestaAlDiaDeOperaciones` (PT2M) reintenta. **Resultado:** con TC ausente, dos cargas 4.200+2.800 BOB → **ambas ACREDITAN** (orden ACREDITADA, saldo 0→7.000; tope REFORZADA de RECARGA es BOB, no necesita TC), cumplimiento deja 2 `operacion_evaluada_uif.estado=PENDIENTE_TIPO_CAMBIO`, **registros UIF=0**, cuadre 0/0 → la plata no se bloquea y el registro no se inventa ni se pierde. Restaurada la cotización, la puesta al día midió en 34,5 s → **registros UIF=1, estados EVALUADA,EVALUADA**, cuadre 0/0. Peldaño VERIFIED. Reportado a E18 + orquestadora |
| H4.S3.M6 | 2ª entrega UIF de E18 (958cae3c): SIMULTÁNEAS (caso (b) de R6) | el conteo de registros bajo concurrencia coincide, sin perder ni duplicar | `guiones/simultaneas.py` (fuera del repo) | HECHO — **Pila `958cae3c`+#1095 UP (la orquestadora confirmó que es la entrega corregida; 0a00ab02 era la vieja). REFORZADA sembrada, por HTTP, pagos disparados a la vez con hilos.** El motor serializa por persona (`evaluadas.bloquearPersona`). **B) 10 cargas de 250 USD (1.740 BOB c/u) a la vez** → 10/10 ACREDITADAS, 10 `operacion_evaluada_uif` EVALUADA, **registros UIF=2** (2 acumulados; la ventana cierra en 1.000 y 2.000 USD, 2.500<3.000) = esperado de R6; cuadre 0/0; cabe en topes normales. **A) 4 cargas de 5.000 USD (34.800 BOB c/u) a la vez** → 4/4 ACREDITADAS, 4 EVALUADA, **registros UIF=4** = esperado de R6; cuadre 0/0; exigió **subir los topes REFORZADA de RECARGA/SALDO como siembra DECLARADA y REVERSIBLE** (capturados por concepto/ventana y restaurados exactos a 7.000/150.000/50.000). Veredicto PASS en ambas: bajo concurrencia no se pierde ni se duplica ningún registro. Peldaño VERIFIED. Reportado a R6 + E18 + orquestadora |
| H4.S3.M7 | RETIRO cruzando el umbral UIF (CU-11): feliz + rechazado-después-de-cruzar (qué pasa con el registro) + retiro y carga de la misma persona a la vez | registro UIF del retiro observado; rechazo no deja plata a medias; registro revertido/mantenido según corresponda | `POST solicitarRetiro` con `evidenciaMfa` ligada + registro UIF `RETIRO_BILLETERA` | TODO — **DISCOVERED (no ejecutado).** Umbral `RETIRO_BILLETERA PCC-01 i = 1.000 USD/3d acumulado`. Flujo mapeado por código: (1) registrar instrumento de cobro (`nucleo-financiero.yaml`) y verificarlo — hay doble local `VerificadorDeCuentaLocal` (`aportaya.cuentas.verificacion.modo=prueba`) o step-up de operador `POST /cuentas-bancarias/{id}/verificacion-operador` (entregas CU18); hay **enfriamiento** (`ENFRIAMIENTO_DE_CUENTA_DESTINO`; socio=PT72H). (2) **step-up LIGADO al retiro** (F1.L4.M17, `aportaya.retiro.exigir-step-up-ligado=true` por omisión): `POST /sesiones/desafios` con `ligadura`=SHA-256 de `retiro-v1\|<cuenta>\|<instrumentoDestino>\|<monto 2dec>\|<moneda>\|<Idempotency-Key>`; recuperar el OTP SEGUNDO_FACTOR del doble local (HMAC `secretos.firmar("desafio-factor", uid+":"+codigo)` en `identidad.token_verificacion`, brute-force 10⁶ como `otp_de_alta`); `verificarDesafioDeStepUp` → `evidenciaMfa`; `solicitarRetiro` con esa evidencia + `instrumentoDestinoId` + `cotizacionId` + la MISMA Idempotency-Key. **Hallazgo del pacto** `nucleo-financiero-identidad-step-up-ligado-al-retiro.json`: la verificación e2e (identidad emite + núcleo verifica la ligadura, ambos levantados) está declarada PENDIENTE — es justo el hueco que este caso cerraría. **Bloqueo de ejecución:** pedí a T2 (punta a punta) su receta HTTP de step-up+instrumento; alternativa = construir el formato `firmar`/ligadura. Posible tope temporal: el enfriamiento. No simulable con honestidad contra un doble: el valor es el registro UIF real en runtime |

### H4.S2 — Ejecución del lote de A1
**CA:** retirar, pagar a negocio, pagar cuota, cada uno feliz/peor/límite, con saldo=libro, sin doble cobro y qué ve la persona.
**DoD:** salida literal por celda en `evidencia/p1-dinero/`.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H4.S2.M1 | Retirar — feliz / peor / límite | 3 celdas con veredicto | `evidencia/p1-dinero/retiro.log` | A MEDIAS (cotización + controles negativos ejecutados: comisión sale 0,00 —hallazgo, dueño tarifas/E1—; sin cuenta de cobro → 422 AP-CU11-04, saldo intacto. Feliz e idempotencia en vuelo dependen del step-up/JWT de identidad → los cubre T2/CU11. Cuenta sin verificar/ajena sin ejecutar) |
| H4.S2.M2 | Pagar a negocio — feliz / peor / límite | 3 celdas con veredicto | `evidencia/p1-dinero/resumen.md` | A MEDIAS (no ejecutado: 0 publicaciones de tienda sembradas; requiere armar el aliado. Contrato nombrado; coordinado con T2/CU139. Pendiente por presupuesto de la vuelta adelantada) |
| H4.S2.M3 | Pagar cuota — feliz / peor / límite | 3 celdas con veredicto | `evidencia/p1-dinero/cuota.log` | HECHO (comportamiento correcto: idempotencia 1 cobro, centavo→422 AP-CU21-03, inválidos 400/410/422, cuadre 0; confirmado por SQL. Hallazgo previo del centavo RETRACTADO) |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Las ramas cambian mientras se audita | veredictos vencidos | cada fila cita el commit mirado |
| Repetir lo de T2 | trabajo doble | leer su evidencia y avisarle las celdas elegidas |
| La pila no aplica limpia sobre 6bbe43ddd | banco inválido | armar en rama descartable; si hay conflicto, avisar a la orquestadora, no forzar |
| Cobrar dos veces en una prueba real | plata sintética duplicada | toda operación con clave de idempotencia; cuadre del mayor tras cada celda |
