# Plan — Cribado de personas contra listas (condición 125, E18)

- Fecha: 2026-12-25 · Repo: PasanakuBackend · Rama: `claude/e18-cribado-personas-20261225` · Predecesor: `2026-12-25-e18-uif-eventos`
- Resultado observable: Cumplimiento ve y resuelve las coincidencias de una persona, en el alta y al cambiar una lista. Mientras
  corresponde, la persona no puede sacar dinero y no se le dice el motivo.
- Kill-test: `CribadoDePuntaAPunta` (H3.S1.M6) en rojo.

## Alcance
- IN: normalización única del documento para personas, negocios y beneficiario final; fuerza de la coincidencia; cribado en el alta
  y ante una versión nueva de lista; freno de salidas; resolución por dos personas; alarma; control de registros posteriores al reporte de su mes.
- OUT: el contenido real de las listas y su fuente; la condición 92; la 102.

## Hechos
- `cribado_contraparte` ya admite `PERSONA_NATURAL` y `usuario_id`. Se reutiliza.
- `NombreNormalizado` y `Cotejo` comparan nombres y NIT en memoria, sin guardarlos.
- `FuenteDeListas` es un doble declarado; sin configurar falla cerrado.
- `CU03DeclararPep.alConfirmarseCoincidencia` abre el caso de investigación. Se reutiliza.
- El nombre y la fecha de nacimiento viven en `identidad`; del documento, `kyc` guarda una huella. Cumplimiento no guarda ninguno.
- `entregas` ya sabe retener un desembolso y preguntar antes de pagar (`MedidaDeCuenta`): se sigue ese patrón.

## Decisiones
| # | Decisión | Quién |
|---|---|---|
| D1 | En el alta, una coincidencia pendiente no habilita la cuenta | Orquestadora, provisoria |
| D2 | Con la cuenta abierta, el efecto y la urgencia dependen de la fuerza de la coincidencia | Orquestadora, provisoria |
| D3 | Los turnos que le toquen quedan retenidos y visibles para la operación | Orquestadora, provisoria |
| D4 | Confirma o descarta una persona de Cumplimiento; libera otra distinta | Orquestadora |
| D5 | Mismo número con otra extensión o complemento: a revisar, nunca se descarta sola | Orquestadora |
| D6 | El documento no sale de `kyc`: cumplimiento le manda los números de la lista, en tandas con tope, y `kyc` contesta ids de persona y si coincide el número o también la extensión. Con rastro | Orquestadora, a propuesta de E18 |
| D7 | Lo pendiente se calcula (quién no tiene cribado con la versión vigente), no se anota: el mismo recorrido sirve para lo recién declarado y para una lista nueva | E18 |

