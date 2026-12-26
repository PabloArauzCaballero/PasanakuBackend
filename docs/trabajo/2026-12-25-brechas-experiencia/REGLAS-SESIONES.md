# Reglas comunes de las sesiones de esta tanda

Leelas enteras antes de empezar. Valen además de `AGENTS.md` y `.claude/rules`.

## Quién es quién

Orquestadora: session_017i5ctAPMoR9XYA3eHbvrwZ. El inventario y las decisiones del usuario están en `INVENTARIO.md`, en esta misma carpeta de la rama `claude/happy-hopper-tvzma3`.

| Sesión | Trabajo | Archivos propios | Números reservados |
|---|---|---|---|
| E1 | Dinero en el servidor | `servicios/nucleo-financiero`, asientos en `entregas` | ADR-076/077, CU-162 a 164 |
| E2 | Dinero en la app | `apps/movil` billetera, inicio, ingresos y retiros; única que edita `lib/navegacion` | ADR-078, CU-165/166 |
| E3 | Marketplace en el servidor y portal | tienda en `servicios/publicidad`, `apps/portal-socios` | ADR-079/080, CU-167 a 170 |
| E4 | Marketplace en la app | `apps/movil` tienda y chat | ADR-081, CU-171/172 |
| E5 | Soporte | `servicios/conversaciones`, tickets en app y backoffice, `nucleo/menu.ts` | ADR-075, CU-160/161 |
| E6 | Grafana y proveedores | `despliegue/observabilidad`, `despliegue/alertas`, proveedores en `notificaciones` y backoffice | ADR-082/083, CU-173/174 |
| E7 | Alta de proveedores | socios en `servicios/publicidad` y backoffice, identidad de socios | ADR-084/085, CU-175 a 179 |
| E8 | Campañas push y anuncios | envío y campañas en `notificaciones`, anuncios en `publicidad`, backoffice `rutas/publicidad` salvo `socios` y `chat` | ADR-086/087, CU-180 a 184 |
| E9 | Motor de links | módulo propio y backoffice `rutas/enlaces` | ADR-088/089, CU-185 a 188 |
| E10 | Errores de app y webs, pendientes y latencia | captura de errores en los clientes, backoffice `rutas/sistemas/outbox` e `incidentes`, caché de los nginx | ADR-090, CU-189 a 191 |
| E11 | Libro de asientos | backoffice `rutas/contabilidad`, lectura de asientos | ADR-091, CU-192/193 |
| E12 | Autenticador y usuarios por correo | `servicios/identidad` (enrolamiento, invitación, respaldo), backoffice `rutas/ingreso`, `acceso/invitacion` y `perfil` | ADR-092, CU-194 a 197 |
| T1 | Permisos reales de base en todos los servicios | pruebas y políticas de los servicios sin ejecutora | ADR-093 |

Un archivo ajeno no se toca: se pide el cambio a su dueña con `send_message` y se sigue contra un doble.

## Contratos compartidos

- `publicidad.yaml`: una sola 4.0.0, en #977 (E3), que ya integra los permisos de E7 (cambio del 02:48 UTC: las dos se habían integrado mutuamente). Lo aprueban R2 y R4. Antes entra el PR chico de reglas de fila de T1.
- E3 usa CU-167 a 170 y E7 CU-175 a 179; se renombran también sus códigos de error.

## Condiciones antes de pedir el pase de `dev` a TEST

