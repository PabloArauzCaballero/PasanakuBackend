> **AVANCE: 39 / 40 — 97,5 %.**

# Reporte — Cribado de personas contra listas (condición 125, E18)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e18-cribado-personas-20261225`
- Peldaño de evidencia: TESTED. `identidad` y `kyc` se probaron cada uno con su base y su rol, y el contrato con los pactos de los dos lados; falta correr
  los servicios reales a la vez. Las listas siguen siendo un doble declarado.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | El documento se compara por número, extensión y complemento, con una sola función | `:plataforma:comun-dominio:test --tests '*DocumentoNormalizado*'` | PASS, `evidencia/H1.S1.txt` |
| H1.S1.M2 | Cada coincidencia dice si es fuerte o a revisar | `:servicios:cumplimiento:test --tests '*CotejoDeCribados*'` | PASS, el mismo |
| H1.S1.M3 | El beneficiario final declarado se criba solo, y otra vez con cada versión de lista | `:servicios:cumplimiento:integrationTest --tests '*cribados*'` | PASS, el mismo |
| H2.S1.M2 | Una identidad aprobada deja a la persona en espera y se criba una vez, aunque el aviso se repita | `:servicios:cumplimiento:integrationTest --tests '*CribadoDePersonas*'` | PASS, `evidencia/H2.S1.txt` |
| H2.S1.M3 | Una lista nueva criba a todas de a tandas, retoma donde quedó y no repite | el mismo | PASS, el mismo |
| H2.S1.M4 | Alarma ALR-08: suena, no se repite y se resuelve | `ensayo_alarmas.sh` | PASS, el mismo |
| H2.S1.M7 | Sin documento comparable queda dicho en el cribado y no cuenta como limpia | `integrationTest --tests '*CribadoDePersonas*'` | PASS, el mismo |
| H2.S1.M1 | `identidad` contesta nombre y nacimiento por páginas, solo a cumplimiento y con rastro por persona; sin cuentas de servicio | `:servicios:identidad:{webTest,integrationTest} --tests '*PersonasParaCribado*'` | PASS, `evidencia/H2.S1.M1-M5-M6-M8.txt` |
| H2.S1.M5 | Al cargar el documento quedan sus dos huellas con el identificador de la clave, y nunca el número | `:servicios:kyc:integrationTest --tests '*HuellasDelDocumento*'` | PASS, el mismo |
| H2.S1.M6 | `kyc` dice quién tiene un documento de las listas y quién no se puede comparar: solo identificadores, con tope y rastro; sin clave contesta 503 | `*DocumentosDeListasPacto*` (kyc), `*FuentesDelCribadoPacto*` (cumplimiento) | PASS, el mismo |
| H2.S1.M8 | El aviso de `kyc` dice cuándo fue la primera aprobación de esa persona | `*VerificacionResueltaPacto*` (kyc), `*PrimerRecorrido*` (cumplimiento) | PASS, el mismo |
| H3.S1.M4 | Una persona descarta y otra distinta devuelve las salidas; confirmada, se abre un caso y nadie la libera | `:servicios:cumplimiento:integrationTest --tests '*FrenoDeSalidas*'` | PASS, `evidencia/H3.S1.txt` |
| H3.S1.M1 | El aviso sale de `cumplimiento` y lo aplica `nucleo-financiero`, una vez y en orden; no lleva motivo | `contractTest` de los dos lados; `CU11SalidasDePersonaKafkaTest` | PASS, `evidencia/H3.S1.M2.txt` |
| H3.S1.M2 | De esa billetera no sale dinero por ningún camino, lo que entra entra, y el rechazo es el de una cuenta que no opera | `:servicios:nucleo-financiero:integrationTest --tests '*SalidasFrenadas*'` | PASS, el mismo |
| H3.S1.M3 | El pozo que le toca espera, como con cualquier retención, y sale una sola orden por el neto cuando se levanta; la que ya salió no se toca | `:servicios:entregas:integrationTest --tests '*TurnoRetenido*'` | PASS, el mismo |
| H3.S1.M5 | Un turno que espera se ve igual sin cuenta de cobro, sin proveedor, con una medida o sin salidas; la app avisa por la fecha, sin la causa | `*ReservaDelCribado*`, `mi_turno_llego_test.dart`, capturas miradas | PASS, `evidencia/H3.S1.M5.txt` |
| H3.S1.M6 | De la identidad aprobada al aviso que leen los otros servicios, con el servicio entero, su rol de base y Kafka reales. Identidad, kyc y listas son dobles | `:servicios:cumplimiento:integrationTest --tests '*CribadoDePuntaAPunta*'`, diez veces seguidas | PASS, `evidencia/H3.S1.M6.txt` |
| H3.S1.M7 | Una coincidencia ya descartada no frena otra vez si nada cambió; si cambia la lista, la persona, su riesgo o pasan doce meses, se revisa. La base también lo comprueba (R-UIF-23) | `:servicios:cumplimiento:integrationTest --tests '*DecisionAnterior*'` | PASS, `evidencia/H3.S1.M7.txt` |
| H3.S1.M8 | Quien cuenta plazos recibe si el de una persona está detenido, sin causa, y lo recibe otra vez cada día | `:servicios:nucleo-financiero:integrationTest --tests '*PlazosDePersonas*'` | PASS, el mismo |
| H3.S1.M9 | `inversiones` rechaza la orden en firme y no lo cuenta como caída del libro | `:servicios:inversiones:{integrationTest,contractTest}` | PASS, el mismo |
| H3.S2.M1 | Otras áreas no pueden leer la causa: motivo único, bitácora sin detalle y tablas solo del sistema | `:servicios:auditoria:integrationTest`, `*SalidasFrenadas*`, `*TurnoRetenido*` | PASS, `evidencia/H4.S1.M2.txt` |
| H3.S2.M2 | Nadie ve, resuelve ni libera lo suyo, y se le contesta que no existe | `*FrenoDeSalidas*`, `*CU06FrenoRechazos*` | PASS, el mismo |
| H4.S1.M2 | Lo que nace después del reporte de su mes se cuenta, se lista y hace sonar `ALR-40`; el reporte no cambia (R-UIF-24) | `*FueraDeReporte*`, `ensayo_alarmas.sh`, visual | PASS, el mismo |
| H3.S2.M4 | Nace apagado; encendido sin listas, identidad o kyc el servicio no arranca y dice cuál falta; apagado donde es exigido suena `ALR-42` | `*GuardiaDelControlDePersonas*`, `ensayo_alarmas.sh` | PASS, `evidencia/H3.S2.M4-M5-M9.txt` |
| H3.S2.M5 | A quien ya operaba solo se lo cuenta; dos personas deciden aplicarlo y frena de a tandas; una aprobación anterior no frena (R-UIF-25) | `*PrimerRecorrido*`, `*ControlDePersonasWeb*` | PASS, el mismo |
| H3.S2.M9 | Las altas y el recorrido de la lista, a la vez y sobre las mismas personas, no se traban | `*PrimerRecorrido*` (concurrencia) | PASS, el mismo |
| H3.S2.M3 | Quien comparte grupo o negocio con la persona no ve, no resuelve ni libera; lo impide la base (R-UIF-26) | `*CasoPropio*`, `*CU06FrenoRechazos*` | PASS, `evidencia/H3.S2.M3-M11.txt` |
| H3.S2.M11 | Lo suyo no deja hueco: conteos, listados y casos son los mismos que antes de que existiera; el caso queda a nombre de otra persona | `*CasoPropio*` | PASS, el mismo |
| H3.S2.M6 | La espera por una fuente caída se ve con su antigüedad y suena `ALR-08`; la persona sabe antes de cargar que hoy no puede sacar, sin la causa | `*SalidasFrenadas*`, `test_front.sh` de la app, capturas miradas | PASS, `evidencia/H3.S2.M6-M7-M8.txt` |
| H3.S2.M7 | Una inversión ya apartada se completa una vez, la nueva se rechaza y lo rescatado entra | `*InversionConSalidasFrenadas*` | PASS, el mismo |
| H3.S2.M8 | La app trata `AP-CU11-22` y `AP-CU13-20` como definitivos y no pide reintentar | `test_front.sh` (2067 pruebas) | PASS, el mismo |
| H4.S1.M3 | Ver y resolver piden su permiso, el cargo solo no alcanza, y la base exige que firme quien está en sesión | `*CU06Freno*`, `webTest` | PASS, `evidencia/H4.S1.M3.txt` |
| H4.S1.M1 | Cumplimiento ve las coincidencias, con quién y en qué coinciden, decide con su porqué, y otra persona devuelve las salidas; desde ahí también se aplica el control | `cribados.spec.ts`, a11y, visual, `*BandejaDeCribados*`, `*CribadosDePersonasWeb*` | PASS, `evidencia/H4.S1.M1.txt` |
| H3.S2.M12 | Subir de nivel a quien está en revisión espera, y quien opera no ve por qué | `*CU02EnRevision*` | PASS, `evidencia/H3.S2.M12-M14.txt` |
| H3.S2.M13 | Quien ya operaba y renueva su identidad se cuenta y no se frena | `*PrimerRecorrido*` | PASS, el mismo |
| H3.S2.M14 | Descartar mientras se aplica el control no deja un freno suelto | `*PrimerRecorrido*` | PASS, el mismo |
| H3.S2.M10 | Otro servicio también puede detener las salidas: sale recién cuando ninguno lo impide y el rechazo es el mismo | `*Salidas*`, `*Plazos*`, `*TurnoRetenido*`, `contractTest`, Kafka real con los dos avisos | PASS, `evidencia/H3.S2.M10.txt` |
| H3.S2.M16 | Con el control apagado se anota a quien se aprueba, sin frenarlo; y no se puede encender si `kyc` no informa la primera aprobación | `*GuardiaDelControl*`, `*PrimerRecorrido*` | PASS, `evidencia/H3.S2.M16-M17.txt` |
| H3.S2.M17 | ALR-07, 08, 40 y 42 van a la Oficialía de Cumplimiento y escalan a su Jefatura, a nadie más | `*AlarmasContrato*`, `ensayo_alarmas.sh` | PASS, el mismo |

