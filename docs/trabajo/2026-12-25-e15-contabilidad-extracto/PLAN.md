# Plan — Contabilidad automática completa y extracto bancario (E15)

- Fecha: 2026-12-25 · Repos afectados: este · Predecesor: #976 y #1006 (E1), #1007 y `claude/e11-libro-asientos-20261225` (E11)
- Rama: `claude/e15-contabilidad-extracto-20261225` · Decisión: ADR-097
- Resultado observable: todo movimiento de plata deja su asiento solo; si falta uno, Contabilidad se entera ese día; y la persona descarga de la app o la web un extracto como el de un banco, que cierra al centavo con su saldo.
- Kill-test: mover plata de una persona a otra y mirar si hay asiento; pedir el extracto y sumar sus líneas.

## Cambios de rumbo
- 2026-12-25: la orquestadora ordenó dos pases y PR chicos, uno por hecho. R1 subió la entrega a primer lugar: es un P0, reproducido.
- La transferencia entre personas: va una versión propia y chica, con la regla R-CTB-12 de E11. El auxiliar por línea de E11 queda para el segundo pase.
- El PDF y el CSV los arma una pieza común de E16.

## Alcance
- IN: matriz de cobertura; reglas contables por hecho en datos; asientos que faltan; control diario con alarma y caso; extracto (servidor, app, web, backoffice); diario, mayor y sumas y saldos descargables.
- OUT: tasas, impuestos y reconocimiento de ingresos sin definición de Contabilidad; el libro en pantalla (E11); el ERP y sus pantallas (E14); fusionar; servidores y TEST.
- Ambigüedades registradas: en `MATRIZ.md`, cada una con recomendación y a quién confirmarla.

## H1 — Saber qué hecho tiene asiento y cuál no
**CA:** Dado cualquier hecho económico del sistema, cuando se consulta la matriz, entonces dice si hoy asienta, con qué cuentas y si cuadra, comprobado al ejecutarlo.
**DoD:** prueba de la matriz ejecutada contra PostgreSQL y el plan de cuentas real; `MATRIZ.md` enviada a la orquestadora.
**Estado:** HECHO

### H1.S1 — Descubrimiento y matriz
**CA:** cada fila tiene resultado ejecutado o dice «leído, sin ejecutar». **DoD:** salida en `evidencia/`. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Base integrada de E1 y E11 | Compila con las cuatro ramas unidas | `./gradlew :servicios:nucleo-financiero:testClasses` → exit 0 | HECHO |
| H1.S1.M2 | Ejecutar cada hecho contra el plan real | Cada evento o caso de uso da REGISTRADO, rechazo o nada | `integrationTest --tests '*CU24MatrizContableTest'` → salida pegada | HECHO |
| H1.S1.M3 | `MATRIZ.md` con huecos y dudas | Enviada a la orquestadora | mensaje entregado | HECHO |

## H2 — Primer pase: plata de clientes sin registro
**CA:** Dado un hecho con plata de clientes, cuando ocurre, entonces mayor y billetera dicen lo mismo, una sola vez.
**DoD:** los cinco puntos de la regla 91.6 por hecho; revisión de R1; un PR por hecho.
**Estado:** HECHO (2026-12-30, plata-hecha)