| D8 | `kyc` guarda dos huellas con clave (HMAC, clave fuera de la base, con su identificador): número solo y número con extensión. La huella anterior no cambia | Orquestadora |
| D9 | Sin huella nueva la persona queda «documento sin comparar», contada en pantalla; nunca limpia. `kyc` caído deja el control pendiente | Orquestadora |
| D11 | Hay un freno por control. Las salidas vuelven cuando no queda ninguno, y el aviso sale solo cuando eso cambia | E18 |
| D12 | Permisos propios `CRIBADO_VER` y `CRIBADO_RESOLVER` (con segundo factor y motivo), con los códigos de E13, en lugar del cargo. La base comprueba además que `liberado_por` sea quien está en sesión | E13 y E18 |
| D13 | Una decisión de descarte vale para el mismo registro de lista sin cambios y los mismos datos de la persona. Vence a los 12 meses o si sube su nivel de riesgo, y se anota cada vez que se aplica. Una confirmada nunca se libera sola | Orquestadora, provisoria |
| D14 | La cuota del grupo también se frena y su plazo se detiene; de `aportes` y `garantia` se ocupa E4 con un evento neutro (condición 142) | Orquestadora |
| D15 | Lo que ya está en el proveedor y las compras ya confirmadas se completan: son compromisos anteriores. Un retiro autorizado que no salió espera con su importe apartado | E18 |
| D17 | En `entregas` la espera usa el estado, el código y el texto de la retención que ya existía: quien opera ve la entrega retenida y no la causa | E18 |
| D18 | Para saber si coincide lo mismo se guarda un resumen con clave (`R-UIF-23`), no nombres ni documentos. Sin la clave, todo se revisa de nuevo. Quien vuelve a verificar su identidad se revisa siempre | E18 |
| D19 | El control de alta rige hasta el primer cribado hecho por una identidad aprobada, aunque un recorrido la haya alcanzado antes. Quien ya operaba al encender el control no pasa por él: lo dice la primera aprobación, que informa `kyc` (corregido por R1) | E18 |
| D22 | Las aprobaciones anteriores a encender el control no frenan a nadie: a esas personas las alcanza el recorrido, que empieza solo contando. Pasar a aplicar no vuelve atrás; lo proponen y aprueban dos personas (R-UIF-25) | E18 |
| D23 | «Comparte grupo» es estar o haber estado en uno; postularse o estar invitado no cuenta, para que nadie pueda apartar a un oficial creando el vínculo. «Comparte negocio» es representarlo o haberlo representado | E18, a confirmar con Cumplimiento |
| D24 | Una inversión con el importe ya apartado se completa, como una compra confirmada: va a la custodia propia y el rescate vuelve a la misma billetera. Una nueva se rechaza | E18, a confirmar con Cumplimiento |
| D25 | Antes de cargar, la app dice si hoy no puede salir dinero de esa billetera. Es el mismo aviso para cualquier causa, y solo lo ve quien cotiza una recarga propia | E18, a revisar por R4 |
| D26 | Un depósito que no salió en su fecha se le dice a la persona mirando solo la fecha, con un texto único para cualquier causa. A quien opera, «lo está revisando el equipo correspondiente», también cuando es una medida de CU-134 | E18, por lo que pidió la orquestadora |
| D27 | «En revisión» para CU-02 es tener un caso abierto o las salidas detenidas. El pedido queda `PENDIENTE_2DA`, el mismo estado que un PEP, y la segunda revisión responde AP-CU02-07 hasta que termine | Orquestadora y E18 |
| D28 | Cada servicio que decide manda su propio total, y se compara solo con lo suyo: los relojes de dos servicios no se comparan. La hora que ven quienes cuentan plazos la pone `nucleo-financiero` y siempre crece | E17 y E18 |
| D20 | No entra a `dev` sin las rutas de identidad y kyc. En producción no se enciende sin una causa común funcionando ni sin el plazo detenido (condición 142) | Orquestadora |
| D21 | A quien está cribado se le contesta que ese cribado no existe: decirle que no puede ya le avisa | E18 |
| D16 | El plazo detenido se repite a diario, también el reanudado reciente, con el mismo `decididoEn`. La hora de cada decisión es siempre posterior a la anterior de esa persona, aunque los relojes difieran | E4 y E18 |
| D10 | Nombre y nacimiento se leen de `identidad` por páginas, con identidad de servicio y rastro por persona; no se guardan | E18 |

## Ambigüedades
| # | Pregunta | Supuesto | A quién |
|---|---|---|---|
| A1 | Qué listas y de qué fuente | Listas simuladas en TEST; producción falla cerrado | Cumplimiento, por la orquestadora |
| A2 | Umbral de parecido de nombres | El configurado, 0,9, propuesto | Cumplimiento |
| A3 | Si falta un dato para comparar (sin extensión) | Cuenta como «a revisar» | Cumplimiento |

## H1 — La misma comparación para personas, negocios y beneficiario final
**CA:** dado el mismo documento escrito de formas distintas, cuando se compara, entonces coincide; y con otra extensión o complemento queda a revisar.
**DoD:** `./gradlew :servicios:cumplimiento:test --tests '*cribados*'` → verde
**Estado:** HECHO

