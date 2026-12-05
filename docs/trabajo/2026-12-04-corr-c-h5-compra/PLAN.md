# Plan — CORR-C H5: compra con retención en la tienda de aliados

- Fecha: 2026-12-04 · Repos afectados: monorepo `PasanakuBackend` · Rama: `claude/corr-c-h5-compra` (desde `origin/dev`)
- Predecesor: `docs/trabajo/2026-12-04-corr-c-marketplace/` (PLAN §H5, filas H5.S1.M1–M4; diseño y decisiones de Pablo del 2026-12-04 en `evidencia/propuesta-contrato-tienda.md`). **No se reabren**: retención 7 días; la devolución después de pagar la paga el aliado (descontada de su próxima liquidación); comisión desde `tarifas` (hoy 0).
- Resultado observable: un participante con saldo toca «Comprar con mi saldo» en una oferta de la Tienda, confirma en una hoja, y su saldo queda **retenido** 7 días; si el aliado confirma la entrega se genera **un** asiento cuadrado a favor del aliado; si no, la retención se libera sola y la compra se cierra con el stock devuelto una vez.
- Kill-test: dos `POST /publicidad/compras` con la misma `Idempotency-Key` contra base real devuelven `compraId` distintos, o generan dos retenciones.

## Alcance
- IN: `servicios/nucleo-financiero` (motivo `COMPRA_A_ALIADO`, `pagarAlAliado`, marca `ejecucion_pendiente`, evento `retencion_liberada` al vencer), `servicios/publicidad` (compra, confirmación de entrega, cancelación, consumidor del evento), modelo (`docs/entidades/10_*.puml`, `14_*.puml` → `sql/` por `scripts/generar_ddl.py`), OpenAPI de ambos, cliente Dart de publicidad, `apps/movil` (botón y hoja), `docs/Restricciones.md`, este directorio.
- OUT: Kong (`infra/gateway`, `servicios/kyc`, `docs/trabajo/2026-12-02-kong-*`); pantallas de escritorio de CORR-D (rama `claude/corr-d2-escritorio-resto`); liquidación por lote al aliado (T+N, decisión abierta de Pablo); expediente ante `COMPRA_VENCIDA` con entrega real (decisión abierta); UIF/sujeto obligado.
- Ambigüedades registradas:
  - **A-H5-1 (REV-C R-C-13)** plazo de entrega ≥ 7 días vs retención fija de 7 días. Supuesto: la retención es **7 días fijos** (decisión de Pablo) y `comprarAAliado` rechaza con 422 `PLAZO_DE_ENTREGA_FUERA_DE_RETENCION` las ofertas con `entrega_estimada_dias >= 7` (opción (a) del diseño, la más conservadora: nadie queda con una compra que vence antes de poder entregarse). Confirmar con Pablo.
  - **A-H5-2** cuenta de billetera de la compra: el cuerpo trae `cuentaBilleteraId` (el diseño no la nombra); núcleo verifica que sea del titular del token (BOLA en el dueño del dato) y que sea la billetera **personal** (nunca la del pozo, decisión 2026-12-04). Confirmar con Pablo.
  - **A-H5-4** quién actúa por el aliado: no existía vínculo usuario↔socio comercial. Supuesto: tabla nueva `representante_socio_comercial` (socio, usuario, ACTIVO/REVOCADO); sin fila nadie confirma. Su alta (pantalla o endpoint de backoffice) queda fuera de este trabajo: hoy se carga por semilla/SQL de operaciones. Confirmar con Pablo.
  - **A-H5-3** stock: `publicacion_comercial` no tiene stock hoy; se agregan `stock_total` (NULL = sin tope) y `stock_reservado` con `CHECK 0 ≤ reservado ≤ total` como pide el diseño §2.

## H5 — Compra con retención (build siguiente)
**CA:** Dado un participante con saldo, cuando compra una publicación, entonces su saldo queda retenido 7 días; si el aliado confirma la entrega se le paga, y si no, la retención se libera sola.
**DoD:** evidencia completa de las reglas 91.6 y 98.8 en `evidencia/`; regresión de `nucleo-financiero`, `publicidad` y app; `yarn lint`; PR draft a `dev` sin merge.
**Estado:** A MEDIAS — reabierto por F1-bis (ronda 2): M6–M8 HECHO; M9 A MEDIAS (CI: goldens Linux cancelado por entorno y jobs iOS todavía sin terminar en el run 47456488924); peldaño TESTED — el ensayo con los servicios levantados queda pendiente fuera del plan (ver REPORTE)