Además, sobre el trabajo anterior: una prueba de que una operación confirmada tarde hace registrar la posterior ya medida.

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H3.S2.M15 | TODO | Que `identidad` emita su aviso (E17, rama -h9) y la prueba de R4 |
| Fuente de las listas | DECISION_REQUIRED | Cumplimiento, por la orquestadora |

## Evidencia
- `evidencia/H1.S1.txt`
- `evidencia/H2.S1.txt`
- `evidencia/H3.S1.txt`
- `evidencia/H3.S1.M2.txt`
- `evidencia/H3.S1.M5.txt`
- `evidencia/H3.S1.M6.txt`
- `evidencia/H3.S1.M7.txt`
- `evidencia/H4.S1.M2.txt`
- `evidencia/H3.S2.M4-M5-M9.txt`
- `evidencia/H3.S2.M3-M11.txt`
- `evidencia/H3.S2.M6-M7-M8.txt`
- `evidencia/H3.S2.M16-M17.txt`
- `evidencia/H2.S1.M1-M5-M6-M8.txt`
- `evidencia/H4.S1.M3.txt`
- `evidencia/H4.S1.M1.txt`
- `evidencia/H3.S2.M12-M14.txt`
- `evidencia/H3.S2.M10.txt`
- Artifact de capturas: pendiente de publicar con el PR (30 capturas del control de operaciones, miradas por muestra).