### H1.S1 — Dominio
**CA:** una sola función normaliza; la fuerza sale de documento, nombre y fecha. **DoD:** pruebas unitarias. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Documento normalizado | Espacios, signos, extensión y complemento no cambian el número | `:plataforma:comun-dominio:test --tests '*DocumentoNormalizado*'` → verde | HECHO |
| H1.S1.M2 | Fuerza de la coincidencia | Tabla de casos fuerte, a revisar y ninguna | `:servicios:cumplimiento:test --tests '*CotejoDeCribados*'` → verde | HECHO |
| H1.S1.M3 | Negocios y beneficiario final usan la misma función | CU-143 compara el NIT normalizado; el beneficiario final declarado se criba solo, y otra vez con cada versión de lista | `:servicios:cumplimiento:integrationTest --tests '*cribados*'` → verde | HECHO |

## H2 — Cribar en el alta y al cambiar una lista
**CA:** dada un alta limpia, cuando se publica una lista con esa persona, entonces Cumplimiento la ve pendiente sin que nadie lo pida.
**DoD:** integración de `cumplimiento`, `kyc` e `identidad` y Kafka real → verde
**Estado:** TODO

### H2.S1 — Datos y disparo
**CA:** cada persona tiene su cribado por versión de lista, una sola vez. **DoD:** pruebas de integración. **Estado:** TODO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Lectura de nombre y nacimiento en `identidad` | Solo cumplimiento, por páginas y con rastro; otros roles 403 | `:servicios:identidad:webTest` e `integrationTest` del caso → verde |HECHO |
| H2.S1.M5 | Huellas del documento en `kyc` | Al capturar quedan las dos, con el id de la clave; con una clave corta o sin la variable no arranca; con la variable vacía arranca, lo avisa y ese documento queda sin comparar (cambiado: el control está apagado y no puede tirar abajo el ingreso ni el alta) | `:servicios:kyc:integrationTest --tests '*HuellasDelDocumento*'` → verde |HECHO |
| H2.S1.M6 | Consulta de coincidencias en `kyc` | Tope por tanda, rastro, solo ids; otros roles 403 | `:servicios:kyc:webTest` y pacto de los dos lados → verde |HECHO |
| H2.S1.M7 | «Documento sin comparar» | Sin huella nueva la persona se cuenta aparte y no queda limpia | `:servicios:cumplimiento:integrationTest --tests '*CribadoDePersonas*'` → verde | HECHO |
| H2.S1.M2 | Cribado al verificarse la identidad | Oyente idempotente; listas caídas: no se habilita y se reintenta | `integrationTest --tests '*CribadoDePersonas*'` → verde | HECHO |
| H2.S1.M3 | Recorrido por versión nueva | En lotes, retoma donde quedó, no repite | `integrationTest --tests '*CribadoDePersonas*'` → verde | HECHO |
| H2.S1.M4 | Alarma si queda a medias | Suena, no se repite, se resuelve; solo cuenta | `ensayo_alarmas.sh` → PASS | HECHO |

## H3 — Frenar las salidas sin decir el motivo
**CA:** dada una coincidencia fuerte, cuando la persona retira, transfiere o cobra un turno, entonces el dinero no sale y la respuesta no lo delata.
**DoD:** integración de `nucleo-financiero` y `entregas` → verde, con dinero (regla 91.6)
**Estado:** TODO

