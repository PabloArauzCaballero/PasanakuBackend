# Octava: lo que falta para el 100 %

Sobre `claude/f1-ensayo-septima-20261227` (`cbd97b840f`). Se leyeron las filas abiertas de todos los `PLAN*.md`: 291 filas; 55 repetidas, 1 descartada por decisión y 8 que son texto de plantilla no cuentan. **Quedan 227.**

| Categoría | Filas |
|---|---|
| YA HECHA | 111 |
| LA HAGO YO | 60 (29 sin dueño) |
| DECISIÓN DEL DUEÑO | 17 |
| DEPENDE DE AFUERA | 39 |

Cómo se comprobó: cada «YA HECHA» cita un commit que existe y una prueba que está en el árbol. Las pruebas **no se volvieron a correr** aquí.
Las filas de medidas de cuenta que rescata el trabajo de E17 se revisan aparte (`e17.tsv`).

## DECISIÓN DEL DUEÑO (17)

| Plan | Fila | Pregunta y recomendación | Quién la tiene |
|---|---|---|---|
| 2026-10-08-endurecimiento-integral | H15.S1.M2 | ¿Qué proveedores de custodia, liquidación y QR se contratan? Recomiendo: pedir ofertas a dos y empezar por un banco con QR y sandbox. | nadie |
| 2026-10-08-endurecimiento-integral | H15.S1.M4 | ¿Quién es el responsable fiscal que aprueba cargos y retenciones? Recomiendo: designar un contador externo antes del piloto con dinero real. | nadie |
| 2026-10-08-endurecimiento-integral | H16.S1.M3 | ¿Qué período y métricas habilitan ampliar el piloto? Recomiendo: un ciclo completo sin descuadres, con topes de mora y reclamos fijados antes. | nadie |
| 2026-12-10-dec7-corr-h3 | H1.S1.M3 | ¿Qué grupos «afecta» un cambio de parámetro (solo por iniciar o también en curso, filtrando por parámetro y moneda)? Recomiendo: solo los que aún no iniciaron, filtrando por moneda, y mostrar los en curso como «conservan el valor anterior». | nadie |
| 2026-12-25-e12q-avisos-de-resoluciones | H3.S2.M1 | ¿A quiénes se avisa un cambio de tarifas? Recomiendo: a todas las personas activas, por app y teléfono, con constancia por persona | nadie |
| 2026-12-25-e13-roles-segregacion | H1.S1.M2 | ¿Alcance del administrador general y quién propone y publica tarifas (D-1, D-2)? Recomiendo: administrador ve y administra accesos sin operar; Jefatura financiera propone y Contabilidad publica. | roles |
| 2026-12-25-e13-roles-segregacion | H1.S1.M3 | ¿Se deja de ofrecer ADMIN_PLATAFORMA (D-1)? Recomiendo: sí, después de pasar sus permisos propios al cargo que corresponda. | roles |
| 2026-12-25-e13-roles-segregacion | H2.S1.M9 | ¿Qué cargos deciden una verificación de identidad? Recomiendo: solo los de Cumplimiento. | roles |
| 2026-12-25-e15-contabilidad-extracto | H2.S1.M7 | ¿A dónde vuelve una cuota pagada por QR que se reembolsa? Recomiendo: al saldo de la persona. | contabilidad |
| 2026-12-25-e15-contabilidad-extracto | H2.S1.M8 | ¿Alcanza con lo hecho para marcar ejecutado un reembolso o se trae -h19? Recomiendo: alcanza mientras los otros canales sigan apagados. | contabilidad |
| 2026-12-25-e15-contabilidad-extracto | H3.S1.M6 | ¿A quiénes se avisa un precio nuevo? Recomiendo: a todas las personas activas a las que aplica; con eso se emite la constancia. | contabilidad |
| 2026-12-25-e16-motor-tableros | H3.S1.M3 | ¿El cálculo automático puede contar requerimientos vencidos? Recomiendo: sí, solo el número y para Cumplimiento. | tableros |
| 2026-12-26-e1-union-pagar-por-un-banco | H1.S1.M4 | ¿Se exige el visto escrito de R1 y R7 sobre algo ya fusionado (#1210)? Recomiendo: que F1 lo descarte dejando constancia | recorridos |
| 2026-12-27-cierre-contabilidad | H1.S1.M2 | ¿Alcanza con reembolsar solo lo pagado con saldo o se trae -h19? Recomiendo: traer -h19 para que aprobado no figure como devuelto | contabilidad |
| 2026-12-27-cierre-recorridos | H1.S2.M4 | ¿La cuota por QR externo entra en esta entrega? Recomiendo: no, cerrar el recorrido con saldo y transferencia y dejar el QR para cuando se conecte | recorridos |
| 2026-12-27-cierre-tableros | H1.S1.M12 | ¿El cálculo automático puede contar requerimientos vencidos? Recomiendo: sí, solo el número y visible solo para Cumplimiento | tableros |
| carril-Q | H5.M1 | ¿Un aporte consume límites de CU-40 y cuál es la contrapartida de los canales distintos de billetera? Recomiendo: que Producto y Contabilidad lo fijen antes de habilitar otro canal; mientras, solo billetera. | nadie |

## LA HAGO YO (60)

| Plan | Fila | Qué falta | Quién la tiene |
|---|---|---|---|
| 2026-10-08-endurecimiento-integral | H13.S1.M3 | Por comprobar: no encontré juntos el commit y la prueba que la dan por hecha. | nadie |
| 2026-10-08-endurecimiento-integral | H13.S1.M4 | Por comprobar: no encontré juntos el commit y la prueba que la dan por hecha. | nadie |
| 2026-10-08-endurecimiento-integral | H14.S1.M1 | Sumar al recorrido del ciclo central retiro, transferencia, inversión y rescate (venta de turno ya no aplica) y pegar la salida | nadie |
| 2026-10-08-endurecimiento-integral | H14.S1.M2 | Por comprobar: no encontré juntos el commit y la prueba que la dan por hecha. | nadie |
| 2026-10-08-endurecimiento-integral | H14.S1.M3 | Por comprobar: no encontré juntos el commit y la prueba que la dan por hecha. | nadie |
| 2026-10-08-endurecimiento-integral | H14.S1.M5 | Por comprobar: no encontré juntos el commit y la prueba que la dan por hecha. | nadie |
| 2026-12-09-dec3-campania-recarga | H1.M3 | Por comprobar: no encontré juntos el commit y la prueba que la dan por hecha. | nadie |
| 2026-12-12-l7-servicios-slo-ficha | H4.S1.M5 | Escribir el E2E real de la ficha de servicio y correrlo contra el stack local. | nadie |
| 2026-12-12-l8-mapa-de-flujos-grafo | H3.S1.M9 | Agregar la variante de móvil ajustado al e2e visual del grafo de flujos para que el CI publique las dos capturas. | nadie |
| 2026-12-13-cierre-backoffice | H3.S1.M2 | Cerrar el plan y reporte de cierre-backoffice con el estado vigente de sus filas. | nadie |
| 2026-12-25-a1-auditoria | H4.S4.M8c | Ejecutar en el stack los escenarios 1, 3, 4 y 5 (el 2 se descartó y el 6 ya corrió) | nadie |
| 2026-12-25-e1-dinero-servidor | H4.S2.M6 | Ajuste de configuración de TEST pendiente, coordinado con la app desplegada. | nadie |
| 2026-12-25-e1-dinero-servidor | H6.S1.M3 | Entregar lo que queda de H4 (M6) y actualizar su reporte. | nadie |
| 2026-12-25-e10-errores-latencia | H4.S1.M1 | Listar uno por uno los envíos fallidos del outbox, con motivo y sin cuerpo. | links |
| 2026-12-25-e12f-avisos-de-dinero | H2.S1.M4 | Publicar venta_en_local desde publicidad con su pacto definitivo y retirar los dobles de pactos-en-camino | nadie |
| 2026-12-25-e12j-avisos-que-faltan | H1.S1.M5 | Publicar desde publicidad los eventos de reclamo de entrega y probar todos los avisos contra pactos definitivos | nadie |
| 2026-12-25-e12q-avisos-de-resoluciones | H1.S1.M1 | Lectura interna en cumplimiento para que notificaciones sepa a quién avisar (no requiere sumar persona al evento) | nadie |
| 2026-12-25-e12q-avisos-de-resoluciones | H1.S2.M1 | Los tres avisos del reclamo, tras H1.S1.M1 | nadie |
| 2026-12-25-e12q-avisos-de-resoluciones | H3.S1.M1 | Modelo y carga de la lista de afectados del incidente con segunda persona | nadie |
| 2026-12-25-e12q-avisos-de-resoluciones | H3.S1.M2 | Aviso por persona y conteo real, tras M1 | nadie |
| 2026-12-25-e12q-avisos-de-resoluciones | H3.S1.M3 | Pantalla de fallidos y sin constancia, tras M2 | nadie |
| 2026-12-25-e13-roles-segregacion | H1.S2.M4 | Construir la excepción temporal con segunda persona (tabla nueva y ajuste de la regla en la base). | roles |
| 2026-12-25-e13-roles-segregacion | H1.S2.M5 | Pantalla de asignación y excepciones, después de H1.S2.M4. | roles |
| 2026-12-25-e13-roles-segregacion | H1.S3.M3 | Terminar de pasar a permiso las rutas que quedan en la lista del barrido. | roles |
| 2026-12-25-e13-roles-segregacion | H1.S4.M5 | Guardar y comprobar el hash del archivo de respuesta a la autoridad. | roles |
| 2026-12-25-e13-roles-segregacion | H2.S1.M4 | Crear el permiso LECTURA_GENERAL con su matriz negativa. | roles |
| 2026-12-25-e13-roles-segregacion | H3.S1.M1 | Correr el recorrido real identidad, Kafka y notificaciones para el correo (el registro del canal ya está). | roles |
| 2026-12-25-e13-roles-segregacion | H3.S1.M3 | Reintento y alarma visible si el correo de aviso no sale. | roles |
| 2026-12-25-e13-roles-segregacion | H4.S1.M1 | Informe de accesos sin uso y constancia de revisión (tabla nueva). | roles |
| 2026-12-25-e13-roles-segregacion | H4.S1.M11 | Alta de ficha a cuenta interna entre dos personas, con esquema y pantalla. | roles |
| 2026-12-25-e13-roles-segregacion | H4.S1.M3 | Correr la siembra de invitaciones con correo local. | roles |
| 2026-12-25-e13-roles-segregacion | H4.S1.M5 | Recorrido real por cargo, de la pantalla a la base. | roles |
| 2026-12-25-e15-contabilidad-extracto | H2b.S1.M1 | Escribir el ADR del motor contable (el número 097 lo ocupa otra decisión). | contabilidad |
| 2026-12-25-e15-contabilidad-extracto | H2b.S1.M3 | Pasar las reglas por hecho a una tabla, con freno a reglas provisorias en producción. | contabilidad |
| 2026-12-25-e15-contabilidad-extracto | H2b.S1.M5 | Completar las reglas provisorias restantes según la matriz (cuentas a confirmar por Contabilidad). | contabilidad |
| 2026-12-25-e15-contabilidad-extracto | H3.S1.M9 | El evento de nota de crédito ya existe: completar visibilidad, antigüedad y freno del cierre del mes. | contabilidad |
| 2026-12-25-e4-descargo-por-mora | H2.S2.M4 | Acción «Anular» expediente con motivo y segunda persona (servidor y backoffice) | nadie |
| 2026-12-25-e4-entrega-automatica-fallida | H4.S1.M2 | La app debe decir «en proceso» cuando la fecha programada pasó sin acreditar, con prueba y capturas | nadie |
| 2026-12-25-e6-observabilidad-proveedores | H4.S1.M5 | Repetir por HTTP el ciclo de dos personas con identidad y notificaciones reales | nadie |
| 2026-12-25-e7-kyp-proveedores | H4.S1.M1 | Recorrer el asistente entero solo con teclado (prueba E2E) | nadie |
| 2026-12-26-e13-ultima-union-para-test | H1.S1.M6 | #1196 ya está fusionado: anotar en el plan la corrida verde que lo cubre | roles |
| 2026-12-26-e4-invitacion-que-no-se-creo | H1.S1.M4 | Tomar y mirar las capturas de ese estado (tres anchos, dos temas) | nadie |
| 2026-12-26-e4-retiro-igual-y-contrato | H1.S1.M2 | Tomar y mirar la captura del aviso en claro y oscuro | nadie |
| 2026-12-27-cierre-contabilidad | H1.S1.M4 | Publicidad debe mandar la fecha en el evento de factura corregida y contabilidad consumirlo | contabilidad |
| 2026-12-27-cierre-dinero | H1.S1.M13 | Correr sobre la unión las pruebas de base pendientes y las suites enteras, y diagnosticar la falla aislada de CU83TopeDeCorreoTest | dinero |
| 2026-12-27-cierre-links | H2.S2.M1 | Que cada servicio con outbox exponga sus envíos fallidos y auditoría los liste | links |
| 2026-12-27-cierre-recorridos | H1.S2.M10 | Armar la matriz sin filas en «sin probar» | recorridos |
| 2026-12-27-cierre-recorridos | H1.S2.M11 | Recorrido del reclamo hasta soporte contra contrato | recorridos |
| 2026-12-27-cierre-recorridos | H1.S2.M12 | Recorrido de cuenta suspendida | recorridos |
| 2026-12-27-cierre-recorridos | H1.S2.M14 | Recorrido completo, después de implementar la conexión (cierre-roles H1.S1.M12) | recorridos |
| 2026-12-27-cierre-recorridos | H1.S2.M6 | Recorrido de comisión devuelta con el consumidor encendido | recorridos |
| 2026-12-27-cierre-recorridos | H1.S2.M8 | Compilar la app web contra el stack, ingresar y pagar | recorridos |
| 2026-12-27-cierre-roles | H1.S1.M10 | Completar el permiso por ruta en los servicios que restan | roles |
| 2026-12-27-cierre-roles | H1.S1.M11 | Completar las filas de identidad de e13 enumeradas | roles |
| 2026-12-27-cierre-roles | H1.S1.M12 | Conectar publicidad y conversaciones en el reclamo de entrega (publicidad no emite los eventos) | roles |
| 2026-12-27-cierre-roles | H1.S1.M7 | Corrida completa sobre la punta, capturas y reporte | roles |
| 2026-12-27-cierre-vinculos | H2.S1.M3 | Traer la rama de cribado de personas y probar la causa común sobre las tres | vinculos |
| 2026-12-27-freno-de-un-negocio | H1.S2.M5 | Completar el recorrido con un negocio que ya vendió y retiros encendidos en base descartable | nadie |
| L2 | H2.S1.M11 | Agregar el dato de motivo al rechazar una cuenta del negocio (modelo, caso de uso y prueba). | nadie |
| L2 | H3.S2.M8 | Capturar la traza distribuida entre conversaciones y notificaciones con el stack de observabilidad local. | nadie |

## DEPENDE DE AFUERA (39)

| Plan | Fila | Qué falta | Quién la tiene |
|---|---|---|---|
| 2026-09-28-testflight-ios | H1.S3.M1 | Instalar un build reciente por TestFlight en iPhone y confirmar la primera llamada a TEST (Apple, dispositivo, TEST). | nadie |
| 2026-09-28-testflight-ios | H1.S8.M4 | Abrir el build release en un iPhone físico. | nadie |
| 2026-10-08-endurecimiento-integral | H15.S1.M1 | Dictamen de un asesor jurídico (Cumplimiento) antes de operar con dinero real | nadie |
| 2026-10-08-endurecimiento-integral | H15.S1.M5 | Credenciales y sandbox oficial de un proveedor aún no contratado | nadie |
| 2026-10-08-endurecimiento-integral | H16.S1.M4 | Se cierra sobre un piloto real en un ambiente desplegado | nadie |
| 2026-10-08-endurecimiento-integral | H17.S7.M3 | Redesplegar a TEST y repetir el recorrido A/B allí (acceso y clave del dueño) | nadie |
| 2026-10-11-alta-atlas-sesion-premium | H10.S2.M2 | Completar el alta en un teléfono real con cámara y rostro (fases 2 a 4) | nadie |
| 2026-10-11-alta-atlas-sesion-premium | H6.S2.M3 | Diez altas de prueba en teléfono real para ajustar umbrales del juez de pose | nadie |
| 2026-10-11-alta-atlas-sesion-premium | H6.S3.M8 | Medir cuadros en un Android físico de gama media con flutter run --profile | nadie |
| 2026-10-17-kyc-diferido | H1.M7 | Comprobar CU-01 sin documento contra TEST desplegado. | nadie |
| 2026-10-18-app-aprobacion-recarga-invitar | H4.M2 | Probar el botón Compartir (WhatsApp, SMS, hoja) en un teléfono físico. | nadie |
| 2026-10-18-backoffice-como-atlas | H7.S1.M3 | Verificación en vivo en TEST con credencial y segundo factor del operador real. | nadie |
| 2026-10-19-app-arreglos-del-telefono | H5.M2 | Probar el botón de PIN en el teléfono físico, también tras apagar la pantalla. | nadie |
| 2026-10-19-enlace-de-grupo-qr | H5.M1 | Tras desplegar, verificar el enlace de app con adb y la redirección /g/ en navegador. | nadie |
| 2026-10-19-enlace-de-grupo-qr | H6.M3 | Recorrer enlace y QR en dos teléfonos reales. | nadie |
| 2026-10-21-rediseno-bancario | H5.S3.M1 | Perfil de rendimiento de Inicio con flutter run --profile en iPhone. | nadie |
| 2026-10-21-rediseno-bancario | H6.S2.M10 | Comprobar el marco de escaneo sobre cámara real en un teléfono. | nadie |
| 2026-10-21-rediseno-bancario | H6.S3.M5 | Comprobar la guía de cámara sobre cámara real en un teléfono. | nadie |
| 2026-10-21-rediseno-bancario | H9.S1.M1 | Compartir la galería final y abrirla en un teléfono (lo hace una persona). | nadie |
| 2026-10-27-backoffice-rediseno | H6.M5 | Verificar el bundle nuevo en el ambiente desplegado (el código ya está en el árbol). | nadie |
| 2026-10-29-rediseno-bancario-al-repo-desplegado | H1.M6 | Publicar el APK y los PR a dev/test (depende de CI y del pase a TEST). | nadie |
| 2026-10-30-autodespliegue-checkout | H1.M4 (agregada 30/10) | Solo falta la corrida real en el host tras instalar el guion; el orden esquema antes de compilar ya está en el código. | nadie |
| 2026-11-21-plan-correcciones | H3.S3.M8 | Opinión escrita de Cumplimiento sobre dos puntos del fondo. | nadie |
| 2026-11-21-plan-correcciones | H3.S8.M7 | Cumplimiento confirma los parámetros provisionales antes de operar con dinero real. | nadie |
| 2026-12-02-kong-capturas-microservicios | H6.S1.M10 | Obtener el trace de la primera falla nueva del e2e de invitación en el CI antes de corregir. | nadie |
| 2026-12-10-dec5-tanda2 | H1.S1.M6 | Solo falta comprobar en un iPhone el canje de invitación; el código está y el resto de las filas nombradas se cerraron. | nadie |
| 2026-12-13-cierre-backoffice | H3.S1.M1 | Recorrido de alta y firma con correo y TOTP en TEST desplegado. | nadie |
| 2026-12-25-e11-retencion-en-reclamo | H1.S2.M2 | El código está en la unión y todavía no en dev: depende del PR y de su CI. | ramas |
| 2026-12-25-e13-aviso-superusuarios | H1.S1.M4 | Depende de una cuenta de correo real y del ambiente TEST desplegado. | roles |
| 2026-12-25-e18-uif-eventos | H2.S2.M2 | Publicar las capturas ya miradas como artifact del CI de un PR | nadie |
| 2026-12-25-s5-kong-intermitente | H1.S1.M3 | Hace falta un rojo del CI con su trace para demostrar la causa | nadie |
| 2026-12-27-cierre-vinculos | H1.S2.M3 | Confirmación de Cumplimiento de la regla de la declaración | vinculos |
| 2026-12-27-cierre-vinculos | H2.S1.M2 | Confirmación de Cumplimiento para liberar una sola devolución | vinculos |
| 2026-12-27-tanda-seis | H1.S2.M2 | Integración y Flutter de los módulos tocados los corre la CI del PR | nadie |
| 2026-12-27-tanda-seis | H1.S2.M3 | Falta el resultado en verde de la CI | nadie |
| 2026-12-27-tanda-seis | H1.S2.M4 | PR a dev: depende de CI en verde y del visto de revisor | nadie |
| OLA-2 | H2.S4.M5 | Correr el E2E del portal contra TEST con sus credenciales. | nadie |
| OLA-2 | H2.S6.M6 | Correr el E2E de retiro con segundo factor contra TEST. | nadie |
| OLA-3 | H3.S5.M1 | Clave APNs de Apple y prueba de push en dispositivo contra TEST. | nadie |

## YA HECHA (111)

| Plan | Fila | Commit y prueba |
|---|---|---|
| 2026-10-08-endurecimiento-integral | H10.S1.M1 | efd56952bc servicios/inversiones/src/test/java/bo/aportaya/inversiones/CU120OperacionesTest.java |
| 2026-10-08-endurecimiento-integral | H10.S1.M2 | e8ad8ff5cb servicios/inversiones/src/test/java/bo/aportaya/inversiones/CU121Test.java |
| 2026-10-08-endurecimiento-integral | H10.S1.M3 | efd56952bc servicios/inversiones/src/test/java/bo/aportaya/inversiones/CU122Test.java |
| 2026-10-08-endurecimiento-integral | H10.S1.M4 | efd56952bc servicios/inversiones/src/test/java/bo/aportaya/inversiones/dominio/CalculosDeDpfTest.java |
| 2026-10-08-endurecimiento-integral | H10.S1.M5 | efd56952bc servicios/inversiones/src/test/java/bo/aportaya/inversiones/CU123FondoTest.java |
| 2026-10-08-endurecimiento-integral | H10.S1.M6 | 4bf68e14aa servicios/inversiones/src/test/java/bo/aportaya/inversiones/CU124Test.java |
| 2026-10-08-endurecimiento-integral | H10.S1.M7 | efd56952bc servicios/inversiones/src/test/java/bo/aportaya/inversiones/CU129Test.java |
| 2026-10-08-endurecimiento-integral | H11.S1.M1 | 1120a0b8fe servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/CU10CotizacionTest.java |
| 2026-10-08-endurecimiento-integral | H11.S1.M2 | 9614837968 servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/CU14CargosTest.java |
| 2026-10-08-endurecimiento-integral | H11.S1.M3 | 55e3cf4690 servicios/inversiones/src/test/java/bo/aportaya/inversiones/CU126Test.java |
| 2026-10-08-endurecimiento-integral | H11.S1.M4 | 55e3cf4690 servicios/inversiones/src/test/java/bo/aportaya/inversiones/CU125ComisionTest.java |
| 2026-10-08-endurecimiento-integral | H11.S1.M5 | 6e5d4d1364 servicios/inversiones/src/test/java/bo/aportaya/inversiones/web/InversionesReporteFiscalWebTest.java |
| 2026-10-08-endurecimiento-integral | H12.S1.M2 | efd56952bc apps/movil/test/billetera/explicacion_del_retenido_test.dart |
| 2026-10-08-endurecimiento-integral | H12.S1.M3 | 4a8b461d1a apps/movil/test/billetera/operacion_en_duda_test.dart |
| 2026-10-08-endurecimiento-integral | H12.S1.M4 | 2eee6a6102 apps/movil/test/a11y/flujos_criticos_a11y_test.dart |
| 2026-10-08-endurecimiento-integral | H12.S1.M5 | c9ea1aa886 apps/movil/test/capturas/retiro_en_espera_capturas_test.dart |
| 2026-10-08-endurecimiento-integral | H13.S1.M1 | 2802f7d8d0 servicios/aportes/src/test/java/bo/aportaya/aportes/CU132ConciliacionTest.java |
| 2026-10-08-endurecimiento-integral | H13.S1.M2 | 9614837968 plataforma/comun-pruebas/src/test/java/bo/aportaya/plataforma/pruebas/seguridad/MatrizDeAutorizacionContratoTest.java |
| 2026-10-08-endurecimiento-integral | H13.S1.M5 | 9290be9f55 despliegue/alertas/test_avisos.py |
| 2026-10-08-endurecimiento-integral | H13.S1.M6 | bf32dca121 servicios/garantia/src/test/java/bo/aportaya/garantia/CU27ReclamoEnCursoTest.java |
| 2026-10-08-endurecimiento-integral | H14.S1.M4 | 70020352c1 apps/backoffice/e2e-real/recorrido-del-ciclo.real.ts |
| 2026-10-08-endurecimiento-integral | H16.S1.M1 | e8ad8ff5cb servicios/grupos/src/test/java/bo/aportaya/grupos/CU20LimiteDelPilotoTest.java |
| 2026-10-08-endurecimiento-integral | H16.S1.M2 | ce4bfe8634 servicios/grupos/src/test/java/bo/aportaya/grupos/CU69PausaDelPilotoTest.java |
| 2026-10-08-endurecimiento-integral | H2.S1.M1 | efd56952bc servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/dominio/CuadrarPartidasPropiedadTest.java |
| 2026-10-08-endurecimiento-integral | H2.S1.M2 | efd56952bc servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/CU12DobleGastoTest.java |
| 2026-10-08-endurecimiento-integral | H2.S1.M3 | efd56952bc servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/CU10IdempotenciaTest.java |
| 2026-10-08-endurecimiento-integral | H2.S1.M4 | d515dadb72 servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/CU24EventosReinicioTest.java |
| 2026-10-08-endurecimiento-integral | H2.S1.M5 | 97f70ddaa6 servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/CU12ProyeccionTest.java |
| 2026-10-08-endurecimiento-integral | H3.S1.M1 | efd56952bc packages/simulado/pruebas/ejemplos-contra-esquema.spec.ts |
| 2026-10-08-endurecimiento-integral | H3.S1.M2 | efd56952bc herramientas/proveedor_simulado/test_proveedor.py |
| 2026-10-08-endurecimiento-integral | H3.S1.M3 | efd56952bc herramientas/proveedor_simulado/test_escenario_publicado.py |
| 2026-10-08-endurecimiento-integral | H3.S1.M4 | 70020352c1 apps/backoffice/e2e-real/recorrido-del-ciclo.real.ts |
| 2026-10-08-endurecimiento-integral | H3.S1.M5 | ae358b3fe3 servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/ArranqueProduccionTest.java |
| 2026-10-08-endurecimiento-integral | H4.S1.M1 | efd56952bc servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/CU10IdempotenciaTest.java |
| 2026-10-08-endurecimiento-integral | H4.S1.M2 | 123a8287b6 servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/infraestructura/ProveedorSimuladoHostilTest.java |
| 2026-10-08-endurecimiento-integral | H4.S1.M3 | 585ae244fb servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/CU13RetencionDeRetiroTest.java |
| 2026-10-08-endurecimiento-integral | H4.S1.M4 | 1120a0b8fe servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/CU11ProveedorSimuladoTest.java |
| 2026-10-08-endurecimiento-integral | H4.S1.M5 | efd56952bc servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/CU12QrTest.java |
| 2026-10-08-endurecimiento-integral | H4.S1.M6 | 4a6b2d7f8d packages/simulado/pruebas/qr-interno-vs-interoperable.spec.ts |
| 2026-10-08-endurecimiento-integral | H5.S1.M3 | e8ad8ff5cb servicios/grupos/src/test/java/bo/aportaya/grupos/CU20CreoUnGrupoTest.java |
| 2026-10-08-endurecimiento-integral | H5.S1.M4 | 4ee1faad03 servicios/grupos/src/test/java/bo/aportaya/grupos/CU69CanjeTest.java |
| 2026-10-08-endurecimiento-integral | H5.S1.M7 | e8ad8ff5cb servicios/grupos/src/test/java/bo/aportaya/grupos/CU68SustitucionTest.java |
| 2026-10-08-endurecimiento-integral | H6.S1.M1 | e8ad8ff5cb servicios/grupos/src/test/java/bo/aportaya/grupos/CU68MotorTest.java |
| 2026-10-08-endurecimiento-integral | H6.S1.M2 | e8ad8ff5cb servicios/grupos/src/test/java/bo/aportaya/grupos/CU68MotorTest.java |
| 2026-10-08-endurecimiento-integral | H6.S1.M3 | e8ad8ff5cb servicios/grupos/src/test/java/bo/aportaya/grupos/CU68MotorTest.java |
| 2026-10-08-endurecimiento-integral | H6.S1.M5 | e9120fe19e servicios/grupos/src/test/java/bo/aportaya/grupos/CU68AdmisionTest.java |
| 2026-10-08-endurecimiento-integral | H7.S1.M1 | e8ad8ff5cb servicios/grupos/src/test/java/bo/aportaya/grupos/CU69ReglamentoAlIniciarTest.java |
| 2026-10-08-endurecimiento-integral | H7.S1.M3 | efd56952bc servicios/grupos/src/test/java/bo/aportaya/grupos/web/GruposCalendarioWebTest.java |
| 2026-10-08-endurecimiento-integral | H8.S1.M1 | 2802f7d8d0 servicios/aportes/src/test/java/bo/aportaya/aportes/CU21CalendarioTest.java |
| 2026-10-08-endurecimiento-integral | H8.S1.M2 | e8ad8ff5cb servicios/garantia/src/test/java/bo/aportaya/garantia/CUCoberturaAutomaticaTest.java |
| 2026-10-08-endurecimiento-integral | H8.S1.M4 | 2802f7d8d0 servicios/entregas/src/test/java/bo/aportaya/entregas/CU133PozoCompletoTest.java |
| 2026-10-08-endurecimiento-integral | H8.S1.M5 | e8ad8ff5cb servicios/garantia/src/test/java/bo/aportaya/garantia/CUSubrogacionTest.java |
| 2026-10-24-backoffice-correccion-y-atlas | H4.S1.M5 (antes H4.B.M5) | efd56952bc packages/ui/src/exportar-listado/exportar.spec.ts ; git grep extraccion/exportaciones en apps/backoffice/src sin resultados |
| 2026-11-21-tanda2-l4l6 | H1.S3.M9 | 488b2973c8 docs/trabajo/2026-12-10-dec11-lote11/REPORTE.md ; 4ea0e6aa84 servicios/identidad/src/test/java/bo/aportaya/identidad/CU08PersonalInternoAcotadoTest.java |
| 2026-12-09-dec3-campania-recarga | H2.M1 | aaf67ea207 servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/CU10SimulacionEscenariosTest.java y CU10SimulacionSaldoMaximoTest.java |
| 2026-12-09-dec3-campania-recarga | H2.M3 | ce7e67b515 apps/movil/integration_test/recarga_en_test_vivo.dart ; 2026-10-24-recarga-simulada-hexagonal#H7.S2.M4 |
| 2026-12-09-dec4-recarga-tanda2 | H2.S1.M1 | 6ea5032e4e servicios/garantia/src/test/java/bo/aportaya/garantia/infraestructura/CifrasDeLosDuenosPorHttpTest.java ; DisolucionConCifrasRealesResilienciaTest.java |
| 2026-12-10-dec6-corr-h3c | H2.M1 | 5a95408590 servicios/grupos/src/test/java/bo/aportaya/grupos/TipoDeAcuerdoTest.java |
| 2026-12-10-dec6-corr-h3c | H7.M1 | 585ae244fb servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/RetiroMonitoreoResilienciaTest.java |
| 2026-12-10-dec6-corr-h3c | H8.M1 | 1dcae004f9 servicios/cumplimiento/src/test/java/bo/aportaya/cumplimiento/DeteccionDeFraccionamientoResilienciaTest.java |
| 2026-12-10-dec7-corr-h3 | H1.S1.M1 | a17bc266e8 servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/consumo/ConsumidorDeComisionDevueltaKafkaTest.java |
| 2026-12-10-dec7-corr-h3 | H1.S1.M5 | 1d035ee505 servicios/transparencia/src/test/java/bo/aportaya/transparencia/GrupoPerfectoAlCerrarseElCicloResilienciaTest.java |
| 2026-12-13-cierre-backoffice | H2.S1.M1 | 6efd19573c servicios/identidad/src/test/java/bo/aportaya/identidad/CU04TripleFactorRenovacionTest.java |
| 2026-12-13-cierre-backoffice | H2.S1.M2 | 095f8f755a apps/backoffice/e2e/visual-mensajeria-l11.e2e.ts ; docs/trabajo/2026-12-25-backoffice-visuales/REPORTE.md 11/11 |
| 2026-12-13-cierre-backoffice | H2.S1.M3 | b1ebbb58d4 apps/backoffice/e2e/visual-guia-procedimientos.e2e.ts ; 2026-12-25-backoffice-visuales#H1.S2 |
| 2026-12-25-e1-corrida-4-dinero | H1.S1.M4 | d2060b89ad; servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/CU12TransferenciaConfirmadaTest.java; 2026-12-27-tanda-cinco (CI 52142824688, d2060b89ad) |
| 2026-12-25-e1-corrida-4-dinero | H1.S1.M5 | d2060b89ad; apps/movil/test/unidad/destinos_vivos_test.dart; .github/workflows/ci.yml; 2026-12-27-tanda-cinco (CI 52142824688, d2060b89ad) |
| 2026-12-25-e1-corrida-4-dinero | H1.S1.M6 | d2060b89ad; servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/CU12TransferenciaConfirmadaTest.java; 2026-12-27-tanda-cinco (CI 52142824688, d2060b89ad) |
| 2026-12-25-e1-dinero-servidor | H4.S2.M10 | 417ba10459; servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/CU12ContraTarifasRealTest.java |
| 2026-12-25-e1-dinero-servidor | H4.S2.M11 | 417ba10459; servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/dominio/puertos/CuentaEnEsperaTest.java; servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/CU11RetiroRechazadoTest.j |
| 2026-12-25-e1-dinero-servidor | H4.S2.M9 | 417ba10459; servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/CU12PagoANegocioPorQrTest.java |
| 2026-12-25-e1-dinero-servidor | H6.S1.M2 | a728dfb86c; scripts/test_registrar_esquemas.py; registrar_esquemas.py extraer --verificar corrido hoy: 299/299, 0 deriva |
| 2026-12-25-e1-negocio-frenado | H1.S1.M1 | 6b9336a0e6; servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/socios/CU149NegocioFrenadoTest.java |
| 2026-12-25-e1-negocio-frenado | H1.S1.M2 | 6b9336a0e6; servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/socios/CU149NegocioFrenadoTest.java; servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/consumo/FrenoDeSocioPactoCont |
| 2026-12-25-e1-negocio-frenado | H1.S1.M3 | 6b9336a0e6; servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/socios/CU149NegocioFrenadoTest.java |
| 2026-12-25-e1-negocio-frenado | H1.S1.M4 | 6b9336a0e6; servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/socios/CU149NegocioFrenadoTest.java |
| 2026-12-25-e1-negocio-frenado | H1.S1.M5 | 6b9336a0e6; servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/socios/CU149NegocioFrenadoTest.java |
| 2026-12-25-e1-negocio-frenado | H1.S1.M6 | 6b9336a0e6; servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/socios/CU149NegocioFrenadoTest.java |
| 2026-12-25-e1-negocio-frenado | H1.S1.M7 | 6b9336a0e6; servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/socios/CU149NegocioFrenadoTest.java; 2026-12-27-tanda-cinco (CI 52142824688, d2060b89ad) |
| 2026-12-25-e1-retiros-de-negocio-despachados | H1.S1.M10 | 0de9729ec2; servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/socios/FrenoPorHttpTest.java; 2026-12-27-tanda-cinco (CI 52142824688, d2060b89ad) |
| 2026-12-25-e1-retiros-de-negocio-despachados | H1.S1.M5 | 6b9336a0e6; servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/socios/CU149DespachoDeNegocioTest.java; 2026-12-27-tanda-cinco (CI 52142824688, d2060b89ad) |
| 2026-12-25-e1-retiros-de-negocio-despachados | H1.S1.M6 | 6b9336a0e6; servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/socios/CU149DespachoDeNegocioTest.java; 2026-12-27-tanda-cinco (CI 52142824688, d2060b89ad) |
| 2026-12-25-e1-retiros-de-negocio-despachados | H1.S1.M7 | 6b9336a0e6; servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/socios/CU149DespachoDeNegocioTest.java; 2026-12-27-tanda-cinco (CI 52142824688, d2060b89ad) |
| 2026-12-25-e1-retiros-de-negocio-despachados | H1.S1.M8 | b1cad0a04c; servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/socios/CU149FirmaConVinculoTest.java; servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/socios/VinculosPorHttpTest.j |
| 2026-12-25-e1-retiros-de-negocio-despachados | H1.S1.M9 | 6b9336a0e6; servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/socios/CU149NegocioFrenadoTest.java; 2026-12-27-tanda-cinco (CI 52142824688, d2060b89ad) |
| 2026-12-25-e11-avisos-con-lo-justo | H1.S1.M4 | 48e1de774b (ancestro de d2060b89ad); servicios/grupos/src/test/java/bo/aportaya/grupos/CU65RepartoDelCierreTest.java |
| 2026-12-25-e11-libro-asientos | H3.S1.M3 | 9614837968 (ancestro de d2060b89ad); servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/CU192ControlTest.java |
| 2026-12-25-e11-reparto-del-cierre | H1.S4.M4 | 56357d2b3a; servicios/grupos/src/test/java/bo/aportaya/grupos/CU65RepartoDelCierreTest.java |
| 2026-12-25-e11-retiro-con-cuota-vencida | H1.S1.M6 | e0a23364fb; servicios/grupos/src/test/java/bo/aportaya/grupos/CU65RetiroConCuotaVencidaTest.java (alta 2a08233fbd en dev) |
| 2026-12-25-e11-turno-devuelto | H1.S2.M2 | 563ab091d3; servicios/grupos/src/test/java/bo/aportaya/grupos/CU65DeQuienEsElTurnoDevueltoTest.java (ancestro de d2060b89ad) |
| 2026-12-25-e12q-avisos-de-resoluciones | H3.S2.M2 | 08ee547611 servicios/tarifas/src/test/java/bo/aportaya/tarifas/CU34AvisoDeTarifarioTest.java |
| 2026-12-25-e15-contabilidad-extracto | H2b.S1.M2 | 8c149e3ae1; servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/CU193MesCerradoTest.java |
| 2026-12-25-e17-acceso-personas | H3.S1.M1 | 805e3178ee docs/trabajo/2026-12-25-e17-acceso-personas/evidencia/h3-ingreso-con-intentos-ajenos.txt; servicios/identidad/src/test/java/bo/aportaya/identidad/CU04FrenoDeIngresoTest.java |
| 2026-12-25-e17-acceso-personas | H3.S1.M2 | 6efd19573c servicios/identidad/src/test/java/bo/aportaya/identidad/CU04FrenoDeIngresoTest.java |
| 2026-12-25-e17-acceso-personas | H3.S1.M3 | 6efd19573c servicios/identidad/src/test/java/bo/aportaya/identidad/CU04FrenoDeIngresoTest.java |
| 2026-12-25-e17-acceso-personas | H3.S1.M4 | 6efd19573c servicios/identidad/src/test/java/bo/aportaya/identidad/CU04FrenoDeIngresoTest.java |
| 2026-12-25-e5-soporte | H6.S1.M7 | 8d13a6674e servicios/cumplimiento/src/test/java/bo/aportaya/cumplimiento/CU52MisReclamosTest.java; apps/movil/test/widget/soporte/mis_reclamos_test.dart |
| 2026-12-25-t1-semantica-ios | H1.S1.M4 | 35a8df732f apps/movil/test/unidad/semantica_de_los_recorridos_test.dart; cierre-recorridos/evidencia/filas-viejas.txt |
| 2026-12-26-e1-saldo-convive-con-1191 | H1.S1.M4 | 3b2d3310d6 servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/infraestructura/EstadoGrupoPorGrupoTest.java |
| 2026-12-26-e1-transferencia-igual-avisa | H1.S1.M5 | 8085a9c69b servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/CU12TransferenciaIgualTest.java |
| 2026-12-26-s4-dinero-app | H7.S1.M2 | bad4f3f7cd apps/movil/test/pasanaku/cuenta_destino_con_codigo_test.dart |
| 2026-12-27-cierre-vinculos | H2.S1.M1 | de28624b12 apps/backoffice/src/app/rutas/cumplimiento/coincidencias/retiros-tras-confirmar.spec.ts |
| carril-N2 | H2.S1.M1 | efd56952bc servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/CU24MonedaTest.java |
| carril-N2 | H2.S1.M4 | d515dadb72 servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/CU24EventosReinicioTest.java y CU24EventosTest.java |
| carril-N2 | H2.S1.M5 | 97f70ddaa6 servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/CU12ProyeccionTest.java |
| carril-Q | H1.M1 | efd56952bc servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/CUAperturaDeBilleterasTest.java |
| carril-Q | H1.M2 | efd56952bc servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/consumo/ConsumidorDeAperturasKafkaTest.java |
| carril-Q | H1.M3 | efd56952bc servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/CUAperturaYAporteTest.java |
| carril-Q | H2.M1 | 858d8ba1ff servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/infraestructura/HechosPorHttpPorUsuarioTest.java |
| carril-Q | H3.M1 | efd56952bc servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/CUAporteNoAplicadoTest.java |
| carril-Q | H3.M2 | e50dd4fce4 servicios/aportes/src/test/java/bo/aportaya/aportes/CU21CompensaTest.java |