## No cubierto
- El cribado de personas contra los procesos reales de `identidad` y `kyc` a la vez, con la cuenta de servicio y Kafka reales: cada lado se probó contra el pacto.
- Los dos servicios reales a la vez: cada uno se probó con Kafka real contra el mismo pacto, por separado.
- Las pantallas.
- El plazo detenido en `garantia` y `aportes`: acá está solo el lado que avisa; lo que hace quien escucha es de E4.
- La carrera se probó con una transferencia y con el despacho de un retiro; los demás caminos toman el mismo candado, sin prueba propia de carrera.
- Las listas son un doble declarado, con datos sintéticos.

## Desvíos del plan
- La comparación del documento se hace en `kyc` y no en cumplimiento (D6): se sumaron tres microtareas.
- La normalización se mudó a `plataforma:comun-dominio`, porque la usan dos servicios.

- H2.S1.M5: el criterio decía que sin clave no se arranca. Se cambió: vacía arranca y avisa, porque con el control apagado esa clave no puede tirar abajo el
  ingreso ni el alta. Con el control encendido y sin ella, `kyc` contesta 503 y nadie queda por limpio.
- Integración con `dev` del 2026-12-25: el rechazo de una cuota queda con un solo motivo (`DEBITO_NO_APLICADO`), también cuando la billetera no opera. Una cuota ya
  rechazada no se debita aunque se levante el freno y el aviso se repita, con su prueba.
