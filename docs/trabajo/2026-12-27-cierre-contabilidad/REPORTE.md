> **AVANCE: 15 / 15 — 100 %.** El 100 % son las 15 microtareas de este plan. Aparte, de las 30 filas de contabilidad de
> `PENDIENTES.txt` hay 29 hechas (una con su interruptor apagado) y 1 bloqueada, `e15 H3.S1.M6`, que es de otro plan y no
> entra en las 15.

# Reporte — Cierre de contabilidad, extracto y libro de asientos

- Fecha: 2026-12-27 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-cierre-contabilidad-20261227` (desde `deeb430c9`, con `dev` `84c61c883` unido)
- Peldaño de evidencia: `TESTED`. No hubo servicios reales corriendo juntos ni teléfono.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Control diario del libro (CU-230), con su caso y las alarmas ALR-73 y ALR-74 | `integrationTest`, `webTest`, `probar_con_el_rol.py` | PASS |
| H1.S1.M3 | El preaviso de tarifas puede correr desde que consta (apagado por defecto) | suites de `tarifas` | PASS |
| H1.S1.M2 | El reembolso con saldo queda «en camino» hasta que el libro confirma; la cuota lo muestra; ALR-75 (`753c1eb4f`) | `CU19ConfirmacionDelLibroTest`, `devolucion_en_camino_test.dart` | PASS |
| H1.S1.M4 | Un mes con notas de crédito sin asentar no se cierra, R-CTB-61 (`5fd8f321a`) | `CU100CierreConNotasSinAsentarTest` | PASS |
| H1.S1.M5 | Diario, mayor y sumas y saldos descargables (CU-193); cada línea de una transferencia dice su billetera | `integrationTest`, pruebas del backoffice, Playwright | PASS |
| H1.S1.M6 | Revisión del extracto (ver abajo) | pruebas de app, web, backoffice, documentos, gateway y núcleo | PASS |
| H1.S1.M9 | Un mes cerrado no cambia: los reportes usan el período contable y muestran la fecha del hecho (`8c149e3ae`) | `CU193MesCerradoTest` | PASS |
| H1.S1.M7 | Regresión, verificadores y frontend | ver Evidencia | PASS |
| H1.S1.M8 | Cada fila de la lista tiene su veredicto en su PLAN de origen | lectura | hecho |

También: ALR-19 probada (suena a las 25 horas y no a las 2).

## Revisión del extracto

La lista original de P3 no está en ninguna rama; la reemplaza la revisión sobre `e5610c4fd`, por sus números.

| N.º | Veredicto |
|---|---|
| 1, 2, 7 | HECHO (`bc2dd25b6`): textos de los rechazos, tope de 366 días en el selector, hora de Bolivia |
| 3 | HECHO el aviso: un período que no se cargó ya no dice «no hubo movimientos». Los movimientos se piden por período, con cursor, como parámetros opcionales (contrato 3.54.0): `CU13MovimientosPorPeriodoTest`, `lectura_del_periodo_test.dart` |
| 4, 6, 14, 15 | HECHO (`cbd35ac83`): el backoffice no arrastra el motivo, cuenta suspendida manda a Soporte (interruptor apagado), la fila de escritorio se abre, el comprobador suelta el archivo |
| 5 | La hace la sesión de movimientos legibles |
| 8, 9 | HECHO (`d753086fa`): miles en el PDF, sin «?» por un emoji |
| 10 | HECHO (`056025b77`): el borde espera 75 s en `/extractos`; probado contra Kong 3.9.1 |
| 11, 12, 13 | HECHO (`6dfc3d300`): dice que incluye lo retenido, ya no se llama certificado, el archivo se borra al salir |
| 16 | HECHO (`a2483fc56`): salir durante la descarga no pierde el archivo |
| 17 | HECHO (`e977ecc64`): `emitir` declara el tope de tiempo; la prueba mira la declaración, no corta una consulta real |
| 18 | HECHO la misma fecha de apertura (`525a911d1`). «No contar hoy» no se hizo: `CU15Test` y la prueba HTTP exigen que el día de hoy avise que falta el cierre |
| 19 | No se hizo: no es de una línea (la consulta no trae la moneda) y es del certificado, no del extracto |
| 20 | HECHO (`33a9a873c`): la página dice que el código no vence; qué configurar quedó en `docs/operacion/extracto-comprobacion.md` |

## Octava tanda: IVA calculado por el servidor
Traídos y adaptados `b3ecf7bec9`, `352abb443b` y `2a6318f58f`. `tarifas`, `contractTest` y verificadores en verde.
- El servidor calcula el IVA y rechaza uno distinto; `montoIva` pasa a opcional; nueva `calcularImpuestos` (contrato
  `tarifas` 8.0.0).
- **Al desplegar no cambia ningún importe:** rige la cuenta de `dev` (por separado, bancario, según si el precio incluye el
  impuesto). La cuenta por `tipo_calculo` queda disponible por dato con vigencia (columna nueva
  `catalogo.impuesto.segun_tipo_calculo`, vacía). La base (`fn_tar_precio`) hace la misma en los dos casos.
- Cambiar método o tasa: `docs/operacion/cambiar-un-impuesto.md` (cierra la vigencia e inserta la nueva). No la corre nadie solo.
- La regla de una versión por día ya había entrado como R-TAR-32: no se duplicó.
- La semilla de impuestos quedó como estaba en la rama (un `ON CONFLICT` frenado por R-TAR-32), no la de `352abb443b`.
- El `REPORTE.md` traído en `docs/trabajo/2026-12-25-e1-metodo-del-iva/` cita evidencia que no está en el repositorio: vale
  esta sección y sus pruebas, no aquella.
- Segunda pasada (observaciones de la revisora): el devengo guarda el detalle (`calculo_impuesto`) y la factura lo usa; la
  cuenta toma IVA e IT según el concepto; falta IVA = se rechaza aunque haya IT; la base cuenta los días de Bolivia; la nota de
  crédito guarda su IVA proporcional (columna nueva `nota_credito_debito.monto_iva`).
- Antes de desplegar: `despliegue/diagnosticos/comisiones_cobradas_sin_factura.sql`.
- Pendiente aparte: el paso del devengo a `COBRADO` (ver `EstadoDelDevengo`).

## Octava tanda: cierre (2026-12-29)
Contratos repartidos: `aportes` 4.18.0, `nucleo-financiero` 3.59.0, `tarifas` 8.0.0. Los dos interruptores de la vuelta al
saldo siguen apagados. Séptima aprobada `ed537ea0e` unida.
- Vuelta al saldo de la cuota por QR (decisión 9 del dueño), apagada: `0793c46886`, `dcbcd0f8e5`, `ba6b2f68d9` adaptados.
- Lista y pantalla de reembolsos aprobados sin devolver (`244dc6bc3a`, `3a5045249e`, `c9deba306b` adaptados a mano). La
  alarma que la cubre es ALR-75, que ya existía.
- **No se trajeron** `3e228149c6` (parte de que el reverso de un pago por QR no acredita nada; con la decisión 9 sí acredita,
  y traerlo podía devolver dos veces) ni `138bab013d` (su ALR-49 mide la misma condición que ALR-75).
- Extracto: un pedido nuevo de un reembolso ya pagado repite el aviso (la reentrega del mismo evento no, por el pacto con
  `garantia`); concepto en otro alfabeto; aviso de lista cortada con servidor anterior; prueba del corte el primer día.

| Comprobación | Resultado |
|---|---|
| `aportes:integrationTest` (CU19, CU14, AppendOnly) · `webTest` dirigido | 148 y 44, 0 fallas |
| `nucleo-financiero:test` · `comun-documentos:test` | 321 y 78, 0 fallas |
| `nucleo-financiero:integrationTest` (CU13, CU14, CU15, CU149, reembolsos) | 415, 1 falla corregida; reembolsos repetidos, 14 y 0 |
| `tarifas:test` · `webTest` · `integrationTest` (`*CU3*`) | 114, 120 y 281; 1 falla (faltaba cargar el IVA en una prueba de la séptima), corregida y repetida |
| `regenerar.sh`, `tarifas` repetida y `contractTest` | `tarifas` 281 y 0 fallas · `contractTest` 102 y 0 |
| backoffice: typecheck, lint, 5 archivos de prueba | 0 errores; 192 pasan |
| `flutter test` (período, lectura, extracto, descarga) · `dart analyze` de lo tocado | 30 pasan; sin avisos |
| `scripts/verificar_*.py` | los 18 en verde |

Sin probar: suite completa de integración de los tres servicios, `test:a11y` del backoffice, pantalla nueva en el navegador,
servicios corriendo juntos con Kafka. Antes de encender los interruptores: revisión de otra persona.

Decisiones pendientes (no se inventaron): el cálculo del IVA y del IT (ver `PREGUNTA-IVA.md`) y las cuentas contables de
CU-245. A dónde va la cuota pagada por QR ya está decidido (decisión 9: al saldo).

`tarifas` 8.0.0 (incompatible): rechaza un IVA distinto del calculado. Ningún servicio, pantalla ni app llama a
`emitirFactura`; los ejemplos de Postman ya no mandan `montoIva` (queda solo en el caso de borde, que admite el rechazo).

Cierre para fusionar (29/12): `regenerar.sh` (catálogo y Postman al día), `testClasses`, `spotlessCheck`, `test`, `webTest`,
`testBarrido` de todo el repositorio, typecheck y lint del backoffice y `verificar_*.py`. Salieron dos fallas, corregidas: la
web de `aportes` importaba un registro de infraestructura (pasó a `dominio`) y `CU31DevengarComision` llegó a 300 líneas.
La integración completa, `test:a11y`, Kafka y la captura de la pantalla nueva quedan sin correr, para la CI de la unión.

## Arreglos tras la revisión de `329213fa3`
- IVA/IT: la cuenta de hoy se mantiene (ver arriba); probado con la semilla en `CU30ImpuestosDeLaSemillaTest`.
- «Otros canales» encendido admite solo billetera y QR; el resto se rechaza antes de tocar la cuota.
- Probar el día anterior al anotar el impuesto ya no frena el devengo si ese día no tiene IVA.
- Precios avisados sin `metodo` se leen con la cuenta de hoy, sin pedir otro aviso.
- **Paso obligatorio antes de desplegar:** `despliegue/diagnosticos/reembolsos_ejecutados_sin_devolver.sql`; con filas no se
  despliega hasta resolverlas entre dos personas (`despliegue/TEST.md`). No hay reemisión automática.

```text
test y webTest (aportes, nucleo-financiero, tarifas), testClasses, spotlessCheck, testBarrido    BUILD SUCCESSFUL
tarifas:integrationTest --tests '*CU3*'      287 pruebas, 0 fallas
aportes:integrationTest --tests '*CU19*'     115 pruebas, 0 fallas
comun-pruebas:contractTest                   BUILD SUCCESSFUL
scripts/regenerar.sh                         exit 0
scripts/verificar_*.py                       0 fallan
```

## A medias
Ninguna.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| e15 H3.S1.M6 | BLOQUEADO | E12 (notificaciones): emitir la constancia del aviso; el dueño: a quiénes se avisa |

Cambio del 2026-12-29: se quitó la fila `e15 H2.S1.M7`, que figuraba BLOQUEADO esperando saber a dónde vuelve la plata de una
cuota pagada por QR. La decisión 9 del dueño ya lo responde (vuelve al saldo), el código está en esta rama y el interruptor
sigue apagado hasta la revisión de otra persona.

## Evidencia
```text
./gradlew test webTest integrationTest --continue      (todo el repositorio)
  215 tareas; 1 fallo: CU24MatrizContableTest (dependía del orden de las clases)
  arreglo reproducido: con la cuenta huérfana sembrada falla; con el arreglo, exit 0