1. La segunda confirmación en transferencia y compra está en `dev` completa: servidor (E1), marketplace (E3) y app (E2 y E4).
2. Los dos interruptores de E1 vuelven a quedar encendidos en la configuración de TEST.
3. T2 recorrió todo junto con servicios reales, sin P0 ni P1 abiertos.
4. Una persona puede abrir su segundo factor con el rol real `svc_identidad` (E1).
5. La app conserva la clave de idempotencia ante un 409 de operación en proceso (E2).
6. El comercio cobra con `tarifas` real: permiso del servicio y formato de la clave (E1).
7. #977 con la sucursal validada en la entrega, y el alta de proveedor de E7 terminando de punta a punta.
8. #976 y el PR de E11 pasan juntos, con las semillas aplicadas: sin el de E11, 16 roles leen el libro de asientos.
9. P0 de T2: el rescate de inversión con ganancia se paga con capital de otra persona y no deja asiento. Resuelto por E11, o inversiones apagadas en TEST.
10. #991 entra antes que #976: ata la cotización a su cuenta y su importe; sin eso, la comisión del QR y del retiro se puede reutilizar. P0 según R1: NO cargar ninguna tarifa en ningún entorno antes de ese arreglo.
11. `CONTACTO_LLAVES` (secreta) y `CONTACTO_LLAVE_VIGENTE` cargadas por el usuario y `crear-topicos.sh` corrido, comprobando que no salen avisos viejos por correo.
12. En producción, dos personas con permiso para aprobar el cambio de autenticador ANTES de operar.
13. Cobro de facturas de publicidad: hoy no deja asiento (nadie consume `erp.cobro_registrado`). No cobrar publicidad con dinero real hasta que Contabilidad defina el reconocimiento del ingreso y la cuenta de saldos a favor, y E8 conecte el asiento.
14. En producción, fuente real de listas de sancionados elegida por Cumplimiento antes de dar de alta proveedores.
15. Todo servicio con oyente de Kafka lee desde el principio la primera vez (`auto-offset-reset: earliest`), comprobando antes que releer no repita efectos. Lo hace E12; erp, E8.
16. La convivencia de #977 (comprar sin `confirmacionDeCompra`) apagada en TEST: la apaga el PR de la segunda parte de E4. Mientras esté prendida no se pide el pase.
17. Fondo de garantía: el reverso de un recargo que llega antes que el recargo deja el fondo con plata ya devuelta (error que ya estaba en `dev`, halló R3). Arreglo en #1002 (E6, revisa R1), y entra ANTES que el `earliest` de garantia. Quien opere TEST corre `despliegue/diagnosticos/fondos_con_recargo_ya_devuelto.sql` (solo lectura); si aparecen fondos, se corrigen con un ajuste aprobado.
18. Transparencia: ningún grupo nuevo se sella (la ventana desde el origen supera los 366 días que admite el núcleo; halló T2). Lo arregla E10 en `-h2`, revisa R3. Reprocesar los eventos que quedaron en la cola muerta.
19. Confirmar en el servidor de TEST que `CONSUMO_DE_ASIENTOS_HABILITADO` no esté en `false`: apagado, las entregas quedan sin asiento. En el compose de desarrollo viene apagado (T2 lo probó encendido: el asiento entra y cuadra).
20. Datos personales de la semilla (#994): correr en TEST el conteo que R3 dejó en el PR; si las filas viejas están, reemplazarlas con el paso escrito ahí. Según `despliegue/TEST.md` esa semilla no entra en TEST, sin verificar en el servidor.
21. Producción, no TEST: Contabilidad confirma el mapeo de cuentas (`CUENTAS_LOGICAS_APTO_PRODUCCION`). Sin eso el servicio de dinero no arranca, y E6 agrega que tampoco arranque con el consumo de asientos apagado.

## Trabajo

1. `PLAN.md` antes de código y `REPORTE.md` al cerrar, en `docs/trabajo/2026-12-25-<slug>/`. Cada fila cerrada se sube en el momento, con su evidencia: de ahí sale el porcentaje que ve el usuario.
2. Investigar el estándar internacional en fuentes oficiales y anotar cómo cambió el diseño.
3. Probar con los roles `svc_*` de la base, nunca solo como dueño.
4. En pantallas: capturas en tres anchos y dos temas, miradas. No se versionan.
5. El repositorio es público: ningún secreto, correo real, dato personal ni código copiado de otro producto.
6. Sin subagentes y sin lanzar otras sesiones.
7. Los archivos generados se regeneran con su script; en un conflicto se toma lo de `dev` y se vuelve a correr. No se toca `.github/.trivyignore`, `osv-scanner.toml` ni la versión de Tomcat.

## Para que sea rápido

1. **PR chico y pronto.** Si una parte ya sirve sola, está probada y no rompe nada, va en su propio PR. No se espera a tener todo. Cada PR adicional usa su propia rama: la rama de la sesión con el sufijo `-h2`, `-h3`, etc. (por ejemplo `claude/e10-errores-latencia-20261225-h2`), partiendo de `dev`, o de la parte anterior si depende de ella. El `PLAN.md` al día va siempre en la rama sin sufijo.
2. **El CI es compartido y es el cuello de botella.** Todo se prueba en el contenedor antes; se sube en grupo y no commit por commit una vez abierto el PR.
3. Un bloqueo de más de diez minutos se avisa y se sigue con otra fila.

## Revisión y fusión

1. Cada PR a `dev` lo revisa una sesión distinta de la que lo hizo. La aprobación vale para un commit exacto: si el código cambia, vuelve a revisión.
2. P0 y P1 bloquean. La corrección se prueba y vuelve a la misma revisora hasta que apruebe.
3. Solo la fusionadora fusiona, de a un PR, con aprobación vigente, CI en verde y la rama al día con `dev`.
4. **Nadie toca `test` ni `main`**, ni el servidor de TEST, ni fusiona PR de la otra orquestadora (#970, #971, #973, #974) o de dependabot.

| PR de | Revisora |
|---|---|
| E1, E2, E11 | R1 |
| E3, E4, E9 | R2 |
| E5, E6, E8, E10 | R3 |
| E7, E12, T1 | R4 |

## Dirección de cada sesión

| Sesión | ID para `send_message` |
|---|---|
| F1 fusionadora | session_017i5ct8t5tMxrAVaXEzenez |
| R1 | session_017i5ctAsQWTBcZBjcUEbYQN |
| R2 | session_017i5ct82iXM6AwkBrF3Ux3B |
| R3 | session_017i5ct9h6s4eZe29n1Vhw6H |
| R4 | session_017i5ct6ufLJdHn2oLhwcTF1 |
| T1 permisos reales | session_017i5ct8XX8cg5Gs9rCsqHDW |
| T2 todo junto | session_017i5ct9NfrEwf4crjoW9RQS |
| E1 | session_017i5ct9cVo8pKSNxo7ngDzz |
| E2 | session_017i5ct9xrf1b5X5mgyXnu86 |
| E3 | session_017i5ctBURBSwpPCPX8k6REh |
| E4 | session_017i5ct8dLsJQQa4w5Y9ZL9W |
| E5 | session_017i5ct8GAeWyi8EuwMzs7Jx |
| E6 | session_017i5ct7xvZzXxdLYM2JfMLh |
| E7 | session_017i5ct9U5HwwDNmhkAWxK3H |
| E8 | session_017i5ct7vDMWnsn2scwd8kQW |
| E9 | session_017i5ct8mMKjKCgTLWn3N4rv |
| E10 | session_017i5ct9eqhGnS8F4JgcFdYF |
| E11 | session_017i5ctArQVNz4qnnfhruCuz |
| E12 | session_017i5ct7cbSrz3PiuqGNYVTr |

## Decisiones del usuario del 2026-12-25 (03:44 UTC): «sí a todo lo mas recomendado»

1. Las sesiones pueden subir ramas propias adicionales `claude/<slug>-20261225-h2`, `-h3`… y abrir PR a `dev`. Nunca a `test` ni a `main`.
2. Fusión más rápida: los PR aprobados por su revisora y con su CI en verde que no compartan archivos con lo que entró después de su base se fusionan seguidos, sin repetir el CI. Si `dev` queda rojo, se frena todo. Dinero, identidad y permisos de base siguen con el control completo. Sin saltear las protecciones de GitHub.
3. El correo de Gmail de los datos de desarrollo se reemplaza por uno inventado. El historial no se reescribe.
4. El negocio puede abrir un reclamo antes de los 7 días si el cliente no muestra el código. El dinero queda retenido hasta que resuelva soporte.
5. Una sola cuenta para cobrar y para retirar.
6. Comisión cero en el pago por QR.
7. Segunda confirmación también al pagar una cuota con saldo.
8. Corrección de una factura de publicidad ya pagada: saldo a favor para el mes siguiente.
9. Nivel BASICO de identidad para el representante del negocio.
10. Avisos comerciales: ninguno de 20:00 a 09:00 y hasta 2 cada 7 días.
11. Las inversiones no se abren a la gente hasta resolver el rescate.
12. Espera de 24 horas para retirar después de cambiar la cuenta de destino (`ENFRIAMIENTO_DE_CUENTA_DESTINO`). Falta la confirmación de Cumplimiento. En TEST se carga por la API con dos personas, después del pase.
13. (04:07 UTC, «Sí a las dos») Listas de sancionados simuladas SOLO en TEST, con cartel visible. Producción falla cerrado hasta que Cumplimiento elija una fuente real.
14. (04:07 UTC, «Sí a las dos») Reemplazar por datos inventados los datos personales de USR000090 y USR000091 en los seeders. El historial no se reescribe.

Sigue abierto: vencimiento y devengo de la factura de publicidad, asientos por definir con Contabilidad, y el pase a TEST, que se pide aparte.

## Orden del usuario del 2026-12-25 (04:55 UTC): «Meregea todo lo que haga falta primero a dev, luego a test y finalmente a prod»

- Autoriza los tres pasos, en ese orden: `dev`, después `test`, después `main`. Reemplaza la regla anterior de no tocar `test` ni `main`.
- A `dev` sigue fusionando F1, con aprobación de la revisora y CI en verde. A `test` y a `main` fusiona solo la orquestadora. Ninguna otra sesión.
- La orden no afloja la calidad: las condiciones de arriba se cumplen antes de fusionar a `test`; las marcadas «producción», antes de fusionar a `main`.
- Fusionar a `test` puede desplegar solo y el cambio de esquema borra una columna: antes, respaldo probado en el servidor. Fusionar a `main` publica la landing si cambió `landing/**`: antes, sin datos de ejemplo.

## Pedido del usuario del 2026-12-25 (05:07 UTC)

1. Revisar a fondo si todo lo del pedido original está hecho. Puede empezar ya: sesión A1.
2. Al terminar, pasada final ultraestricta: cada flujo en tres escenarios (camino feliz, peor escenario y escenario límite), con el código robusto en todos.

- La pasada final corre sobre `dev` completo, contra servicios reales, y va ANTES del pase a `test`. Ninguna sesión prueba lo que ella misma escribió.
- Todo P0 y P1 se corrige y se vuelve a probar; el ciclo se repite hasta que una vuelta entera termine sin ninguno.

## Huecos que encontró A1 (05:12 UTC, leídos, sin ejecutar) y su dueño

| Hueco | Dueño |
|---|---|
| Avisar cuando la plata se mueve; avisar venta, entrega, cancelación y devolución | E12, con eventos de E1 y E3 |
| Bandeja de retiros; pago al negocio rechazado; asiento de transferencias entre personas | E11 |
| Resolver una coincidencia de listas en el alta | E7 |
| Simular recarga y retiro desde el backoffice; menú completo; respuestas guardadas y encuesta | E5 |
| Comprobante compartible | E2 |
| Anuncio visible en la app, imagen, impresiones, clics y toque del push | E8 |
| Página de enlaces, estadísticas y abrir la app | E9 |
| Bandeja de fallidos con reproceso; latencia | E10 |
| Grafana con https e ingreso | E6 prepara, decide el usuario |
| `PAGOS_DE_PRUEBA` en los guiones de TEST; portal del proveedor en Coolify | D1 |

Condiciones nuevas para `test`: 22, pasada final en tres escenarios sin P0 ni P1; 23, portal del proveedor desplegado con su dominio.

## Condiciones 24 a 42 (05:15 a 05:54 UTC)

La matriz con su estado la lleva D1. Kafka actualizado es la 37 de D1 y es condición de producción.

| N.º | Para | Condición | Dueño |
|---|---|---|---|
| 24 | Producción | Pagos y cobros del ERP cerrados en el gateway hasta tener dos personas y asientos | D1 |
| 25 | Producción | Separación de funciones en la base, consulta de personas en conflicto y al menos una administradora con acceso | E13 |
| 26 | Producción | Tableros: valores ocultos, cada área lo suyo y sin mezclar versiones | E16 |
| 27 | TEST | Contar representantes activos sin rol antes de desplegar #977 y asignarles uno | E7, D1 |
| 28 | TEST | La comisión devengada llega al mayor | E15 |
| 29 | TEST | Un período cerrado no admite asientos | E15 |
| 30 | TEST | `CONSUMO_DE_SOCIOS_HABILITADO` coherente con el marketplace encendido | E15 |
| 31 | TEST | La billetera del grupo coincide con el mayor después de una entrega, cobertura incluida | E15 |
| 32 | TEST | #1013 entra junto con los permisos de erp de T1 | E14, T1 |
| 33 a 35 | TEST | Recuperar la clave, datos del alta y bloqueo de ingreso | E17 |
| 36 | TEST | Alarma por operación sin asiento | E6 |
| 38 | TEST | Una devolución de cuota pagada por QR no figura hecha sin mover la plata | E15 |
| 39 | TEST | El balance incluye los asientos automáticos, también los que no tienen período | E15 |
| 40 | TEST | Pagar una cuota sin saldo suficiente no responde «pagado» | E1 |
| 41 | TEST | Dueño del esquema comprobado antes de aplicarlo | E13, D1 |
| 42 | TEST | La devolución a quien deja un grupo se paga | E11 |

Decisiones de la orquestadora: el rol del representante de un negocio se exige siempre; la reserva corta de idempotencia se declara por operación y solo donde el reintento retoma sin duplicar; un código de error publicado no cambia de significado.

43 (TEST): `crear-topicos.sh` crea las colas de error de todos los oyentes. Dueño: T1.

| N.º | Pase | Condición | Dueña |
|---|---|---|---|
| 44 | TEST | Una cuenta suspendida puede pagar sus cuotas | E17 |
| 45 | TEST | Un reverso que deja saldo negativo queda visible en Tesorería | E6 |
| 46 | TEST | Alarma si no queda ningún superusuario a quien avisar | E6 |
| 47 | PRODUCCIÓN | Las rutas de dinero, accesos, tarifas y datos personales piden permiso, no rol | E13 |
| 48 | TEST | El alta de personal con permisos críticos pide segunda persona | E13 |
| 49 | TEST | El pago automático de cuotas funciona de punta a punta o no se puede activar | E1 |
| 50 | ANTES DE ENCENDER EL MODELO A | El fondo de garantía se reparte según ADR-056 A5 y todo grupo terminado lo recibe (hoy está apagado, T11-2) | E6 |
| 51 | TEST | Un grupo llega a su fin: turno cobrado, período liquidado y cierre | E11 |
| 52 | TEST | A quien se retira se le anulan las cuotas futuras | E11 |
| 53 | TEST | El reverso del pago de una compra se ve en el negocio | E3 |
| 54 | TEST | La cotización de comisión interrumpida se retoma | E3 |
| 55 | TEST | El cierre de mes sella el mismo total que el libro; ningún mes se cierra, ni en TEST, hasta que la regla de asientos sin período (E15) esté en la misma versión, y el sistema rechaza ese cierre | E14, E15 |
| 56 | TEST | Quien aprueba un permiso de un rol ve quiénes lo reciben; si la lista cambia, la aprobación se invalida | E13 |
| 57 | TEST | Los servicios que usan cuenta de servicio no arrancan sin ella fuera de desarrollo, con error claro | D1 |
| 58 | TEST | Una dependencia caída no saca de servicio a todo el servicio en Kong | E10 |
| 59 | TEST | El segundo factor está encendido para compra y transferencia, con las tres piezas adentro (#1056, #977 y #1033), y se comprueba que sin código se rechaza | D1, E2, E3, E4 |
| 60 | PRODUCCIÓN | La baja de cuenta pedida por la persona se completa | E17 |
| 61 | PRODUCCIÓN | Toda afirmación pública sobre dinero, orden de cobro, plazos, costos, garantías o autorizaciones tiene respaldo; la valida el área legal | D1 |
| 62 | TEST | Quien espera cobrar recibe aviso cuando falta un aporte del grupo | E12 |
| 63 | TEST | La persona puede leer sus avisos dentro de la app | E8 |
| 64-A | TEST | Reemplazo y disolución apagados con error claro (lo cubre la 185; el resto es la 237) | E7, E12 |
| 64-B | PRODUCCIÓN | El reemplazo cambia al titular del cupo y la disolución le paga a cada integrante, de punta a punta | E7, E11, E1 |
| 65 | TEST | Registrar o cambiar la cuenta destino de una persona pide código | E1 |
| 66-A | TEST | El aviso de un expediente de mora queda guardado y el plazo de descargo corre desde ahí, en días hábiles (provisorio); vale también para los ya abiertos | E12, E4 |
| 66-B | PRODUCCIÓN | La persona ve su expediente, responde y apela desde la app | E4 |
| 67 | TEST | Dos operaciones cruzadas sobre las mismas cuentas del libro no se traban | E15 |
| 68 | PRODUCCIÓN | El saldo del libro no se recalcula entero en cada asiento; medido con un millón de líneas y con control diario | E15, E6 |
| 69 | PRODUCCIÓN | Una entrega devuelta por el banco vuelve atrás con contra-asiento, aviso y turno corregido | E6, E11 |
| 70 | TEST | En TEST ninguna cuenta se suspende sola, y nadie suspende salvo una persona de prueba (la pantalla de la app es la 241) | E17, T2, D1 |
| 71 | PRODUCCIÓN | Responder el requerimiento de una autoridad exige dos personas | E13 |
| 72 | TEST | Un interruptor de dinero o seguridad con valor no reconocido impide arrancar | D1, E6 |
| 73 | TEST | La plata del turno de quien se retiró queda retenida: completa las bolsas cortas y después devuelve lo suyo | E11 |
| 74 | PRODUCCIÓN | Todo pago confirmado por la pasarela se registra con su asiento, aunque llegue tarde | E6, E12 |
| 75 | PRODUCCIÓN | Los avisos obligatorios se envían y dejan constancia | E12 |
| 76 | PRODUCCIÓN | La sanción a quien organiza pasa por descargo antes de regir | E4 |
| 77 | TEST | El personal de todos los departamentos puede usar el segundo factor | E17 |
| 78 | TEST | Cada cargo sembrado puede terminar sus tareas y ninguna tarea queda sin nadie que la pueda hacer | E13, E14 |
| 79 | TEST | La transferencia no se presenta como pago de una cuota | E1 |
| 80 | TEST | La persona recibe aviso si una entrega, un retiro o una carga no se concreta, y si cambia su cuenta de cobro | E12 |
| 81 | PRODUCCIÓN | Los consentimientos del contrato quedan guardados y la baja de datos se ejecuta | E17 |
| 82 | PRODUCCIÓN | Los descuadres y los incidentes de transparencia generan alarma | E6 |
| 83 | TEST | Transferir a un grupo sin indicar la cuota se rechaza y lleva a pagarla (provisorio) | E1 |
| 84 | PRODUCCIÓN | Las reglas de un negocio en revisión valen también para sus movimientos de saldo | E1, E7 |
| 85 | PRODUCCIÓN | Los formularios y las alertas de Cumplimiento se generan solos, con control y alarma | E18 |
| 86 | PRODUCCIÓN | Los eventos sin destinatario no llevan datos sensibles y lo reservado a Cumplimiento no llega a la persona | E18, E12 |
| 87 | PRODUCCIÓN | Los plazos de disputas con proveedores y de contingencia fiscal se vigilan | E1, E5, E15 |
| 88 | TEST | Las operaciones que requieren registro para Cumplimiento se completan y quedan registradas | E18 |
| 89 | PRODUCCIÓN | Una base con el esquema de `main` se actualiza a `dev` completa y sin perder filas | D1 |
| 90 | TEST | Repetir un retiro en proceso devuelve el mismo retiro, sin apartar saldo de más | E1 |
| 91 | TEST | El portal muestra la cuenta de retiro del negocio | E1 |
| 92 | PRODUCCIÓN | El saldo máximo por nivel de verificación se aplica a cargas y transferencias entrantes, nunca a un cobro de turno ni a una devolución | E18 |
| 93 | TEST | Acreditar una recarga y conciliar la custodia son de personas distintas | E13 |
| 94 | TEST | Un presupuesto lo aprueba una persona distinta de quien lo cargó | E14 |
| 95 | PRODUCCIÓN | Tarifario, reglas automáticas y cobros del ERP exigen una segunda persona | E13, E14 |
| 96 | TEST | Salen los avisos de turno acreditado, grupo completo y sorteo realizado | E12 |
| 97 | TEST | El pago al negocio se retoma solo cuando vuelve un servicio caído | E3 |
| 98 | PRODUCCIÓN | Una operación sin tarifa definida falla con error claro | E1 |
| 99 | TEST y PRODUCCIÓN | Corrida de CI completa y forzada sobre el commit exacto que pasa | F1, D1 |
| 100 | Después de TEST | Hay tipo de cambio vigente y se avisa antes de que venza | D1, E18 |
| 101 | TEST | Los hallazgos viejos del escaneo de secretos están clasificados uno por uno | R4 |
| 102 | PRODUCCIÓN | El control de umbrales usa una cotización vigente, cargada cada día | E18 |
| 103 | TEST | Los correos se reparten por prioridad, con cupo reservado para los de seguridad | E12 |
| 104 | TEST | Los anuncios se liquidan por mes terminado y todo consumo queda facturado o pendiente, conciliado cada día | E14, E8 |
| 105 | TEST | Quien participa en una operación no pide ni autoriza su reverso, devolución o desbloqueo | E5 |
| 106 | TEST | El aumento de diligencia aprobado llega al tope de la cuenta | E1 |
| 107 | PRODUCCIÓN | Una diligencia vencida deja la cuenta limitada, con avisos previos | E17 |
| 108 | PRODUCCIÓN | El código que confirma un retiro queda atado al importe y al destino | E1 |
| 109 | TEST | El chat en vivo está probado con el rol real de la base | T1 |
| 110 | TEST | Solo un pago confirmado acredita una cuota, también con avisos repetidos o en desorden | E6 |
| 111 | TEST | Las fotos de usuarios y negocios se guardan sin metadatos | E9, E3 |
| 112 | PRODUCCIÓN | Enrolar o cambiar el segundo factor exige clave y código al contacto confirmado, con aviso y espera | E17 |
| 113 | TEST | Los topes de gasto de anuncios se aplican en la base y lo facturado no los pasa | E8 |
| 114 | PRODUCCIÓN | Las operaciones de dinero hechas a mano exigen comprobante y una segunda persona | E11, E13 |
| 115 | TEST | Extracto, retención y cierre de billetera probados con el rol real de la base | T1 |
| 116 | TEST | Los documentos de identidad los abre solo Cumplimiento, con motivo y bitácora | E13, E7 |
| 117 | PRODUCCIÓN | Cada servicio usa su propia cuenta del almacén de archivos | D1 |
| 118 | TEST | Un producto aprobado que se corrige puede volver a revisarse | E16 |
| 119 | TEST | Los topes diario y mensual se aplican a todas las salidas de dinero | E1 |
| 120 | TEST | Los miembros de un negocio atienden sus chats, y pierden el acceso al ser quitados | E7 |
| 121 | TEST / PRODUCCIÓN | Los cobros y pagos del ERP emiten su aviso y se muestran «sin asentar» (TEST); el mayor los asienta una sola vez (PRODUCCIÓN) | E14, E15 |
| 122 | PRODUCCIÓN | El pedido de cierre de billetera se ejecuta con dos personas y repitiendo los controles (TEST: la app dice que lo revisa una persona) | E17 |
| 123 | PRODUCCIÓN | La recarga real se confirma con el proveedor, también tarde, y se concilia cada día | E6 |
| 124 | TEST | Los oyentes nuevos procesan lo publicado antes de su primer arranque, sin repetir efectos | E6 |
| 125 | PRODUCCIÓN | El control de listas cubre a las personas, en el alta y cuando cambia una lista, con dos personas de Cumplimiento; el documento se compara normalizado | E18 |
| 126 | TEST | Moderar aprueba la versión leída: si el contenido cambió, se rechaza y se vuelve a mostrar; «Mis compras» conserva título e imagen del momento de la compra | E16 |
| 127 | TEST | Subir archivos comprueba permiso y peso antes de leer y mantiene acotada la memoria en todos los servicios | E9 |
| 128 | PRODUCCIÓN | Quien dejó un negocio no aprueba devoluciones de ese negocio durante 12 meses (provisorio) | E5, E7 |
| 129 | Después de TEST | Dar de alta un proveedor de pagos responde bien por la entrada pública, y ningún contrato combina largo máximo con un formato que la validación no admite | E13 |
| 130 | PRODUCCIÓN | La base también limita qué retenciones puede liberar la titular | D1 |
| 131 | TEST | Endurecimiento de funciones y roles de la base, con verificación en la prueba de humo del esquema | D1 |
| 132 | TEST | La reversa directa de una compra entregada se rechaza salvo que nazca de un reclamo resuelto; la de un pago QR queda apagada hasta que se decida | E5 |
| 133 | TEST y PRODUCCIÓN | Un retiro de negocio autorizado y sin despachar se ve en Tesorería con su antigüedad (TEST); se despacha solo, con las mismas reglas que el de personas (PRODUCCIÓN) | E1 |
| 134 | PRODUCCIÓN | Reclamo del comprador por una compra ya pagada al negocio; plazo y compensación los decide el usuario | E5 |
| 135 | TEST | Por cada movimiento original, lo devuelto por todas las vías juntas nunca supera el importe, con garantía en la base | E11 |
| 136 | TEST | Garantía restringe por mora con los permisos reales: consulta de sí o no sobre reclamos abiertos, con permiso propio y rastro | E4 |
| 137 | PRODUCCIÓN | Un incidente con datos personales no figura notificado sin lista confirmada por dos personas y constancia de entrega | E12 |
| 138 | PRODUCCIÓN | La consulta de supresión responde bien a quien pidió la baja | T1 |
| 139 | PRODUCCIÓN | Quién dispara la restricción por mora (propuesta: la confirma Cobranzas), con interruptor; espera decisión del usuario | E4 |
| 140 | PRODUCCIÓN | Alarmas críticas de dinero y cumplimiento: correo a los roles, tomar la alarma y escalar a las 4 h | E6 |
| 141 | PRODUCCIÓN | La persona ve en la app una sanción y un expediente sobre su cuenta, con plazo, descargo y apelación | E2 |
| 142 | PRODUCCIÓN | Con el plazo detenido por un control interno, la mora no corre y no se muestra el motivo | E18, E4 |
| 143 | PRODUCCIÓN | La sanción a quien organiza rige recién después del descargo y la resolución de otra persona; lectura de lo propio | E8 |
| 144 | TEST | Todos los tópicos y colas de fallidos esperados existen, comprobado en CI y en el servidor antes de levantar servicios | E10, D1 |
| 145 | TEST | El simulador público de costos usa las operaciones reales del tarifario; sin dato, dice que no pudo calcular | E12 |
| 146 | PRODUCCIÓN | Simulación pública de costos de solo lectura, con el mismo cálculo que cobra | E1 |
| 147 | PRODUCCIÓN | El contrato, el tarifario y el servicio dicen y hacen lo mismo con la comisión por turno; espera decisión del usuario | E1 |
| 148 | PRODUCCIÓN | El control de registros cuenta los que nacen después de generado el reporte de su mes; antes de activar #1107 | E18 |
| 149 | PRODUCCIÓN | Un tercero no puede dejar afuera a un operador del backoffice probando claves | E17 |
| 150 | PRODUCCIÓN | Una inversión no queda confirmada sin cobro cuando vence lo apartado; antes de reabrir inversiones | E11 |
| 151 | PRODUCCIÓN | Antes de habilitar el traspaso de comisiones o un cierre de año, sus cuentas entran en el cálculo de custodia esperada | E16, E15 |
| 152 | TEST | Varios envíos a la vez del mismo retiro de negocio no se traban entre sí (#1113) | E1 |
| 153 | PRODUCCIÓN | A quién alcanza y qué impide la sanción a quien administra un grupo; espera decisión del usuario | E8 |
| 154 | PRODUCCIÓN | El recargo por mora figura en el contrato y el reglamento con cifra, gracia y tope; espera decisión del usuario y legal | E4 |
| 155 | PRODUCCIÓN | Un solo método de cálculo del IVA para todas las facturas, confirmado por Contabilidad | E1, E14, E8 |
| 156 | PRODUCCIÓN | El tope del recargo por mora guarda su moneda | E4 |
| 157 | PRODUCCIÓN | La persona suspendida ve de su expediente solo lo que le corresponde para defenderse | E17 |
| 158 | TEST | Los correos de identidad comparten un tope diario, con parte reservada para el ingreso del personal | E17, E6 |
| 159 | TEST | Al transferir se distingue a dos compañeros con el mismo nombre antes de confirmar | E1, E2 |
| 160 | PRODUCCIÓN | Un reembolso o una devolución de comisión se puede rechazar con motivo | E5, E11 |
| 161 | Después de TEST | Los esquemas de eventos coinciden con lo publicado y el CI lo controla | T1 |
| 162 | TEST | Quien tenía el pago automático encendido recibe un aviso obligatorio, una sola vez, de que se apagó | E12 |
| 163 | PRODUCCIÓN | Las compras de la empresa desde el importe fijado llevan una firma extra, y el importe lo cambian dos personas | E14 |
| 164 | TEST | Los eventos de una misma tanda se publican en el orden en que se escribieron | T1 |
| 165 | TEST | El resultado de una verificación de identidad se aplica aunque llegue antes que su inicio, o queda visible para reprocesar | T1 |
| 166 | PRODUCCIÓN | Un evento que falla no es pasado por los siguientes del mismo agregado, sin frenar a los demás | T1 |
| 167 | PRODUCCIÓN | El logro del grupo se evalúa cuando se cierra el último expediente abierto | T1 |
| 168 | PRODUCCIÓN | Los avisos de retención y de cribado que llegan antes de tiempo a publicidad no se dan por atendidos | E3 |
| 169 | PRODUCCIÓN | No se avisa «en espera» una entrega cuyo período ya se completó | E4 |
| 170 | PRODUCCIÓN (a TEST si llega) | A quien le toca el turno y no tiene cuenta de cobro apta se le avisa antes y cuando queda en espera | E12 |
| 171 | TEST | Identidad tiene margen de memoria y un tope de cálculos simultáneos, probado con muchos ingresos a la vez | D1, E17 |
| 172 | TEST | Una cuota reversada con un reembolso apenas pedido queda pendiente, y la plata vuelve una sola vez | E11 |
| 173 | TEST | Las alarmas las recibe una persona por la campana y por correo, y se avisa si el evaluador deja de correr | E6, E13 |
| 174 | Después de TEST | Cada control que decide si algo pasa da rojo con una falla puesta a propósito | T1, F1 |
| 175 | PRODUCCIÓN | Todo adaptador bancario pasa una prueba de contrato: misma clave en cada reintento, respuesta perdida y rechazo tardío | E1, E4 |
| 176 | TEST | En las listas del backoffice, abrir una ficha justo después de buscar siempre funciona | E16 |
| 177 | PRODUCCIÓN | El código para confirmar dinero se envía solo con una operación ya comprobada por el servicio que la va a ejecutar | E17, E1 |
| 178 | TEST | Una reversa de cuota no se puede reversar: se rechaza con texto claro y sin mover plata | E11 |
| 179 | TEST | Antes y después del pase: interruptores que deben seguir apagados y cuotas pagadas sin su cobro en el libro, en cero al cerrar | D1 |
| 180 | PRODUCCIÓN | Lista de reembolsos y reversos en el backoffice, con estado, motivo y dos personas (junto con la 160) | E11 |
| 181 | TEST | Un reintento de una salida de dinero devuelve el resultado de la primera, aunque otro servicio no responda | E1, E2, E3, E4, E6 |
| 182 | PRODUCCIÓN | Un servicio que no contesta se distingue siempre de un «no» en mensajes, alarmas y bandejas; una sola pieza común | E6 y dueñas de cada servicio |
| 183 | TEST | Los mensajes de error entre servicios usan un texto propio y fijo, también en los registros | E6 |
| 184 | PRODUCCIÓN | Un reclamo con devolución se cierra solo con la devolución de ese reclamo ya autorizada (provisional) | E5 |
| 185 | TEST | Interruptores propios en el servidor para disolución y reemplazo, y para traspaso de cupo, apagados por defecto | E12 |
| 186 | PRODUCCIÓN | Versión mínima de la app y aviso claro de actualizar | E2 |
| 187 | PRODUCCIÓN | Traspaso de cupo completo antes de prenderse: aceptación, votación, controles y titular confirmado al pagar | E12, E4 |
| 188 | PRODUCCIÓN | Quien integra o integró un negocio en los últimos 12 meses no firma la liberación de sus retiros | E1 |
| 189 | PRODUCCIÓN | Cada servicio usa su propia credencial del almacén de archivos, limitada a su carpeta | D1, E14 |
| 190 | PRODUCCIÓN | El conflicto de interés con un negocio incluye a beneficiarios finales y representantes reemplazados; requisito para encender sus retiros | E7, E3 |
| 191 | PRODUCCIÓN | Las búsquedas de personas viajan en el cuerpo, nunca en la dirección ni en los registros de acceso | E17, E13 |
| 192 | PRODUCCIÓN | La app dice «Tu turno está en proceso» cuando el cobro se atrasa, exista o no la entrega, sin motivo interno | E4 |
| 193 | PRODUCCIÓN | Un pago a proveedor cargado con un dato equivocado se corrige entre dos personas, sin perder rastro ni duplicar el comprobante; requisito para encender esos pagos | E14 |
| 194 | TEST: tope · PRODUCCIÓN: cierre de clave | Tope único de duración en el servidor para cada salida de dinero (TEST); consultar y cerrar una operación por su clave, con respuesta exacta (PRODUCCIÓN) | E1, con E2, E3 y E9 |
| 195 | PRODUCCIÓN | Una votación la cancela solo quien la propuso y sin votos emitidos; requisito para encender disolución y reemplazo | E12 |
| 196 | PRODUCCIÓN | Antes de cada salida de dinero de un negocio se consulta el freno a Cumplimiento en el momento; sin respuesta, no sale. Requisito para encender retiros de negocios | E7, con E1 |
| 197 | TEST si no atrasa; si no, PRODUCCIÓN | Avisar a la persona cuando su reembolso se cierra porque la cuota ya fue revertida | E12 |
| 198 | TEST | La persona titular consulta, responde y apela una medida sobre su propia cuenta, probado con su rol real de base | E17 |
| 199 | PRODUCCIÓN | Toda medida sobre una cuenta se avisa, la entrega queda registrada y sin aviso no queda abierta en silencio | E17, con E12 |
| 200 | PRODUCCIÓN | Tesorería cierra una restitución pendiente como recuperada, acordada en pagos o asumida por la empresa (aprobado por el usuario), entre dos personas, con constancia y asiento; nunca se descuenta sola del saldo | E11, con E6 |
| 201 | TEST si llega con la corrida 10; obligatoria en PRODUCCIÓN | Toda reversa de una cuota pagada por QR registra lo que corresponde devolver, con antigüedad y causa, en la lista de Tesorería; las excepciones llevan motivo, evidencia y dos personas. Mientras no esté, en TEST no se reversan cuotas pagadas por QR | E15 (R1, R7) |
| 202 | TEST | Decisión del usuario del 2026-12-25 («Visuales antes de TEST»): la tanda visual está en dev, con pantallas miradas en 360/412/768, claro y oscuro, sin P0 ni P1 de aspecto o ergonomía | V1, E2, E10 (R1, R2, R6) |
| 203 | TEST | Toda recarga cobrada por el proveedor termina acreditada una sola vez o visible para Tesorería con alarma y aviso, también si se confirma tarde (#1107), con un control que compara lo cobrado por el proveedor con lo acreditado o en revisión | E6 (R1, R7, T2) |
| 204 | TEST y PRODUCCIÓN | Pasos previos del pase, con freno si fallan: topics de Kafka declarados creados antes de arrancar, cuentas de servicio resincronizadas y autenticando, eventos sin publicar bajando a cero, y el evaluador de alarmas programado y probado con una alarma real | D1, A1, E6, T1 |
| 205 | TEST | #1160 no llega a TEST sin la app que maneja AP-CU11-25 (segundo retiro igual con el primero en camino) | E2, E11, F1 |
| 206 | Previa a encender los retiros de negocios, en cualquier ambiente | `SOCIOS_RETIROS_HABILITADOS` queda en false hasta que el retiro de un negocio tenga el mismo control de repetición que el de una persona, en portal y servidor, con el visto de R7 | E1, E3, R7, D1 |
| 207 | PRODUCCIÓN | Si `alarmas` y `notificaciones` caen a la vez, una persona de guardia se entera por un canal que no depende de ninguna de las dos ni del mismo servidor, probado apagándolas | E6, D1 |
| 208 | TEST | La persona registra su cuenta bancaria desde la app con la segunda confirmación que pide el servidor, y cada rechazo de cargar, registrar y retirar explica el motivo; probado en la app contra los servicios reales | E2, E8, R1 |
| 209 | TEST | El borde distingue un servicio caído de una respuesta de error puntual, y un archivo inexistente se contesta como tal; probado con servicios reales | E10, E3, R3, E8 |
| 210 | TEST | El detalle de un integrante del grupo responde en la app, respetando quién puede ver el contacto y con qué consentimiento; un control impide lecturas sin transacción en todos los servicios | T1, R4, E8 |
| 211 | PRODUCCIÓN | El teléfono de un integrante se comparte solo con la forma de permiso que elija el usuario, escrita en el reglamento y en la política; hasta entonces, apagado | T1, R4 |
| 212 | PRODUCCIÓN | Una defensa, una apelación o una medida sin aviso confirmado que nadie atiende hace sonar un aviso a Cumplimiento por antigüedad | E6, E17, A1 |
| 213 | PRODUCCIÓN | Con Redis caído el borde cierra según el ADR-060 (J-06), contesta 503 con un mensaje claro y avisa con una alarma | E10, E6, R4 |
| 214 | TEST | Cumplimiento resuelve una apelación desde el backoffice, con otra persona, y quien apeló ve el resultado en la app; probado con servicios reales | E16, R6, R4, A1 |
| 215 | TEST | La campana de la app muestra los avisos de la persona, los conserva al cerrar y cuenta bien los no leídos | E8, V1, R2 |
| 216 | TEST | Un control contra listas simuladas se muestra como simulado en el alta y en Cumplimiento, y producción no arranca con ellas | E7, R4, R2, D1 |
| 217 | TEST, si entra el ERP | Un hecho contable que queda en espera o es rechazado avisa con una alarma a una persona, no solo en el registro | E6, E14, R3, R7 |
| 218 | TEST | Lo que ve un usuario del negocio en la analítica respeta las sucursales que tiene asignadas | E7, R4 |
| 219 | TEST | Los reembolsos de cuota cumplen la misma separación de personas que los reversos y las comisiones | E5, R5 |
| 220 | Antes de encender los retiros de negocios | El saldo y los retiros de un negocio son solo para quien tiene todas sus sucursales (se suma a la 206) | E7, R4 |
| 221 | Antes de encender los retiros de negocios | El portal reconoce el aviso de «retiro igual» y pide confirmación (se suma a la 206) | E3, E1, R7 |
| 222 | PRODUCCIÓN | Alarma del fondo de garantía por recargos devueltos; quién cubre la diferencia lo decide el usuario | E6, R7 |
| 223 | PRODUCCIÓN | Un solo aviso de mora por cuota | E11, R1 |
| 224 | TEST | Tocar un aviso y «Ver mis grupos» llevan siempre a la pantalla que corresponde (va con la 215) | E8, R2, V1 |
| 225 | TEST si llega a la última unión | El detalle de un grupo iniciado dice «En curso» y los indicadores lo cuentan | E11, E2, E16 |
| 226 | PRODUCCIÓN | Las webs siguen el tamaño de letra que la persona elige en su navegador | E10, R6 |
| 227 | TEST | Pagar la cuota con saldo funciona aunque la persona esté en muchos grupos (arreglo de Pablo en #1183) | E1, R1, R7 |
| 228 | TEST si tarda más de 1 segundo; si no, PRODUCCIÓN | La pantalla de saldo no hace una llamada por grupo | E1, R1 |
| 229 | TEST | Producción no arranca con el registro contable apagado (#1032) | F1, R4 |
| 230 | PRODUCCIÓN | Garantía comprueba por sí misma el vencimiento y la gracia antes de abrir un caso de mora | E16, R1, R4 |
| 231 | DESCARTADA | Entrega del turno: autorizar y emitir a mano están retirados (410). Si se vuelven a encender, cumplen antes la separación de personas | E5, R5 |
| 232 | PRODUCCIÓN | Una recarga sin respuesta del banco nunca se abandona sin caso, alarma y aviso | E6, R7 |
| 233 | PRODUCCIÓN | El banco devuelve un pago ya confirmado: asiento, plata de vuelta, turno y aviso (#1064 y #1078) | E15, R1, R7 |
| 234 | TEST | Simular recargas y retiros se ve en la web y en el menú de TEST, y no existe en producción (#1014 y #1023) | E1, E10, E13, D1 |
| 235 | Antes de encender los retiros de negocios | La cuenta bancaria de un negocio la verifica una persona sin vínculo con ese negocio | E5, R4 |
| 236 | PRODUCCIÓN | La bitácora general respeta la reserva de Cumplimiento | E16, R4 |
| 237 | Antes de encender reemplazo o disolución | El resto de la 64-A: expediente firme, personas distintas y lista de grupos trabados | E7, R4 |
| 238 | TEST | El cierre diario se completa con los servicios reales y la persona obtiene su extracto | E15, E4, T1, R7 |
| 239 | TEST | Cambiar la contraseña desde la app la cambia de verdad, avisa el resultado y cierra las otras sesiones | E4, R2, R6 |
| 240 | PRODUCCIÓN (junto con la 230) | No se abre un expediente por mora a quien ya pagó o tiene la cuota reprogramada | E6, R1 |
| 241 | PRODUCCIÓN | La persona con la cuenta suspendida ve en la app qué pasa, hasta cuándo, cuánto debe y cómo responder, y puede pagar sus cuotas | E17, E4, E2, R1, R4 |
| 242 | PRODUCCIÓN | El mismo largo mínimo de contraseña al abrir la cuenta, recuperarla y cambiarla, sin obligar a quien ya tiene una | E12, E4, R6 |
| 243 | TEST | La declaración de cargo público se envía y la pantalla dice cómo quedó | E4, R2, R4 |
| 244 | TEST | «Tus dispositivos» no ofrece lo que no hace y lleva a cambiar la contraseña | E4, R2 |
| 245 | TEST | La pantalla de una recarga sin QR muestra cómo terminó | E2, R1 |
| 246 | PRODUCCIÓN | Un día se puede cerrar cuadrado: la custodia se concilia contra el saldo de ese día | E15, R7, Contabilidad |
| 247 | PRODUCCIÓN | Un pedido sobre datos personales se cierra solo con constancia de lo hecho | E18, R4 |
| 248 | PRODUCCIÓN | El borrado o la anonimización se ejecuta en cada servicio y respeta lo que hay que conservar | por repartir, R4 |
| 249 | PRODUCCIÓN (a TEST si llega con lo visual) | «Salir» en las webs no dice que la sesión se cerró si el servidor no lo confirmó | E10, R6 |
| 250 | TEST | Los plazos de una compra se cumplen solos, probado con el reloj adelantado | E1, E3, R1, R7 |
| 251 | PRODUCCIÓN | Un negocio con la billetera bloqueada no recibe compras nuevas | E3, E1, R1 |
| 252 | PRODUCCIÓN | Suspender a un negocio, entre dos personas y con descargo | por repartir, R4 |
| 253 | PRODUCCIÓN | Alcance de las consultas del organizador, con prueba negativa | E12, R5, R4 |
| 254 | PRODUCCIÓN | El negocio puede reclamar antes de los 7 días y el dinero queda frenado hasta que se resuelve | E3, E1, E4, E5, R1, R2 |
| 255 | PRODUCCIÓN | La declaración de cargo público no se duplica y se puede ver la ya hecha | E4, R4 |
| 256 | PRODUCCIÓN | Los filtros por estado de reportes, alarmas y trabajos usan estados que existen, con prueba | E6, R6 |
| 257 | PRODUCCIÓN | A los 15 días de mora el caso llega a la bandeja de una persona de cobranza | E6, R1, R4 |
| 258 | TEST | El cambio de contraseña tiene los mismos controles que el ingreso | E17, E4, R5, R4 |
| 259 | PRODUCCIÓN | Auditoría interna no se combina con roles que operan, aprueban o administran accesos | E13, R6, R4 |
| 260 | PRODUCCIÓN | Los plazos de las inversiones se cumplen solos, antes de reabrirlas | E11, R1 |
| 261 | TEST | Efectos de un descargo aceptado, comprobados en ejecución | E6, R1, R4 |
| 262 | TEST | Las fotos y los audios del chat se ven, y solo los ve quien está en la conversación | E5, R3, T2 |
| 263 | PRODUCCIÓN | Devolución automática de un recargo ya pagado cuando el descargo prospera, y expedientes anulados por error nuestro | E6, R1, R7 |
| 264 | PRODUCCIÓN | Conciliación del recaudo contra el banco y contra el libro, y una diferencia abierta frena el cierre | E15, E11, R7, R1 |
| 265 | PRODUCCIÓN | Alarma si un día queda sin cerrar | E6, R3 |
| 266 | PRODUCCIÓN | Los plazos de cumplimiento avisan antes de vencer y al vencer | E18, R4 |
| 267 | PRODUCCIÓN | Las tareas programadas del organizador se ejecutan o no se ofrecen | E6, R2 |
| 268 | PRODUCCIÓN | Quitar a un superusuario pide dos personas y siempre queda uno activo | E12, R4, R6 |
| 269 | TEST | Pantallas de salir del grupo y ver mi reparto, y la bandeja de Contabilidad | E11, R1, R2 |
| 270 | TEST | El asiento de una transferencia entre personas, comprobado en ejecución | E15, E11, R1 |
| 271 | Después de TEST | Encuesta y respuestas guardadas de soporte | E5, R3 |
| 272 | PRODUCCIÓN | El preaviso de tarifas corre desde que consta el aviso | E15, R1 |
| 273 | PRODUCCIÓN | Recuperar la cuenta con ayuda de una persona | E17, R4 |
| 274 | PRODUCCIÓN | Control en CI de rutas que la app y las webs piden y no existen | E10, R3 |
| 275 | TEST | Comparación de todas las ramas contra lo que entra, repetida sobre la última unión | D1 |
| 276 | TEST | Un cambio de accesos o de permisos rige enseguida en todas las sesiones | E13, E17, R5, R4 |
| 277 | TEST | El negocio ve y contesta los mensajes de sus clientes en su bandeja | E7, E3, R2, T2 |
| 279 | TEST | Tesorería abre la pantalla de pagos a proveedores y paga; Contabilidad registra; nadie paga lo que registró | E14, R6, R1 |
| 280 | TEST | SUPER_ADMIN no pierde ningún permiso frente a dev, incluida la lectura del libro, hasta que el usuario lo decida | E11, R4, R5 |
| 281 | PRODUCCIÓN | El día de negocio es siempre el de La Paz en todos los servicios, probado de noche | E13, R7, R1 |
| 282 | PRODUCCIÓN (unida a la 293; sola acortaba plazos de noche) | El plazo para apelar se cuenta completo, en horario de La Paz (corrida chica) | dueña del servicio, R5 |
| 283 | PRODUCCIÓN | Con el almacén de fotos colgado, el pedido corta a los 10 segundos con un mensaje claro | E10, E9, R3 |
| 284 | TEST | Reintentar una operación de dinero desde la app es siempre la misma operación | E2, R1, E4 |
| 285 | TEST | Las fotos y audios que ve otra persona se entregan sin los datos que agrega el teléfono | E5, E3, R4 |
| 286 | TEST | Una transferencia igual a una reciente pide confirmar, como el retiro (corrida chica) | E1, E2, R1, R7 |
| 287 | PRODUCCIÓN | Un pago con QR sin importe fijo igual a uno reciente pide confirmar | E1, E2, R1 |
| 288 | PRODUCCIÓN | Siete detalles de textos y accesibilidad vistos por E4 recorriendo la app | E4, E2, E1, E11, R2 |
| 289 | PRODUCCIÓN | Cargar por pantalla la ficha de personal a una cuenta interna existente, con dos personas | E13, R5 |
| 290 | PRODUCCIÓN | Cómo nacen los dos primeros administradores en una base nueva (diseño primero) | E13, R5, R4 |
| 291 | PRODUCCIÓN | Al volver de una caída, una entrega confirmada a tiempo siempre gana | E1, E3, R1 |
| 292 | PRODUCCIÓN | Cuenta bancaria del proveedor en el ERP: protegida, con dos personas y espera para cambiarla | E14, R6, R4 |
| 293 | PRODUCCIÓN | Los plazos para defenderse y apelar una medida cuentan solo días hábiles; recálculo sin acortar ninguno | E17, R5 |
| 294 | PRODUCCIÓN | El cupo de correos no frena los registros: proveedor profesional, cupo reservado para recuperar cuentas y aviso antes del tope | E12, R4, R5; proveedor: usuario |
| 295 | PRODUCCIÓN | Cambiar el nivel de riesgo de una persona pide dos firmas y nunca sube sus límites | E18, R4, R5 |
| 296 | TEST | Los audios del chat grabados con Android se aceptan igual que los del iPhone (corrida chica) | E5, R5, R4 |
| 297 | PRODUCCIÓN | Al decidir una verificación de identidad, la respuesta dice siempre si quedó guardada | E12, R4 |
| 298 | PRODUCCIÓN | Subir de nivel de verificación pide dos firmas y documentos comprobados | E18, R4, R5 |
| 299 | TEST (no frena) | El despliegue reintenta solo si el cambio de base choca con un trabajo en curso | T1, R4 |
| 300 | TEST | El portal del negocio muestra las fotos y los audios de sus propios chats (corrida chica) | E5, R3, R4 |
| 301 | PRODUCCIÓN | Decidir si cada sucursal ve solo sus chats con clientes (decisión del usuario) | E3, E5, R4 |
| 302 | TEST | Quien crea un grupo desde la app puede invitar por número (corrida chica si llega con vistos; si no, paso 2) | E12, R5, R4 |
| 303 | TEST | Semillas de tarifas sin repetidos al desplegar en días distintos (corrida chica) | E13, R7, R4, D1 |
| 304 | TEST, paso 2 | La entrega pagada registra su fecha y el importe entregado (no mueve plata) | E1, R7, R1 |
| 305 | TEST, paso 2 | Recorrido del dinero de punta a punta en la CI, que falle si no encuentra pruebas | T2, R1 |
| 306 | TEST, paso 2 | El aviso de ticket vencido se dirige por permiso (TICKET_ATENDER), no por nombre de rol; `rutas-por-rol.txt` no se agranda, tampoco por la 268 | E5, E12, R4 |
| 307 | TEST, paso 2 | Topes de las invitaciones por número (reservada) | E12, R5 |
| 308 | PRODUCCIÓN | Respuestas de las invitaciones por número, con Cumplimiento (reservada) | E12, R4 |
| 309 | TEST, paso 2 | Abrir una invitación de otro número explica qué pasa y no ofrece «Reintentar» | E4, R2 |
| 310 | PRODUCCIÓN | Bajas de mensajes en las invitaciones, con Cumplimiento (reservada) | E12, R4 |
| 311 | TEST, paso 2 | Invitar a un segundo número sin reabrir la app: clave de pedido nueva al cambiar el número | E4, R2 |
| 312 | TEST, paso 2 | Anular una invitación por número desde la app si el servidor ya lo permite; si no, corregir el texto AP-CU69-09 | E4, R2, R5 |
| 313 | TEST, paso 2 | Volver a pedir la guía del backoffice al navegar si no pudo bajar (`83e57687c`, salió entera del paso 1) | E16, R6 |
| 314 | TEST, paso 1 | `CU25ReaperturaDelPlazoTest` (garantía) fallaba entre las 04:00 y las 12:00 UTC: error de la prueba, no del producto; se corrige dentro de #1196 sin aflojarla | E13, R7 |
| 315 | TEST, paso 1 | `tableros-propios.e2e.ts` esperaba mal el foco y fallaba en máquinas lentas: corregir la prueba y barrer las que tengan el mismo patrón | E13, R6 |
| 316 | TEST, paso 2 | Tableros: un doble Enter rápido no agrega el indicador de al lado | E16, R6 |

La condición 40 incluye dos cuotas pagadas seguidas con saldo para una.

Códigos de restricción repartidos: R-CTB-12 a 18 E14, 19 a 29 E15, 30 a 34 E8, 40 a 49 E11, 50 a 59 E14; R-PUB-17 a 34 E3 y E7, 40 a 49 E8, 50 a 54 E14; R-NOT-05 a 09 E6, 10 a 19 E8.

## Decisión del usuario, 2026-12-25 22:33 (Bolivia)

**TEST en dos pasos.** Paso 1: #1189, última unión y corrida chica. Paso 2: visuales de la app y las webs, cuota con código, bandeja, anuncios, alta y enlaces. Reemplaza, solo para el paso 1, la condición «visuales antes de TEST». Plan: `docs/trabajo/2026-12-25-d1-pases/PLAN-B.md`, rama `claude/d1-pases-20261225`.