- En `CotejoDeCribados` el mismo número con otro complemento pasa a «a revisar»; antes no coincidía.
- Se sumó H3.S1.M9: `inversiones` leía este rechazo como caída del libro y habría abierto su cortacircuitos.
- `AP-CU11-22` queda fuera de la tabla de CU-11 hasta que se integre el código 21, que viene por otra rama.

- La prueba de punta a punta destapó un defecto propio, ya corregido con su prueba: si el recorrido de una lista alcanzaba a una
  persona antes que el aviso de su alta, el control de alta no regía.

## Dinero (regla 91)
- El freno no mueve saldo ni genera asientos: las pruebas comparan el saldo del libro antes y después.
- La cuota rechazada se compensa por el camino que ya existía (`aporte_no_aplicado`); no hay contra-asiento porque no hubo asiento.
- Idempotencia: el mismo aviso dos veces se aplica una; el mismo pago repetido con su clave devuelve el comprobante original.
- Redondeo: no aplica, no se calcula ningún importe.

## Riesgos residuales
- El publicador común de la bandeja de salida toma cada tanda sin orden: dos avisos seguidos de una misma persona pueden salir al
  revés. Los oyentes de este trabajo ordenan por la hora de la decisión. No se tocó: es de la plataforma y quedó informado.
- Un documento cargado antes de esta versión no tiene huella y el número no se guarda: esa persona queda «sin comparar» hasta que lo vuelva a cargar. Se la cuenta aparte, nunca por limpia.
- `kyc` se despliega antes que `identidad`: el alta manda campos que un `kyc` anterior rechaza (solo con la clave puesta).
- Una aprobación sin fecha de resolución no cuenta como primera aprobación: esa persona se trataría como un alta.
- Si dos oficiales comparan los conteos del control, la diferencia les dice que hay un caso de alguien cercano a uno de los dos, sin decir quién ni qué. Queda declarado.
- Mientras `identidad` no emita su aviso, el único que apaga las salidas es este control: es condición para encenderlo, igual que el visto de Legal sobre el aviso antes de cargar.
- `CRIBADO_HUELLA_CLAVE` hay que cargarla en cada ambiente. Sin ella el servicio anda y todo se revisa de nuevo.
- Mientras el aviso viaja, una salida ya pedida puede completarse. Si el aviso no llega a publicarse suena la alarma de
  `outbox` detenido, y si no se puede aplicar queda en la cola de fallos.
- El umbral de parecido de nombres (0,9) es una propuesta: lo fija Cumplimiento.

- Para que alguien vea el caso cuando el observado es el Oficial hace falta otra persona con el permiso: hoy es organización, no
  código. Los permisos propios (H4.S1.M3) se lo dan a dos cargos.

- El grupo hoy no tiene ninguna pantalla que muestre si el pago de un turno salió: ve lo mismo en todos los casos porque no ve nada.
  Si se agrega una, tiene que usar el mismo texto para cualquier causa.

## Decisiones y ambigüedades
- Completar la inversión ya apartada (D24). A confirmar con Cumplimiento.
- Qué es compartir grupo o negocio (D23). A confirmar con Cumplimiento.
- Reportes generados antes del control de registros fuera de reporte: decide la fecha. Antes de activarlo hay que contar cuántos hay.
- A Cumplimiento: si un reporte rechazado u observado sigue contando sus registros como informados.
- Si falta la extensión de un lado, la coincidencia queda a revisar. A confirmar con Cumplimiento.
- Las decisiones provisorias D1 a D3 las lleva la orquestadora a Cumplimiento.
