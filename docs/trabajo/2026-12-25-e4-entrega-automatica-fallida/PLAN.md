# Plan — Una entrega automática no se da por perdida ante un error pasajero (condición 181)

- Fecha: 2026-12-25 · Repo: PasanakuBackend · Predecesor: #1120 y #1143 (base `0c49d7c314`)
- Resultado observable: quien tiene que cobrar su turno lo cobra aunque un servicio haya fallado en el medio; si algo no se arregla solo, Operaciones lo ve y puede retomarlo entre dos personas, sin pagar dos veces.
- Kill-test: con el paso contestando `AP-CU28-01` una vez, la saga termina en `FALLIDA` y ningún aviso la reabre.

## Hechos
- `EntregaAutomatica` y `DesembolsoAutomatico` cierran como `FALLIDA` ante todo código que no conocen; `avisar` no reabre una `FALLIDA`.
- `AP-CU22-12` (el período no tiene obligaciones) también la cierra, aunque las obligaciones se generen un minuto después.
- 401, 403 y 429 de `aportes`, `grupos` e `identidad` no la cierran: los adaptadores los leen como «no contestó». Pero se reintenta cada 5 minutos para siempre y sin alarma.
- Un error inesperado no toca la saga: el barrido la vuelve a tomar en cada vuelta, siempre primera. Con 50 así, las demás no avanzan.
- La orden usa la clave `desembolso-auto-<período>` y hay una sola orden viva por entrega: repetir el paso no paga dos veces.

## Alcance
- IN: clasificación de fallas, espera creciente, medida para la alarma, retomar una `FALLIDA`.
- OUT: reemitir tras un rechazo definitivo del banco (decisión pendiente); la regla de alarma en Grafana (E6).
- Ambigüedades: «tope» se toma como tope de la espera (1 hora) y de los intentos en silencio (6, unas dos horas); después sigue probando cada hora, a la vista. A confirmar con la orquestadora.

## H1 — Un error pasajero no cierra la entrega (sin contrato)
**CA:** Dado un período recaudado, cuando un paso falla por algo que no es un rechazo definitivo, entonces se reintenta solo y se paga una vez.
**DoD:** suite de `entregas` en verde. **Estado:** HECHO

### H1.S1 — Reintento
**CA:** ídem hito. **DoD:** ídem. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Lista cerrada de rechazos definitivos | Solo «período o turno de otro grupo» y «el monto ya está autorizado» cierran `FALLIDA`; cualquier otro código reintenta | `EntregaAutomaticaTest` | HECHO |
| H1.S1.M2 | Espera creciente con tope, guardada en la saga | 5, 10, 20, 40 min y después 1 h; el barrido no la toma antes | `EsperaCrecienteTest`, `CU133ReintentoDeLaEntregaTest` | HECHO |
| H1.S1.M3 | Al sexto intento queda a la vista | cuenta en `aportaya.entregas.periodos_atascados` y sigue probando | ídem | HECHO |
| H1.S1.M4 | Un error inesperado cuenta como intento y no tapa a las demás | la saga rota espera su turno | ídem | HECHO |
| H1.S1.M5 | «Identidad no contestó» no se confunde con «tiene una medida» | la primera cuenta como intento; la segunda espera sin alarma | `MedidaDeCuentaPorHttpTest` | HECHO |
| H1.S1.M6 | Repetir no paga dos veces | con la orden emitida y el cierre perdido, el reintento deja una sola orden | `CU133ReintentoDeLaEntregaTest` | HECHO |

## H2 — Una `FALLIDA` se retoma entre dos personas (contrato 6.2.0)
**CA:** Dada una entrega `FALLIDA`, cuando una persona de Tesorería lo pide y otra de Riesgos lo confirma, entonces se vuelve a intentar y se paga una vez.
**DoD:** suite, matriz negativa y contrato. **Estado:** HECHO

### H2.S1 — Rutas
**CA:** ídem hito. **DoD:** ídem. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Listar las que fallaron o están atascadas, con su motivo | sin datos personales; paginado | prueba web | HECHO |
| H2.S1.M2 | Pedir y confirmar, con dos personas distintas | la misma persona recibe 403; dos confirmaciones a la vez, una sola vale | prueba con base real | HECHO |
| H2.S1.M3 | Retomar no paga dos veces | con una orden ya emitida, o viva por otro camino, no sale otra | prueba con base real | HECHO |
| H2.S1.M6 | El historial de la retoma no se pierde (R1, P2) | un aviso posterior conserva `retomas`; cada acto queda en `comun.bitacora_evento`, en la misma transacción | `CU133RetomarEntregaFallidaTest` | HECHO |
| H2.S1.M5 | Una entrega que una persona anuló no se reintenta (R1, P3) | `ANULADA`, `RECHAZADA_POR_BENEFICIARIO` y `REVERSADA` cierran `FALLIDA` | `CU133ReintentoDeLaEntregaTest` | HECHO |
| H2.S1.M4 | Sin permiso, 403; sin sesión, 401 | matriz negativa de las tres rutas | prueba web | HECHO |

## H3 — Tesorería y Riesgos lo hacen desde el backoffice
**CA:** Dada una entrega detenida, cuando la persona entra a «Entregas», entonces ve cuál es, por qué, y pide o confirma según su permiso.
**DoD:** pruebas de pantalla, accesibilidad y capturas miradas. **Estado:** HECHO

### H3.S1 — «Entregas detenidas»
**CA:** ídem hito. **DoD:** ídem. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Lista con sus estados | cargando, con datos, vacía, error y sin permiso | `entregas-detenidas.spec.ts` | HECHO |
| H3.S1.M2 | Pedir con motivo y confirmar | cada botón solo con su permiso; sin doble envío; el motivo no se pierde ante un error | ídem | HECHO |
| H3.S1.M3 | Mirada en tres anchos y dos temas | sin desbordes, con teclado y foco | capturas y `test:a11y` | HECHO |

## H4 — Pedidos posteriores de la orquestadora (2026-12-25)
**CA:** Dado un ambiente con entregas detenidas, cuando Operaciones lo revisa, entonces sabe cuántas hay; y quien cobra sabe que su turno está en proceso.
**DoD:** los de cada microtarea. **Estado:** HECHO

### H4.S1 — Contarlas y decirlo
**CA:** ídem hito. **DoD:** ídem. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Consulta de solo lectura para contarlas en TEST antes de prender lo automático | una fila por situación; un rol sin permiso falla en vez de decir cero | `despliegue/diagnosticos/entregas_automaticas_detenidas.sql` sobre datos sintéticos | HECHO |
| H4.S1.M2 | La app dice «Tu turno está en proceso» cuando se atrasa, sin motivo interno (PRODUCCIÓN) | con la fecha programada pasada y sin acreditar, no dice «Programada» | prueba de la tarjeta y capturas | HECHO |
| H4.S1.M3 | Los textos de «Entregas detenidas» que marcó R3 (un P2 y dos P3) | la lista vacía dice qué no incluye; no culpa a aportes ni a grupos; «cerrada por una persona» cubre los tres casos | `entregas-detenidas.spec.ts` | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Un código que sí era definitivo se reintenta para siempre | ruido, no plata | espera de 1 h y alarma |
| Varios PR tocan `entregas` | conflictos al unir | base y turno de F1 |