### H5.S0 — Modelo y contrato (lo que faltaba en el plan original)
**CA:** el esquema y los contratos admiten la compra sin romper a ningún consumidor (cambios aditivos).
**DoD:** `python3 scripts/generar_ddl.py` → «Sin pendientes a nivel de datos.»; deriva en verde contra base real; OpenAPI versionados (publicidad 1.2.0, núcleo 1.9.0).
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H5.S0.M1 | Modelo: motivo `COMPRA_A_ALIADO` + `ejecucion_pendiente` en `retencion_saldo`; tablas `compra_a_aliado`, `compra_a_aliado_operacion`, stock en `publicacion_comercial`; tipo de transacción `COMPRA_A_ALIADO`; cuenta de sistema obligación con aliados | el DDL generado aplica en base limpia | `python3 scripts/generar_ddl.py` + `ArranqueTest`/deriva de ambos servicios en verde → `evidencia/s0-modelo.txt` | HECHO (`evidencia/s0-modelo.txt`) |
| H5.S0.M2 | Contrato OpenAPI: núcleo 1.9.0 (`pagarAlAliado`, `marcarEjecucionPendiente`), publicidad 1.2.0 (`comprarAAliado`, `confirmarEntregaDeCompra`, `cancelarCompra`) | compila el código generado | `./gradlew :servicios:nucleo-financiero:compileJava :servicios:publicidad:compileJava` exit 0 | HECHO (núcleo 1.9.0 y publicidad 1.2.0 compilan: código generado usado por los controladores; `evidencia/s1-regresion-*.txt`) |