### H2.S1 — Un PR chico por hecho
**CA:** cada uno se aprueba y se fusiona solo. **DoD:** abajo. **Estado:** HECHO (2026-12-30, plata-hecha)

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H2.S1.M1 | `-h2` · Comisión devengada entra al mayor | El evento real de `tarifas` queda REGISTRADO con el plan sembrado, y devuelto deja cero | `integrationTest --tests '*Comision*' --tests '*Matriz*'` | HECHO (cierre 2026-12-27): `3514ae663`; `CU24Comision*`, `CU24MatrizContableTest` |
| H2.S1.M2 | `-h4` · La entrega baja la billetera del grupo | Cuota, entrega y reembolso: no se paga con plata entregada | `integrationTest --tests '*EntregaEnBilletera*'` | HECHO |
| H2.S1.M3 | `-h4` · Entregas viejas completadas sin editar | Una entrega con asiento y sin movimiento se completa una vez | la misma | HECHO |
| H2.S1.M4 | `-h3` · Período puesto por la base; un mes cerrado no recibe nada | Prueba con cierre simultáneo, en los dos órdenes | `integrationTest --tests '*CU24Periodo*'` | HECHO |
| H2.S1.M5 | `-h3` · Cierre y balance suman los asientos viejos; no se cierra con huecos | Totales por fecha y R-CTB-20 | la misma, y `:servicios:erp:integrationTest` | HECHO |
| H2.S1.M6 | `-h6` · Asientos de negocios encendidos, o el servicio no arranca | Guardia y compose | `test --tests '*GuardiaDeAsientosDeSocios*'` | HECHO (cierre 2026-12-27): `dcad30394`; `GuardiaDeAsientosDeSociosTest` |
| H2.S1.M7 | `-h7` · La cuota por QR reembolsada vuelve al saldo de la persona | Asiento y movimiento, una vez | `integrationTest --tests '*Reembolso*'` | HECHO (2026-12-30, plata-hecha): decidido por el dueño (vuelve al saldo). `CUConsumoDeReembolsosTest` en verde: asiento D grupos / H usuarios, una vez, sin mover custodia: `servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/CUConsumoDeReembolsosTest.java:186`; reverso: `servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/CU14ReversoDeCuotaPorQrTest.java:48`. Evidencia: `evidencia/cien-plata-hecha-20261230.txt` |
| H2.S1.M8 | `aportes` dice EJECUTADO solo cuando la plata se movió | Aprobado sin devolver no figura ejecutado | pruebas de `aportes` y `nucleo-financiero` | HECHO (`753c1eb4f`): aprobar deja APROBADO y pasa a EJECUTADO con `reembolso_aplicado` (`CU19ConfirmacionDelLibroTest`); ALR-75 si no llega; `-h19` no se trae |
| H2.S1.M9 | Transferencia entre personas, propia, con la regla de E11 (`-h5`) | Un asiento por transferencia, sostenido por la base | `integrationTest --tests '*Transferencia*'` | HECHO (cierre 2026-12-27): `161beb210`; `CU12*Transferencia*` |
| H2.S1.M10 | `-h18` (#1156) · Condiciones 28 y 30: el devengo usa la subcuenta y uno republicado no duplica | Un devengo, un asiento, con mensajes viejos y nuevos | `:servicios:nucleo-financiero:integrationTest`, `:servicios:tarifas:integrationTest` | HECHO (cierre 2026-12-27): `91049fa22`; suites de `nucleo-financiero` y `tarifas` |

## H2b — Segundo pase: motor de reglas en datos
**CA:** Dado un hecho económico, cuando llega, entonces sus cuentas salen de datos versionados y no del código.
**DoD:** hechos del ERP y publicidad asentados contra el contrato de E14. **Estado:** TODO

### H2b.S1 — Motor
**CA:** cambiar la regla cambia el asiento sin tocar código. **DoD:** abajo. **Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H2b.S1.M1 | ADR-097 | Motor, auxiliar, fecha valor, control | `python3 scripts/verificar_boveda.py` → 0 errores | TODO (2026-12-30, plata-hecha): no existe en `dev`. ADR del motor de reglas (el número 097 ya lo usó el extracto). Espera D1 a D10 de `MATRIZ.md`: los decide Contabilidad |
| H2b.S1.M2 | Fecha valor en el asiento | Se guarda la del hecho | `integrationTest --tests '*FechaValor*'` | TODO (2026-12-30, plata-hecha): no existe en `dev`. fecha valor en el asiento: hoy solo hay fecha de registro. Espera D10 de `MATRIZ.md`: los decide Contabilidad |
| H2b.S1.M3 | Reglas por hecho en una tabla | Regla provisoria frenada en producción | `integrationTest --tests '*ReglaContable*'` | TODO (2026-12-30, plata-hecha): no existe en `dev`. tabla de reglas por hecho. Espera las cuentas de D1 a D9 de `MATRIZ.md`: los decide Contabilidad |
| H2b.S1.M4 | Condición 121 (`-h14`): los hechos del ERP al libro, contra el pacto v2 de E14 | Uno repetido no duplica; la anulación adelantada espera; mes cerrado, primer mes abierto; custodia y banco propio no se mezclan | `integrationTest --tests '*HechosDelErp*' --tests '*MasasSeparadas*'` | HECHO |
| H2b.S1.M6 | El camino entero con Kafka y el ERP reales | Una factura aprobada en el ERP queda enlazada a su asiento | recorrido con E14 | HECHO |
| H2b.S1.M5 | Publicidad, comisión cobrada e incobrable, costo del proveedor, ajustes | Provisorios, según D1 a D10 | la misma | TODO (2026-12-30, plata-hecha): no existe en `dev`. publicidad, comisiones, costo del proveedor y ajustes. Espera D1 a D10 de `MATRIZ.md`: los decide Contabilidad |

## H3 — Si falta un asiento, alguien se entera
**CA:** Dado un hecho sin asiento o un descuadre, cuando corre el control diario, entonces hay métrica, alarma y caso para Contabilidad.
**DoD:** control ejecutado con un faltante provocado; regla de alarma evaluada. **Estado:** HECHO (2026-12-30, plata-hecha)

### H3.S1 — Control diario
**CA:** compara hechos, asientos, saldos y custodia. **DoD:** pruebas en camino feliz, peor caso y límite. **Estado:** HECHO (2026-12-30, plata-hecha)

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H3.S1.M1 | `-h17` · Comparar el libro con las billeteras por masa, cada billetera con sus movimientos y la custodia con el banco (R-CTB-25) | Un faltante provocado aparece; un día sano, nada; sin conciliación, «sin dato» y nunca «igual» | `integrationTest --tests '*CU230Control*'` | HECHO (cierre 2026-12-27): `CU230ControlTest` |
| H3.S1.M2 | ALR-47 (descuadre) y ALR-48 (no corrió), pactadas con E6 | La alarma salta con el faltante y si el control no corre | prueba de la función con `rol_alarmas` y evaluador de E6 | HECHO (cierre 2026-12-27): quedaron como ALR-73 y ALR-74; `CU230*Test`, `probar_con_el_rol.py` |
| H3.S1.M3 | Caso para Contabilidad: lo cierra otra persona distinta de quien lo explica (R-CTB-26) | Un caso por hallazgo, sin duplicar; la misma persona no cierra; con la diferencia en pie no se cierra | `integrationTest --tests '*CU230Caso*'` | HECHO (cierre 2026-12-27): `CU230CasoTest` |
| H3.S1.M7 | Endpoints del control y de los casos | Matriz negativa: sin token, sin permiso, misma persona | `webTest --tests '*ControlContable*'` | HECHO (cierre 2026-12-27): `DiferenciasContablesWebTest`, `CU230RolRealTest` |
| H3.S1.M8 | Pantalla del backoffice | Cuatro estados, tres anchos, dos temas | `yarn test:front` y capturas miradas | HECHO (cierre 2026-12-27): `pantalla-de-diferencias.spec`, `visual-diferencias.e2e` en 3 anchos y 2 temas |
| H3.S1.M9 | Notas de crédito de publicidad sin asentar: visibles, con cantidad y antigüedad, y frenan el cierre de su mes (después de la 121) | Una nota en espera impide cerrar su mes y no otro | `integrationTest --tests '*NotaDeCredito*'` | HECHO: R-CTB-61 frena el cierre del mes (AP-CU100-13); cantidad y antigüedad las informa ALR-59; `CU100CierreConNotasSinAsentarTest` |
| H3.S1.M4 | Condición 68: el saldo contable avanza por línea y un control lo compara con el mayor | Asientos cruzados sin traba; una diferencia frena el cierre; el rol del servicio no escribe el saldo | `integrationTest --tests '*ControlDeSaldos*' --tests '*CarreraDeCuentas*'` | HECHO |
| H3.S1.M5 | Cobertura y desembolso en oyentes separados, si se reproduce la espera que vio E6 | Una entrega adelantada no impide leer su cobertura | prueba con Kafka real | HECHO |
| H3.S1.M6 | `tarifas`: el aviso de precio nuevo no consta como hecho hasta que el envío conste (con E12) | Sin envío, el aviso figura pendiente | `:servicios:tarifas:integrationTest` | HECHO (2026-12-30, plata-hecha): las dos mitades existen y pasan: `CU34AvisoDeTarifarioTest` (sin constancia no rige nunca) `servicios/tarifas/src/test/java/bo/aportaya/tarifas/CU34AvisoDeTarifarioTest.java:126` y `AvisoDeTarifarioRepositorioTest` en `notificaciones`. Los interruptores siguen APAGADOS; encenderlos es del dueño (falta el contrato de la lista de destinatarios). Evidencia: `evidencia/cien-plata-hecha-20261230.txt` |

### H3.S0 — Diseño (rama `-h17`, sobre #1123)
- No repite lo que ya mira otra alarma: ALR-27 (saldo guardado contra el mayor), ALR-33/34 (libro contra libro) y ALR-01 (banco contra lo emitido).
- Masas: 2.1.01 = USUARIO + CUSTODIA_INVERSION; 2.1.02 = GRUPO; 2.1.03 − 1.2.02 = FONDO_GARANTIA + FONDO_GRUPO; 2.1.04 = SUSPENSO_NO_IDENTIFICADO; 2.3.02 = SOCIO_COMERCIAL + OBLIGACION_ALIADOS. Provisorio, a confirmar con Contabilidad.
- El asiento de algunos hechos llega por mensaje, después del movimiento. Por eso corre dos veces por noche y abre caso solo si la diferencia sigue en la segunda.
- No corrige nada. El caso se explica, y lo cierra otra persona cuando el control ya da igual.

## H4 — Extracto como el de un banco
**CA:** Dada una persona con movimientos, cuando descarga su extracto, entonces ve saldo inicial, cada movimiento con saldo corrido, totales y saldo final, que cierra al centavo con su saldo.
**DoD:** pruebas de servidor, app y web; capturas miradas. **Estado:** HECHO (2026-12-30, plata-hecha)

### H4.S0 — Diseño (rama `-h8`, sobre dev y la pieza de documentos de E16)
- El saldo del extracto es disponible + retenido: una retención no es un movimiento. Si el período llega a hoy, el pie muestra además cuánto está retenido y cuánto disponible.
- No depende del cierre diario, que se corre a mano. Se emite si inicial + créditos − débitos = final, si la suma del libro = saldo de la cuenta y si no contradice al cierre sellado del último día, cuando existe.
- Cada descarga deja una fila en `estado_cuenta_billetera` con la huella del archivo y la del código; el código en claro solo está en el documento.
- La comprobación pública dice si es auténtico, cuándo se emitió y de qué período. El que tiene el archivo puede además comparar su huella.
- Rango máximo: 366 días. Si el PDF no entra, se rechaza y se sugiere partirlo o bajar el CSV; nunca se corta.
- QR con `com.google.zxing:core`, aprobado por la orquestadora; se justifica en ADR-097.

### H4.S1 — Servidor
**CA:** sale del libro y no se emite si no cierra. **DoD:** pruebas abajo. **Estado:** HECHO (2026-12-30, plata-hecha)

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Composición con saldo corrido, en día de La Paz | Mes vacío, 23:59 y 00:00, y 5000 movimientos cierran | `integrationTest --tests '*Extracto*'` | HECHO |
| H4.S1.M2 | PDF y CSV | Los totales del archivo son los del libro; un concepto con fórmula sale neutralizado | `test --tests '*Extracto*'` | HECHO |
| H4.S1.M3 | Código y comprobación pública | Uno inventado se rechaza; la respuesta no trae cuenta ni importes | `integrationTest --tests '*VerificarExtracto*'` | HECHO |
| H4.S1.M4 | Solo la persona; el backoffice, con motivo de una lista | Ajena, rechazo; con motivo, rastro de exportación | `webTest` y prueba con el rol real | HECHO |
| H4.S1.M5 | Registro inmutable de cada emisión (R-CTB-21) | La base rechaza una emisión sin formato, moneda o solicitante, y su edición | `integrationTest --tests '*CU15Rechazos*'` | HECHO |
| H4.S1.M6 | El nombre del titular, pedido a identidad; sin él no se emite | Con identidad apagada, 503 y ninguna constancia | `*NombreDelTitularPacto*`, `*CUConsultarNombreConRolReal*` y recorrido real | HECHO |
| H4.S1.M7 | Leyenda si el período incluye días sin cerrar | Falta un cierre, la dice; están todos, no | `integrationTest --tests '*CU15ComprobarExtracto*'` | HECHO |
| H4.S1.M8 | Camino completo con los 17 servicios | Cargar, pagar cuota, transferir, retirar, bajar y comprobar en la página pública | recorrido real por el gateway | HECHO |
| H4.S1.M9 | Las observaciones de la revisión del extracto | Cada una con su prueba, o anotada con su motivo | pruebas de la app, la web y el servidor | HECHO: la lista original de P3 se perdió y la reemplaza la revisión sobre `e5610c4fd`; veredicto de cada una en el `REPORTE.md` de `2026-12-27-cierre-contabilidad` |
| H4.S1.M11 | La constancia sin el nombre del titular; el código se lee con cualquier guion (`-h8-siguiente`) | La fila no trae el nombre; con guion largo se comprueba igual | `integrationTest --tests '*CU15*'` y `test` | HECHO |
| H4.S1.M10 | `-h12` · Una cuenta suspendida baja su propio extracto solo con `CUENTA_SUSPENDIDA_BAJA_SU_EXTRACTO` (alcance corregido por F1: apagado por defecto) | Apagado, 422 que manda a Soporte sin decir el motivo; encendido, solo el suyo | `webTest --tests '*ExtractosController*' --tests '*ExtractoDeCuentaSuspendida*'` | HECHO |
| H4.S1.M12 | `-h20` · Un período anterior a la cuenta: no se emite y dice qué día se abrió; si empieza antes, el documento lo dice | Primer extracto, día de apertura, día anterior, 23:30 de La Paz, cuenta migrada | `integrationTest --tests '*CU15CuentaNueva*'`, `flutter test test/widget/descarga_del_extracto_test.dart` | HECHO (cierre 2026-12-27): `CU15CuentaNuevaTest`, `descarga_del_extracto_test.dart` |

### H4.S2 — App y web
**CA:** descargar y compartir desde la app y la web. **DoD:** pruebas y capturas en tres anchos y dos temas. **Estado:** HECHO (2026-12-30, plata-hecha)

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H4.S2.M1 | App: elegir mes o rango, descargar y compartir | Cuatro estados resueltos | `flutter test` | HECHO (cierre 2026-12-27): `b597a1046`; pruebas de extracto de la app; sin teléfono real |
| H4.S2.M2 | Página web para comprobar un extracto | Auténtico, alterado e inexistente se distinguen | pruebas de la web | HECHO |
| H4.S2.M3 | Backoffice: descargar el de otra persona con motivo | Sin motivo no se puede | `yarn test:front` | HECHO |

## H5 — Reportes contables descargables
**CA:** Dado un período, cuando Contabilidad descarga diario, mayor o sumas y saldos, entonces los totales son los del mayor.
**DoD:** pruebas de servidor y backoffice, capturas miradas. **Estado:** HECHO (2026-12-30, plata-hecha)

### H5.S1 — Diario, mayor y sumas y saldos
**CA:** extiende el libro de E11 sin duplicarlo. **DoD:** abajo. **Estado:** HECHO (2026-12-30, plata-hecha)

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H5.S1.M1 | Servidor | Debe = haber y saldo final = saldo de la cuenta | `integrationTest --tests '*ReporteContable*'` | HECHO (cierre 2026-12-27): `CU193ReportesTest` |
| H5.S1.M2 | Backoffice | Descarga con rastro y permiso | `yarn test:front` | HECHO (cierre 2026-12-27): `pantalla-libro-de-asientos.spec`, capturas |

## H6 — Cierre
**CA:** todo lo hecho tiene evidencia y revisión de R1. **DoD:** regresión y `REPORTE.md`. **Estado:** A MEDIAS (2026-12-30): la regresión y el reporte están; falta el veredicto de revisión de R1 registrado

### H6.S1 — Regresión y entrega
**CA:** módulo en verde. **DoD:** abajo. **Estado:** HECHO (2026-12-30, plata-hecha)

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H6.S1.M1 | Generados y verificadores | Sin deriva | `verificar_boveda.py`, `verificar_criterios.py` | HECHO (cierre 2026-12-27): `scripts/verificar_*.py` en 0 |
| H6.S1.M2 | Regresión del módulo | 0 fallos | suites de los servicios tocados | HECHO (cierre 2026-12-27): `./gradlew test webTest integrationTest`, y `nucleo-financiero` repetido tras el arreglo |
| H6.S1.M3 | Reporte y aviso a R1 | `REPORTE.md` completo | mensaje entregado | HECHO (cierre 2026-12-27): REPORTE en `2026-12-27-cierre-contabilidad` |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| #976, #1006 y #1007 cambian antes de entrar | Rehacer la integración | La rama local los une; se vuelve a integrar al fusionarse |
| Cuentas que solo Contabilidad define | No se puede cerrar para producción | Provisorias, frenadas por `CUENTAS_LOGICAS_APTO_PRODUCCION` |
| E14 usa el mismo motor | Dos formas de asentar | Contrato del motor avisado a E14 antes de construir |
