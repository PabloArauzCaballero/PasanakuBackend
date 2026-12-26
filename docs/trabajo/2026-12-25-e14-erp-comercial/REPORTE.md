# Reporte — ERP comercial

> **AVANCE: 79 / 86 — 91,9 %.**

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e14-erp-comercial-20261225`
- Peldaño de evidencia alcanzado: `TESTED` en los controles de compra del servidor; `DISCOVERED` en el resto

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | [Inventario](./INVENTARIO.md) de lo propuesto, lo que existe y once problemas | búsquedas en [evidencia/lecturas.txt](./evidencia/lecturas.txt) | PASS |
| H1.S1.M2 | [Propuesta](./PROPUESTA.md) en siete entregas y siete preguntas con recomendación | `grep -c Recomiendo PROPUESTA.md` | PASS: 7 |
| H2.S1.M1 | ADR-096, en estado propuesta | `python3 scripts/verificar_boveda.py` | PASS, salida en [evidencia/boveda.txt](./evidencia/boveda.txt) |
| H2.S2.M1 | Un pago va en la moneda de su factura, y una factura en la de su orden (R-CTB-12) | `:servicios:erp:integrationTest` | PASS: [rojo](./evidencia/entrega1-rojo.txt) → [verde](./evidencia/entrega1-controles-verde.txt) |
| H2.S2.M2 | Las facturas de una orden no superan juntas lo aprobado, también si llegan a la vez (R-CTB-13) | mismo comando | PASS, misma evidencia; carrera repetida 10 veces |
| H2.S2.M4 | Quien crea una orden no la aprueba (R-CTB-14) | mismo comando | PASS, misma evidencia |
| H2.S1.M2 | Pacto del hecho contable y del aviso del libro, en los tres niveles | `:servicios:erp:test` y `integrationTest` | PASS: [asiento-contra-doble.txt](./evidencia/asiento-contra-doble.txt) |
| H2.S2.M8 | La factura aprobada y el pago informan un solo hecho, y el aviso repetido deja un solo enlace | mismo comando | PASS **contra un doble del libro**, misma evidencia |
| H2.S2.M3 | La factura nace registrada y la aprueba otra persona; ni quien la carga ni quien la aprueba la paga (R-CTB-05, R-CTB-15) | `:servicios:erp:test`, `webTest`, `integrationTest` | PASS: [entrega1-tres-personas-y-cierre.txt](./evidencia/entrega1-tres-personas-y-cierre.txt) |
| H2.S2.M6 | El pago lleva su comprobante, que no se repite, y no va en efectivo (R-CTB-16) | mismo comando | PASS, misma evidencia |
| H2.S2.M14 | Compras nuevas solo en bolivianos, en el servicio y en la base (R-CTB-12), y con dos decimales | mismo comando | PASS, misma evidencia |
| H2.S2.M13 | El mes deja de recibir asientos antes de sellar sus totales, y se cierra después de su último día (R-CTB-17) | mismo comando | PASS **contra un doble del libro**, misma evidencia |
| H2.S2.M15 | Lo que no dice quién lo cargó se bloquea hasta que otra persona responda por ello, con su pantalla | `:servicios:erp:integrationTest` y vitest | PASS: [autor-conocido.txt](./evidencia/autor-conocido.txt) |
| H2.S2.M16 | La factura de un mes cerrado se carga y se aprueba en el primer mes abierto, con su fecha original | mismo comando | PASS **contra un doble del libro**, misma evidencia |
| H2.S2.M7, M9, M10 y M18 | Una factura, un pago o una cuenta por cobrar se anula entre dos personas, sin borrar; una factura anulada se vuelve a cargar como corrección (CU-210, R-CTB-18) | `:servicios:erp:integrationTest` | PASS en el servidor: [anulaciones.txt](./evidencia/anulaciones.txt) |
| H2.S3.M6 | Se pide anular una factura, un pago o una cuenta por cobrar desde su pantalla, y otra persona confirma o descarta en la cola | vitest y `playwright test visual-anulaciones` | PASS **con respuestas simuladas**: [anulaciones-pantalla.txt](./evidencia/anulaciones-pantalla.txt) |
| H2.S2.M5 | Se listan y se buscan los proveedores por nombre; del documento solo salen sus tres últimos caracteres | `:servicios:erp:webTest`, `integrationTest` | PASS: [proveedores-y-reloj.txt](./evidencia/proveedores-y-reloj.txt) |
| H2.S2.M19 | Un mes sin terminar no se sella: lo decide el reloj de la base | `:servicios:erp:integrationTest` | PASS, misma evidencia |
| H2.S2.M20 | Repetir una reconfirmación por un corte de red ya no da un rechazo | `:servicios:erp:integrationTest` | PASS: [recorrido-real.txt](./evidencia/recorrido-real.txt) |
| H2.S3.M7 | Las anulaciones recorridas contra el ERP real, cada persona en su navegador | `playwright test -c playwright.erp-real.config.ts` | PASS, misma evidencia; encontró dos defectos, corregidos |
| H2.S3.M8 | Donde no se registran pagos ni cobros, la pantalla lo dice y no ofrece el botón | mismo comando | PASS, misma evidencia |
| H2.S3.M1 y M9 | Tesorería y Finance Manager entran a Compras, pagan, cobran y anulan; Contabilidad carga, aprueba y anula facturas | `playwright test -c playwright.erp-real.config.ts roles` | PASS contra el ERP real: [roles-y-presupuesto.txt](./evidencia/roles-y-presupuesto.txt) |
| H2.S2.M21 | Anular una factura devuelve su presupuesto, una sola vez y aunque el mes haya cerrado | `:servicios:erp:integrationTest` | PASS, misma evidencia |
| H2.S2.M22 | No se anula lo que tiene dinero de antes, y una devolución del banco respalda un solo pago | mismo comando | PASS, misma evidencia |
| H2.S3.M10 | Un control del CI falla si el ERP y Kong no coinciden sobre pagos y cobros | `verificar_dinero_del_erp.py` | PASS con la lista de #1018; sin ella falla, como debe |
| H2.S3.M2, M3 y M4 | Se da de alta un proveedor, se crea su orden y se carga su factura desde la pantalla | `playwright test -c playwright.erp-real.config.ts altas`, vitest y `visual-altas` | PASS contra el ERP real: [altas.txt](./evidencia/altas.txt) |
| H2.S2.M23 | Un presupuesto lo aprueba otra persona que quien lo creó o le agregó partidas; aprobado, ya no cambia (R-CTB-50) | `:servicios:erp:integrationTest` | PASS: [presupuesto-entre-dos.txt](./evidencia/presupuesto-entre-dos.txt) |
| H2.S2.M24 | Una factura gasta sólo del presupuesto de su centro; sin centro, la pantalla dice «Gasto sin asignar» (R-CTB-51) | `CU103CentroDeCostoTest`, rama -h6 d907a8184 | PASS: [centro-y-cobro.txt](./evidencia/centro-y-cobro.txt) |
| H2.S2.M25 | Quien abre una cuenta por cobrar no registra su cobro; una de antes, sin autor, se reconfirma primero (R-CTB-52) | `CU104SegregacionTest`, recorrido real | PASS: el mismo archivo |
| H2.S2.M26 | Abrir y cobrar una cuenta informan al libro en la misma transacción, una vez por documento (R-CTB-53). El libro todavía no los asienta: el consumidor es de E15 | `CU104HechoContableTest`, rama -h8 d6dc2e668 | PASS: suites de erp en verde, humo 168/0 |
| H2.S2.M27 | Un trabajo diario informa lo aprobado, pagado, abierto y cobrado antes; dos corridas, o dos a la vez, informan una vez. Lo anulado no se informa | `CU104PuestaAlDiaTest`, rama -h8 2ea6d17c2 | PASS (rol svc_erp, base real) |
| H2.S2.M28 | El mismo trabajo cuenta por hecho lo que sigue sin informar o sin asiento, y vuelve a mandar a los 6 días lo que no tuvo respuesta | `CU104PuestaAlDiaTest` | PASS. No cubierto: contra el consumidor real de núcleo; un pago viejo que sólo quedó sumado en la factura, sin fila propia, no se cuenta |
| H2.S2.M29 | La factura guarda la cuenta de gasto elegida y el hecho la lleva; una cuenta que no existe se rechaza al cargar. La pantalla todavía no la deja elegir (H2.S3.M11) | `CU103HechoContableTest`, rama -h8 9dc20ae43 | PASS: suites de erp y barrido del repositorio en verde; esquema aplicado dos veces sobre base nueva; humo sin fallas |
| H2.S2.M33 | La anulación se sigue hasta su contra-asiento: conteo diario, reenvío y «Anulación sin asentar» en pantalla | `CU210AnulacionEnElLibroTest`, rama -h8 a6b4872de | PASS. Con el núcleo de E15 (938392c84) el contra-asiento queda enlazado |
| H2.S2.M17 | Un cobro o un pago con el ERP muerto a mitad: dentro del minuto contesta «en proceso»; después lo retoma y no se repite. El cobro guarda su clave (R-CTB-54) | `DineroRetomableRepositorioTest` y kill -9 real en cada paso, [salida](./evidencia/h9-muerte-en-cada-paso.txt), rama -h9 6443c34e1 | PASS: 4 muertes, 4 movimientos |
| H2.S4.M1 | Los dos servicios juntos, con el libro apagado y vuelto a prender: un asiento por documento, avisos repetidos sin efecto, contra-asiento al anular, debe = haber | [salida](./evidencia/h9-dos-servicios.txt), rama -h9 | PASS. También: el reverso que llega antes que el alta, y un aviso perdido que se recupera con el reenvío |
| H2.S3.M13 | «Sin asentar» en facturas, pagos y cuentas por cobrar; en tablet, «Pagada en parte» y «Cobrada en parte» ya no quedan tapadas por las acciones | `visual-gasto-y-cobro.e2e.ts` (red simulada), 3 anchos × 2 temas | PASS: 29 recorridos visuales; 2017 pruebas de pantalla |
| H2.S3.M14 | Con un cobro registrado, la fila dice que no se anula desde ahí y que se avise a Contabilidad | `pantalla-de-cobros.spec.ts` y `visual-gasto-y-cobro.e2e.ts`, rama -h8 17498b358 | PASS: 286 pruebas de contabilidad, 6 visuales |
| H2.S3.M15 | Los estados financieros generados se listan y se descargan sin generarlos; cada lectura y cada descarga queda en la bitácora | `CU106ListadoTest`, `ErpPeriodosWebTest`, `visual-estados-generados.e2e.ts` (red simulada), rama -h10 | PASS: 2024 pruebas de pantalla, 3 anchos × 2 temas con sus cuatro estados |
| H2.S3.M11 | La orden elige su centro; la factura muestra el de la orden o lo elige, y elige su cuenta de gasto. Si el libro no contesta, se carga igual y va a la cuenta general | `CU103OpcionesDeGastoTest`, `CU24CuentasDeGastoTest`, `elegir-gasto.spec.ts`, `visual-altas.e2e.ts` (red simulada), rama -h11 26568f443 | PASS: ERP completo, 2062 pruebas de pantalla, 3 anchos × 2 temas |
| H2.S2.M30 | Dar de alta un proveedor que ya estaba deja una fila en la bitácora | `CU102AltaYSaldoDeOrdenTest`, rama -h11 | PASS |
| H2.S2.M34 | El balance provisorio ya no impide el definitivo. La situación va adentro de lo sellado y en el documento; los guardados antes no se tocan. Si el mes cierra mientras se lee el libro, se relee | `CU106DefinitivoTest`, rama `claude/e14-estado-definitivo-20261225` 28953535a | PASS, en rojo antes. Esquema viejo con un provisorio → nuevo, dos veces, sin errores |
| H2.S2.M32 | Un cobro se anula entre dos personas: la cuenta vuelve a deberlo y el libro hace su contra-asiento | `CU210AnularCobroTest` y dos servicios reales, [salida](./evidencia/anular-cobro-dos-servicios.txt), rama `claude/e14-anular-cobro-20261225` 1a9507706 | PASS: debe = haber en cada paso; el aviso repetido no suma asientos; no confirman quien pidió, quien cobró ni quien abrió la cuenta |
| H2.S2.M38 | Sin saber quién cargó, abrió o registró, nadie confirma la anulación de un pago o un cobro | `CU210AnularCobroTest`, rama `claude/e14-cierre-entrega1-20261225` 239510470 | PASS, en rojo antes |
| H2.S2.M11 | El mismo número de factura o documento escrito con otros espacios, signos o mayúsculas se rechaza, también si llegan dos a la vez | `CU103NumerosParecidosTest`, misma rama, d2dd5a59e y el commit que sigue | PASS: ERP completo, 0 fallas. La serie cuenta: «1-12» y «11-2» son dos |
| H2.S2.M37 | El aviso de estado financiero generado dice si es provisorio o definitivo | `CU106DefinitivoTest`, rama `claude/e14-ficha-y-aviso-20261225` | PASS |
| H2.S2.M35 | El control diario cuenta los documentos vigentes cuyo asiento Contabilidad revirtió a mano (`revertido_en_libro`) | `CU210AnulacionEnElLibroTest`, misma rama | PASS: ERP completo, 0 fallas |
| H2.S2.M36 | La factura guarda el IVA que dice el papel, opcional y sin calcularlo; se ve en la lista y en la descarga | `CU103ListadoTest`, `elegir-gasto.spec.ts`, `visual-gasto-y-cobro.e2e.ts` (red simulada), rama `claude/e14-iva-declarado-20261225` | PASS: ERP completo, 2064 pruebas de pantalla, 3 anchos × 2 temas |
| H2.S2.M12 | El tope de la segunda aprobación lo propone una persona y lo confirma otra, y rige desde su fecha | `CU211TopeDeCompraTest`, rama `claude/e14-firma-extra-20261225` df5730c1e | PASS, [evidencia/firma-extra.txt](./evidencia/firma-extra.txt) |
| H2.S2.M39 | Desde el tope, sin la segunda aprobación la compra no se paga ni va al libro | `CU103SegundaAprobacionTest`, misma rama | PASS, [evidencia/firma-extra.txt](./evidencia/firma-extra.txt) |
| H2.S2.M40 | Compras al mismo proveedor en siete días que juntas llegan al tope: se avisa, sin bloquear | `CU103SegundaAprobacionTest` | PASS, [evidencia/firma-extra.txt](./evidencia/firma-extra.txt) |
| H2.S2.M41 | Al ir a cerrar el mes se ven las compras que esperan la firma, y el mes cierra igual | `CU103SegundaAprobacionTest` | PASS, [evidencia/firma-extra.txt](./evidencia/firma-extra.txt) |
| H2.S2.M42 | Un documento de proveedor sin letras ni números se rechaza | `CU102ProveedoresTest`, c57f09da0 | PASS, [evidencia/firma-extra.txt](./evidencia/firma-extra.txt) |
| H2.S3.M16 | La pantalla pide la firma, avisa, dice si no hay tope y deja cambiarlo entre dos | `compra-grande.spec`, `visual-compra-grande` | PASS con red simulada, [evidencia/firma-extra.txt](./evidencia/firma-extra.txt) |
| H2.S2.M43 | El último tope confirmado cancela el programado; las dos personas lo ven antes | `CU211TopeDeCompraTest`, 296fdb6a7 | PASS, [evidencia/firma-extra.txt](./evidencia/firma-extra.txt) |
| H2.S2.M44 | La liquidación de publicidad, unida con #998 | rama `claude/e14-liquidacion-publicidad-20261225` 1718fdb43, con su propio reporte y evidencia | PASS |
| H2.S3.M12 | Lo escrito de una factura sigue al cerrar el formulario; sólo en memoria, por persona y por orden | `borrador-de-factura.spec`, 2.084 pruebas del backoffice; `visual-altas`, 10, comprueba que nada queda en el navegador. Rama `claude/e14-borrador-factura-20261225` ed3d76333 | PASS |
| H2.S2.M45 | El ERP, #1018, la 104 y #1156 unidos sobre los tramos 2A y 2B | rama `claude/e14-union-erp-20261225` a2e586a3c | PASS, [evidencia/union-erp.txt](./evidencia/union-erp.txt) |
| H2.S3.M19 | Prueba visual de Presupuestos, con sus cuatro estados | `visual-presupuesto.e2e.ts`, 18. Rama `claude/e14-visual-presupuesto-20261225` f154a67e1 | PASS, capturas miradas |
| H2.S2.M46 | La base impide pagar o cobrar más que el saldo, y cobrar en otra moneda que la de la cuenta | `CU103SaldoEnLaBaseTest`, rama `claude/e14-saldo-en-la-base-20261225` 254db99bf | PASS, [salida](./evidencia/saldo-y-dato-equivocado.txt) |
| H2.S3.M20 | En tablet, la desviación del presupuesto se ve sin desplazar la tabla | `visual-presupuesto.e2e.ts`, misma rama 47891667d | PASS, capturas miradas |
| H2.S3.M18 | Al anular un pago, la pantalla avisa que su comprobante todavía no se puede volver a usar | `visual-anulaciones.e2e.ts`, misma rama 10aa38612 | PASS, capturas miradas |
| H2.S2.M47 | Un pago cargado con un dato equivocado se vuelve a cargar una vez, enlazado al anulado (R-CTB-57) | `CU210DatoEquivocadoTest`, `visual-dato-equivocado.e2e.ts`, rama `claude/e14-dato-equivocado-20261225` e2a4d11dd | PASS, [salida](./evidencia/saldo-y-dato-equivocado.txt). Falta la revisión de R7 |
| H2.S2.M48 | `ALR-59`: avisa a los 30 minutos si una compra, un pago o un cobro de la empresa no entró al libro, con su procedimiento | `AlarmaHechosSinAsentarRepositorioTest`, `AlarmasContratoTest`, rama `claude/e14-alarma-hechos-20261225` 56a63aaeb | PASS, [salida](./evidencia/alarma-hechos.txt). Falta la revisión de R7 y R6 |
| H2.S3.M21 | Las once pantallas del ERP entran a 360 px en claro y oscuro, con sus estados; Períodos ofrece volver a intentar y una factura anulada ya no figura vencida | `visual-erp-360.e2e.ts`, 22. Rama `claude/e14-control-360-20261225` 3fba12321 | PASS con red simulada, capturas miradas, [salida](./evidencia/control-360.txt) |
| H2.S2.M51 | Lo que falta del ERP para TEST, en una sola rama y probado junto | suites de `erp` y núcleo, rama `claude/e14-para-test-20261225` 578fd82f1 | PASS, [salida](./evidencia/para-test.txt) |
| H2.S3.M22 | Una factura anulada no sale en «Al día» ni en «Vencida». Va después de TEST | `tablas-de-compras.spec.ts`, rama `claude/e14-despues-de-test-20261225` 485c168fe | PASS, [salida](./evidencia/filtro-de-vencimiento.txt) |
| H2.S2.M52 | Tesorería y Finance Manager abren los pagos a proveedores, ven sólo lo aprobado y pagan; Contabilidad no paga; Auditoría y Soporte no entran; un pago en cero se rechaza | recorridos contra el ERP real y `CU103RechazosTest`, rama `claude/e14-union-arreglos-20261226` 5c3cbeb4e | PASS, [salida](./evidencia/condicion-279.txt) |
| H2.S3.M23 | Los 81 casos rojos del backoffice eran tres causas, corregidas; las pruebas entran con cargos de la semilla | E2E, rama `claude/e14-e2e-roles-20261225` 0dc6544e9 | PASS, [salida](./evidencia/e2e-por-cargo.txt) |
| H2.S3.M24 | Ninguna tarea nueva sin terminar; los pagos y recargas trabados se resuelven en pantalla entre dos personas | `tareas-por-rol.spec.ts`, `pagos-sin-aplicar-entre-dos.e2e.ts` (red simulada), 3ce824ccb y 80cb911bc | PASS, [salida](./evidencia/e2e-por-cargo.txt) |
| H2.S3.M25 | El E2E completo del backoffice: 1.126 en verde y 6 rojos, de una prueba que entraba con un permiso suelto; corregida, pasa | `correr_e2e_backoffice.sh`, 80cb911bc y 987d6efad; sobre la última unión (61372503e), 254 de accesos y roles | PASS, [salida](./evidencia/e2e-por-cargo.txt) |
| H2.S3.M26 | Con una letra más ancha que la de esta máquina, las tablas en tablet y dos pantallas en el celular ya no se desbordan | visuales con DejaVu Sans, Liberation Sans e Inter, rama `claude/e14-tablas-con-otra-letra-20261226` fcdbc61a8 | PASS, [salida](./evidencia/otra-letra.txt) |
| H2.S3.M17 | El archivo de la factura se sube, se guarda con su huella y se descarga, con la cuenta propia del ERP (CU-212, R-CTB-58) | `CU212ArchivoDeFacturaTest`, `ArchivoDeFacturaWebTest`, `visual-archivos-de-factura.e2e.ts` y un almacén real, rama `claude/e14-archivo-de-factura-20261225` 850a772c6 | PASS, [salida](./evidencia/archivo-de-factura.txt). Falta la revisión de R4 |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H2.S2.M31 · nota de crédito | TODO | La parte de E15 en dev; la cuenta y el saldo a favor los decide Contabilidad |
| H2.S3.M5 · ficha con su asiento | TODO | #1076, que trae la pantalla del asiento |
| H2.S2.M49 · la alarma falla si le faltan los minutos | TODO | Después de TEST: R5 ya aprobó la punta que va |
| H2.S2.M50 · ensayo de `ALR-59` | TODO | Después de TEST |
| H2.S2.M53 · cuenta bancaria del proveedor | TODO | Se empieza al cerrar la última unión |
| H2.S2.M54 · P3 de R4 en el archivo de la factura | TODO | Después de TEST |
| H2.S2.M55 · P3 de R1 en pagos y cobros | TODO | Después de TEST |
| Entregas 2 a 7 | Sin descomponer: no cuentan en el total | Terminar la entrega 1 y las respuestas del usuario |

## Evidencia
PR: [#1013](https://github.com/PabloArauzCaballero/PasanakuBackend/pull/1013), con los tres controles de compra. Depende de #989.
Salida literal en [evidencia/lecturas.txt](./evidencia/lecturas.txt).
- Rama `claude/e14-erp-comercial-20261225-h3`, congelada en `d28ad8ad3` para revisión, sin PR todavía. Va en un solo PR con `claude/e14-erp-comercial-20261225-h5`, congelada en `dd83d2f8d`. Lo nuevo va en `claude/e14-erp-comercial-20261225-h6`.
- Artifact de capturas: ninguno todavía. Se sacaron en tres anchos y dos temas y se miraron las representativas; se publican con el CI del PR

## No cubierto
- Los problemas 1, 2 y 5 a 11 salen de leer el código, sin reproducir. El 3, el 4 y el 6 (órdenes) se reprodujeron y se corrigieron.
- Las ramas de E1, E7, E8 y E11 se leyeron en parte y siguen cambiando.

- El centro, la cuenta de gasto y la anulación del cobro se vieron en pantalla con red simulada; contra los servicios reales se probaron por HTTP, no desde el navegador.
- El recorrido con dos servicios corrió en una base de ensayo, con un emisor de sesiones propio y sin el gateway.
- Contra el ERP real se recorrieron las anulaciones de facturas y pagos, y el aviso de ambiente sin pagos. El ingreso lo da un emisor de ensayo: identidad, el gateway y el libro no participan. También el ciclo de cada rol sembrado y la cuenta por cobrar. Y el ciclo completo desde la pantalla, del proveedor nuevo al pago.
- El cierre espera a los asientos en curso solo con la regla de E15 en la base: probado con las dos ramas unidas en una copia ([cierre-unido-con-e15.txt](./evidencia/cierre-unido-con-e15.txt)). Un asiento cuyo mes no existe hace que el cierre se rechace y lo diga; probado con #1029 y esa rama, repitiendo la consulta del libro en la prueba ([cierre-unido-con-e15-29.txt](./evidencia/cierre-unido-con-e15-29.txt)). Hasta que esa rama entre a `dev`, un asiento sin confirmar al empezar el cierre puede quedar fuera del total.
- `aportaya.erp.dinero.habilitado` solo informa: quien corta los pagos en producción es el borde. Los dos se encienden a mano, y el control del CI falla si no coinciden.

- La segunda aprobación se probó con el rol real de la base y contra un doble del libro; no con el servicio del libro levantado. Sus pantallas se vieron con red simulada.

- La corrección de un pago mal cargado se probó con el rol real de la base y con red simulada en pantalla; no con el libro levantado.

- A 360 px no se miraron los diálogos ni los cajones: tienen sus capturas a 390.

- Los pagos y recargas sin aplicar se resolvieron en el navegador con red simulada, no contra `aportes` ni `nucleo-financiero` levantados.
- La rama para TEST no corrió en CI ni con los servicios levantados juntos.

## Desvíos del plan
Se agregó H2.S2.M51 para que la última unión sume una rama y no cinco commits.
Se agregó H2.S3.M21: lo pidió D1 para TEST. Mirarlo encontró dos defectos, corregidos en la misma rama.
El borrador se hizo primero en el almacenamiento del navegador; la orquestadora pidió que quedara sólo en memoria y se cambió.
`:servicios:erp:testBarrido` no se corría: se usaba el de `comun-pruebas`, que no mira el ERP. R5 encontró el rojo. Se partieron los archivos largos y ahora se corre el de todos los módulos.
El tope de Bs 5.000 no se cargó: nadie tiene todavía el permiso de segunda aprobación y las compras grandes quedarían trabadas. Lo carga quien lo reciba, con la confirmación de otra persona.
H2.S2.M13 cambió de criterio: E15 asienta en el primer período abierto, así que lo que hay que sostener es el total sellado.
Las capturas mostraron tres defectos que se corrigieron: el vencimiento se veía un día antes, un importe sin formato y el estado tapado en tablet.
La reproducción mostró que, con el rol real de la base, pagar una factura fallaba siempre. T1 ya lo había arreglado en #989: se integró su rama en vez de repetirlo.
Se agregaron H2.S2.M9 a M14: salieron de las revisiones de R6 y R1.

Se agregaron H2.S2.M15 a M17: salieron de la revisión de R6 y de la orquestadora. El cierre de mes pasó a un PR propio, #1029.
Una función de la base que usa el pago no la veía el servicio desplegado. Se corrigió antes de publicar un PR, y las pruebas de `erp` corren ahora con la ruta de esquemas real.

Se agregó H2.S2.M48: salió de la prueba de T2 con Kafka real.

## Riesgos residuales
**La segunda aprobación está programada y apagada.** Hasta que E13 siembre el permiso, haya al menos dos personas con él y carguen el tope, alcanza con una aprobación. La pantalla lo dice. E13 ya sembró el permiso, sin cargo, y lo sumó al menú (`claude/e13-roles-segregacion-20261225-h32` 6dba41eb8); qué cargo lo recibe lo decide el usuario.

«1234567-1» y «12345671» se toman por el mismo documento (P2 de R6). Si el complemento distingue a dos personas lo tiene que confirmar quien conozca el formato; hasta entonces, la pantalla muestra de quién es la ficha encontrada.
**Nadie puede cerrar un mes real antes de que entre el cambio de E15.** Sin él, los asientos automáticos nacen sin período y el mes se sellaría en cero, sin vuelta atrás. #1029 y ese cambio entran juntos.
La base no compara el total sellado con el del libro: son de servicios distintos. Lo controla `erp` al cerrar, pidiéndole los totales al libro.
Los asientos automáticos dependen de que entren juntas las ramas del ERP y la del libro (E15).
Si un cierre de mes no termina porque el libro no responde, los asientos que entraron mientras tanto quedan en el mes siguiente. No se pierden; Contabilidad tiene que saberlo.
Las órdenes en borrador anteriores a este cambio no dicen quién las creó y no se pueden aprobar: hay que cargarlas de nuevo.

Hasta que esas ramas entren, el balance no incluye compras, pagos ni cobros. La depreciación sigue sin asiento.

Durante el despliegue, el ERP viejo contra el esquema nuevo no puede generar estados financieros hasta que se actualice: la base exige que digan su situación.

Un cobro de antes que no dice quién lo registró no se puede anular: no hay cómo reconfirmar su autor. Los nuevos siempre lo dicen.

Con una letra pegada, los ceros de una factura cuentan: «F-0012» y «F-12» entran como dos, igual que «Nº12» y «N12» (P3 de R1).

En comprobantes de pago y números de devolución, «1-12» y «11-2» todavía se toman por el mismo (P2 de R1, corregido sólo en facturas): cambiarlo exige rehacer el índice que los compara.

Los números de factura o documentos parecidos que ya estén cargados no se detectan: la regla frena sólo los nuevos.

Si Contabilidad revierte a mano el asiento de un documento vigente, el control diario lo cuenta en métricas y registro, sin decir cuál es; la pantalla no lo muestra.

Una cuenta vieja con dinero anotado y sin la fila de su cobro devuelve un «cobrado» menor al repetir un cobro (P3 de R5).

La rama `-h3` sola falla en `h17-pago-a-proveedor`, que espera la opción de efectivo; está corregido en `-h5`.

La punta única (a84b32761) necesita #1018: sin su lista de rutas, `verificar_dinero_del_erp.py` falla. F1 pidió sumarla en la unión final.

El historial de topes muestra por qué se canceló uno y con qué importe, no el nombre de quien lo hizo: queda guardado en la base.

- Una factura gasta sólo en su centro desde -h6; Contabilidad todavía tiene que confirmar esa decisión de la orquestadora. Las ya cargadas conservan lo que sumaron.
- Al unir -h6 con #998, `AP-CU104-05` pasa a `AP-CU104-07`: esos dos números ya los usa la rama de publicidad.
- Si el error fue cargar el pago en otra factura, no se corrige con «dato equivocado»: el comprobante sólo se libera para la misma (condición 193).
- El ERP no sabe si había otra persona disponible. Quien registró el pago puede pedir la corrección si deja dicho que no hay otra; lo ve quien confirma.
- El archivo de una factura no pasa por un antivirus. Se entrega siempre como descarga, nunca abierto en el sitio.
- Guardar y leer del almacén no tiene un plazo propio en la plataforma: con el almacén colgado, la subida puede tardar en avisar.
- Un archivo subido por error no se borra: se sube el correcto al lado (hasta cinco).
- Mientras Contabilidad no defina la cuenta del banco propio, los pagos y los cobros no se asientan y `ALR-59` queda sonando. Es a propósito.
- `ALR-59` llega a una persona recién cuando entre #1164, que trae el envío de los avisos.

- El título de la barra superior se abrevia a 360 px («Comp…»). Es del armazón común; el título completo está debajo.

- El ERP no guarda la cuenta del proveedor: Tesorería la toma de la factura, y el diálogo lo dice. Es la condición 292.
- El cobro en cero lo frena la pantalla; en el servidor lo rechaza la base con el error genérico.
- Subir dos veces el mismo archivo de factura deja un objeto suelto en el almacén; nadie lo ve (P3 de R4).
- Un analista de cumplimiento o de fraude ve el formulario para decidir un caso aunque no pueda: el servidor lo rechaza. Es de la pantalla de casos.

- La pantalla depende de la letra del sistema hasta que se cargue la de la marca (E10). Una monoespaciada desborda Presupuestos en tablet; no es un caso realista.

## Decisiones y ambigüedades
- Quien registró un pago puede pedir su corrección dejando el motivo, nunca confirmarla. Lo decidió la orquestadora de forma provisoria; lo tiene que confirmar el usuario antes de producción.
- Firma extra en compras: desde Bs 5.000, provisorio. Lo fijó la orquestadora porque el usuario no contestó; a confirmar con el usuario.
- Al anular un cobro se dice si el dinero nunca entró o si se devolvió, con el número de la devolución. Es el mismo criterio del pago; a confirmar con Contabilidad.
- El IVA de una compra se guardará como lo diga la factura, sin calcularlo: lo decidieron E1 y la orquestadora (condición 155).
- «ERP completo» prevalece sobre «contable esencial»: lo respondió el usuario el 2026-08-14 y lo pide de nuevo hoy.
- Una factura con fecha de un mes cerrado se carga y cuenta en el primer mes abierto. Lo decidió la orquestadora de forma provisional; a confirmar con Contabilidad.
- Las siete preguntas de la propuesta son del usuario; cuentas e impuestos, de Contabilidad.