### H5.S1 — Compra (microtareas del plan original, tal cual)
**CA:** la compra retiene, paga una sola vez y libera una sola vez.
**DoD:** los tests de abajo en verde contra base real (Testcontainers).
**Estado:** A MEDIAS (M6–M8 HECHO; M9 A MEDIAS: falta el veredicto de goldens Linux y de los jobs iOS en la CI)

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H5.S1.M1 | `comprarAAliado` (retención CU-13 `COMPRA_A_ALIADO`, 7 días) | doble envío → mismo `compraId` | test de idempotencia con base real: `./gradlew :servicios:publicidad:test --tests '*CompraAAliado*'` | HECHO (`evidencia/s1-m1-m3-publicidad-compra.txt`: misma clave → mismo `compraId`, una retención; base real; núcleo como doble declarado) |
| H5.S1.M2 | `pagarAlAliado` solo servicio (núcleo 1.9.0), comisión desde `tarifas` (hoy 0) | un asiento cuadrado | test de asientos + cuadre desde el mayor: `./gradlew :servicios:nucleo-financiero:test --tests '*PagoAlAliado*'` | HECHO (`evidencia/s1-m2-nucleo-pago-al-aliado.txt`, regresión `evidencia/s1-regresion-nucleo.txt`) |
| H5.S1.M3 | Confirmación de entrega (BOLA) con marca `ejecucion_pendiente` + evento `retencion_liberada` | carrera resuelta, stock devuelto una vez | test de concurrencia + reloj + evento repetido (publicidad y núcleo) | HECHO (núcleo: `evidencia/s1-m2-nucleo-pago-al-aliado.txt` reloj + carrera; publicidad: concurrencia y evento repetido en `evidencia/s1-m1-m3-publicidad-compra.txt`) |
| H5.S1.M4 | Botón «Comprar con mi saldo» con hoja de confirmación (reemplaza el botón apagado) | doble envío bloqueado | test de widget `flutter test test/alianzas/` (goldens Linux: job de CI «App — goldens (Linux)») | HECHO (`evidencia/s1-m4-app.txt`: 18/18 widget, doble envío → 1 POST; peldaño VERIFIED_FUNCTIONAL_ONLY: goldens Linux y capturas por viewport/tema los juzga la CI) |
| H5.S1.M5 | F1 de la revisión independiente (`evidencia/REVISION.md`): una retención con `ejecucion_pendiente` no se puede LIBERAR por ninguna ruta (precondición en el `UPDATE`), solo ejecutar | dado un titular que libera una retención marcada → rechazo AP-CU13-03 y el pago al aliado sigue asentando | `./gradlew :servicios:nucleo-financiero:integrationTest --tests '*PagoAlAliado*'` con el caso nuevo en verde | HECHO (rojo sin el arreglo y verde con él, regresión de núcleo completa: `evidencia/s1-m5-f1-liberacion-marcada.txt`) |
| H5.S1.M6 | Núcleo: ruta de servicio para el flujo dueño de la cancelación, `POST /billetera/retenciones/{id}/liberacion-de-compra` (`liberarRetencionDeCompra`, `SERVICIO_PUBLICIDAD`; solo `COMPRA_A_ALIADO` → si no AP-CU13-05; solo LIBERA y respeta `ejecucion_pendiente` → AP-CU13-03) en el contrato 1.9.0 (todavía no liberado: aditivo dentro de este PR) | publicidad libera una retención de compra sin marca → LIBERADA y evento `retencion_liberada`; con marca → AP-CU13-03; otro motivo → AP-CU13-05; sesión de usuario → 403 | `./gradlew :servicios:nucleo-financiero:integrationTest --tests '*CierreDeCompraAAliado*' :servicios:nucleo-financiero:webTest --tests '*PagoAlAliadoWeb*'` en verde; Postman y catálogo de operaciones regenerados sin diff pendiente | HECHO (`evidencia/s1-m6-m8-f1bis.txt`: 3/3 integración + 5/5 web) |
| H5.S1.M7 | Publicidad: `BilleteraPorHttp.liberar` (cancelación de la compra) deja de llamar `/cierre` con el token de la persona y usa `liberacion-de-compra` con la credencial de servicio | la cancelación llama a la ruta nueva con `Bearer` de servicio; sin credencial → `NO_DISPONIBLE` | `./gradlew :servicios:publicidad:test --tests '*BilleteraPorHttp*'` + `:servicios:publicidad:{test,webTest,integrationTest}` en verde | HECHO (`evidencia/s1-m6-m8-f1bis.txt`: BilleteraPorHttpTest 7/7; publicidad 16/36/81) |
| H5.S1.M8 | F1-bis de la revisión (ronda 2): ninguna retención `COMPRA_A_ALIADO` se cierra por `/cierre` del titular, con NINGÚN desenlace. Precondición en la escritura: el `UPDATE` de `RetencionRepositorio.cerrar` que corre para el titular lleva `motivo <> 'COMPRA_A_ALIADO'`; 0 filas → 422 `AP-CU13-05 MOTIVO_INCOMPATIBLE` (código existente, texto que encaja) | titular con LIBERADA o EJECUTADA, antes o después de la marca → AP-CU13-05, saldos sin cambio, y el pago al aliado y el vencimiento siguen funcionando; una retención de otro motivo se sigue cerrando por `/cierre` | `./gradlew :servicios:nucleo-financiero:integrationTest --tests '*CierreDeCompraAAliado*' --tests '*PagoAlAliadoCarrera*'` ROJO sin el arreglo y VERDE con él; mutante que quita la condición → cae un test | HECHO (`evidencia/s1-m6-m8-f1bis.txt`: ROJO 3 fallan → VERDE 9/9; mutante → 2 fallan) |
| H5.S1.M9 | Regresión de los dos servicios + CI del PR + comentario «CORRECTORA: F1-bis corregido» en #604 | todo verde | `./gradlew :servicios:nucleo-financiero:{test,webTest,integrationTest} :servicios:publicidad:{test,webTest,integrationTest} --continue` con conteos; check-runs del head | A MEDIAS (regresión local verde; CI de e9ac99572: 15 success, «Los cinco corredores» y «Formato» en verde; «App — goldens (Linux)» CANCELADO por entorno y 2 jobs iOS todavía sin terminar al cierre: `evidencia/s1-m6-m8-f1bis.txt`) |

### H5.S2 — Cliente, autorización negativa y evidencia
**CA:** la app consume el contrato generado; nadie fuera del titular/aliado/servicio puede operar una compra.
**DoD:** ver filas.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H5.S2.M1 | Cliente Dart de publicidad con las operaciones de compra | compila | `dart analyze clientes/dart/publicidad` sin errores | HECHO (`evidencia/s1-m4-app.txt`: `dart analyze` sin errores; 1 warning en código generado) |
| H5.S2.M2 | Matriz de autorización negativa (80.2.3): sin token, otro participante, otro aliado confirma, rol insuficiente en `pagarAlAliado` | 401/403/404 según contrato | tests web de publicidad y `AutorizacionNegativaTest` de núcleo en verde | HECHO (`CompraAAliadoWebTest` 9/9 y `PagoAlAliadoWebTest` 4/4: 401, 403 rol/servicio, 404 BOLA, 503; `CU139EntregaDeCompraTest.soloElAliadoDuenoConfirma`) |
| H5.S2.M3 | Evidencia 91.6 (asientos, idempotencia, cuadre, reversa, redondeo) y 98.8 (saltos, contrato, duplicado, caída, traza, inconsistencia) | los 11 puntos tienen salida pegada o BLOQUEADO declarado | `evidencia/91-6.md`, `evidencia/98-8.md` | HECHO (`evidencia/91-6.md`, `evidencia/98-8.md`; lo no ejercitado declarado BLOCKED/No cubierto) |

