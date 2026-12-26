# Las condiciones del pase, con evidencia comprobada

Foto del 2026-12-25, cerca de las 05:30 UTC. Las 22 a 121-B se sumaron después. `dev` = `d3d7f9ca5`, `test` = `5b391ffd8` (desde las 08:09 UTC, `e74ddb1b6`, por #1001; desde las 16:51 UTC, `e0e600dbc`, por #1132). `dev` pasó a `09133123a` a las 17:28 UTC (tramo 1), `main` = `38e5fe977`.
Fuente de las condiciones: `REGLAS-SESIONES.md` de la rama `claude/happy-hopper-tvzma3`.

**Resumen de 301: 1 cerrada, 25 preparadas, 275 abiertas. Hoy no se puede fusionar a `test`.**
«Preparada» = el código está aprobado y falta su CI o su fusión, o ya está en `dev` y falta mirarlo en el servidor.
«Leído» = lo dice el PR o su revisión y no lo reproduje.

| # | Condición | Estado | Evidencia que comprobé | Quién la cierra | Frena |
|---|---|---|---|---|---|
| 1 | Segunda confirmación completa en `dev` | Abierta | Servidor en `dev` (#1037). Faltan #1033, #1056 y #977, aprobados; la guía comprueba las piezas | E1, E3, E2, E4, F1 | TEST |
| 2 | Los dos interruptores de E1 encendidos en TEST | Abierta | En `docker-compose.coolify.yml` de #1006 y de la unión de T2, `TRANSFERENCIA_` y `COMPRA_EXIGIR_SEGUNDO_FACTOR` traen omisión `false`. Hay que cambiar la omisión o cargar `true` en Coolify | E1 y E4 (código) u operador | TEST |
| 3 | Recorrido conjunto de T2 sin P0 ni P1 | Abierta | Reporte de T2 en `2f0b7c485`: 17 de 23, con 1 P0 y 6 P1 abiertos | T2 y las dueñas | TEST |
| 4 | Abrir el segundo factor con `svc_identidad` | **Cerrada en código** | #982 está en `dev` (`c0f5aae63`). En mi ensayo, el código de `test` responde 500 y el de `dev`, 201, con el rol real | — | TEST |
| 5 | La app conserva la clave ante un 409 en proceso | Preparada | #996 está en `dev`. No lo reproduje | F1 | TEST |
| 6 | El comercio cobra con `tarifas` real | Preparada | #1034 está en `dev`. Probé que su cambio de base no toca cotizaciones viejas; el cobro no lo reproduje | E1, R1 | TEST |
| 7 | #977 con sucursal validada y alta de proveedor completa | Abierta | E9 recorrió el alta entera en local (25/12): pasa; el correo de invitación no se probó. #977 ya está en `dev`; falta T2 sobre la 8+9 y la 216 | E3, E7, R2 | TEST |
| 8 | #976 y el libro de asientos de E11 juntos | Abierta | #1036 está en `dev`. El libro de asientos de E11 es #1076, sin aprobar | E1, E11, R1 | TEST |
| 9 | Rescate de inversión, o inversiones apagadas | Preparada | #1007 está en `dev` (`9046448f5`, dentro de #1063). Falta mirar en el servidor: los rescates viejos y los créditos pendientes tienen que dar 0 (guía, paso 3) | E11, R1, operador | TEST y producción |
| 10 | #991 antes que #976; sin tarifas cargadas | Preparada | #1034 y #1036 están en `dev`, en ese orden. Falta mirar en el servidor que no haya tarifas cargadas (guía, paso 3) | E1, F1, operador | TEST y producción |
| 11 | `CONTACTO_LLAVES` y tópicos | Abierta | **Código en `dev` con #1070** (25/12, 17:28 UTC); falta verlo en TEST. #1070 (E12 `-h3`), sin aprobar. Que falte la llave corta el pase; se carga cuando esté la condición 103 | E12; el usuario carga la secreta; operador | TEST y producción |
| 12 | Dos personas que aprueben el cambio de autenticador | Abierta | Depende de #993: aprobado, con conflicto y CI cancelado. Son dos personas reales, no código | El usuario | Producción |
| 13 | No cobrar publicidad con dinero real | Abierta | `git grep erp.cobro_registrado` en `servicios/*/src/main` de `dev`: 0 resultados. #998 no aprobado (5 P1), con su cobro apagado por omisión | Contabilidad, E8 | Producción |
| 14 | Fuente real de listas de sancionados | Abierta | Es una decisión de Cumplimiento | Cumplimiento | Producción |
| 15 | `auto-offset-reset: earliest` en todo servicio con oyente | Abierta | **Código en `dev` con #1070** (25/12, 17:28 UTC); falta verlo en TEST. En `dev` faltan 5: auditoria, entregas, publicidad y transparencia (E12 `-h3`, sin PR) y garantia, que va después de #1002. conversaciones queda fuera a propósito: repetiría mensajes viejos | E12, E8 | TEST |
| 16 | Convivencia de #977 apagada | Abierta | La omisión es `false`, o sea convivencia prendida. R2 probó además que ese modo no funciona: comprar sin evidencia da 422 (leído) | E4, E3 | TEST |
| 17 | Fondo de garantía: reverso antes que recargo | Preparada | #1002 está en `dev`. Falta la consulta de diagnóstico en el servidor | F1; operador corre la consulta | TEST y producción |
| 18 | Sellado de grupos nuevos | Abierta | `ConsultarHechosDelGrupo.java:28` en `dev` sigue en 366 días. El arreglo va dentro de #995. Orden: núcleo antes que transparencia, y después reprocesar la cola muerta | E10, R3 | TEST |
| 19 | `CONSUMO_DE_ASIENTOS_HABILITADO` no apagado | Preparada | La omisión del compose de TEST es `true` (línea 859). Falta mirar si Coolify guardó `false`. A1 probó que al encenderlo se asienta una sola vez, también lo atrasado (informado por la orquestadora; no lo reproduje) | Operador | TEST |
| 20 | Datos personales de la semilla | Preparada | #994 está en `dev` (`24a7b8e76`). Falta el conteo en el servidor (guía, paso 3) | F1; operador corre el conteo | TEST |
| 21 | Mapeo de cuentas confirmado | Abierta | `CUENTAS_LOGICAS_APTO_PRODUCCION` está **fijo** en `"false"` (línea 861): aunque Contabilidad confirme, no se puede cambiar desde Coolify. Hace falta un cambio en el generador del compose Lo arregla #1032 (condición 229) | Contabilidad, E6 | Producción |
| 22 | Pasada final de cada flujo en tres escenarios, sin P0 ni P1 | Abierta | Espera a que `dev` esté completo. El ensayo se levanta con un comando: `ensayo/LEER.md` | A1, T2 | TEST y producción |
| 23 | Portal del proveedor creado en Coolify, con dominio | Abierta | Nunca se desplegó. Depende de #977. Pasos en la guía, paso 6-B | Operador | TEST |
| 24 | El ERP no se usa con datos reales en el primer pase | Abierta | PR de D1 (rama `-h4`) que cierra pagos y cobros en el gateway de producción. Falta la revisión de R6 | R6, F1 | Producción |
| 25 | Separación de funciones sostenida por la base (parte A de E13) | Abierta | Ramas E13, sin fusionar. Antes de activarla: consulta de personas con permisos incompatibles, y al menos un administrador con acceso | E13, operador | Producción; la consulta, TEST |
| 26 | Los tres primeros puntos de E16 sobre indicadores | Abierta | No encontré la rama publicada | E16 | Producción |
| 27 | Representantes de negocio activos sin rol | Abierta | Consulta en la descripción de #977 y en la guía, paso 3 | Operador, E3 | TEST |
| 28 | La comisión devengada entra al mayor | Abierta | En `dev` la comisión usa la cuenta `4.1`, que es un título, y la base la rechaza (leído). E15 `-h18` trae la 28 y la 30: #1156 (91049fa2), sin aprobar. La guía para si falta | E15 | TEST |
| 29 | Un mes cerrado no acepta asientos | Abierta | Según la matriz de E15; no lo reproduje | E15 | TEST |
| 30 | `CONSUMO_DE_SOCIOS_HABILITADO` encendido | Abierta | E15 pasa la omisión a `true` y agrega la guardia (#1156, `91049fa2`, sin aprobar). Si en Coolify hay un `false` cargado, hay que quitarlo antes | E15, operador | TEST |
| 31 | Tras una entrega, la billetera del grupo coincide con el mayor | Preparada | #1043 está en `dev`. Con movimientos repetidos el esquema falla, y la consulta de la guía los detecta antes. Falta correrla en el servidor | E15, operador | TEST |
| 32 | A `test` no llega #989 sin el PR chico de E14 (#1013) | Abierta | #989 ya está en `dev` (`19f4dba49`). #1013 todavía no: mientras tanto, este `dev` no puede ir a `test` | E14, D1 | TEST |
| 33 | Recuperar la clave sin haber ingresado | Abierta | **Código en `dev` con #1080** (25/12, 17:28 UTC); falta verlo en TEST. E17 no publicó rama todavía | E17 | TEST |
| 34 | Datos del registro validados en el servidor | Abierta | Ídem. Falta la consulta de cuentas ya cargadas | E17, operador | TEST |
| 35 | El bloqueo por claves malas no deja afuera a la dueña | Abierta | Ídem | E17 | TEST |
| 36 | Alarma por operación sin asiento | Abierta | Depende de #979 | E6 | TEST |
| 37 | Kafka del servidor actualizado | Preparada | Ensayado con los 17 servicios, ida y vuelta. Rama `-h6`, PR sin abrir: va entre TEST y producción | Orquestadora, operador | Producción |
| 38 | Una devolución de cuota pagada por QR no puede figurar hecha sin mover la plata | Abierta | La función completa va después de TEST. Para TEST alcanza con que pedirla y aprobarla se rechace con error claro, con su prueba. La guía trae la comprobación | E5, R5, R7 | TEST |
| 39 | El balance incluye los asientos automáticos, también los viejos sin período | Abierta | Lo informó E15; no lo reproduje | E15 | TEST |
| 40 | Pagar una cuota sin saldo suficiente no responde «pagado» | Abierta | **Código en `dev` con #1052** (25/12, 17:28 UTC); falta verlo en TEST. No se cierra solo con #1022: también dos cuotas pagadas seguidas con saldo para una (otro PR de E1). No lo reproduje | E1 | TEST |
| 41 | El dueño del esquema tiene `BYPASSRLS` o es superusuario | Preparada | Ensayado: con un dueño común sin `BYPASSRLS` las semillas ya fallan en `dev`; con `BYPASSRLS` y **sin** superusuario entra todo, E13 incluido, y se asignan roles. Quitándoselo a propósito, el guion corregido frena sin tocar nada (#1028). Falta mirar el servidor (guía, pasos 2-B y 4) | Operador, E13 | TEST y producción |
| 42 | La devolución a quien deja un grupo se paga de verdad | Abierta | Lo informó T1; no lo reproduje. Falta la consulta de las ya anunciadas | E11 | TEST |
| 43 | `crear-topicos.sh` crea la cola de error de todos los oyentes | Abierta | T1 lo reprodujo y tiene el arreglo sin PR. La guía crea los canales antes de los servicios (paso 5-B) | T1 | TEST |
| 44 | Una cuenta suspendida puede pagar sus cuotas | Abierta | **Código en `dev` con #1045** (25/12, 17:28 UTC); falta verlo en TEST. No lo reproduje | E17 | TEST |
| 45 | Un reverso que dejaría a alguien en negativo queda pendiente y visible en Tesorería | Abierta | No lo reproduje | E6 | TEST |
| 46 | Alarma si no queda ningún superusuario a quien avisar | Abierta | No lo reproduje | E6 | TEST |
| 47 | Las rutas de dinero, accesos, tarifas y datos personales piden permiso, no rol | Abierta | Faltan pasar 39 rutas de rol a permiso, según E13 (otras 11, de organizador, están retiradas y contestan 410). Lista en `RUTAS-POR-ROL.md` de su rama; no las conté | E13 | Producción |
| 48 | Dar de alta a personal con permisos críticos pide una segunda persona | Abierta | Aprobada por R6 en `576f65b6f`; falta que entre a `dev` | E13 | TEST |
| 49 | El pago automático de cuotas funciona de punta a punta, o no se puede activar | Abierta | **Código en `dev` con #1040** (25/12, 17:28 UTC); falta verlo en TEST. #1040 lo apaga y avisa. La consulta ya está en la guía | E1 | TEST |
| 50 | El fondo de garantía de un grupo terminado con atraso, o que no arrancó, se devuelve o queda pendiente y visible | Abierta | No lo reproduje | E6 | Antes de encender el fondo de garantía |
| 51 | Un grupo llega a su fin de verdad, y quien ya cobró no puede retirarse como si no | Preparada | #1048 está en `dev` (`9839f7553`). Tiene que ir con el paquete de E11. No lo reproduje. Consultas y paso 8-C en la guía | E11 | TEST |
| 52 | A quien se retira se le anulan las cuotas futuras y no cae en mora por ellas | Abierta | No lo reproduje. Consulta en la guía | E11 | TEST |
| 53 | Si se deshace el pago de una compra, el negocio deja de verla cobrada | Abierta | Está en la rama principal de E3 (6b24a3641); no lo reproduje | E3 | TEST |
| 54 | Si `tarifas` se corta al cotizar, el cobro al negocio se retoma solo | Abierta | No lo reproduje | E3 | TEST |
| 55 | El cierre de mes nunca sella un total distinto al del libro, y el sistema rechaza cerrar un mes hasta que E15 `-h3` esté en la misma versión | Abierta | El disparador ya está en `dev`; no lo probé | E14, E15 | TEST |
| 56 | Quien aprueba sumar un permiso a un rol ve quiénes lo reciben, y si la lista cambió se vuelve a pedir | Abierta | No lo reproduje | E13 | TEST |
| 57 | Desplegado, un servicio no arranca sin su cuenta de servicio y dice qué variable falta | Preparada | **Código en `dev` con #1099 y #1051** (25/12, 17:28 UTC); falta verlo en TEST. #1038 y #1051 aprobados. T2 encontró que nadie creaba la cuenta de `aportes`: la crea #1099, aprobado por R4, que tiene que entrar antes | D1 | TEST |
| 58 | Una dependencia caída no hace que Kong deje afuera a un servicio entero | Abierta | No encontré la rama que la resuelve. #1018 es la condición 24, no esta | E10 | TEST |
| 59 | Transferir y comprar exigen segundo factor en TEST | Preparada | Es la condición 2. Ensayado con la rama de #1037 y los dos interruptores en `true` (`evidencia/sin-codigo.txt`). La app vieja pide actualizarse, sin tapar el saldo, y la nueva lleva a la descarga (#1049, aprobado por R3; falta su CI). #1037 ya está en `dev`; faltan la app de E2 (transferir), la de E4 (comprar, #1033) y publicidad de E3 (#977). La guía para si falta alguna | D1, E1 | TEST |
| 60 | La baja de cuenta que pide la persona se completa | Abierta | Hoy nadie la atiende, según la orquestadora | E17 | Producción |
| 61 | Los textos públicos solo afirman lo que tiene respaldo | Preparada | Tabla en `AFIRMACIONES-PUBLICAS.md`; #1039, en `dev` (`02192335f`). Falta que una persona del área legal valide los textos legales, y publicar la landing: lo decide el usuario | D1 | Producción |
| 62 | Quien espera cobrar recibe un aviso cuando falta un aporte | Abierta | **Código en `dev` con #1097** (25/12, 17:28 UTC); falta verlo en TEST. #1097 (E12), con el visto bueno de R3 al commit; falta confirmar la unión y el CI. Solo avisa con la entrega automática encendida. No lo reproduje | E12 | TEST |
| 63 | La persona puede leer sus avisos dentro de la app | Abierta | No lo reproduje | E8 | TEST |
| 64-A | Reemplazar a un integrante y disolver un grupo quedan apagados en TEST, con error claro; lo cubre la 185 | Abierta | Decidido por la orquestadora el 25/12. T2 lo comprobó en ejecución sobre 4452dfc2a: 422 y ninguna fila tocada; el resto es la 237 | E12, T2 | TEST |
| 64-B | El reemplazo cambia el titular del cupo y la disolución le paga a cada integrante, probado de punta a punta | Abierta | No lo reproduje | E7, E11, E1 | Producción |
| 65 | Registrar o cambiar la cuenta destino de una persona pide código | Abierta | Servidor en E1 `-h15` y app en E2 `-h7`. La guía para si falta una. No lo reproduje | E1, E2 | TEST |
| 66-A | A quien se le abre un expediente le llega el aviso con la fecha límite; sin aviso guardado, el plazo no corre ni queda firme | Abierta | **Código en `dev` con #1065** (25/12, 17:28 UTC); falta verlo en TEST. No lo reproduje | E12, E4 | TEST |
| 66-B | Quien queda en mora ve su expediente, presenta su descargo y apela desde la app | Abierta | No lo reproduje | E4 | Producción |
| 67 | Dos operaciones cruzadas sobre las mismas cuentas del libro no se traban | Preparada | Leído: #1053 está en `dev` (04113f779). No lo reproduje; se mira en el ensayo final | E15 | TEST |
| 68 | El saldo del libro no se recalcula entero en cada asiento, medido con un millón de líneas | Abierta | No lo reproduje | E15, E6 | Producción |
| 69 | Si el banco devuelve una entrega ya confirmada, `entregas` lo publica y el turno del grupo vuelve atrás | Abierta | No lo reproduje | E11 | Producción |
| 70 | En TEST nadie suspende cuentas, salvo una persona de prueba, y ninguna suspensión ocurre sola | Abierta | Alcance definido por la orquestadora el 25/12; la pantalla y el resto son la 241. E17 confirmó, leyendo el código, que ninguna ocurre sola | E17, T2 | TEST |
| 71 | Responder un requerimiento de una autoridad exige dos personas distintas y muestra su plazo | Abierta | No lo reproduje | E13 | Producción |
| 72 | Un interruptor de dinero o seguridad mal escrito no deja arrancar, y nunca apaga una protección en silencio | Preparada | **Código en `dev` con #1054** (25/12, 17:28 UTC); falta verlo en TEST. Los 17 servicios reales arrancados con ocho valores: 136 corridas, 0 mal (`evidencia/interruptores.txt`). #1054, aprobado por R4. Convive con lo de E6 en #1032 | D1, E6 | TEST |
| 73 | A quien se retiró del grupo nunca se le paga el pozo; la plata de su turno queda retenida | Preparada | #1048 está en `dev` (`9839f7553`). Tiene que ir con el paquete de E11. No lo reproduje | E11 | TEST |
| 74 | Un pago QR confirmado que llega tarde, o con la cuota ya pagada, se registra siempre con su asiento | Abierta | No lo reproduje | E6, avisos E12 | Producción, antes de cualquier pasarela real; deseable en TEST |
| 75 | Avisos obligatorios con constancia: fuga de datos, sanciones, medidas de cuenta, restricciones, reclamos y bloqueos | Abierta | No lo reproduje. En TEST esos flujos no se usan con gente | E12 | Producción |
| 76 | La sanción al organizador pasa por descargo antes de regir | Abierta | No lo reproduje | E4 | Producción |
| 77 | El personal de todos los departamentos, Comercial y Ejecutivo incluidos, puede usar su segundo factor | Preparada | #1072 está en `dev` (`a236a7b30`). No lo reproduje | E17 | TEST |
| 78 | Cada rol sembrado puede terminar las tareas de su cargo en el backoffice, y no hay tarea que ningún rol pueda terminar | Abierta | No lo reproduje | E13, E14 | TEST |
| 79 | Una transferencia no acepta decir que paga una cuota | Abierta | No lo reproduje | E1 | TEST |
| 80 | La persona recibe aviso si su cobro, retiro o recarga se rechaza, y si se carga o cambia su cuenta de cobro | Abierta | **Código en `dev` con #1097** (25/12, 17:28 UTC); falta verlo en TEST. #1097 (E12), con el visto bueno de R3 al commit; falta confirmar la unión y el CI. Para no repetir cada día un aviso falta también E1 `-h13`. No lo reproduje | E12 | TEST |
| 81 | Los consentimientos de contratos quedan guardados y el borrado de datos se ejecuta | Abierta | No lo reproduje | E17 | Producción |
| 82 | Hay alarmas de descuadres y de incidentes de transparencia | Abierta | No lo reproduje | E6 | Producción |
| 83 | No se puede transferir a un grupo sin decir qué cuota: se rechaza y lleva a pagarla | Abierta | No lo reproduje. La guía ya lista las transferencias viejas, para Tesorería | E1 | TEST |
| 84 | Un negocio frenado por Cumplimiento no puede sacar plata: queda retenida y se libera con el negocio | Abierta | No lo reproduje. En TEST queda no cubierta, por decisión de la orquestadora. `publicidad` (E7) va antes que `nucleo-financiero` (E1). Pide al menos dos personas de Cumplimiento cargadas | E1, E7 | Producción |
| 85 | Los formularios de umbral de la UIF (CU-41 y CU-42) se generan solos con las operaciones reales, y una alarma avisa si falta uno. La persona declara origen y destino con un texto validado por Cumplimiento, y hay alertas de operación inusual | Abierta | No lo reproduje | E18 | Producción |
| 86 | Todo evento con datos sensibles tiene un destinatario definido, y nada de UIF llega a la persona | Abierta | No lo reproduje | E18, E12 | Producción |
| 87 | Los plazos de disputas con el proveedor de pago y de contingencia fiscal están vigilados | Abierta | No lo reproduje | E1, E5, E15 | Producción |
| 88 | Una operación que cruza un umbral acumulado se completa y queda registrada para evaluar | Abierta | `claude/e18-uif-eventos-20261225` (1dcae004f), unida a `dev`; espera turno de CI. No lo reproduje | E18 | TEST |
| 89 | Una base con el esquema de `main` se actualiza hasta `dev` sin cortarse y sin perder filas | Preparada | #1071, aprobado por R4. Una base de `main` se actualiza dos veces, sin perder filas ni piezas (`evidencia/base-de-main.txt`), y el cambio entra todo o nada (`evidencia/todo-o-nada.txt`). Un retiro `EN_REVISION` la frena a propósito: lo resuelve una persona antes. Entre `main` y `dev` hay 164 restricciones nuevas o cambiadas sobre tablas existentes (`evidencia/restricciones-main-dev.txt`) | D1, revisa R4 | Producción |
| 90 | Repetir un retiro en proceso devuelve el mismo retiro, sin error y sin saldo apartado de más | Preparada | #1063 está en `dev` (`9046448f5`), aprobado por R1. No lo reproduje; T2 repite los casos | E1, revisa R1 | TEST |
| 91 | El portal muestra la cuenta para retirar | Preparada | #1063 está en `dev` (`9046448f5`), aprobado por R1. No lo reproduje; T2 repite los casos | E1, revisa R1 | TEST |
| 92 | Hay un saldo máximo según el nivel de verificación de la persona | Abierta | No lo reproduje | E18 | Producción |
| 93 | Acreditar y conciliar piden permisos distintos | Abierta | No lo reproduje | E13 | TEST |
| 94 | Un presupuesto lo aprueba otra persona | Abierta | No lo reproduje | E14 | TEST |
| 95 | El tarifario, las reglas automáticas y los cobros del ERP exigen una segunda persona | Abierta | No lo reproduje | E13, E14 | Producción |
| 96 | Los avisos de turno acreditado, grupo completo y sorteo llegan a cada integrante | Abierta | **Código en `dev` con #1089** (25/12, 17:28 UTC); falta verlo en TEST. Lo pidió E12; no lo reproduje | E12 | TEST |
| 97 | Un pago al negocio que quedó a mitad se retoma solo cuando `tarifas` vuelve | Abierta | Lo pidió E3; no lo reproduje | E3, E1 | TEST |
| 98 | Una operación sin tarifa definida se rechaza y queda avisada | Abierta | Lo pidió E1; no lo reproduje | E1 | Producción |
| 99 | Corrida de CI completa y lanzada a mano, sin controles salteados, sobre el commit exacto que pasa | Abierta | `ci.yml` admite `workflow_dispatch` y ahí no filtra por cambios. La guía la comprueba primero | F1, orquestadora | TEST y producción |
| 100 | La cotización del Banco Central avisa antes de vencer | Abierta | `CotizacionOficialDiaria` avisa cuando una vuelta falla; no encontré un aviso de «vence pronto». Vale 5 días, valor propuesto sin confirmar por negocio Pasa a después de TEST (orquestadora, 25/12) | E18 o E6; el usuario confirma los días | Producción |
| 101 | Los hallazgos viejos del escaneo de secretos están revisados uno por uno | Preparada | #1077 está en `dev` (`c94359af6`). Según F1, R4 revisó los 102 avisos viejos y ninguno es una credencial real | R4, F1 | TEST y producción |
| 102 | La cotización de bolivianos a dólares que usa el control de umbrales se carga cada día con su fuente, y avisa si queda vieja | Abierta | Control a comprobar antes de producción; el detalle se lo pasé a la orquestadora | E18; Cumplimiento confirma la fuente y los días | Producción |
| 103 | El correo se reparte por prioridad y con tope diario antes de prender los avisos de seguridad | Abierta | **Código en `dev` con #1083** (25/12, 17:28 UTC); falta verlo en TEST. Lo está haciendo E12; sin eso no se carga `CONTACTO_LLAVES` | E12 | TEST |
| 104 | La liquidación de publicidad cubre solo meses terminados, y todo consumo queda facturado o pendiente | Abierta | Lo lleva E14, con #998; la guía cuenta antes los comprobantes repetidos | E14, E8 | TEST |
| 105 | Un reverso no lo pide ni lo autoriza quien participa en la operación | Abierta | Lo lleva E5; #1088. No lo reproduje | E5 | TEST |
| 106 | El tope de la cuenta sube al aprobarse la diligencia | Abierta | #1081 (E1). La guía suma la puesta al día de lo aprobado antes; el arranque con ese interruptor no lo probó nadie todavía | E1, A1 | TEST |
| 107 | Una diligencia vencida deja la cuenta `LIMITADA` | Abierta | Lo lleva E17; no lo reproduje | E17 | Producción |
| 108 | El código del retiro queda atado al importe y al destino | Abierta | #1113, de E1; no lo reproduje | E1 | Producción |
| 109 | El chat en vivo funciona con el rol real de la base | Preparada | #1084 está en `dev` (`6fdb1c5e1`), aprobado por R4. No lo reproduje | T1, E5 | TEST |
| 110 | Un aviso de pago rechazado no acredita | Abierta | **Código en `dev` con #1090** (25/12, 17:28 UTC); falta verlo en TEST. Lo lleva E6; #1090. No lo reproduje | E6 | TEST |
| 111 | Las fotos se guardan sin metadatos | Abierta | Lo lleva E9; no lo reproduje | E9 | TEST |
| 112 | El alta del segundo factor pide la clave y un código | Abierta | Lo lleva E17; no lo reproduje | E17 | Producción |
| 113 | Los topes de gasto de los anuncios se cumplen | Abierta | Lo lleva E8; #998. No lo reproduje | E8 | TEST |
| 114 | Las operaciones de dinero a mano exigen dos personas | Abierta | Lo lleva E11; no lo reproduje | E11 | Producción |
| 115 | El extracto, la retención y el cierre de billetera funcionan con el rol real de la base y con sus frenos | Abierta | **Código en `dev` con #1091** (25/12, 17:28 UTC); falta verlo en TEST. Lo lleva T1; #1091. No lo reproduje | T1 | TEST |
| 116 | Los documentos de identidad los abre solo Cumplimiento | Abierta | Lo llevan E13 y E7; E13 `-h16`, sin PR. No lo reproduje | E13, E7 | TEST |
| 117 | Cada servicio que guarda archivos usa su propia cuenta del almacén, con permiso solo sobre su carpeta | Abierta | #1100 (df0d3f31c), falta que R4 la apruebe. `publicidad` alcanza `socios/` y `paginas-de-enlaces/`. Probada contra un almacén real: 28 combinaciones. Entra después de TEST | D1 | Producción |
| 118 | Un producto aprobado que se corrige puede volver a revisarse y no queda sin venta | Abierta | **Código en `dev` con #1101** (25/12, 17:28 UTC); falta verlo en TEST. Lo lleva E16; no lo reproduje | E16 | TEST |
| 119 | Los topes diario y mensual se aplican a todas las salidas de dinero | Abierta | **Código en `dev` con #1095** (25/12, 17:28 UTC); falta verlo en TEST. Lo lleva E1, con puesta al día contada en el despliegue; #1095. No lo reproduje | E1 | TEST |
| 120 | Solo quien atiende hoy un negocio lee sus chats; al perder el acceso deja de leerlos en segundos, y cada negocio ve solo los suyos | Abierta | E7 la subió en su rama principal (b9f1ae2f5). No lo reproduje | E7 | TEST |
| 121-A | Los cobros y pagos del ERP emiten su aviso y se muestran «sin asentar» | Abierta | Lo lleva E14; no lo reproduje | E14 | TEST |
| 121-B | El mayor asienta una sola vez los cobros y pagos del ERP | Abierta | Lo lleva E15; no lo reproduje | E15 | Producción |
| 123 | Las recargas con dinero real siguen cerradas hasta tener pasarela real, cero órdenes con discrepancia y el reintento de las vencidas | Abierta | Control en `RIESGOS-MAIN.md`, sección 9 | E6 | Producción |
| 124 | Un oyente nuevo no se saltea lo publicado antes de su primer arranque | Abierta | **Código en `dev` con #1102** (25/12); falta verlo en TEST. Lo lleva E6; no lo reproduje | E6 | TEST |
| 125 | El control de listas cubre a las personas, en el alta y cada vez que cambia una lista, con resolución por dos personas de Cumplimiento | Abierta | Lo lleva E18; no lo reproduje | E18 | Producción |
| 122 | El pedido de cierre de billetera se ejecuta con dos personas y repitiendo los controles | Abierta | Lo lleva E17; no lo reproduje | E17 | Producción |
| 126 | Moderar aprueba la versión leída: si el contenido cambió, se rechaza y se vuelve a mostrar | Abierta | Lo lleva E16; no lo reproduje | E16 | TEST |
| 127 | Subir archivos comprueba permiso y peso antes de leer, y mantiene acotada la memoria | Abierta | E9, sin subir; no lo reproduje | E9 | TEST |
| 128 | Quien dejó un negocio no aprueba devoluciones de ese negocio durante 12 meses | Abierta | Lo llevan E5 y E7; no lo reproduje | E5, E7 | Producción |
| 129 | Dar de alta un proveedor de pagos responde bien por la entrada pública | Abierta | Lo lleva E13; no lo reproduje Pasa a después de TEST (orquestadora, 25/12) | E13 | Producción |
| 130 | La base también limita qué retenciones puede liberar la titular | Abierta | Escrita y probada con SQL directo (`R-BIL-51`), encima de #1105. Falta revisión; va después de TEST | D1 | Producción |
| 131 | Endurecimiento de funciones y roles de la base, con verificación en la prueba de humo del esquema | Abierta | #1116 (08166ea86). Humo 161 de 161 desde cero, `test` y `dev`; R4 la vuelve a mirar. Va junto con #1071 | D1, revisa R4 | TEST |
| 132 | La reversa directa de una compra entregada se rechaza salvo que nazca de un reclamo resuelto; la de un pago con QR queda apagada, por omisión | Abierta | E5 `-h14`, detrás de #1088; no lo reproduje. Encender la del QR lo decide el usuario | E5 | TEST |
| 144 | Todos los canales de mensajes y sus colas de error existen antes de levantar los servicios | Preparada | #1097 está en `dev` y `test_listar_topicos.py` da OK. La guía compara nombre por nombre y frena (paso 5-B); probado con un Kafka como el de TEST. Falta hacerlo en el servidor | E10, D1 | TEST |
| 145 | El simulador de costos de `/tarifas`, en la web pública, muestra el costo real | Abierta | **Código en `dev` con #1122** (25/12); falta verlo en TEST. Lo arregla E12; no lo reproduje. La web se publica en TEST; no hay despliegue de producción definido | E12 | TEST |
| 135 | Un movimiento no se devuelve más de una vez ni por más de su importe, y lo ya excedido queda a la vista de una persona | Abierta | E11 `-h14` (d82bc1a40), sin PR. Consultas en la guía. Ensayado con el `nucleo-financiero` viejo: rechaza la transacción entera; el reembolso queda en la cola de error y se reprocesa en el paso 7; con el servicio nuevo se paga una sola vez | E11 | TEST |
| 158 | Identidad tiene topes de correo propios | Abierta | Lo lleva E17; faltan sus variables para la guía | E17 | TEST |
| 162 | `notificaciones` puede leer el aviso cuando se apagan los pagos automáticos | Abierta | Lo lleva E12, encima de #1114; #1052 ya está en `dev` | E12, T2 | TEST |
| 171 | `identidad` tiene margen de memoria y de conexiones para los ingresos simultáneos | Abierta | Las dos mitades ensayadas juntas: #1136 (f821ceeb7) y E17 (80c3c971b), las dos con el visto bueno de R4. E17 las une en una sola rama. Falta su CI | D1, E17 | TEST |
| 125-B | Tarifario vigente completo antes de desplegar #1121, y aviso de un precio nuevo con su constancia (137) | Abierta | Consultas previas en `RIESGOS-MAIN.md` | E1, E15, E12 | Producción |
| 165 | Nadie queda con la identidad aprobada y la cuenta trabada | Abierta | #1140, de T1, sin aprobar. La consulta para contarlos está en la guía | T1 | TEST |
| 172 | Una cuota no figura pagada si su plata ya volvió | Abierta | E11 `-h14` (da2b271b9), sin PR. Consulta en la guía, antes y después | E11 | TEST |
| 179 | Ninguna cuota figura pagada sin su cobro en el libro, y las inversiones con el aliado y los retiros de negocios siguen apagados | Preparada | Guía, pasos 1-D, 3, 7 y 8. Probado con datos sintéticos (`evidencia/cuotas-sin-cobro.txt`); falta correrlo en TEST. No frena el despliegue, sí el cierre | D1 y quien opera TEST | TEST |
| 178 | Deshacer el reverso de una cuota deja iguales el libro y la cuota | Abierta | E11 `-h17` (15d872bfd), sin PR. Consulta en la guía, antes y después; probada con datos sintéticos sobre el esquema de `test` | E11 | TEST |
| 185 | Disolver un grupo, reemplazar a un integrante y traspasar un cupo quedan apagados con sus propios interruptores, y un intento se rechaza después de instalar | Abierta | `REEMPLAZO_Y_DISOLUCION_HABILITADO` y `TRASPASO_DE_CUPO_HABILITADO`, en #1155 (35a44e242), falta R3. La guía para si alguno falta en el pase o quedó encendido, y trae los intentos con su código | E12, D1 | TEST |
| 167 | El reconocimiento del grupo se evalúa cuando se cierra el último expediente abierto | Abierta | #1150 (T1), en revisión con R2. Pasos en `RIESGOS-MAIN.md`, sección 10 | T1 | Producción |
| 181 | Un reintento de una salida de dinero devuelve el resultado de la primera, aunque otro servicio no responda o se haya cerrado la app | Abierta | Comprobación en el paso 7 de la guía. No lo reproduje | E1, E2, E3, E4, E6 | TEST |
| 182 | Un servicio que no contesta se distingue siempre de un «no» en mensajes, alarmas y bandejas | Abierta | No lo reproduje | E6 y dueñas de cada servicio | Producción |
| 183 | Un servicio que falla da un mensaje propio y 503, también en los registros | Abierta | No lo reproduje | E6 | TEST |
| 184 | Un reclamo con devolución se cierra solo con la devolución de ese reclamo ya autorizada | Abierta | No lo reproduje | E5 | Producción |
| 186 | La app tiene versión mínima y, ante un código desconocido en una operación de plata, vuelve a consultar la versión y pide actualizar sin ofrecer reintentar | Abierta | El aviso previo a los usuarios y la respuesta de Soporte están en `RIESGOS-MAIN.md`, sección 11 | E2 | Producción |
| 187 | El traspaso de un cupo se enciende recién con aceptación, votación y pago seguros | Abierta | `TRASPASO_DE_CUPO_HABILITADO` queda sin cargar. En TEST se cuentan los ya hechos y se revisan antes de pagar (`consultas/salidas-de-grupo-iniciadas.sql`) | E12, E4 | Producción |
| 189 | Cada servicio entra al almacén con su propia credencial y solo a su carpeta: se carga en paralelo, se cambia de a uno y al final se retira la común | Abierta | **Absorbida por la 117** (orquestadora, 25/12): #1100, más el ensayo del cambio de a uno y la cuenta del ERP cuando guarde archivos. El orden está en `RIESGOS-MAIN.md`, sección 14; falta ensayarlo y saber si el ERP va a guardar archivos | D1, E14; revisa R4 | Producción |
| 133 | Un retiro de negocio autorizado y sin despachar se ve en Tesorería con su antigüedad (TEST); se despacha solo, con las mismas reglas que el de personas (PRODUCCIÓN) | Abierta | No lo reproduje | E1 | TEST y producción |
| 134 | Reclamo del comprador por una compra ya pagada al negocio; plazo y compensación los decide el usuario | Abierta | No lo reproduje | E5 | Producción |
| 136 | Garantía restringe por mora con los permisos reales: consulta de sí o no sobre reclamos abiertos, con permiso propio y rastro | Abierta | No lo reproduje | E4 | TEST |
| 137 | Un incidente con datos personales no figura notificado sin lista confirmada por dos personas y constancia de entrega | Abierta | No lo reproduje | E12 | Producción |
| 138 | La consulta de supresión responde bien a quien pidió la baja | Abierta | No lo reproduje | T1 | Producción |
| 139 | Quién dispara la restricción por mora (propuesta: la confirma Cobranzas), con interruptor; espera decisión del usuario | Abierta | No lo reproduje | E4 | Producción |
| 140 | Alarmas críticas de dinero y cumplimiento: correo a los roles, tomar la alarma y escalar a las 4 h | Abierta | No lo reproduje | E6 | Producción |
| 141 | La persona ve en la app una sanción y un expediente sobre su cuenta, con plazo, descargo y apelación | Abierta | No lo reproduje | E2 | Producción |
| 142 | Con el plazo detenido por un control interno, la mora no corre y no se muestra el motivo | Abierta | No lo reproduje | E18, E4 | Producción |
| 143 | La sanción a quien organiza rige recién después del descargo y la resolución de otra persona; lectura de lo propio | Abierta | No lo reproduje | E8 | Producción |
| 146 | Simulación pública de costos de solo lectura, con el mismo cálculo que cobra | Abierta | No lo reproduje | E1 | Producción |
| 147 | El contrato, el tarifario y el servicio dicen y hacen lo mismo con la comisión por turno; espera decisión del usuario | Abierta | No lo reproduje | E1 | Producción |
| 148 | El control de registros cuenta los que nacen después de generado el reporte de su mes; antes de activar #1107 | Abierta | No lo reproduje | E18 | Producción |
| 149 | Un tercero no puede dejar afuera a un operador del backoffice probando claves | Abierta | No lo reproduje | E17 | Producción |
| 150 | Una inversión no queda confirmada sin cobro cuando vence lo apartado; antes de reabrir inversiones | Abierta | No lo reproduje | E11 | Producción |
| 151 | Antes de habilitar el traspaso de comisiones o un cierre de año, sus cuentas entran en el cálculo de custodia esperada | Abierta | No lo reproduje | E16, E15 | Producción |
| 152 | Varios envíos a la vez del mismo retiro de negocio no se traban entre sí (#1113) | Abierta | No lo reproduje | E1 | TEST |
| 153 | A quién alcanza y qué impide la sanción a quien administra un grupo; espera decisión del usuario | Abierta | No lo reproduje | E8 | Producción |
| 154 | El recargo por mora figura en el contrato y el reglamento con cifra, gracia y tope; espera decisión del usuario y legal | Abierta | No lo reproduje | E4 | Producción |
| 155 | Un solo método de cálculo del IVA para todas las facturas, confirmado por Contabilidad | Abierta | No lo reproduje | E1, E14, E8 | Producción |
| 156 | El tope del recargo por mora guarda su moneda | Abierta | No lo reproduje | E4 | Producción |
| 157 | La persona suspendida ve de su expediente solo lo que le corresponde para defenderse | Abierta | No lo reproduje | E17 | Producción |
| 159 | Al transferir se distingue a dos compañeros con el mismo nombre antes de confirmar | Abierta | No lo reproduje | E1, E2 | TEST |
| 160 | Un reembolso o una devolución de comisión se puede rechazar con motivo | Abierta | No lo reproduje | E5, E11 | Producción |
| 161 | Los esquemas de eventos coinciden con lo publicado y el CI lo controla | Abierta | No lo reproduje Pasa a después de TEST (orquestadora, 25/12) | T1 | Producción |
| 163 | Las compras de la empresa desde el importe fijado llevan una firma extra, y el importe lo cambian dos personas | Abierta | No lo reproduje | E14 | Producción |
| 164 | Los eventos de una misma tanda se publican en el orden en que se escribieron | Abierta | No lo reproduje | T1 | TEST |
| 166 | Un evento que falla no es pasado por los siguientes del mismo agregado, sin frenar a los demás | Abierta | No lo reproduje | T1 | Producción |
| 168 | Los avisos de retención y de cribado que llegan antes de tiempo a publicidad no se dan por atendidos | Abierta | No lo reproduje | E3 | Producción |
| 169 | No se avisa «en espera» una entrega cuyo período ya se completó | Abierta | No lo reproduje | E4 | Producción |
| 170 | A quien le toca el turno y no tiene cuenta de cobro apta se le avisa antes y cuando queda en espera | Abierta | No lo reproduje | E12 | Producción |
| 173 | Las alarmas las recibe una persona por la campana y por correo, y se avisa si el evaluador deja de correr | Abierta | No lo reproduje | E6, E13 | TEST |
| 174 | Cada control que decide si algo pasa da rojo con una falla puesta a propósito | Abierta | No lo reproduje Pasa a después de TEST (orquestadora, 25/12) | T1, F1 | Producción |
| 175 | Todo adaptador bancario pasa una prueba de contrato: misma clave en cada reintento, respuesta perdida y rechazo tardío | Abierta | No lo reproduje | E1, E4 | Producción |
| 176 | En las listas del backoffice, abrir una ficha justo después de buscar siempre funciona | Abierta | En `dev` (#1145). R6 la da por cumplida sobre f1bf21630; las pruebas usan respuestas simuladas y en TEST no se miró | E16 | TEST |
| 177 | El código para confirmar dinero se envía solo con una operación ya comprobada por el servicio que la va a ejecutar | Abierta | No lo reproduje | E17, E1 | Producción |
| 180 | Lista de reembolsos y reversos en el backoffice, con estado, motivo y dos personas (junto con la 160) | Abierta | No lo reproduje | E11 | Producción |
| 188 | Quien integra o integró un negocio en los últimos 12 meses no firma la liberación de sus retiros | Abierta | No lo reproduje | E1 | Producción |
| 190 | El conflicto de interés con un negocio incluye a beneficiarios finales y representantes reemplazados; requisito para encender sus retiros | Abierta | No lo reproduje | E7, E3 | Producción |
| 191 | Las búsquedas de personas y la ubicación en el catálogo viajan en el cuerpo, nunca en la dirección ni en los registros de acceso | Abierta | Los registros de los tres sitios y de Kong: `claude/d1-pases-20261225-h25` (fcdcf09bd), probado; aprobado por R4 en esa punta, falta el CI; entra en TEST. Para el próximo cambio que toque la imagen y el compose de Kong: cortar también los signos escritos con «%». La ubicación queda cubierta con esto: la app ya la redondea a cerca de 1 km (E4, por mensaje). Las búsquedas de personas, E17 y E13 | E17, E13, D1 | Producción |
| 192 | La app dice «Tu turno está en proceso» cuando el cobro se atrasa, exista o no la entrega, sin motivo interno | Abierta | No lo reproduje | E4 | Producción |
| 193 | Un pago a proveedor cargado con un dato equivocado se corrige entre dos personas, sin perder rastro ni duplicar el comprobante; requisito para encender esos pagos | Abierta | No lo reproduje | E14 | Producción |
| 194 | Tope único de duración en el servidor para cada salida de dinero (TEST); consultar y cerrar una operación por su clave, con respuesta exacta (PRODUCCIÓN) | Abierta | No lo reproduje. En el pase a TEST alcanza con el tope | E1, con E2, E3 y E9 | TEST y producción |
| 195 | Una votación la cancela solo quien la propuso y sin votos emitidos; requisito para encender disolución y reemplazo | Abierta | No lo reproduje | E12 | Producción |
| 196 | Antes de cada salida de dinero de un negocio se consulta el freno a Cumplimiento en el momento; sin respuesta, no sale. Requisito para encender retiros de negocios | Abierta | No lo reproduje | E7, con E1 | Producción |
| 197 | Avisar a la persona cuando su reembolso se cierra porque la cuota ya fue revertida | Abierta | No lo reproduje. Pasa a después de TEST; E12 en a615e5528 | E12 | Producción |
| 198 | La persona titular consulta, responde y apela una medida sobre su propia cuenta, probado con su rol real de base | Abierta | No lo reproduje | E17 | TEST |
| 199 | Toda medida sobre una cuenta se avisa, la entrega queda registrada y sin aviso no queda abierta en silencio | Abierta | No lo reproduje | E17, con E12 | Producción |
| 200 | Tesorería cierra una restitución pendiente como recuperada, acordada en pagos o asumida por la empresa (aprobado por el usuario), entre dos personas, con constancia y asiento; nunca se descuenta sola del saldo | Abierta | No lo reproduje | E11, con E6 | Producción |
| 201 | Toda reversa de una cuota pagada por QR registra lo que corresponde devolver, con antigüedad y causa, en la lista de Tesorería; las excepciones llevan motivo, evidencia y dos personas. Mientras no esté, en TEST no se reversan cuotas pagadas por QR | Abierta | Decisión provisoria de la orquestadora (25/12), sin confirmar por el usuario: la plata vuelve al saldo. Su código entra después de TEST; hasta entonces, apagado. La guía trae la comprobación | E15 (R1, R7) | Producción |
| 202 | Decisión del usuario del 2026-12-25 («Visuales antes de TEST»): la tanda visual está en dev, con pantallas miradas en 360/412/768, claro y oscuro, sin P0 ni P1 de aspecto o ergonomía | Abierta | No lo reproduje | V1, V2, V3 (R1, R2, R6) | TEST |
| 203 | Toda recarga cobrada por el proveedor termina acreditada una sola vez o visible para Tesorería con alarma y aviso, también si se confirma tarde (#1107), con un control que compara lo cobrado por el proveedor con lo acreditado o en revisión | Abierta | No lo reproduje | E6 (R1, R7, T2) | TEST |
| 204 | Pasos previos del pase, con freno si fallan: topics de Kafka declarados creados antes de arrancar, cuentas de servicio resincronizadas y autenticando, eventos sin publicar bajando a cero, y el evaluador de alarmas programado y probado con una alarma real | Abierta | No lo reproduje | D1, A1, E6, T1 | TEST y producción |
| 205 | #1160 no llega a TEST sin la app que maneja AP-CU11-25 (segundo retiro igual con el primero en camino) | Abierta | Escrita, sin subir: E2 `-h4` (7472fa57b), probada contra dobles (por mensaje). Espera el permiso del usuario; después E8 la repite contra los servicios reales | E2, E11, F1 | TEST |
| 206 | Los retiros de negocios quedan apagados en todos los ambientes hasta que tengan el mismo control de repetición que los de una persona, en portal y servidor, con el visto de R7 | Abierta | La guía frena si están encendidos (pasos 1-D y 7). Para encenderlos faltan la parte del servidor (E1 `-h38`) y la del portal (E3), sin PR | E1, E3, R7, D1 | TEST y producción |
| 207 | Si las alarmas y los avisos se caen a la vez, una persona de guardia se entera por un canal que no depende de ninguna de las dos ni del mismo servidor, probado apagándolas | Abierta | Es la sección 16 de `RIESGOS-MAIN.md`; va después de lo de TEST | E6 | Producción |
| 208 | La persona registra su cuenta bancaria desde la app con la segunda confirmación que pide el servidor, y cada rechazo de cargar, registrar y retirar explica el motivo; probado en la app contra los servicios reales | Abierta | Escrita, sin subir: E2 `-h7` (adcabfbd0), probada contra dobles (por mensaje). Espera el permiso del usuario; después E8 la repite contra los servicios reales | E2, E8, R1 | TEST |
| 209 | El borde distingue un servicio caído de una respuesta de error puntual, y un archivo inexistente se contesta como tal; probado con servicios reales | Abierta | No lo reproduje | E10, E3, R3, E8 | TEST |
| 210 | El detalle de un integrante del grupo responde en la app, respetando quién puede ver el contacto y con qué consentimiento; un control impide lecturas sin transacción en todos los servicios | Abierta | No lo reproduje | T1, R4, E8 | TEST |
| 211 | El teléfono de un integrante se comparte solo con la forma de permiso que elija el usuario, escrita en el reglamento y en la política; hasta entonces, apagado | Abierta | No lo reproduje | T1, R4 | Producción |
| 212 | Una defensa, una apelación o una medida sin aviso confirmado que nadie atiende hace sonar un aviso a Cumplimiento por antigüedad | Abierta | No lo reproduje | E6, E17, A1 | Producción |
| 213 | Con Redis caído el borde cierra según el ADR-060 (J-06), contesta 503 con un mensaje claro y avisa con una alarma | Abierta | No lo reproduje | E10, E6, R4 | Producción |
| 214 | Cumplimiento resuelve una apelación desde el backoffice, con otra persona, y quien apeló ve el resultado en la app; probado con servicios reales | Abierta | No lo reproduje | E16, R2, R4, A1 | TEST |
| 215 | La campana de la app muestra los avisos de la persona, los conserva al cerrar y cuenta bien los no leídos | Abierta | No lo reproduje | E8, V1, R2 | TEST |
| 216 | Un control contra listas simuladas se muestra como simulado en el alta y en Cumplimiento, y producción no arranca con ellas | Abierta | No lo reproduje | E7, R4, R2, D1 | TEST |
| 217 | Un hecho contable que queda en espera o es rechazado avisa con una alarma a una persona, no solo en el registro | Abierta | No lo reproduje | E6, E14, R3, R7 | TEST |
| 218 | Lo que ve un usuario del negocio en la analítica respeta las sucursales que tiene asignadas | Abierta | No lo reproduje | E7, R4 | TEST |
| 219 | Los reembolsos de cuota cumplen la misma separación de personas que los reversos y las comisiones | Abierta | No lo reproduje | E5, R5 | TEST |
| 222 | Alarma del fondo de garantía por recargos devueltos; quién cubre la diferencia lo decide el usuario | Abierta | No lo reproduje | E6, R7 | Producción |
| 223 | Un solo aviso de mora por cuota | Abierta | No lo reproduje | E11, R1 | Producción |
| 224 | Tocar un aviso y «Ver mis grupos» llevan siempre a la pantalla que corresponde (va con la 215) | Abierta | No lo reproduje | E8, R2, V1 | TEST |
| 225 | El detalle de un grupo iniciado dice «En curso» y los indicadores lo cuentan | Abierta | No lo reproduje | E11, E2, E16 | TEST |
| 226 | Las webs siguen el tamaño de letra que la persona elige en su navegador | Abierta | No lo reproduje | E10, R6 | Producción |
| 227 | Pagar la cuota con saldo funciona aunque la persona esté en muchos grupos (arreglo de Pablo en #1183) | Abierta | No lo reproduje | E1, R1, R7 | TEST |
| 228 | La pantalla de saldo no hace una llamada por grupo | Abierta | Medida por E1 (vía F1): de 5,05 a 0,34 segundos con 16 grupos | E1, R1 | TEST y producción |
| 220 | El saldo y los retiros de un negocio son solo para quien tiene todas sus sucursales; requisito para encender los retiros de negocios | Abierta | No lo reproduje | E7, R4 | Producción |
| 221 | El portal reconoce el aviso de «retiro igual» y pide confirmación; requisito para encender los retiros de negocios | Abierta | No lo reproduje | E3, E1, R7 | Producción |
| 229 | Producción no arranca con el registro contable apagado (#1032) | Abierta | R4 lo aprobó en bdf2e2d70; falta que entre | F1, R4 | TEST |
| 230 | Garantía comprueba por sí misma el vencimiento y la gracia antes de abrir un caso de mora | Abierta | Va con la 240, en una sola rama, en la primera tanda después de TEST. E16 en 16b79c9b2 | E16, R1, R4 | Producción |
| 232 | Una recarga sin respuesta del banco nunca se abandona sin caso, alarma y aviso | Abierta | No lo reproduje | E6, R7 | Producción |
| 233 | El banco devuelve un pago ya confirmado: asiento, plata de vuelta, turno y aviso (#1064 y #1078) | Abierta | No lo reproduje | E15, R1, R7 | Producción |
| 234 | Simular recargas y retiros se ve en la web y en el menú de TEST, y no existe en producción (#1014 y #1023) | Abierta | No lo reproduje | E1, E10, E13, D1 | TEST |
| 235 | La cuenta bancaria de un negocio la verifica una persona sin vínculo con ese negocio; requisito para encender los retiros de negocios | Abierta | No lo reproduje | E5, R4 | Producción |
| 236 | La bitácora general respeta la reserva de Cumplimiento | Abierta | Control a comprobar antes de producción | E16, R4 | Producción |
| 237 | Requisito para encender reemplazo o disolución: el resto de la 64-A (expediente firme, personas distintas y lista de grupos trabados) | Abierta | No lo reproduje; se apaga en TEST con la 185 | E7, R4 | Producción |
| 238 | El cierre diario se completa cada día y hay extractos | Abierta | No lo reproduje; arreglo de E15 en la última unión. Falta saber cómo se cierran los días atrasados | E15, R7, R1, E4 | TEST |
| 239 | «Cambiar contraseña» funciona en la app, de punta a punta | Abierta | No lo reproduje | E4, R2, R6 | TEST |
| 240 | No se abre un expediente por mora a quien ya pagó o tiene la cuota reprogramada | Abierta | #1188, que E6 rehace. Sale de TEST (orquestadora, 25/12): va con la 230, en una sola rama, en la primera tanda después | E6, E16, R1 | Producción |
| 241 | Quien tiene la cuenta suspendida ve en la app qué pasa, hasta cuándo, cuánto debe y cómo responder, y puede pagar sus cuotas | Abierta | El servidor, casi (E17); la app no tiene pantalla propia. En TEST entra si llega y no frena | E17, E4, E2, R1, R4 | Producción |
| 242 | El mismo largo mínimo de contraseña al abrir la cuenta, recuperarla y cambiarla, sin obligar a quien ya tiene una | Abierta | No lo reproduje | E12, E4, R6 | Producción |
| 243 | La declaración de «Verificación adicional» se envía y la pantalla dice cómo quedó | Abierta | No lo reproduje | E4, R2, R4 | TEST |
| 244 | «Tus dispositivos» en la app, en su forma mínima, con el camino a cambiar la contraseña | Abierta | No lo reproduje | E4, R2 | TEST |
| 245 | La pantalla de una recarga sin QR muestra cómo terminó | Abierta | No lo reproduje | E2, R1 | TEST |
| 246 | Un día se puede cerrar cuadrado: la custodia se concilia contra el saldo de ese día | Abierta | No lo reproduje. Hasta entonces los cierres quedan «con observaciones» | E15, R7, Contabilidad | Producción |
| 247 | Un pedido sobre datos personales se cierra solo con constancia de lo hecho | Abierta | Control a comprobar antes de producción | E18, R4 | Producción |
| 248 | El borrado o la anonimización se ejecuta en cada servicio y respeta lo que hay que conservar | Abierta | Control a comprobar antes de producción | por repartir, R4 | Producción |
| 249 | «Salir» en las webs no dice que la sesión se cerró si el servidor no lo confirmó | Abierta | Escrita por E10 en 338e69ed6, sin subir; no verifiqué. Viaja dentro de lo visual (202), que frena TEST; no es freno propio. Si se separan, es de producción (orquestadora, 26/12) | E10, R6 | Producción |
| 250 | Los plazos de una compra se cumplen solos, probado con el reloj adelantado | Abierta | No lo reproduje | E1, E3, R1, R7 | TEST |
| 251 | Un negocio con la billetera bloqueada no recibe compras nuevas | Abierta | No lo reproduje | E3, E1, R1 | Producción |
| 252 | Suspender a un negocio, entre dos personas y con descargo | Abierta | No lo reproduje | por repartir, R4 | Producción |
| 253 | Alcance de las consultas del organizador, con prueba negativa | Abierta | No lo reproduje | E12, R5, R4 | Producción |
| 254 | El negocio puede reclamar antes de los 7 días y el dinero queda frenado hasta que se resuelve | Abierta | No lo reproduje | E3, E1, E4, E5, R1, R2 | Producción |
| 255 | La declaración de cargo público no se duplica y se puede ver la ya hecha | Abierta | No lo reproduje | E4, R4 | Producción |
| 256 | Los filtros por estado de reportes, alarmas y trabajos usan estados que existen, con prueba | Abierta | No lo reproduje | E6, R6 | Producción |
| 257 | A los 15 días de mora el caso llega a la bandeja de una persona de cobranza | Abierta | No lo reproduje | E6, R1, R4 | Producción |
| 258 | El cambio de contraseña, del lado del servidor; entra junto con la 239 | Abierta | No lo reproduje | E17, E4, R5, R4 | TEST |
| 259 | Auditoría interna no se combina con roles que operan, aprueban o administran accesos | Abierta | No lo reproduje | E13, R6, R4 | Producción |
| 260 | Los plazos de las inversiones se cumplen solos, antes de reabrirlas | Abierta | No lo reproduje | E11, R1 | Producción |
| 261 | Efectos de un descargo aceptado, comprobados en ejecución | Abierta | No lo reproduje | E6, R1, R4 | TEST |
| 262 | Las fotos y los audios del chat se ven, y solo los ve quien está en la conversación | Abierta | No lo reproduje | E5, R3, T2 | TEST |
| 263 | Devolución automática de un recargo ya pagado cuando el descargo prospera, y expedientes anulados por error nuestro | Abierta | No lo reproduje | E6, R1, R7 | Producción |
| 264 | Conciliación del recaudo contra el banco y contra el libro, y una diferencia abierta frena el cierre | Abierta | No lo reproduje | E15, E11, R7, R1 | Producción |
| 265 | Alarma si un día queda sin cerrar | Abierta | No lo reproduje | E6, R3 | Producción |
| 266 | Los plazos de cumplimiento avisan antes de vencer y al vencer | Abierta | No lo reproduje | E18, R4 | Producción |
| 267 | Las tareas programadas del organizador se ejecutan o no se ofrecen | Abierta | No lo reproduje | E6, R2 | Producción |
| 268 | Quitar a un superusuario pide dos personas y siempre queda uno activo | Abierta | No lo reproduje | E12, R4, R6 | Producción |
| 269 | Pantallas de salir del grupo y ver mi reparto, y la bandeja de Contabilidad | Abierta | No lo reproduje | E11, R1, R2 | TEST |
| 270 | El asiento de una transferencia entre personas, comprobado en ejecución | Abierta | No lo reproduje | E15, E11, R1 | TEST |
| 271 | Encuesta y respuestas guardadas de soporte | Abierta | Después de TEST (orquestadora) | E5, R3 | Producción |
| 272 | El preaviso de tarifas corre desde que consta el aviso | Abierta | No lo reproduje | E15, R1 | Producción |
| 273 | Recuperar la cuenta con ayuda de una persona | Abierta | No lo reproduje | E17, R4 | Producción |
| 274 | Control en CI de rutas que la app y las webs piden y no existen | Abierta | No lo reproduje | E10, R3 | Producción |
| 275 | Comparación de todas las ramas contra lo que entra, repetida sobre la última unión | Abierta | Hecha sobre #1189 y 23 puntas (QUE-QUEDO-AFUERA.md); falta sobre la última unión armada | D1 | TEST |
| 276 | Al quitar un acceso o un permiso, quien lo tenía deja de usarlo enseguida | Abierta | De E13, desde la `-h32` | E13, R5, R4 | TEST |
| 277 | El negocio ve y contesta los mensajes de sus clientes en su bandeja | Abierta | No lo reproduje | E7, E3, R2, T2 | TEST |
| 279 | Tesorería abre la pantalla de pagos a proveedores y paga; Contabilidad registra; nadie paga lo que registró | Abierta | No lo reproduje | E14, R6, R1 | TEST |
| 280 | SUPER_ADMIN no pierde ningún permiso frente a dev, incluida la lectura del libro, hasta que el usuario lo decida | Abierta | No lo reproduje. Es solo la lectura del libro de asientos; las fotos del documento quedan afuera a propósito, por la 116 (F1) | E11, R4, R5 | TEST |
| 281 | El día de negocio es siempre el de La Paz en todos los servicios, probado de noche | Abierta | No lo reproduje | E13, R7, R1 | Producción |
| 282 | El plazo para apelar se cuenta completo, en horario de La Paz (corrida chica) | Abierta | No lo reproduje | E12, R5 | Producción |
| 283 | Con el almacén de fotos colgado, el pedido corta a los 10 segundos con un mensaje claro | Abierta | No lo reproduje | E10, E9, R3 | Producción |
| 284 | Reintentar una operación de dinero desde la app es siempre la misma operación | Abierta | No lo reproduje | E2, R1, E4 | TEST |
| 285 | Las fotos y audios que ve otra persona se entregan sin los datos que agrega el teléfono | Abierta | No lo reproduje | E5, E3, R4 | TEST |
| 286 | Una transferencia igual a una reciente pide confirmar, como el retiro (corrida chica) | Abierta | No lo reproduje | E1, E2, R1, R7 | TEST |
| 287 | Un pago con QR sin importe fijo igual a uno reciente pide confirmar | Abierta | No lo reproduje | E1, E2, R1 | Producción |
| 288 | Siete detalles de textos y accesibilidad vistos por E4 recorriendo la app | Abierta | No lo reproduje | E4, E2, E1, E11, R2 | Producción |
| 289 | Cargar por pantalla la ficha de personal a una cuenta interna existente, con dos personas | Abierta | No lo reproduje | E13, R5 | Producción |
| 290 | Cómo nacen los dos primeros administradores en una base nueva (diseño primero) | Abierta | No lo reproduje | E13, R5, R4 | Producción |
| 291 | Al volver de una caída, una entrega confirmada a tiempo siempre gana | Abierta | No lo reproduje | E1, E3, R1 | Producción |
| 292 | Cuenta bancaria del proveedor en el ERP: protegida, con dos personas y espera para cambiarla | Abierta | No lo reproduje | E14, R6, R4 | Producción |
| 293 | Los plazos para defenderse y apelar una medida cuentan solo días hábiles; recálculo sin acortar ninguno | Abierta | No lo reproduje | E17, R5 | Producción |
| 294 | El cupo de correos no frena los registros: proveedor profesional, cupo reservado para recuperar cuentas y aviso antes del tope | Abierta | No lo reproduje | E12, R4, R5; proveedor: usuario | Producción |
| 295 | Cambiar el nivel de riesgo de una persona pide dos firmas y nunca sube sus límites | Abierta | No lo reproduje | E18, R4, R5 | Producción |
| 296 | Los audios del chat grabados con Android se aceptan igual que los del iPhone (corrida chica) | Abierta | No lo reproduje | E5, R5, R4 | TEST |
| 297 | Al decidir una verificación de identidad, la respuesta dice siempre si quedó guardada | Abierta | No lo reproduje | E12, R4 | Producción |
| 298 | Subir de nivel de verificación pide dos firmas y documentos comprobados | Abierta | No lo reproduje | E18, R4, R5 | Producción |
| 299 | El despliegue reintenta solo si el cambio de base choca con un trabajo en curso | Abierta | No lo reproduje | T1, R4 | TEST |

## Fuera de la lista, y también frena

| Qué | Evidencia | Quién |
|---|---|---|
| **`test` no tiene protección:** quien tenga permiso de escritura puede fusionar ahí. #1001 entró así el 25/12 a las 08:09 UTC | `rules/branches/test` → `[]`; `protected: false` | El usuario |
| La unión de T2 necesitó 7 destrabes propios que no están en `dev` | Reporte de T2 | T2 y las dueñas |
