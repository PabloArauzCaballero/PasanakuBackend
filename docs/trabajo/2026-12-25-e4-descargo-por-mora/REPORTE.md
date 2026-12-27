> **AVANCE: 38 / 38 — 100 %.** En rojo sobre la base 4da54a4caf: 1 prueba de `identidad` (`CU08ParesIncompatiblesTest`), ajena a este cambio.

# Reporte — Defenderse de un expediente por mora, desde la app (E4, condición 66)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e4-app-marketplace-20261225-h4`
- Anulación (H2.S2.M4, 2026-12-27, rama `claude/f1-cierre-tableros-20261227`, sin commit): peldaño `TESTED`, sin recorrido con servicios levantados. El del trabajo es el más bajo.
- Segundo factor y aviso de la cuota (H2.S2.M9 y M10, 2026-12-27, sin commit): peldaño `TESTED`, sin recorrido con servicios levantados ni capturas.
- Peldaño anterior: `VERIFIED` en el recorrido de la defensa. No es `REGRESSION_VERIFIED`: falta el CI (con iOS). R5, R3 y R4 confirmaron `7a59f0c80a`; R5 y R4 miran además lo que sumó la punta final.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 a M4 | La persona ve su caso, con motivo, monto, estado y fecha límite; llega desde «Tus grupos» y desde el estado del grupo | `flutter test test/pasanaku/expediente_test.dart` | PASS, 43 |
| H1.S2.M1 a M3 | Responde y apela; un corte no pierde lo escrito, y si vale un envío anterior se lo dice | ídem | PASS |
| H1.S3.M1 | Mirada en 360, 768 y 1280 px, claro y oscuro, y 320 px con letra al doble | `test/capturas/expediente_capturas_test.dart` | PASS, 56 capturas miradas por muestra |
| H1.S3.M2 | Solo lee lo suyo; una cuenta suspendida puede leer, responder y apelar | suites de garantia y recorrido | PASS, `evidencia/recorrido-real.txt` §3 y §5 |
| H1.S3.M3 | Recorrido con un expediente real | manual | PASS, §1 y §2 |
| H2.S1.M1 a M5 | Sin constancia del aviso no hay plazo, firmeza ni restricción | `check integrationTest contractTest` | PASS, `evidencia/suites.txt` |
| H2.S2.M1 y M2 | Los abiertos sin aviso se avisan otra vez; los vencidos se listan y una persona puede pedirlo | ídem | PASS, §4 |
| H2.S2.M3 | «Expedientes sin aviso» en el backoffice, con «Avisar de nuevo» y confirmación | `yarn workspace @aportaya/backoffice test:front`, `test:a11y`, E2E contra doble | PASS, 1828 y 107; E2E 1. Mirada en 390, 768 y 1440 px, en los dos temas |
| H2.S2.M5 | Abrir el caso en la app prueba que la persona se enteró: desde ahí corre su plazo entero | `CU25MisExpedientesTest` | PASS |
| H2.S2.M6 y M7 | La lista muestra el caso desde el primer día hábil; con dos constancias vale la fecha más tardía | suites de garantia, 518; backoffice 1832; E2E 1 | PASS |
| H2.S4.M1 a M10 y H2.S2.M8 | Con la cuenta bloqueada o suspendida el plazo se frena y sigue al volver; Cumplimiento lo ve y el caso sale de la lista; si un aviso reabre el plazo, se levanta la restricción | garantia 544; backoffice 1837, a11y 107, E2E 1; servicios reales | PASS, `evidencia/freno-del-plazo.txt` |
| H2.S4.M11 | Las pruebas con Kafka de `notificaciones` apagan los oyentes antes de limpiar; antes podían poner el CI en rojo de a ratos | carrera forzada, las dos clases juntas y la suite entera | PASS, 5 vueltas y 539 pruebas; `evidencia/limpieza-de-avisos.txt` |
| H2.S3.M1 | Tocar el aviso abre «Tus casos», probado contra un doble de la unión con #978 | `ruta_del_aviso_test.dart` y `:servicios:notificaciones:test` | PASS, 43 y suite completa; `evidencia/destino-del-aviso.txt` |