### H5.S3 — Gates y entrega
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H5.S3.M1 | Regresión de módulos tocados + `yarn lint` | verde | salidas en `evidencia/regresion.txt` | HECHO (regresión Java y app local en verde; `yarn lint` y `flutter test` PASS en la CI del PR, job 145357889497: `evidencia/lint.txt`) |
| H5.S3.M2 | PR draft a `dev` con avance y evidencia; comentario final | abierto, sin merge | `gh api repos/PabloArauzCaballero/PasanakuBackend/pulls?head=...` | HECHO (PR draft #604 a `dev`, sin merge) |
| H5.S3.M3 | O2 de la revisión: la CI corre `test/alianzas` (el DoD de H5.S1.M4) dentro de `test:front` de la app | `compra_test.dart` lo ejecuta el job Frontend | `yarn workspace @aportaya/movil test:front` en CI (log del job) + `flutter test test/alianzas` local | HECHO (job Frontend 145428364843 en verde corre `compra_test.dart` y `tienda_test.dart`: `evidencia/s3-m3-ci-alianzas.txt`) |

## Simulación de dependencias (regla 65)
- `tarifas` (comisión): contrato `POST /comisiones/cotizaciones` → `CotizadorDeComision.costoDe`. Doble en tests de núcleo en tres niveles: **correcto** (0 por `AP-CU30-01` gratuita), **límite** (comisión que no divide exacto → HALF_EVEN, residuo al aliado; comisión = precio), **inválido** (tarifas caído → vacío → no se paga, falla cerrado).
- `nucleo-financiero` desde `publicidad`: contrato `retenerSaldo`/`pagarAlAliado`/`marcarEjecucionPendiente`. Doble HTTP en tests de publicidad: **correcto** (201/200), **límite** (repetida con la misma clave → misma retención; `RETENCION_YA_EJECUTADA` en la carrera), **inválido** (422 saldo insuficiente, 5xx/red caída → la compra no queda a medias).
- Pendiente contra lo real: ensayo de integración con los dos servicios levantados (98.8.4 «apagar el contenedor») — se declara en el reporte si no se corre.

## Desvíos registrados
- `pagarAlAliado` no le pregunta a `publicidad` el socio y el precio (el diseño lo sugería): el precio es exactamente lo retenido (lo fijó publicidad del lado del servidor al comprar) y el reparto por aliado vive en la compra; preguntarle de vuelta sería una cadena de tres saltos (regla 98.2.5). El libro acredita UNA cuenta `OBLIGACION_ALIADOS` por moneda (tipo nuevo, R-BIL-25).
- Redondeo: `Dinero` rechaza más de 2 decimales; la comisión llega de `tarifas` ya redondeada (CU-30). No hay residuo en núcleo: `alAliado = precio − comisión` es exacto. Comisión ≥ precio se rechaza.
- `generar_ddl.py` admite ahora columnas obligatorias agregadas con DEFAULT constante (`COLUMNAS_AGREGADAS_CON_DEFECTO`): `ejecucion_pendiente` y `stock_reservado` sobre bases existentes (PG ≥ 11 no reescribe la tabla). Probado: aplicar `sql/` de `origin/dev` y luego el nuevo → exit 0.
- Docker Hub devolvió 429: la imagen `postgres:16` se bajó de `mirror.gcr.io` y se re-etiquetó; Testcontainers con `TESTCONTAINERS_RYUK_DISABLED=true`.
- Se actualizaron las cifras citadas en `docs/planes/*` y `README.md` (118 CU, 369 tablas…) porque `verificar_boveda.py` las exige; las notas regeneradas de `docs/Modelos` ajenas al cambio se descartaron (igual que en 301a00cfc).

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Flutter no viene en el entorno | M4 sin test local | instalar 3.44.8 por git; si no, la CI del PR lo corre y se declara |
| Saga compra ↔ núcleo partida por red | compra en `PENDIENTE_RETENCION` | reintento con la misma clave reanuda; clave derivada determinística hacia núcleo |
| Tamaño del trabajo vs. límite de uso | quedar a medias | commit + push tras cada microtarea |
