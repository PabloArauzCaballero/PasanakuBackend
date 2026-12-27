# Plan — ERP comercial

- Fecha: 2026-12-25 · Repos afectados: pasanakubackend · Predecesor: `2026-12-25-brechas-experiencia` (SEGUNDA-TANDA, E14)
- Resultado observable: cada área entra a su parte del backoffice, hace su trabajo de punta a punta y cada documento muestra su asiento.
- Kill-test: entrar como Tesorería y pagar una factura que cargó y aprobó otra persona; el pago tiene que mostrar un asiento que cuadre.

## Alcance
- Base: la rama de T1 (#989), que ya arregla el bloqueo de facturas y cuentas por cobrar con el rol real. Mi PR entra después.
- IN: inventario, propuesta, ADR-096 y las siete entregas de [PROPUESTA.md](./PROPUESTA.md).
- OUT: motor y reglas de asientos (E15), roles (E13), tableros (E16), alta de negocios (E7), factura de publicidad (E8), libro de asientos (E11), `test` y `main`.
- Ambigüedades registradas: las siete preguntas de PROPUESTA.md, a confirmar con el usuario; las fiscales, con Contabilidad. Supuesto mientras tanto: la recomendación escrita en cada una, configurable y frenada en producción.

Las entregas 2 a 7 se descomponen en microtareas al aprobarse la propuesta; se agregan a este plan antes de escribir su código.

## H1 — Inventario y propuesta
**CA:** Dado el pedido, cuando la orquestadora lee la propuesta, entonces sabe qué existe, qué falta, en qué orden se hace y qué decide el usuario.
**DoD:** los tres documentos en la rama y la propuesta enviada.
**Estado:** HECHO

### H1.S1 — Leer y proponer
**CA:** cada afirmación cita su fuente. **DoD:** `evidencia/lecturas.txt`. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Inventario del ERP y de lo ya propuesto | Cita documento o archivo por fila | `evidencia/lecturas.txt` → salidas que lo respaldan | HECHO |
| H1.S1.M2 | Propuesta por entregas y dudas con recomendación | Siete entregas ordenadas y siete preguntas con recomendación | `grep -c Recomiendo PROPUESTA.md` → 7 | HECHO |

## H2 — Entrega 1 · Comprar y pagar
**CA:** Dada una compra, cuando tres personas la cargan, la aprueban y la pagan desde la pantalla, entonces queda pagada una sola vez y con sus asientos enlazados.
**DoD:** pruebas de `erp` y del backoffice en verde, recorrido con servicios reales y rol `svc_erp`, y las cinco evidencias de la regla 91.6.
**Estado:** TODO

### H2.S1 — Acuerdos y decisión
**CA:** el contrato con E15 y los permisos con E13 están escritos. **DoD:** ADR-096 en la rama. **Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H2.S1.M1 | ADR-096: dónde vive cada parte y cómo se enlaza el asiento | Justifica no crear servicio con la regla 98.7 | `python3 scripts/verificar_boveda.py` → sin errores | HECHO |
| H2.S1.M2 | Pacto del hecho contable con E15 | Esquema y pacto validan los tres niveles: correcto, límite e inválido | prueba de contrato de `erp` → verde | HECHO |

### H2.S2 — Servidor y base
**CA:** ninguna de las fallas 3 a 6 del inventario se puede repetir. **DoD:** `./gradlew :servicios:erp:check` en verde. **Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H2.S2.M1 | Rechazar el pago en otra moneda que la de la factura | Factura en USD pagada en BOB → 422 y ninguna fila | `:servicios:erp:integrationTest --tests '*CU103*'` → verde | HECHO |
| H2.S2.M2 | Sumar todas las facturas de una orden contra lo aprobado | Dos facturas simultáneas que juntas la superan → una entra | mismo comando → verde | HECHO |
| H2.S2.M3 | Aprobar una factura en un paso propio, por otra persona | Quien la cargó, pidió la orden o dio de alta al proveedor no la aprueba; la base también lo frena | mismo comando → verde | HECHO |
| H2.S2.M4 | Impedir que quien crea una orden la apruebe | Mismo usuario → 422 | `--tests '*CU102*'` → verde | HECHO |
| H2.S2.M5 | Listar y buscar proveedores con paginación | Página con cursor; sin permiso → 403 | `:servicios:erp:webTest` → verde | HECHO |
| H2.S2.M6 | Guardar el número de operación bancaria del pago | Pago sin comprobante → 422; comprobante repetido con otra clave → rechazo | `--tests '*CU103*'` → verde | HECHO |
| H2.S2.M7 | Anular una factura con un documento de anulación | Factura con pagos → rechazo; sin pagos → anulada, sin editar la original | mismo comando → verde | HECHO |
| H2.S2.M11 | Comparar normalizados el número de factura, el documento del proveedor y el comprobante | Mismo número escrito distinto → rechazo por la base | mismo comando → verde | HECHO |
| H2.S2.M12 | Guardar el tope de la firma extra como dato con vigencia, cambiable entre dos personas; inicial Bs 5.000, provisorio (condición 163, PRODUCCIÓN) | Lo propone una y lo confirma otra; rige desde su fecha; sin tope no se exige | prueba dirigida → verde | HECHO |
| H2.S2.M39 | Desde el tope, una factura necesita otra aprobación, de alguien con permiso propio y distinto de los demás | Sin ella no se paga ni se informa al libro; por debajo, todo como hoy | prueba dirigida → verde | HECHO |
| H2.S2.M40 | Avisar a quien aprueba si el mismo proveedor suma el tope en 7 días corridos | Dos facturas de Bs 3.000 → aviso, sin bloquear | prueba dirigida → verde | HECHO |
| H2.S2.M41 | Listar antes del cierre las facturas del mes que esperan la segunda firma, sin bloquearlo | Una factura esperando → se ve al ir a cerrar, y el mes cierra igual | prueba dirigida → verde | HECHO |
| H2.S2.M42 | Rechazar un documento de proveedor sin letras ni números (P2 de R6) | «---» o «000» → `AP-CU102-09`, en el servicio y en la base | prueba dirigida → verde | HECHO |
| H2.S2.M43 | El último tope confirmado cancela el programado (decisión de la orquestadora) | El programado no vuelve en su día, queda en el historial, y si cambió desde que se propuso no se confirma | `CU211TopeDeCompraTest` → verde | HECHO |
| H2.S2.M44 | Unir la liquidación de publicidad con #998 (condición 104) | Suites y controles de la unión en verde | plan propio, `2026-12-25-e14-liquidacion-publicidad` | HECHO |
| H2.S3.M16 | La pantalla pide la firma extra, avisa de la compra partida, dice si no hay tope y deja cambiarlo entre dos | Los cuatro estados, 3 anchos × 2 temas | prueba de la pantalla y visual → verde | HECHO |
| H2.S2.M13 | Cerrar el mes en tres pasos: dejar de recibir asientos, leer los totales y sellarlos | Asiento durante el cierre → rechazado, y lo sellado coincide con el libro | `--tests '*CU100*'` → verde | HECHO |
| H2.S2.M14 | Aceptar compras solo en bolivianos y con dos decimales, hasta tener tipo de cambio | Orden o factura en USD, o con tres decimales → 422 | mismo comando → verde | HECHO |
| H2.S2.M15 | Bloquear lo que no dice quién lo cargó hasta que otra persona lo reconfirme | Factura, orden o proveedor de antes → no se aprueba ni se paga; reconfirmado, sí, y no por quien reconfirmó | `--tests '*CU102ReconfirmarAutor*'` → verde | HECHO |
| H2.S2.M16 | Cargar y aprobar una factura cuyo mes ya cerró, con su fecha original, en el primer mes abierto | Lo sellado no cambia; sin mes abierto → 422 | mismo comando → verde | HECHO |
| H2.S2.M17 | Retomar un pago o un cobro que se cortó a la mitad | El reintento no duplica y la pantalla dice «no sabemos si se registró» | prueba de corte → verde; espera #977 en `dev` | HECHO |
| H2.S2.M18 | Anular una cuenta por cobrar mal abierta | Con cobros → rechazo; confirmada por otra persona → no se cobra más | `--tests '*CU210*'` → verde | HECHO |
| H2.S2.M19 | Comparar el fin del mes con el reloj de la base, no con la fecha que escribe el servicio | Sellar con una fecha futura → rechazo | `--tests '*CU100*'` → verde | HECHO |
| H2.S2.M20 | Repetir una reconfirmación por un corte de red | La misma persona, dos veces → una fila y ningún rechazo | `--tests '*CU102Reconfirmar*'` → verde | HECHO |
| H2.S2.M21 | Anular una factura devuelve lo que gastó del presupuesto | Anular y corregir → un solo gasto; con el mes cerrado también; dos veces → una | `--tests '*CU210Presupuesto*'` → verde | HECHO |
| H2.S2.M22 | No anular lo que tiene dinero de antes, ni respaldar dos pagos con la misma devolución | Los dos casos → rechazo por la base | mismo comando → verde | HECHO |
| H2.S2.M23 | Quien crea un presupuesto o le agrega partidas no lo aprueba (R-CTB-50) | Los dos autores → rechazo; una tercera persona → aprobado; uno viejo → se reconfirma primero | `--tests '*CU101*'` → verde | HECHO |
| H2.S2.M24 | Una factura gasta solo en el centro de costo que dice; sin centro, «sin asignar» | Dos áreas con la misma cuenta → el gasto en una sola | `:servicios:erp:integrationTest` → verde | HECHO |
| H2.S2.M25 | Quien abre una cuenta por cobrar no registra su cobro | La misma persona → rechazo por la base | mismo comando → verde | HECHO |
| H2.S2.M26 | Abrir y cobrar una cuenta informan su hecho contable en la misma transacción (condición 121, pacto v2) | Un hecho por documento, repetirlo → rechazo por la base | `CU104HechoContableTest` → verde | HECHO |
| H2.S2.M27 | Puesta al día: informar lo aprobado, pagado, abierto y cobrado antes | Dos corridas → un solo hecho por documento | `CU104PuestaAlDiaTest` → verde | HECHO |
| H2.S2.M28 | Control diario del ERP contra el libro: cuántos documentos siguen sin asiento | Falta un asiento → lo cuenta; no falta → calla | `CU104PuestaAlDiaTest` → verde | HECHO |
| H2.S2.M29 | La cuenta de gasto queda en la factura y viaja al libro | El hecho la lleva | `CU103HechoContableTest` → verde | HECHO |
| H2.S2.M30 | Dar de alta un proveedor que ya existe no revela su razón social sin dejar rastro (P2 de R6) | El intento queda en la bitácora | prueba dirigida → verde | HECHO |
| H2.S2.M31 | Nota de crédito sobre una cuenta por cobrar, con su asiento inverso; E8 la pide por evento con ajusteId y facturaPublicidadId, en la moneda de la cuenta; si deja saldo a favor se frena hasta que Contabilidad decida (PRODUCCIÓN). Contrato acordado con E15: NOTA_DE_CREDITO_EMITIDA, pacto v3; no se emite antes de que su parte esté en dev | Baja el saldo, una vez, entre dos personas | `CU104NotaDeCreditoTest`, `CU114FacturaPorKafkaTest` y `CU24HechosDelErpTest` → verde | HECHO |
| H2.S2.M32 | Anular un cobro, pedido por una persona y confirmado por otra, con su contra-asiento (PRODUCCIÓN) | El saldo vuelve; repetirlo no hace nada | prueba dirigida → verde | HECHO |
| H2.S2.M33 | Una anulación sin contra-asiento se cuenta, se reenvía y se ve (P1 de R5) | Con el original asentado y la anulación sin respuesta: la cuenta y la vuelve a mandar | `CU210AnulacionEnElLibroTest` → verde, en rojo antes | HECHO |
| H2.S2.M34 | El balance provisorio no impide el definitivo, y el documento dice cuál es (P1 de R6) | Con un provisorio guardado, tras el cierre sale el definitivo, uno solo, sin tocar el otro | `CU106DefinitivoTest` → verde, en rojo antes | HECHO |
| H2.S2.M35 | Un documento vigente cuyo asiento Contabilidad revirtió a mano se ve y se cuenta (P3 de R5) | Reverso sin anulación en el ERP → el control diario lo cuenta | prueba dirigida → verde | HECHO |
| H2.S2.M36 | Guardar el IVA que dice la factura del proveedor, como dato cargado y sin calcularlo (condición 155, PRODUCCIÓN; la función es de E1) | Se carga y se ve; el ERP no lo deduce del total | prueba dirigida → verde | HECHO |
| H2.S2.M37 | El aviso de estado financiero generado dice si es provisorio (P2 de R6) | Dos avisos del mismo mes y tipo se distinguen | prueba del evento → verde | HECHO |
| H2.S2.M38 | Sin autor conocido no se confirma la anulación de un cobro ni de un pago (P3 de R1) | Cobro sin quien lo registró, o factura sin quien la cargó → 422 AP-CU210-11 | `CU210AnularCobroTest` → verde, en rojo antes | HECHO |
| H2.S2.M9 | Anular un pago con un documento de anulación | Dos anulaciones simultáneas → entra una; la factura recupera su saldo | mismo comando → verde | HECHO |
| H2.S2.M10 | Volver a cargar una factura anulada con el mismo número | Con la anterior vigente → rechazo; anulada → corrección | mismo comando → verde | HECHO |
| H2.S2.M8 | Enlazar documento y asiento en los dos sentidos | El mismo aviso dos veces deja un enlace | prueba del consumidor → verde | HECHO |

### H2.S3 — Pantallas
**CA:** cada rol termina su paso sin pedir un identificador. **DoD:** recorrido con servicios reales y capturas en tres anchos y dos temas, miradas. **Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H2.S3.M1 | Tesorería entra a las facturas y paga | Con solo `CONTABILIDAD_ERP_PAGAR` abre la lista y paga | prueba de menú y guardias → verde | HECHO |
| H2.S3.M2 | Alta de proveedor | Error del servidor junto a su campo, sin perder lo escrito | prueba de la pantalla → verde | HECHO |
| H2.S3.M3 | Nueva orden de compra | Se elige el proveedor por nombre | prueba de la pantalla → verde | HECHO |
| H2.S3.M4 | Registrar factura desde una orden | Muestra cuánto queda de la orden | prueba de la pantalla → verde | HECHO |
| H2.S3.M5 | Ficha de la factura con su asiento | Espera que entre #1076, que trae la pantalla del asiento. Muestra «Todavía sin asiento» o el enlace al asiento | prueba de la pantalla → verde | HECHO |
| H2.S3.M6 | Pedir y confirmar una anulación desde la pantalla | Factura, pago y cuenta por cobrar; la cola dice qué espera a otra persona | prueba de la pantalla → verde | HECHO |
| H2.S3.M7 | Recorrer las anulaciones contra el ERP real, con varias personas | Pedir, confirmar, descartar, la misma persona no confirma, dos a la vez → una | `playwright test -c playwright.erp-real.config.ts anulaciones` → verde | HECHO |
| H2.S3.M8 | Decir que el ambiente no registra pagos ni cobros (#1018) | El servidor lo informa; sin botón y con qué hacer | `playwright test -c playwright.erp-real.config.ts dinero` → verde | HECHO |
| H2.S3.M9 | Recorrer cargar, aprobar, pagar, cobrar y anular con los permisos de cada rol sembrado | Contabilidad, Tesorería y Finance Manager completan lo suyo; los demás no entran | `playwright test -c playwright.erp-real.config.ts roles` → verde | HECHO |
| H2.S3.M10 | Controlar en CI que el ERP y Kong digan lo mismo sobre pagos y cobros | Si difieren, falla y dice qué perfil | `verificar_dinero_del_erp.py` → OK con la lista de #1018 | HECHO |
| H2.S3.M11 | Elegir centro y cuenta de gasto al cargar una orden o una factura | La factura cargada en pantalla suma a su presupuesto | prueba de la pantalla → verde; falta una lista de centros y cuentas para elegir | HECHO |
| H2.S3.M12 | No perder lo escrito de una factura al cerrar el formulario, sin guardar nada en el navegador (decisión de la orquestadora) | Al volver, lo escrito sigue; al recargar, no; cargada, se borra; otra persona no lo ve | `borrador-de-factura.spec.ts` y `visual-altas.e2e.ts` → verde | HECHO |
| H2.S3.M17 | Adjuntar el archivo de la factura | Se sube, se guarda con su huella y se ve en la ficha | prueba del servicio y de la pantalla → verde. Con credencial propia y carpeta `factura/` (condición 189), sobre la rama de D1 f6dcf8342; no va a TEST | HECHO |
| H2.S2.M45 | Unir la punta única con #1018 y el tramo 2B | Suites, humo y controles en verde sobre la base de F1 | evidencia de la unión | HECHO |
| H2.S2.M46 | La base impide pagar o cobrar más que el saldo, y cobrar en otra moneda (P3 de R7, antes de PRODUCCIÓN) | Escribiendo directo con el rol del servicio, se rechaza | prueba dirigida → verde | HECHO |
| H2.S2.M47 | Anular un pago «cargado con un dato equivocado» y volver a cargarlo con su comprobante (condición 193, PRODUCCIÓN) | Mismo proveedor y factura, una vez, enlazado, entre dos personas; dos cargas a la vez, gana una | prueba dirigida → verde | HECHO |
| H2.S2.M48 | Una alarma avisa si una compra, un pago, una venta o un cobro de la empresa no entra al libro (condición 217) | Con el rol de las alarmas cuenta los que no llegaron y los que esperan; asentados, dejan de contar | `AlarmaHechosSinAsentarRepositorioTest`, `AlarmasContratoTest` → verde | HECHO |
| H2.S2.M49 | La alarma de hechos sin asentar falla, y no calla, si le falta el parámetro de minutos (P3 de R5, después de TEST) | Con minutos vacíos da error | `AlarmaHechosSinAsentarRepositorioTest` → verde | HECHO |
| H2.S2.M50 | El ensayo de alarmas provoca el incidente de `ALR-59` (P3 de R5, después de TEST) | `ensayo_alarmas.sh` lo inyecta y la alarma suena | `ensayo_alarmas.sh` → suena | HECHO |
| H2.S2.M51 | Juntar en una rama lo que falta del ERP para TEST, sólo con merges | Las piezas aprobadas conservan sus commits y todo pasa junto | suites de `erp` y núcleo, humo y controles → verde | HECHO |
| H2.S2.M52 | Tesorería abre los pagos a proveedores, ve sólo lo aprobado y paga (condición 279, TEST) | Contabilidad carga y no paga; un tercero no entra; un pago en cero se rechaza | `playwright test -c playwright.erp-real.config.ts roles` y `CU103RechazosTest` → verde | HECHO |
| H2.S3.M23 | Las pruebas del backoffice entran con los cargos de la semilla (pedido de F1) | Cada pantalla abre con su cargo y queda un caso de rechazo | E2E, partes 2 y 3, en verde | HECHO |
| H2.S3.M24 | Las 21 tareas de `tareas-por-rol` quedan explicadas, sin permisos nuevos | Las falsas se leen bien; las que esperan una decisión tienen nombre | `tareas-por-rol.spec.ts` → verde | HECHO |
| H2.S3.M25 | E2E completo del backoffice sobre la última unión | Las tres partes en verde | `correr_e2e_backoffice.sh 1, 2 y 3` → verde | HECHO |
| H2.S3.M26 | Las tablas del ERP y la guía entran con otra letra del sistema (8 rojos del CI) | Con una letra más ancha, nada tapado ni desplazado, y con margen | las visuales del ERP con tres letras → verde | HECHO |
| H2.S2.M53 | La cuenta bancaria del proveedor, cifrada y enmascarada (condición 292, PRODUCCIÓN) | Cambiarla pide dos personas y una espera antes de pagarle | pruebas del servicio y de la pantalla → verde | HECHO |
| H2.S2.M54 | Los P3 de R4 en el archivo de la factura (después de TEST) | Repetir el quinto archivo devuelve la lista; en una factura anulada no entra otro | `CU212ArchivoDeFacturaTest` → verde | HECHO |
| H2.S2.M55 | Cobrar cero tiene su propio código en el servidor; al pagar se mira el importe y no la moneda del alta (P3 de R1, después de TEST) | Cobro en cero → 422 con su código; una factura vieja en otra moneda se puede pagar en la suya | `CU104*Test` y `CU103*Test` → verde | HECHO |
| H2.S3.M18 | La pantalla avisa que el comprobante de un pago anulado todavía no se puede volver a usar (condición 193, TEST) | Al anular un pago se lee el aviso | prueba de la pantalla → verde | HECHO |
| H2.S3.M19 | Prueba visual de Presupuestos (pedido de la orquestadora) | Partida pasada por un centavo, nombre largo, vacío, error y cargando; tres anchos y dos temas | `visual-presupuesto.e2e.ts` → verde | HECHO |
| H2.S3.M20 | En tablet, la desviación del presupuesto se ve sin desplazar la tabla | La tabla entra en su marco a 768 px | `visual-presupuesto.e2e.ts`, sin la excepción de tablet → verde | HECHO |
| H2.S3.M21 | A 360 px, las once pantallas del ERP sin nada cortado ni desbordado, con sus estados y en los dos temas (condición 202, TEST) | Cada pantalla se mira en su captura; Períodos deja reintentar; una anulada no figura vencida | `visual-erp-360.e2e.ts` → verde | HECHO |
| H2.S3.M22 | Una factura anulada no sale en el filtro «Al día» ni en «Vencida» (P2 de R6, después de TEST) | Con cada filtro, la anulada no aparece | `tablas-de-compras.spec.ts` → verde | HECHO |
| H2.S3.M13 | «Sin asentar» en facturas, pagos y cobros mientras no haya asiento | Sin enlace lo dice; con enlace no | pruebas de `contabilidad/` y `visual-gasto-y-cobro.e2e.ts` → verde | HECHO |
| H2.S3.M14 | La cuenta con un cobro dice a quién acudir si está mal | Con cobros lo dice; sin cobros no | `pantalla-de-cobros.spec.ts` → verde | HECHO |
| H2.S3.M15 | Listado de los estados financieros generados, con rastro de lectura y descarga; entra junto con E13 -h23 | Auditoría los encuentra y descarga sin generar; cada lectura deja su fila | `CU106ListadoTest`, `ErpPeriodosWebTest` y `visual-estados-generados.e2e.ts` → verde | HECHO |

### H2.S4 — Cierre
**CA:** el recorrido completo cuadra. **DoD:** REPORTE con la regla 91.6. **Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H2.S4.M1 | Recorrido real con tres personas | Debe = haber; pago repetido, un solo asiento; anulación, su contra-asiento | consulta al libro pegada en `evidencia/` | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| E15 no tiene listo el motor | Sin asiento real | Doble del pacto en tres niveles y prueba final contra el real |
| `menu.ts` es de E5 y el contrato de publicidad lo comparten E3, E7 y E8 | Choques al fusionar | Pedir el cambio a su dueña; PR chicos desde `dev` |
| Cuentas e impuestos sin confirmar | Libro mal expuesto | Marca de provisorio y freno en producción |