| H2.S2.M4 | «Anular» un expediente con motivo y segunda persona; cierra a favor de la persona | `:servicios:garantia:test webTest integrationTest contractTest jacocoTestCoverageVerification spotlessCheck`; backoffice `typecheck lint test:front test:a11y`; `scripts/verificar_*.py` | PASS: 185, 113 y 369; 2653 de 2656 (los 3 rojos son previos); a11y 128; los 18 verificadores en 0 |
| H2.S2.M9 | Confirmar la anulación pide segundo factor (garantia 6.0.0, identidad 2.43.0); proponer y rechazar no | `:servicios:{garantia,identidad}:test webTest contractTest integrationTest`; backoffice `typecheck lint test:front test:a11y` | PASS: garantia 185, 113, 13 y 372; identidad 373, 285, 26 y 770 de 771 (el rojo es ajeno); front 2659, a11y 129 |
| H2.S2.M10 | Proponer y confirmar dicen que anular no perdona la cuota | `pantalla-de-anulacion.spec.ts` | PASS |
| H2.S5.M1 y M2 | La persona se entera, una sola vez, de que se anuló el caso que se le había avisado | `:servicios:notificaciones:test webTest integrationTest contractTest spotlessCheck`; `scripts/regenerar.sh`; `scripts/verificar_*.py` | PASS: 243, 109, 442 y 1 pruebas, 0 fallos; cobertura y formato en verde; sin divergencia en lo generado; 17 de 18 verificadores en 0 (`verificar_frontend.py` pide `tokens.css` sin generar en esta copia; no se tocó frontend). Peldaño `TESTED` |

## A medias
Ninguna.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| ninguno | — | — |

## Evidencia
- `evidencia/recorrido-real.txt`, `evidencia/suites.txt`, `evidencia/freno-del-plazo.txt` y `evidencia/destino-del-aviso.txt`.
- Capturas: en el contenedor, sin versionar. Se publican como adjunto privado.
- Anulación: cola y detalle mirados en 390, 768 y 1440 px, claro y oscuro (muestra), y el diálogo; UI contra doble, sin errores de consola. No se publicaron.

### Anulación (R-GAR-32)
| Amenaza | Control | Prueba |
|---|---|---|
| Una sola persona anula | `AnulacionDeExpedientes` y `ck_decision_de_anulacion_dos_personas`, con triggers | `CU25AnulacionTest` |
| La persona del expediente decide sobre el suyo | Rechazo `AP-CU25-24` y trigger | ídem y prueba web |
| Dos confirmaciones a la vez | Candado por expediente y unicidad de la decisión | dos hilos: una anulación y un aviso |
| Anular después de mover dinero | `AP-CU25-23` y trigger | `CU25AnulacionTest` |

Dinero: no genera asientos ni cambia importes; el recargo impago deja de cobrarse por el aviso `atraso_desestimado`.
Cambios: tablas nuevas solo de inserción `propuesta_de_anulacion` y `decision_de_anulacion`; `garantia.yaml` 5.9.0, aditivo (`AP-CU25-22` a `27`). Orden de despliegue: esquema, `garantia`, backoffice.

### Segundo factor al confirmar (H2.S2.M9)
| Amenaza | Control | Prueba |
|---|---|---|
| Confirmar con la sesión sola | `AnulacionDeExpedientes.confirmar` exige la evidencia (`AP-CU25-28`) | `CU25AnulacionConSegundoFactorTest` |
| Reusar la firma de otro acto, persona, expediente, importe o moneda, o vencida | `SegundoFactorDeAnulacionPorJwt` | ídem |
| Repetir la firma | Repetir en el mismo expediente no hace nada más; en otro se rechaza | ídem |