### H3.S1 — Freno, resolución y liberación
**CA:** el freno y su liberación llegan una vez, aunque se repitan o se crucen. **DoD:** pruebas de integración. **Estado:** TODO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Evento del freno | Solo identificador y si frena o libera; nada del motivo | `contractTest` de los dos lados → verde | HECHO |
| H3.S1.M2 | Salidas frenadas en `nucleo-financiero` | Retiro, transferencia, pago, compra, inversión y cuota no salen; el texto y el código son los comunes; lo que entra, entra | `integrationTest --tests '*SalidasFrenadas*'` → verde | HECHO |
| H3.S1.M9 | Inversiones ante una billetera que no opera | La orden termina rechazada, no se reintenta y no cuenta como caída del libro | `:servicios:inversiones:{integrationTest,contractTest}` → verde | HECHO |
| H3.S1.M3 | Turno retenido en `entregas` | Queda retenido y visible; al liberar, sale una vez | `integrationTest --tests '*TurnoRetenido*'` → verde | HECHO |
| H3.S1.M4 | Dos personas | Quien descartó no puede liberar; la base también lo comprueba (R-UIF-22) | `:servicios:cumplimiento:integrationTest --tests '*FrenoDeSalidas*'` → verde | HECHO |
| H3.S1.M5 | Reserva | Ninguna respuesta, aviso ni pantalla de la persona lo dice | `integrationTest --tests '*ReservaDelCribado*'` → verde | HECHO |
| H3.S1.M6 | De punta a punta | El kill-test, con Kafka real | `integrationTest --tests '*CribadoDePuntaAPunta*'` → verde | HECHO |
| H3.S1.M7 | Decisión anterior que sigue valiendo | Misma coincidencia y mismos datos: no frena y queda anotado; si cambia algo, vence o sube el riesgo, se revisa | `:servicios:cumplimiento:integrationTest --tests '*DecisionAnterior*'` → verde | HECHO |
| H3.S1.M8 | Evento neutro del plazo | Sale al frenar y al liberar, sin causa; se repite a diario con la misma hora de decisión | `:servicios:nucleo-financiero:integrationTest --tests '*PlazosDePersonas*'` → verde | HECHO |

### H3.S2 — Primera vuelta de revisión (R1, R4 y la orquestadora)
**CA:** nada delata la causa, nadie decide sobre lo suyo y el control no frena a quien no corresponde. **DoD:** pruebas de cada fila.
**Estado:** EN CURSO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H3.S2.M1 | Lo que otras áreas pueden leer | Un solo motivo al compensar la cuota; la bitácora sin quién, sobre qué ni por qué, para nadie (el detalle vive en cumplimiento); las dos tablas, solo el sistema | `:servicios:auditoria:integrationTest --tests '*CUBitacora*'` y `*SalidasFrenadas*` → verde | HECHO |
| H3.S2.M2 | Lo propio | Quien está cribado no lo ve, no lo resuelve ni lo libera, y no se le dice que existe; la base también lo impide | `:servicios:cumplimiento:integrationTest --tests '*Freno*'` → verde | HECHO |
| H3.S2.M3 | Quien comparte grupo o negocio | Tampoco ve, resuelve ni libera; lo impide la base | `integrationTest --tests '*CasoPropio*'` → verde | HECHO |
| H3.S2.M4 | Interruptor | Nace apagado; no enciende sin listas, identidad y kyc, y dice cuál falta; apagado en producción, alarma visible | pruebas de las dos posiciones y `ensayo_alarmas.sh` → verde | HECHO |
| H3.S2.M5 | Quien ya opera | El primer recorrido solo cuenta; se aplica por tandas con el visto de dos personas; una aprobación anterior no frena | `integrationTest --tests '*PrimerRecorrido*'` → verde | HECHO |
| H3.S2.M6 | Espera por una fuente caída | Antigüedad visible para Cumplimiento y alarma; la persona nueva lo sabe antes de cargar dinero, sin motivo | pruebas del módulo → verde | HECHO |
| H3.S2.M7 | Inversión con el importe ya apartado | Decidido, escrito y probado | `integrationTest --tests '*SalidasFrenadas*'` → verde | HECHO |
| H3.S2.M8 | La app conoce los rechazos nuevos | AP-CU11-22 y AP-CU13-20 son definitivos y no piden reintentar | pruebas de `apps/movil` → verde | HECHO |
| H3.S2.M9 | Candados en un solo orden | Dos corridas a la vez no se traban | `integrationTest --tests '*CribadoDePersonas*'` → verde | HECHO |
| H3.S2.M11 | Un caso propio no deja hueco | Los conteos y la numeración que ve esa persona no delatan que falta uno; el caso queda asignado a otra y visible para el Oficial, y si es el Oficial, para su reemplazo o Dirección | prueba del listado con y sin caso propio → verde | HECHO |
| H3.S2.M10 | Causa común, lado que consume | `nucleo-financiero` y `entregas` suman el origen `identidad`: puede si ninguno lo impide, con el mismo rechazo; el plazo avisa solo si cambia el total | `integrationTest --tests '*Salidas*' --tests '*Plazos*' --tests '*TurnoRetenido*'` y `contractTest` → verde | HECHO |
| H3.S2.M15 | Causa común, de punta a punta | La medida de CU-134 y la 107 salen de `identidad` por ese aviso; ni el perfil ni los tiempos las distinguen | prueba de R4 sobre las tres causas, con lo de E17 (-h9) | TODO |
| H3.S2.M16 | Nadie que ya opera se toma por un alta al encender | Con el control apagado se anota igual a quien se aprueba, sin frenarlo; y no se puede encender si `kyc` no informa la primera aprobación | `:servicios:cumplimiento:{test,integrationTest} --tests '*GuardiaDelControl*' '*PrimerRecorrido*'` → verde | HECHO |
| H3.S2.M17 | Las alarmas de Cumplimiento son reservadas | ALR-07, 08, 40 y 42 van a la Oficialía y escalan a la Jefatura de cumplimiento, a nadie más | `*AlarmasContrato*` y `ensayo_alarmas.sh` → verde | HECHO |
| H3.S2.M12 | Subir de nivel a quien está en revisión (CU-02) | Quien opera recibe lo mismo que con cualquier diligencia que espera; el pedido queda guardado y no se completa | `:servicios:cumplimiento:integrationTest --tests '*CU02EnRevision*'` → verde | HECHO |
| H3.S2.M13 | Renovación de quien ya operaba (P2 de R1) | Se criba y se cuenta; no la frena una coincidencia débil ni la espera; alguien nuevo sí | `integrationTest --tests '*PrimerRecorrido*'` → verde | HECHO |
| H3.S2.M14 | Descartar mientras se aplica (P3 de R1) | No queda frenado lo ya descartado | el mismo | HECHO |
| H2.S1.M8 | `kyc` dice cuándo fue la primera aprobación | `verificacion_resuelta` suma `primeraAprobacionEn`; pacto de los dos lados | `:servicios:kyc:contractTest` → verde |HECHO |

