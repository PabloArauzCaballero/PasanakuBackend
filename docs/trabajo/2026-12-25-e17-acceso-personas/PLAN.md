# Plan — Acceso de personas: recuperar la clave, altas válidas y protección de intentos

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: ADR-038, CU-09, E12 (#993), E1 (#1006)
- Resultado observable: quien olvidó su clave vuelve a entrar desde la app sin haber ingresado; el servidor valida edad, fecha y nombres; y la protección contra adivinar claves distingue el dispositivo conocido.
- Kill-test: pedir el código desde la pantalla de ingreso, cambiar la clave y entrar con la nueva contra servicios reales.

## Alcance

- IN: `servicios/identidad` (recuperación, alta, intentos), aviso en `servicios/notificaciones`, `apps/movil` pantalla de ingreso, backoffice de la vía asistida, ADR-099.
- OUT: segundo factor de operadores (E12), roles (E13), dinero (E1), navegación general de la app (E2).
- Ambigüedades registradas:
  - Un solo canal nunca alcanza: hace falta el teléfono conocido y el **correo** verificado. Desde un teléfono nuevo, vía asistida. SMS y WhatsApp no están disponibles.
  - La espera de 24 h usa el parámetro hermano que ya existe, `aportaya.acceso.recuperacion.enfriamiento-factor`. Confirmar con Cumplimiento.
  - La espera frena toda salida de dinero. Recargar y pagar la cuota propia siguen disponibles. Confirmar con el usuario.

## Hallazgos

- Hecho: CU-09 (pasos 4 y 5) ya define el flujo de la persona; no hay código. La política de token `RECUPERACION_CONTRASENA` está sembrada (8 dígitos, 15 min, 3 intentos) y nadie la usa.
- Hecho: el evento notificable `CONTRASENA_CAMBIADA` y sus plantillas (bandeja, push, correo) están sembrados y nadie los emite.
- Hecho: todo retiro exige la evidencia de segundo factor que firma identidad: frenarla ahí frena el retiro sin otra llamada entre servicios.
- Desconocido: quién vincula el correo de la persona en `notificaciones.canal_vinculado` (preguntado a E12).

## H1 — La persona recupera su clave (P0)

**CA:** Dada una persona con su correo verificado que olvidó la clave, cuando pide el código y elige una clave nueva, entonces entra con ella, sus otras sesiones se cierran, recibe el aviso y no puede retirar por 24 horas.
**DoD:** pruebas contra PostgreSQL con el rol `svc_identidad`, app en tres anchos y dos temas, recorrido con servicios reales, revisión de R4.
**Estado:** EN CURSO

### H1.S1 — Servidor, por correo

**CA:** Dado cualquier teléfono o correo, cuando se pide el código, entonces la respuesta es la misma exista o no la cuenta.
**DoD:** `./gradlew :servicios:identidad:integrationTest --tests '*ClaveOlvidada*'` en verde.

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Reproducir contra dev | Punto de partida observado con el servicio real | recorrido → notas de la sesión, sin publicar el detalle | HECHO |
| H1.S1.M2 | Contrato 2.8.0 con las dos rutas públicas | El contrato valida y los clientes generan | `./gradlew :servicios:identidad:compileJava` → exit 0 | HECHO |
| H1.S1.M3 | Pedido con respuesta idéntica y topes | Exista o no la cuenta: mismo estado y cuerpo; el tope no se nota desde afuera | `integrationTest --tests '*ClaveOlvidadaPedidoTest'` | HECHO |
| H1.S1.M4 | Confirmación de un solo uso | Código vencido, usado, ajeno o errado dan el mismo rechazo; al tercero muere | `integrationTest --tests '*ClaveOlvidadaConfirmacionTest'` | HECHO |
| H1.S1.M5 | Concurrencia e idempotencia | Dos confirmaciones a la vez cambian la clave una sola vez; repetir la misma responde igual | `integrationTest --tests '*ClaveOlvidadaConfirmacionTest'` | HECHO |
| H1.S1.M6 | Espera de 24 h | A las 23:59 no se firma el retiro y se dice desde cuándo; a las 24:00 sí | `integrationTest --tests '*EsperaTrasRecuperarClaveTest'` | HECHO |
| H1.S1.M7 | Aviso por correo, bandeja y push | Un cambio produce un aviso por canal; el evento repetido no lo duplica | `:servicios:notificaciones:integrationTest --tests '*CU80AvisoDeClave*'` | HECHO |
| H1.S1.M8 | Generados al día | Kong, Postman, catálogos y errores sin diferencia | scripts del CI → diff vacío | HECHO |

### H1.S2 — App

**CA:** Dada una persona sin sesión, cuando toca «¿Olvidaste tu contraseña?», entonces completa el circuito sin salir de la app.
**DoD:** `flutter test` dirigido en verde y capturas miradas.

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Pantalla de pedido y pantalla de código y clave nueva | Los cuatro estados resueltos, sin doble envío, datos preservados ante un fallo | `flutter test test/identidad/clave_olvidada_test.dart` | HECHO |
| H1.S2.M2 | El retiro en espera dice desde cuándo se puede | Se lee la fecha, no un código | `flutter test` de la pantalla de retiro | A MEDIAS |
| H1.S2.M3 | Capturas en tres anchos y dos temas | Miradas, sin desbordes | artifact de CI | A MEDIAS |
| H1.S2.M4 | Recorrido entero con servicios reales | Pedir, cambiar, entrar con la nueva; la vieja no entra | guion → `evidencia/h1-recorrido.txt` | HECHO |

### H1.S3 — Vía asistida (perdió también el correo o el teléfono)

**CA:** Dada una persona sin ningún canal, cuando pide ayuda sin haber ingresado, entonces una persona del equipo verifica su identidad, otra aprueba, y recién después recibe un código en un correo nuevo confirmado.
**DoD:** pruebas con rol real y pantallas de app y backoffice.

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S3.M1 | Diseño y ADR-099 | Decidido qué se pide, quién decide y qué se avisa | ADR escrito | HECHO |
| H1.S3.M2 | Expediente y pedido sin sesión | Misma respuesta exista o no la cuenta; exige correo nuevo confirmado | `integrationTest --tests '*CU09RecuperacionAsistida*'` y recorrido real | HECHO |
| H1.S3.M3 | Verificación y aprobación de dos personas | La base rechaza que sea la misma persona | `integrationTest --tests '*FirmasDeRecuperacion*'` y recorrido real | HECHO |
| H1.S3.M4 | Espera, aviso a los canales viejos y derecho a frenarla | El dueño la cancela desde el aviso o ingresando | `integrationTest --tests '*Asistida*'` y recorrido real | HECHO |
| H1.S3.M5 | Pantallas de la app y del backoffice | Tres anchos y dos temas, miradas | artifact de CI | A MEDIAS |

## H2 — Altas con datos válidos (P1)

**CA:** Dado un pedido de alta con una persona menor, una fecha imposible o un nombre vacío, cuando llega al servidor, entonces no se crea nada y se señala el campo.
**DoD:** pruebas de servicio y de base con rol real.
**Estado:** EN CURSO (rama `-h5`, #1098: hecho y aprobado por R4; falta el CI)

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Punto de partida | Observado con el servicio real | notas de la sesión, sin publicar el detalle | HECHO |
| H2.S1.M2 | Validación en el servidor, edad mínima como parámetro | 18 cumplidos hoy entra; un día menos no; 29 de febrero resuelto | `test --tests '*DatosDeLaPersona*'` | HECHO |
| H2.S1.M3 | Restricción en la base para filas nuevas | La base rechaza sin pasar por la aplicación y no toca filas viejas | `integrationTest --tests '*CU01DatosDeLaPersona*'` | HECHO |
| H2.S1.M4 | La edad a la vista de quien revisa la identidad | El backoffice muestra la edad y marca a menores | spec del backoffice y captura | HECHO |
| H2.S1.M5 | Consulta de solo lectura de cuentas mal cargadas (rama `-h3`) | Encuentra las sembradas y no escribe | `psql -f` → conteo esperado | HECHO |

## H3 — Protección de intentos por dispositivo y origen (P1)

**CA:** Dada una cuenta con intentos fallidos ajenos, cuando su dueña entra desde su dispositivo conocido, entonces entra.
**DoD:** pruebas de concurrencia con rol real.
**Estado:** EN CURSO (#1163, condición 35: escrito y probado; falta el CI)

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Punto de partida | Observado con el servicio real | notas de la sesión, sin publicar el detalle | HECHO |
| H3.S1.M2 | Contar por dispositivo conocido y por el resto | El dispositivo conocido tiene su propio conteo | `integrationTest --tests '*CU04FrenoDeIngreso*'` | HECHO |
| H3.S1.M3 | Demora creciente y tope por origen | Repartir intentos entre dispositivos u orígenes no da más intentos sobre una cuenta | `integrationTest --tests '*CU04FrenoDeIngreso*'` | HECHO |
| H3.S1.M4 | Destrabarse con un código | La dueña entra desde un dispositivo nuevo con el código de su correo | `integrationTest --tests '*CU04FrenoSinDelatar*'` y recorrido con dos réplicas | HECHO |

## H4 — Una cuenta suspendida puede pagar su cuota (P1, rama `-h4`)

**CA:** Dada una cuenta suspendida con una cuota pendiente, cuando la paga, entonces queda pagada; y su sesión no puede nada más.
**DoD:** recorrido con identidad, grupos y aportes reales, antes y después.
**Estado:** EN CURSO (falta la revisión de R4)

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Reproducir de punta a punta | El pago se rechaza con servicios reales | recorrido → `AP-CU21-07` | HECHO |
| H4.S1.M2 | Abrir solo la lectura que hace el pago | 201 al pagar; las demás rutas siguen en 403 | `test --tests '*CuentaSuspendidaPagaWebTest'` y recorrido | HECHO |

## Agregado al punto 1 al integrar #1006 y #993

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M9 | La cuota propia queda fuera de la espera | Cuota propia pasa; la de otro y la de un grupo posterior a recuperar, no | `integrationTest --tests '*CuotaTrasRecuperarClave*'` y recorrido con cuatro servicios (rama `-h7`) | HECHO |
| H1.S1.M10 | Toda ruta que saca plata pide segundo factor o está exceptuada con su motivo | Una ruta nueva sin declarar hace fallar la prueba | `test --tests '*SalidasDeDinero*'` | TODO |

## H5 — Los correos con código alcanzan para todos (condición 158, #1163)

**CA:** Dada una parte de los envíos agotada, cuando otra persona necesita un código de otra parte, entonces lo recibe.
**DoD:** pruebas contra PostgreSQL con los números reales de la configuración.
**Estado:** EN CURSO (falta el CI)

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H5.S1.M1 | Cupo por parte, persona y red | Cada tope rechaza el siguiente y dice desde cuándo | `integrationTest --tests '*CupoDeCorreos*'` | HECHO |
| H5.S1.M2 | Las invitaciones de negocios tienen su parte, con tope por negocio | Agotarla no le saca lugar a nadie más | `integrationTest --tests '*CupoDeSocios*'` | HECHO |
| H5.S1.M3 | Confirmar operaciones no comparte sus lugares | Con las otras cinco partes agotadas a la vez, conserva su tope entero | `integrationTest --tests '*CupoDeSocios*'` | HECHO |

## H6 — La persona se defiende de una medida sobre su cuenta (condición 198, rama `-h17`)

**CA:** Dada una medida que ya se le avisó, cuando la persona entra con su acceso normal, entonces la consulta, presenta su descargo y apela.
**DoD:** pruebas con el rol real del servicio y el de la persona, y la negativa de otra persona.
**Estado:** EN CURSO (falta la revisión de R4)

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H6.S1.M1 | Consultar, contestar y apelar con el rol de la persona | Las tres operaciones pasan y no traen notas internas | `integrationTest --tests '*CU134TitularConSuRol*'` | HECHO |
| H6.S1.M2 | Lo que anota el personal no cambia lo que ella lee | Dos recorridos con notas distintas dan lecturas y errores idénticos | `integrationTest --tests '*CU134CausalReservada*'` | HECHO |
| H6.S1.M3 | Una sola respuesta para lo que no es suyo o no se le avisó | Inventada, ajena abierta, ajena cerrada y propia sin avisar responden igual | `integrationTest --tests '*CU134TitularConSuRol*'` | HECHO |

## H7 — Acceso y medidas: lo que se sumó en la revisión (2026-12-25)

**CA:** Dado un cambio de estado de la cuenta, de red o de clave, cuando la persona o el personal actúan, entonces cada operación permite solo lo declarado y lo dice.
**DoD:** suites completas de cada servicio tocado, prueba dirigida por microtarea y visto de la revisora.
**Estado:** A MEDIAS: falta la regresión en CI de cada rama y los vistos de `-h28` y `-h22`

### H7.S1 — Servidor

**CA:** cada rama llega con su prueba dirigida y sin deriva.
**DoD:** los comandos de la tabla.
**Estado:** A MEDIAS: falta la regresión en CI de cada rama y los vistos de `-h28` y `-h22`

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H7.S1.M1 | El tablero cuenta los correos que quedan (rama `-h18`) | La alarma lee con su rol y cuenta de verdad | `probar_con_el_rol.py` | HECHO |
| H7.S1.M2 | Tope por red en ingreso y recuperación (rama `-h20`) | Pasado el tope, misma respuesta exista o no la cuenta | suites de identidad, publicidad y auditoria | HECHO |
| H7.S1.M3 | Prueba estable de la recuperación del personal (rama `-h21`) | 8 de 8 corridas iguales | `integrationTest --tests '*CU196*'` | HECHO |
| H7.S1.M4 | Con la cuenta suspendida se ven y se firman solo las cuotas propias (rama `-h23`) | Otro propósito 403; cuota ajena 404 | `integrationTest --tests '*CU04CuentaSuspendidaFirma*'` | HECHO |
| H7.S1.M5 | La firma depende del estado de la cuenta para todos los propósitos (rama `-h25`, unión con la cuota) | Un caso por estado de la base | el mismo, y suites de cinco servicios | HECHO |
| H7.S1.M6 | El cambio de clave propio va de a uno por persona, con tope y sin repetir la vigente (rama `-h27`) | Pedidos simultáneos: uno solo cambia | `integrationTest --tests '*CU09CambioDeClaveEnSerie*'` | HECHO |
| H7.S1.M7 | Los plazos de una medida cuentan días hábiles de Bolivia (rama `-h28`) | De viernes a viernes, con fin de año incluido | `test --tests '*PlazosDeMedida*'` y suite | HECHO |
| H7.S1.M10 | Recalcular los plazos ya guardados sin acortar ninguno, y listar lo decidido antes de tiempo (rama `-h28`) | Segunda corrida: 0 cambios | `integrationTest --tests '*CU134PlazosGuardados*'` y ensayo del guion | HECHO |
| H7.S1.M11 | Con el pool de producción, inundar una cuenta no frena a las demás (rama `-h27`) | Otra persona ingresa cinco veces sin rechazo | `integrationTest --tests '*SinAgotarConexiones*'` | HECHO |
| H7.S1.M8 | Aviso de la medida probado y registrado (rama `-h28`) | El plazo corre desde un hecho anotado | `integrationTest --tests '*CU134Avisos*'` | HECHO |
| H7.S1.M9 | Buscar personal interno sin poner el dato en la dirección (rama `-h22`) | La búsqueda por `GET` responde 400 | suite de identidad y front del backoffice | HECHO |

## H8 — Pasada final de accesos sobre la unión 8+9 (con E12)

**CA:** Dados identidad, base y mensajería reales, cuando se recorren registro, ingreso, recuperación, bloqueo y medidas en tres escenarios, entonces todo responde lo declarado.
**DoD:** guion con 0 fallas y salida en `evidencia/`.
**Estado:** HECHO

### H8.S1 — Mitad de personas

**CA:** correcto, límite e inválido en cada flujo.
**DoD:** `evidencia/h8-pasada-final-accesos.txt`.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H8.S1.M1 | Recorrido con servicios reales | 51 comprobaciones, 0 fallas | guion → `evidencia/h8-pasada-final-accesos.txt` | HECHO |

## Agregado después del plan

| ID | Trabajo | Estado |
|---|---|---|
| Condición 112 | Alta o cambio del segundo factor desde una sesión abierta: clave, código a un contacto confirmado, aviso y espera | TODO (PRODUCCIÓN) |
| Condición 122 | Ejecutar el cierre de billetera con dos personas y todos los frenos de nuevo | TODO (PRODUCCIÓN) |
| Condiciones 157 y 199 | Texto de la medida y cuándo una persona queda avisada (rama `-h28`) | En revisión (PRODUCCIÓN), ver H7.S1.M8 |
| Condiciones 149 y 177 | Bloqueo del personal y credencial de servicio | TODO (PRODUCCIÓN) |
| Condición 273 | Pasar la vía asistida (rama `-h2`) sobre el dev del momento | TODO (PRODUCCIÓN) |
| Orden del turno en medidas y suspensión | Tomarlo antes de escribir la cuenta, al unir `-h28` con dev | TODO (PRODUCCIÓN) |
| Aviso a la persona al agotar los intentos de cambiar la clave | Pedido de R5 | TODO (PRODUCCIÓN) |
| Cuota con segundo factor | Unida en la rama `-h16`; sale junto con la app de E2 | EN CURSO |
| `consultarTitularParaCobro` | Lectura de grupos para el cobro automático de #1061 | TODO |

Estas filas no entran en el porcentaje: todavía no tienen microtareas.

## Estándares consultados (2026-12-25)

- NIST SP 800-63B-4 §4.2 y §4.6: código emitido de 6 dígitos o más, hasta 24 h por correo, con límite de intentos; aviso obligatorio a todas las direcciones; reverificar identidad cuando no quedan canales. §3.2.2: tope de intentos y espera creciente.
- OWASP, Forgot Password: misma respuesta y mismo tiempo, tope por cuenta, no abrir sesión sola, cerrar las demás, no bloquear la cuenta por el pedido.
- OWASP, Device Cookies: los clientes conocidos se cuentan aparte de los desconocidos.

Cómo cambió el diseño: el código sale solo desde un teléfono conocido; el identificador del pedido lo genera la app y el servidor lo devuelve igual, así un reintento no revela nada; un código nuevo invalida el anterior; y el envío del correo ocurre fuera de la respuesta.

## Riesgos y bloqueos previstos

| Riesgo | Impacto | Mitigación |
|---|---|---|
| #993 y #1006 tocan los mismos archivos de identidad | Conflictos | Clases nuevas; una línea en los compartidos |
| Quien controla el correo controla la clave | Toma de cuenta | 24 h sin retiros, avisos por otros canales, segundo factor intacto |
| CI saturado | Demora | Un PR por punto, con turno de F1 |