./gradlew :servicios:nucleo-financiero:{test,webTest,integrationTest} --rerun   (con el arreglo)
  BUILD SUCCESSFUL in 13m 11s · BUILD SUCCESSFUL in 33s
yarn lint        12 de 12 tareas
yarn typecheck   17 de 17 tareas
yarn test:front  17 de 17 tareas
yarn test:a11y   17 de 17 tareas
flutter test     3256 pasan, 29 fallan sin la bandera de pagos de prueba
flutter test --dart-define=PAGOS_DE_PRUEBA=true <los archivos que fallaron>   All tests passed
scripts/verificar_*.py   18 verificadores, 0 fallan
scripts/regenerar.sh     exit 0 (nada viejo)
aplicar.sql sobre una base armada con el sql/ de deeb430c9, dos veces   exit 0; la columna nueva queda
probar_con_el_rol.py     68 consultas con rol_alarmas, 1 falla (ALR-06, ver Riesgos) antes de sumar ALR-19
```
- Capturas: miradas en tres anchos y dos temas (diferencias y libro de asientos); no se versionan y no se publicaron como artifact.

Sobre la punta con `dev` unido (`d475571e3`):
```text
./gradlew test webTest integrationTest --continue   BUILD SUCCESSFUL in 46m 32s, 0 fallas
scripts/verificar_*.py                              18 verificadores, 0 fallan
backoffice: lint 6/6 · typecheck 9/9 · test:front 9/9 · test:a11y 9/9 tareas
aplicar.sql sobre una base armada con el sql/ de dev, dos veces   exit 0
```
Después de la revisión del extracto (punta `a2483fc56`):
```text
flutter analyze                                        No issues found!
flutter test --dart-define=PAGOS_DE_PRUEBA=true        +3295 ~4: All tests passed!
yarn lint 12/12 · yarn typecheck 17/17
ng test backoffice (billetera) 28/28 · web (comprobador) 12/12
python3 -I scripts/test_generar_gateway.py             Ran 43 tests, OK
nucleo-financiero test+webTest+integrationTest · comun-documentos test   0 fallas
comun-pruebas contractTest   2 fallas: AlarmasContrato y AlarmasEsperadas (ALR-73/74); ya corregidas en la rama de la unión
scripts/verificar_*.py       0 fallan (con los dos nombres de prueba corregidos)
```

Reembolso en camino (punta `753c1eb4f`):
```text
./gradlew :servicios:aportes:{test,webTest,integrationTest} :plataforma:comun-pruebas:contractTest   exit 0
flutter analyze                                                        No issues found!
flutter test test/pasanaku/devolucion_en_camino_test.dart              +3: All tests passed!
```

Pedidos de la revisión y movimientos por período:
```text
nucleo-financiero test, webTest, integrationTest       0 fallas
erp integrationTest                                    0 fallas (antes chocaban los años de una prueba propia)
aportes CU19/Reembolso · contractTest · CU34AvisoDeTarifarioTest · CU230*   0 fallas
mutación: el reverso sin la billetera de cada línea     7 pruebas, 1 falla (CU12AsientoDeTransferenciaTest)
flutter analyze                                        No issues found!
flutter test --dart-define=PAGOS_DE_PRUEBA=true        2 fallas, en archivos que esta rama no tocó (ver Riesgos)
scripts/verificar_*.py                                 0 fallan
```

## No cubierto
- El reintento simultáneo de un reembolso no tiene prueba de carrera: se corrigió que contestara el estado leído antes de esperar.
- El reembolso no se probó con `aportes` y `nucleo-financiero` corriendo juntos ni con la cola real; el pacto prueba cada lado.
- Un reembolso de otro canal ejecutado antes de esta rama quedó sin devolver: lo lista el diagnóstico obligatorio.
- Android, iOS y teléfono real: la app se probó solo con `flutter test`; no se tomaron capturas de la app.
- Servicios reales corriendo juntos y caída de un dependido (regla 98.8).
- El CI no corrió sobre los commits intermedios (llevan `[skip ci]`); su resultado sobre el último no está leído.
- Las suites completas del backoffice y la web no se repitieron después de la revisión del extracto: solo las pruebas de lo tocado, lint y typecheck.

## Desvíos del plan
- Los arreglos tras la revisión se hicieron desde la lista de la revisora; no se agregaron como microtareas al `PLAN.md`.
- La parte de «cada línea dice su billetera» de `1d0483716` se portó a mano: unir el commit entero chocaba con la base.
- ALR-76 se usó para los precios sin aviso (umbral de una hora, provisorio). `-h19` no se trajo: la confirmación se hizo sobre el aviso que el libro ya publicaba.
- Dos aserciones de `PdfDeDocumentoTest` cambiaron de `-1250,00` a `-1.250,00` porque la observación 8 pide separar los miles.
- Los instantes de `movimientos_del_periodo_test` pasaron a hora de La Paz, con las mismas aserciones, y se regeneraron cuatro imágenes de referencia donde solo cambia la hora.

## Riesgos residuales
- Si falta el IVA para una fecha, solo se entera quien llama (422 `AP-CU32-06` o `AP-CU30-01`): no hay alarma ni caso. Un
  devengo de un día sin IVA queda sin su detalle y su factura se rechaza hasta que se cargue.
- La fecha del impuesto es la de Bolivia; en `dev` era la UTC. Solo difiere entre las 20:00 y las 24:00 del día anterior a
  un cambio de vigencia.
- Una diferencia contable que cambie de importe entre las dos corridas de cada noche no abre caso hasta que dos den el mismo.
- Un asiento atrasado escrito directo en la base con todos los meses cerrados se cuenta en su mes ya cerrado. Por el ERP no
  pasa (espera un mes abierto) y no hay otro camino que ponga una fecha pasada.
- Dos pruebas de la app en rojo que vienen de la sexta tanda, sin cambios de esta rama en sus archivos:
  `inventario_test.dart` (rutas sin captura) y `codigos_de_grupos_y_chat_test.dart` (códigos de publicidad sin texto).
- `probar_con_el_rol.py` marca ALR-06 en la base local sin semillas; sale igual en `deeb430c9`. Falta correrlo sobre una base sembrada.
- `dev` tomó la versión 3.50.0 del contrato de `nucleo-financiero`; los cambios de esta rama quedaron en 3.51.0 y 3.52.0. Otra rama en cola puede haberlas usado.

## Variables, SQL y orden de despliegue

| Variable | Servicio | Valor en TEST |
|---|---|---|
| `TARIFAS_PREAVISO_DESDE_CONSTANCIA` | `tarifas` | `false`, hasta que `notificaciones` emita la constancia |
| `URL_COMPROBAR_EXTRACTO` | `nucleo-financiero` | vacía por defecto: el QR del PDF lleva solo el código. Ver `docs/operacion/extracto-comprobacion.md` |

SQL: `sql/aplicar.sql` y después `sql/sembrar.sql` (sin la semilla nadie tiene permiso para explicar ni cerrar casos):
- Permiso de `rol_alarmas` sobre `fn_ops_tarifarios_sin_aviso` (ALR-76).
- R-CTB-61 (no se cierra un mes con notas de crédito sin asentar) y la función `aportes.fn_ops_reembolsos_sin_confirmar`.
- Función nueva `fn_ctb_inicios_de_periodo` (tiene que estar antes de desplegar `nucleo-financiero`); permisos nuevos `CONTABILIDAD_CASOS_EXPLICAR` y `CONTABILIDAD_CASOS_RESOLVER` en la semilla de roles.
- Tablas nuevas: `nucleo_financiero.control_contable`, `resultado_control_contable`, `caso_contable`, `paso_caso_contable`.
- Columna nueva: `nucleo_financiero.movimiento_contable.auxiliar_id` (opcional, con índice; en `COLUMNAS_AGREGADAS`).
- Restricciones y tablas de solo agregar de esas cuatro, permisos y funciones de alarma.

Orden:
1. Base: `aplicar.sql`. Probado sobre una base armada con el `sql/` de `dev` (`84c61c883`), dos veces.
2. `nucleo-financiero` (contrato hasta 3.54.0; la app nueva contra uno anterior avisa que puede faltar) y `tarifas` (el evento del preaviso suma `tarifarioId`).
3. Borde (Kong regenerado), backoffice, web y app.

El CSV del mayor suma la columna de la fecha del hecho.
4. Reglas de alarmas (ALR-73 a ALR-76).

Reembolso: `nucleo-financiero` no cambia; `aportes` (contrato 4.16.0) empieza a consumir `nucleo_financiero.reembolso_aplicado` al mismo tiempo
que deja de marcar ejecutado al aprobar, así que va en un solo despliegue. Si se vuelve atrás con reembolsos en APROBADO, la versión
anterior no los reconoce como ejecutados: esperar a que no quede ninguno (`fn_ops_reembolsos_sin_confirmar(0)` = 0). La app vieja ignora el
campo nuevo.

Lo bloqueado no deja nada a medias en la rama.

## Decisiones y ambigüedades
- Las alarmas que E15 llamaba ALR-47 y ALR-48 quedaron como ALR-73 y ALR-74 (rango asignado a este trabajo).
- `notificaciones.aviso_de_tarifario_guardado` quedó declarado como hecho sin emisor, con dueño.