## H4 — Lo que ve Cumplimiento
**CA:** una persona de Cumplimiento resuelve una coincidencia desde el backoffice. **DoD:** pruebas de `apps/backoffice` y visual → verde
**Estado:** TODO

### H4.S1 — Pantallas
**CA:** estados completos y rastro de lectura. **DoD:** pruebas y capturas miradas. **Estado:** TODO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H4.S1.M3 | Permisos propios del cribado | Ver y resolver piden su permiso; con solo el cargo, 403; nadie firma por otro | `:servicios:cumplimiento:webTest` e `integrationTest --tests '*CU06Freno*'` → verde | HECHO |
| H4.S1.M1 | Resolver un cribado | Lista, detalle y decisión con fundamento | pruebas del módulo y visual → verde | HECHO |
| H4.S1.M2 | Registros posteriores al reporte de su mes (condición 148) | El control los cuenta, se listan con mes y antigüedad, suena una alarma sin importes ni nombres, y el reporte ya generado no cambia | `integrationTest --tests '*FueraDeReporte*'` y `ensayo_alarmas.sh` → verde | HECHO |

## Orden
H2.S1.M1, M5 y M6 tocan `identidad` y `kyc`: salen de la base que dé F1 después de #1080 y #1097. Mientras tanto, el lado de
`cumplimiento` avanza contra dobles de esos dos contratos (regla 65), y se verifica contra los reales después.

## Riesgos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Fuente de las listas por definir | Dato externo | Sin fuente configurada, falla cerrado |
| Muchas coincidencias para revisar | Bandeja larga | Ordenada por fuerza; el umbral lo fija Cumplimiento |
| Demora de la mensajería | Freno tardío | Confirmación antes de pagar y alarma por demora |