- Saltos (regla 98.8): el backoffice pide la evidencia a `identidad`; `garantia` la verifica con su JWKS, sin llamarlo al confirmar. Contrato del productor: `StepUpV2ContratoConsumidoresTest`; del consumidor, contra un doble de los reclamos. Sin prueba de caída de `identidad`.
- El recurso firmado es el expediente, como en CU-162 (el reclamo): no la propuesta.
- Orden de despliegue: `identidad`, `garantia`, backoffice. Sin cambios de esquema ni variables nuevas; `aportaya.step-up.audiencia` queda fija en `application.yml`.
- Desde que sube `garantia`, un backoffice anterior no puede confirmar.
- Desvío: el plan y el reporte se actualizaron al cerrar, no antes de escribir.
- Se cambió un ejemplo de `SesionesStepUpV2WebTest`: usaba `aportaya-garantia` como audiencia fuera del contrato; ahora usa `aportaya-grupos`.
- Sin capturas de la pantalla nueva y sin E2E.

### Seguridad (regla 90.6)
| Amenaza | Control | Prueba |
|---|---|---|
| Leer o responder el caso de otra persona | Filtro por la persona de la sesión y política de fila; mismo «no existe» | `CU25MisExpedientesTest`, `MisExpedientesWebTest`, recorrido §3 |
| Castigar a quien nunca se enteró | R-GAR-21 en `Firmeza` y en `tg_restriccion_exige_firmeza` | `CU25ConstanciaDelAvisoTest` |
| Un mensaje con fecha falsa que vence el plazo en el acto | `InicioDelPlazo` y `tg_constancia_con_fecha_posible` | `CU25FechaDelAvisoTest` |
| Castigar a quien no puede entrar a su cuenta o no podía pagar | R-GAR-22: `fn_gar_frenos`, la misma en el servicio y en los triggers | `CU25CuentaBloqueadaTest`, `CU25PlazoFrenadoTest`, cruce determinista |
| Bloquearse a propósito para no ser sancionado | El bloqueo solo nace de una medida del personal; el freno se lista con motivo y cantidad, y el plazo vuelve a correr al recuperar la cuenta | `CU25PlazoFrenadoTest` |
| Restringir mientras entra un descargo a tiempo | Mismo candado, en la aplicación y en la base | `CU25DarleLaRazonTest`, cruce determinista |

### Entre servicios (regla 98.8)
Saltos: aportes → garantia → notificaciones → garantia, todos por outbox y Kafka. Con notificaciones apagado el expediente queda abierto y sin plazo hasta que vuelve. Un mensaje repetido deja una sola constancia y un solo aviso.

### Dinero (regla 91.6)
No se genera ningún asiento ni cambia ningún importe: el monto del expediente se lee y se muestra.

## Unión con E12 y E8
Las tres ramas juntas, en `evidencia/union.txt`: chocaron solo cifras y las suites pasan. El aviso ya abre «Tus casos».

## No cubierto
- Anulación: sin recorrido con servicios reales, sin Kafka ni el consumo en `aportes` corriendo (solo su prueba de pacto), sin `test:e2e` ni E2E propio versionado, sin verificación de deriva contra un entorno desplegado.
- Anulación: un expediente que no está en ninguna cola ni en «sin aviso» (avisado y esperando) no tiene camino en la pantalla salvo por su dirección.
- Aviso de anulación (H2.S5): sin recorrido con servicios reales ni Kafka (el oyente nuevo no se ejercitó de punta a punta); no nombra el grupo (el evento no lo trae; usa el código del caso) ni afirma si la cuota está pendiente (solo que anular no la cancela). Si la anulación se consumiera antes que el aviso de apertura (apertura en cola de fallos y reprocesada), no se avisa. Quien solo conoció el caso abriéndolo en la app, sin aviso, no lo recibe. Orden de despliegue: semillas y después `notificaciones`; sin la semilla el evento termina en la cola de fallos.
- Anulación: una cobertura posterior no queda impedida (hoy no está conectada); un reemplazo pendiente de CU-66 no se cancela.
- El recorrido real del freno no cubrió dos cortes seguidos ni un caso que quede firme antes de que `garantia` sepa de la suspensión.
- Si identidad tarda en avisar un bloqueo, en ese lapso una restricción puede entrar; al llegar el mensaje se levanta sola.
- Mientras la cuenta está suspendida, notificaciones todavía muestra una fecha límite que no corre: siempre a favor de la persona.
- Que el caso salga de la lista se vio por la API real, no en la pantalla.
- `aportes` real: su mensaje se publicó a mano, con la forma del pacto.
- El aviso en la bandeja de la app: hoy no se lee del servidor. Lo hizo E8 y todavía no está en ninguna rama.
- Lector de pantalla y teléfono real; solo Chromium y pruebas automáticas.
- El trabajo programado de volver a avisar se probó con el reloj acelerado, no a su hora.

