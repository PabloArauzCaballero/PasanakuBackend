# Reporte — ERP comercial

> **AVANCE: 45 / 53 — 84,9 %.**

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

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| Resto de H2.S2, H2.S3 y H2.S4 (9 microtareas) | TODO | H2.S2: nada, se sigue programando. H2.S3: el menú, de E5, y que entre el PR del libro de E11. H2.S4: el motor de E15 |
| Entregas 2 a 7 | Sin descomponer: no cuentan en el total | Terminar la entrega 1 y las respuestas del usuario |

## Evidencia
PR: [#1013](https://github.com/PabloArauzCaballero/PasanakuBackend/pull/1013), con los tres controles de compra. Depende de #989.
Salida literal en [evidencia/lecturas.txt](./evidencia/lecturas.txt).
- Rama `claude/e14-erp-comercial-20261225-h3`, congelada en `d28ad8ad3` para revisión, sin PR todavía. Va en un solo PR con `claude/e14-erp-comercial-20261225-h5`, congelada en `dd83d2f8d`. Lo nuevo va en `claude/e14-erp-comercial-20261225-h6`.
- Artifact de capturas: ninguno todavía. Se sacaron en tres anchos y dos temas y se miraron las representativas; se publican con el CI del PR

## No cubierto
- Los problemas 1, 2 y 5 a 11 salen de leer el código, sin reproducir. El 3, el 4 y el 6 (órdenes) se reprodujeron y se corrigieron.
- El asiento se probó contra un doble: sin el motor de E15, sin Kafka real y sin el campo `hecho` que E15 suma a su aviso.
- No se generaron asientos todavía: faltan las cinco evidencias de la regla 91.6.
- Las ramas de E1, E7, E8 y E11 se leyeron en parte y siguen cambiando.

- La factura cargada desde la pantalla no lleva cuenta de gasto, así que no suma al presupuesto: no hay una lista de cuentas ni de centros para elegir (H2.S3.M11).
- Contra el ERP real se recorrieron las anulaciones de facturas y pagos, y el aviso de ambiente sin pagos. El ingreso lo da un emisor de ensayo: identidad, el gateway y el libro no participan. También el ciclo de cada rol sembrado y la cuenta por cobrar. Y el ciclo completo desde la pantalla, del proveedor nuevo al pago.
- El cierre espera a los asientos en curso solo con la regla de E15 en la base: probado con las dos ramas unidas en una copia ([cierre-unido-con-e15.txt](./evidencia/cierre-unido-con-e15.txt)). Un asiento cuyo mes no existe hace que el cierre se rechace y lo diga; probado con #1029 y esa rama, repitiendo la consulta del libro en la prueba ([cierre-unido-con-e15-29.txt](./evidencia/cierre-unido-con-e15-29.txt)). Hasta que esa rama entre a `dev`, un asiento sin confirmar al empezar el cierre puede quedar fuera del total.
- `aportaya.erp.dinero.habilitado` solo informa: quien corta los pagos en producción es el borde. Los dos se encienden a mano, y el control del CI falla si no coinciden.

## Desvíos del plan
H2.S2.M13 cambió de criterio: E15 asienta en el primer período abierto, así que lo que hay que sostener es el total sellado.
Las capturas mostraron tres defectos que se corrigieron: el vencimiento se veía un día antes, un importe sin formato y el estado tapado en tablet.
La reproducción mostró que, con el rol real de la base, pagar una factura fallaba siempre. T1 ya lo había arreglado en #989: se integró su rama en vez de repetirlo.
Se agregaron H2.S2.M9 a M14: salieron de las revisiones de R6 y R1.

Se agregaron H2.S2.M15 a M17: salieron de la revisión de R6 y de la orquestadora. El cierre de mes pasó a un PR propio, #1029.
Una función de la base que usa el pago no la veía el servicio desplegado. Se corrigió antes de publicar un PR, y las pruebas de `erp` corren ahora con la ruta de esquemas real.

## Riesgos residuales
**Nadie puede cerrar un mes real antes de que entre el cambio de E15.** Sin él, los asientos automáticos nacen sin período y el mes se sellaría en cero, sin vuelta atrás. #1029 y ese cambio entran juntos.
La base no compara el total sellado con el del libro: son de servicios distintos. Lo controla `erp` al cerrar, pidiéndole los totales al libro.
Los contra-asientos esperan el motor de E15: `erp` ya informa la anulación, pero nadie la escucha todavía. Las cuentas por cobrar aún no informan su apertura al libro, así que anularlas no genera contra-asiento.
Si un cierre de mes no termina porque el libro no responde, los asientos que entraron mientras tanto quedan en el mes siguiente. No se pierden; Contabilidad tiene que saberlo.
Las órdenes en borrador anteriores a este cambio no dicen quién las creó y no se pueden aprobar: hay que cargarlas de nuevo.

Hasta conectar los asientos, el balance y el cierre del mes no incluyen compras, pagos, cobros de clientes ni depreciación.

Un cobro mal cargado no se puede anular todavía: CU-210 cubre facturas, pagos y cuentas por cobrar. Va en la entrega 2, con su contra-asiento.

La rama `-h3` sola falla en `h17-pago-a-proveedor`, que espera la opción de efectivo; está corregido en `-h5`.

La rama `-h5` necesita que #1018 entre antes: sin su lista, el control de pagos y cobros falla.

- Una factura gasta sólo en su centro desde -h6; Contabilidad todavía tiene que confirmar esa decisión de la orquestadora. Las ya cargadas conservan lo que sumaron.
- Al unir -h6 con #998, `AP-CU104-05` pasa a `AP-CU104-07`: esos dos números ya los usa la rama de publicidad.

## Decisiones y ambigüedades
- «ERP completo» prevalece sobre «contable esencial»: lo respondió el usuario el 2026-08-14 y lo pide de nuevo hoy.
- Una factura con fecha de un mes cerrado se carga y cuenta en el primer mes abierto. Lo decidió la orquestadora de forma provisional; a confirmar con Contabilidad.
- Las siete preguntas de la propuesta son del usuario; cuentas e impuestos, de Contabilidad.