## Desvíos del plan
- H2.S5 (aviso de anulación): el plan se actualizó después de escribir el código.
- Entró el servidor garantia (H2), autorizado por la orquestadora: sin él no había qué mostrar.
- El acceso solo estaba en «mi estado», que no es a donde lleva tocar un grupo. Se vio en el recorrido y se agregó en «Tus grupos».

## Riesgos residuales
- Recorrido real de los tres casos que faltaban (`evidencia/freno-recorrido-real.txt`): menos días al volver, apelación rechazada durante el freno y demora mayor a seis reintentos.
- Si el aviso de que una cuenta **volvió** cae en la cola muerta, se corrige solo con la repetición diaria de `identidad` (E17, hasta 7 días). Pasados 7 días sin que llegue ninguna, hay que reprocesar la cola.
- Si el que se pierde es el de la **suspensión**, el plazo corre hasta la repetición diaria (hasta 24 horas).
- El procedimiento de reproceso no arranca tal como está escrito (sobra `SPRING_MAIN_WEB_APPLICATION_TYPE=none`). No es de esta rama.
- `garantia` no puede restringir a nadie con los permisos de hoy: su cuenta de servicio no tiene `RECLAMO_VER` y `cumplimiento` la rechaza. Se niega, no deja pasar de más. Decisión de seguridad abierta.
- Quien está suspendido recibe «Quedó firme» al rechazarse su apelación, aunque la decisión rige recién cuando vuelve y se le avisa otra vez. El texto es de E12.
- «Por vencer» y «quedó firme» se avisan una vez por cada plazo (E12, `faae39415`): si el plazo se reabre, vuelven a salir. Probado con pruebas de garantia (553) y notificaciones (535), no con los servicios levantados.
- Quien estaba restringido desde antes de R-GAR-21, sin aviso, deja de estarlo cuando se le avisa o abre su caso: empieza su plazo. Conviene avisarlo a Cobranzas.
- «Expedientes sin aviso» no pone primero a las cuentas suspendidas: ese dato es de identidad y garantia no lo tiene. Muestra la antigüedad y la restricción propia.
- Quien guarda el aviso y manda la constancia es el trabajo de E12, ya incluido en esta unión.
- Con SQL directo y una fecha de inclusión adelantada, la base admite la restricción antes de tiempo. Por el caso de uso no se llega. Compararla con la hora de la base rompe las pruebas que adelantan el reloj.
- La ayuda de los campos tiene contraste 4,39 en tema claro (mínimo 4,5). Es del componente compartido: rama aparte.

## Decisiones y ambigüedades
| Decisión | Quién la confirma |
|---|---|
| No se anula si ya se movió dinero (cobertura no rechazada o deuda) | Dueño |
| La anulación a mano no es reemplazable: el expediente no se vuelve a abrir solo | Dueño |
| Los expedientes anulados por el sistema tampoco admiten ya resolver descargo ni apelación (`AP-CU25-06`) | Dueño |
| Cinco días hábiles para responder y cinco para apelar | Provisoria, de la orquestadora. Confirma el usuario |
| El plazo corre desde la más tardía entre el aviso guardado y el registro de su constancia | Orquestadora, 2026-12-25 |
| Evidencia: solo el número de comprobante; las fotos, después | Orquestadora |
| Lo escrito se conserva en memoria, no en el teléfono: cerrar la app lo borra | Tomada por privacidad. Confirma el usuario |
| Si una cuenta suspendida puede leer su bandeja de avisos | Consultado al usuario por la orquestadora |
