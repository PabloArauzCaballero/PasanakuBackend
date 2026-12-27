# Verificación de las tareas que figuraban abiertas

- Fecha: 2026-12-27 · Rama: `claude/f1-verificar-pendientes-20261227`, desde dev 01862b914 · Lista: 221 tareas (el archivo trae una más que las 220 anunciadas)
- Resultado: **31** pasan a HECHO, **1** a DESCARTADO, **7** ya estaban en DESCARTADO en la última versión de su plan y **182** siguen abiertas (16 de ellas dudosas).

## Cómo se comprobó

- HECHO solo si el criterio de la fila se cumple entero y hay prueba concreta. En la duda, la fila queda como estaba.
- La corrida de CI de referencia es la 52131233996 (SHA 4a458dfd2, el mismo árbol que dev 01862b914). Se miraron los registros de sus trabajos: las suites se ejecutaron, no salieron de caché, y no hay errores.
- El registro de la CI dice qué suite corrió y si pasó, no el nombre de cada clase. Cuando acá se nombra una clase de Java, está en dev dentro de una suite que corrió entera y en verde.
- No se corrieron pruebas en esta máquina. No se tocó el texto de ninguna tarea, criterio ni prueba: solo la columna de estado.
- Los avances que declaran los REPORTE.md y los estados de cada historia no se recalcularon.

## Pasan a HECHO o DESCARTADO

| Plan | Tarea | Estado anterior | Estado nuevo | Evidencia |
|---|---|---|---|---|
| 2026-12-25-e1-cuota-tras-recuperar-clave | H1.S1.M6 | A MEDIAS | DESCARTADO | El dueño decidió el 27/12/2026 que pagar la cuota con saldo no pide código (`2026-12-26-tanda-tres/REPORTE.md`). Esta tarea probaba con servicios reales una excepción a ese código |
| 2026-12-25-e1-dinero-servidor | H6.S1.M2 | A MEDIAS | HECHO | Los generadores corren con `--verificar` y no hay deriva, tampoco en los esquemas de eventos: trabajos «La bóveda y el esquema no divergen» y «Contratos y clientes generados», corrida 52131233996 (SHA 4a458dfd2, mismo árbol que dev 01862b914) |
| 2026-12-25-e11-avisos-con-lo-justo | H1.S1.M4 | A MEDIAS | HECHO | #1089 en dev. `evidencia/regresion.txt` sin fallas y suites de `grupos` y `entregas` en verde en la corrida 52131233996 (SHA 4a458dfd2, mismo árbol que dev 01862b914) |
| 2026-12-25-e11-libro-asientos | H3.S1.M3 | A MEDIAS | HECHO | Reporte escrito. PR #1076 abierto y fusionado (4711bc003) |
| 2026-12-25-e11-reparto-del-cierre | H1.S4.M4 | A MEDIAS | HECHO | La rama `-h12` entró a dev con el PR #1159 |
| 2026-12-25-e11-rescate-de-inversion | H2.S1.M3 | A MEDIAS | HECHO | PR #1007 aprobado por R1 (6243b993f), en dev con #1063; corrida 51763189769 en verde |
| 2026-12-25-e11-retiro-con-cuota-vencida | H1.S1.M6 | A MEDIAS | HECHO | PR #1159 en dev; suites en verde en la corrida 52131233996 (SHA 4a458dfd2, mismo árbol que dev 01862b914) |
| 2026-12-25-e11-reversar-un-reverso | H1.S1.M8 | TODO | HECHO | PR #1161 en dev, aprobado sobre el commit exacto 5284449ba. Lo revisó R5 y no R1: así lo dice también su REPORTE |
| 2026-12-25-e11-turno-devuelto | H1.S2.M2 | A MEDIAS | HECHO | PR #1078 abierto (es lo que pide el criterio). Se cerró sin fusionar y su código entró por la unión: `CU65TurnoDevueltoTest` está en dev |
| 2026-12-25-e12-autenticador | H6.S1.M7 | BLOQUEADO | HECHO | `2026-12-25-e12b-correo-verificado/evidencia/recorrido-real.txt`: identidad, Kafka y notificaciones reales, correo recibido en un Gmail local (4 pedidos, 4 enviados). Código en dev con #1097 y #1103. El correo real en TEST es otra tarea |
| 2026-12-25-e12x-corrida-6 | H1.S2.M4 | A MEDIAS | HECHO | Corrida 51850111371 de #1173 (f95c8e99a) y corrida 52131233996 (SHA 4a458dfd2, mismo árbol que dev 01862b914): suites de Java con 0 fallas |
| 2026-12-25-e12x-corrida-6 | H1.S2.M6 | A MEDIAS | HECHO | Corrida 51850111371 de #1173 (f95c8e99a), en verde; en la 52131233996, 2.690 pruebas de la app, 0 fallas |
| 2026-12-25-e15-contabilidad-extracto | H2.S1.M1 | A MEDIAS | HECHO | `CU24ComisionConPlanRealTest` (con el plan sembrado; devuelta deja cero) y `CU24MatrizContableTest`, en la suite de `nucleo-financiero`: corrida 52131233996 (SHA 4a458dfd2, mismo árbol que dev 01862b914) |
| 2026-12-25-e15-contabilidad-extracto | H2.S1.M10 | A MEDIAS | HECHO | `-h18` en dev. `CU24ComisionConPlanRealTest`, caso del devengo republicado; suites completas de `nucleo-financiero` y `tarifas`: corrida 52131233996 (SHA 4a458dfd2, mismo árbol que dev 01862b914) |
| 2026-12-25-e15-contabilidad-extracto | H2.S1.M6 | A MEDIAS | HECHO | `GuardiaDeAsientosDeSociosTest` en verde en la corrida 52131233996 (SHA 4a458dfd2, mismo árbol que dev 01862b914); `docker-compose.coolify.yml` trae `CONSUMO_DE_SOCIOS_HABILITADO` en `true` |
| 2026-12-25-e15-contabilidad-extracto | H2.S1.M9 | A MEDIAS | HECHO | `CU12AsientoDeTransferenciaTest`, con el caso en que la base rechaza el segundo asiento: corrida 52131233996 (SHA 4a458dfd2, mismo árbol que dev 01862b914) |
| 2026-12-25-e15-contabilidad-extracto | H4.S1.M12 | A MEDIAS | HECHO | `-h20` en dev. `CU15CuentaNuevaTest` y `descarga_del_extracto_test.dart`: corrida 52131233996 (SHA 4a458dfd2, mismo árbol que dev 01862b914) |
| 2026-12-25-e15-contabilidad-extracto | H4.S2.M1 | A MEDIAS | HECHO | Pruebas de la pantalla, la lista y la descarga del extracto (carga, vacío, error y datos) en verde, corrida 52131233996. En un teléfono real no se probó y el criterio no lo pide |
| 2026-12-25-e15-corrida-10 | H1.S1.M4 | A MEDIAS | HECHO | Todas las suites de los servicios sobre la unión final: corrida 52131233996 (SHA 4a458dfd2, mismo árbol que dev 01862b914) |
| 2026-12-25-e15-corrida-10 | H1.S1.M5 | A MEDIAS | HECHO | Corrida 52131233996: lint, tipos, pruebas de los tres frentes y de la app, y accesibilidad (36), 0 fallas |
| 2026-12-25-e15-corrida-10 | H1.S1.M6 | A MEDIAS | HECHO | En dev #995, #1076, #1186 (la 203), la `-h16` de E5 y la corrida 9 (2f73f64ad es antecesor); las mismas pruebas en verde en la corrida 52131233996 |
| 2026-12-25-e15-tramo-2b | H1.S1.M7 | A MEDIAS | HECHO | `integrationTest` de los 15 servicios ejecutado, no tomado de caché, 0 fallas: corrida 52131233996 (SHA 4a458dfd2, mismo árbol que dev 01862b914) |
| 2026-12-25-e18-uif-eventos | H2.S2.M2 | A MEDIAS | HECHO | Las 30 capturas (5 estados, 3 anchos, 2 temas) del artifact `backoffice-capturas-…-parte-3` de la corrida 52131233996 se miraron otra vez en esta verificación; `visual-operaciones-uif` falla si la consola tiene errores inesperados y pasó |
| 2026-12-25-e4-corrida-5 | H1.S1.M3 | A MEDIAS | HECHO | Corrida 51843052994 de #1169 (3d06cb021): los corredores de todos los servicios y la plataforma, 0 fallas |
| 2026-12-25-e4-corrida-5 | H1.S1.M6 | A MEDIAS | HECHO | Corrida 51843052994 de #1169 (3d06cb021), en verde |
| 2026-12-25-e5-soporte | H6.S1.M2 | TODO | HECHO | El consumidor está en dev por otra rama. `CU155AccesoQueSeQuitaKafkaTest` y `CU155CambioSinAplicarKafkaTest`, con Kafka real y el rol `svc_conversaciones`, están en la suite `conversaciones:integrationTest`, en verde en la corrida 52131233996 (SHA 4a458dfd2, mismo árbol que dev 01862b914). Esquema: `publicidad.miembro_de_socio_actualizado` |
| 2026-12-25-restitucion-pendiente | H1.S1.M4 | A MEDIAS | HECHO | ALR-19 en dev. `2026-12-25-alarma-de-restituciones/evidencia/conteo.txt`: a las 2 h, 0; a las 25 h, 1. El paso de alarmas con el rol real pasa en la corrida 52131233996 |
| 2026-12-25-t1-semantica-ios | H1.S1.M4 | A MEDIAS | HECHO | Trabajo «App — navegación en simulador iOS» en verde, corrida 52131233996 |
| 2026-12-26-e1-saldo-convive-con-1191 | H1.S1.M4 | TODO | HECHO | `nucleo-financiero` completo y `testBarrido`, 0 fallas: corrida 52131233996 (SHA 4a458dfd2, mismo árbol que dev 01862b914) |
| 2026-12-26-e1-transferencia-igual-avisa | H1.S1.M5 | A MEDIAS | HECHO | `nucleo-financiero` completo (con `CU12TransferenciaIgualTest`), `testBarrido`, `lint` y `test:front`, 0 fallas: corrida 52131233996 (SHA 4a458dfd2, mismo árbol que dev 01862b914) |
| 2026-12-26-e13-ultima-union-para-test | H1.S1.M6 | TODO | HECHO | Corrida 51907187024 de #1196 (a2145cef3), en verde |
| 2026-12-26-s4-dinero-app | H7.S1.M2 | A MEDIAS | HECHO | Suite completa de la app en verde: 2.690 pruebas, corrida 52131233996; incluye `cuenta_destino_con_codigo_test.dart` («la rechazada se corrige acá») |

## Siguen abiertas

| Lo destraba | Tareas |
|---|---|
| Código, otra sesión | 88 |
| Código | 51 |
| Prueba con servicios reales | 16 |
| Decisión del dueño | 14 |
| Servidor | 7 |
| Revisión de otra persona | 6 |

Ninguna espera hoy solo a un proveedor.

| Plan | Tarea | Estado | Lo destraba | Qué falta |
|---|---|---|---|---|
| 2026-12-24-caos | H5.S1.M5 | BLOQUEADO | Decisión del dueño | Contabilidad y el dueño: cuál es la contrapartida del reembolso de un cobro por QR |
| 2026-12-24-caos | H5.S1.M6 | BLOQUEADO | Decisión del dueño | Publicar esos dos hechos o quitar los oyentes |
| 2026-12-24-caos | H5.S1.M7 | TODO | Código | Guardar un registro que se pueda consultar |
| 2026-12-25-a1-auditoria | H4.S2.M1 | A MEDIAS | Prueba con servicios reales | Correr el recorrido con los servicios juntos sobre el dev actual. Las pruebas de cada servicio están en verde, pero la fila pide el recorrido |
| 2026-12-25-a1-auditoria | H4.S2.M2 | A MEDIAS | Prueba con servicios reales | Correr el recorrido con los servicios juntos sobre el dev actual. Las pruebas de cada servicio están en verde, pero la fila pide el recorrido |
| 2026-12-25-a1-auditoria | H4.S3.M11 | A MEDIAS | Prueba con servicios reales | Correr el recorrido con los servicios juntos sobre el dev actual. Las pruebas de cada servicio están en verde, pero la fila pide el recorrido |
| 2026-12-25-a1-auditoria | H4.S3.M2 | A MEDIAS | Prueba con servicios reales | Correr el recorrido con los servicios juntos sobre el dev actual. Las pruebas de cada servicio están en verde, pero la fila pide el recorrido |
| 2026-12-25-a1-auditoria | H4.S4.M6 | TODO | Prueba con servicios reales | Correr el recorrido con los servicios juntos sobre el dev actual. Las pruebas de cada servicio están en verde, pero la fila pide el recorrido |
| 2026-12-25-a1-auditoria | H4.S4.M7 | A MEDIAS | Prueba con servicios reales | Correr el recorrido con los servicios juntos sobre el dev actual. Las pruebas de cada servicio están en verde, pero la fila pide el recorrido |
| 2026-12-25-d1-pases | H4.S1.M1 | TODO | Servidor | Reensayar el pase con el commit final de dev |
| 2026-12-25-d1-pases | H4.S1.M2 | TODO | Servidor | El pase a TEST, que ordena el dueño |
| 2026-12-25-d1-pases | H4.S1.M3 | TODO | Servidor | El pase a producción, con TEST ya verificado |
| 2026-12-25-d1-pases | H4.S1.M4 | TODO | Servidor | Se escribe al terminar los pases |
| 2026-12-25-e1-cerrar-una-clave | H1.S1.M1 | A MEDIAS | Código | Escrito en una rama que no entró a dev; falta unirla y correr sus pruebas (`-h48`) |
| 2026-12-25-e1-cerrar-una-clave | H1.S1.M2 | A MEDIAS | Código | Escrito en una rama que no entró a dev; falta unirla y correr sus pruebas (`-h48`) |
| 2026-12-25-e1-cerrar-una-clave | H1.S1.M3 | A MEDIAS | Código | Escrito en una rama que no entró a dev; falta unirla y correr sus pruebas (`-h48`) |
| 2026-12-25-e1-cerrar-una-clave | H1.S1.M4 | A MEDIAS | Código | Escrito en una rama que no entró a dev; falta unirla y correr sus pruebas (`-h48`) |
| 2026-12-25-e1-cerrar-una-clave | H1.S2.M1 | A MEDIAS | Código | Escrito en una rama que no entró a dev; falta unirla y correr sus pruebas (`-h48`) |
| 2026-12-25-e1-cerrar-una-clave | H1.S2.M3 | A MEDIAS | Código | Escrito en una rama que no entró a dev; falta unirla y correr sus pruebas (`-h48`) |
| 2026-12-25-e1-cerrar-una-clave | H1.S2.M4 | A MEDIAS | Código | Escrito en una rama que no entró a dev; falta unirla y correr sus pruebas (`-h48`) |
| 2026-12-25-e1-dinero-servidor | H4.S2.M18 | TODO | Código | DUDOSA. El servidor ya distingue los casos y `CU12TransferenciaConfirmadaTest` lo prueba. En la app no encontré texto propio para AP-CU12-19, 21 y 22, y el criterio pide «cada caso con su mensaje» |
| 2026-12-25-e1-dinero-servidor | H4.S2.M6 | TODO | Decisión del dueño | DUDOSA. En el compose uno quedó en `true` y el otro en `false`. Con la decisión del 27/12 (pagar cuota con saldo y comprar entre personas no piden código) el dueño tiene que decir si la tarea sigue como está escrita |
| 2026-12-25-e1-dinero-servidor | H4.S2.M7 | TODO | Código | El correo del código no dice qué se autoriza |
| 2026-12-25-e1-dinero-servidor | H6.S1.M3 | A MEDIAS | Código | Cierra cuando cierren las otras filas de este plan |
| 2026-12-25-e1-movimientos-legibles | H1.S1.M1 | A MEDIAS | Código | Escrito en una rama que no entró a dev; falta unirla y correr sus pruebas (`-h53`) |
| 2026-12-25-e1-movimientos-legibles | H1.S1.M2 | A MEDIAS | Código | Escrito en una rama que no entró a dev; falta unirla y correr sus pruebas (`-h53`) |
| 2026-12-25-e1-sin-importes-en-la-bitacora | H1.S1.M1 | A MEDIAS | Código | DUDOSA. Escrito en una rama que no entró a dev; falta unirla y correr sus pruebas (`-h50`). Una parte parecida entró con el plan `2026-12-27-g4-avisos`: conviene comparar qué queda |
| 2026-12-25-e1-sin-importes-en-la-bitacora | H1.S1.M2 | A MEDIAS | Código | DUDOSA. Escrito en una rama que no entró a dev; falta unirla y correr sus pruebas (`-h50`). Una parte parecida entró con el plan `2026-12-27-g4-avisos`: conviene comparar qué queda |
| 2026-12-25-e1-sin-importes-en-la-bitacora | H1.S1.M3 | A MEDIAS | Código | DUDOSA. Escrito en una rama que no entró a dev; falta unirla y correr sus pruebas (`-h50`). Una parte parecida entró con el plan `2026-12-27-g4-avisos`: conviene comparar qué queda |
| 2026-12-25-e10-errores-latencia | H1.S2.M1 | TODO | Código, otra sesión | Lo construye `claude/f1-cierre-links-20261227`. |
| 2026-12-25-e10-errores-latencia | H1.S2.M2 | TODO | Código, otra sesión | Lo construye `claude/f1-cierre-links-20261227`. |
| 2026-12-25-e10-errores-latencia | H4.S1.M1 | TODO | Código, otra sesión | Lo construye `claude/f1-cierre-links-20261227`. |
| 2026-12-25-e10-errores-latencia | H4.S1.M2 | TODO | Código, otra sesión | Lo construye `claude/f1-cierre-links-20261227`. |
| 2026-12-25-e10-errores-latencia | H4.S1.M3 | TODO | Código, otra sesión | Lo construye `claude/f1-cierre-links-20261227`. |
| 2026-12-25-e10-errores-latencia | H5.S1.M1 | TODO | Código, otra sesión | Lo construye `claude/f1-cierre-links-20261227`. |
| 2026-12-25-e10-errores-latencia | H5.S1.M2 | TODO | Código, otra sesión | Lo construye `claude/f1-cierre-links-20261227`. |
| 2026-12-25-e10-errores-latencia | H5.S1.M3 | TODO | Código, otra sesión | Lo construye `claude/f1-cierre-links-20261227`. |
| 2026-12-25-e11-asiento-de-transferencias | H1.S2.M1 | A MEDIAS | Código, otra sesión | Lo construye `claude/f1-cierre-contabilidad-20261227`. La billetera por línea todavía no está en dev |
| 2026-12-25-e11-asiento-de-transferencias | H1.S2.M2 | A MEDIAS | Código, otra sesión | Lo construye `claude/f1-cierre-contabilidad-20261227`. La billetera por línea todavía no está en dev |
| 2026-12-25-e11-bandeja-de-retiros | H1.S2.M3 | A MEDIAS | Decisión del dueño | DUDOSA. Esta rama no entró; #1129 puso en dev una bandeja con otro diseño para lo mismo. Decir si alcanza y se descarta, o si se une |
| 2026-12-25-e11-bandeja-de-retiros | H1.S3.M1 | A MEDIAS | Decisión del dueño | DUDOSA. Esta rama no entró; #1129 puso en dev una bandeja con otro diseño para lo mismo. Decir si alcanza y se descarta, o si se une |
| 2026-12-25-e11-bandeja-de-retiros | H1.S3.M2 | A MEDIAS | Decisión del dueño | DUDOSA. Esta rama no entró; #1129 puso en dev una bandeja con otro diseño para lo mismo. Decir si alcanza y se descarta, o si se une |
| 2026-12-25-e11-retencion-en-reclamo | H1.S2.M2 | A MEDIAS | Código | Su código no está en dev |
| 2026-12-25-e12f-avisos-de-dinero | H2.S1.M4 | TODO | Código | `publicidad` todavía no publica uno de los hechos; las pruebas usan un pacto de ejemplo |
| 2026-12-25-e12j-avisos-que-faltan | H1.S1.M5 | TODO | Código | Falta quien publique los hechos; las pruebas usan un pacto de ejemplo |
| 2026-12-25-e12q-avisos-de-resoluciones | H2.S1.M1 | TODO | Código | Los hechos se publican (#1065 está en dev), pero falta el aviso a la persona |
| 2026-12-25-e12q-avisos-de-resoluciones | H2.S1.M2 | TODO | Código | El hecho se publica; falta comprobar y unir el aviso |
| 2026-12-25-e12q-avisos-de-resoluciones | H3.S2.M1 | TODO | Código | Falta el envío por tandas y la constancia. Contabilidad trae la parte de `tarifas` |
| 2026-12-25-e12q-avisos-de-resoluciones | H3.S2.M2 | TODO | Código | Falta el envío por tandas y la constancia. Contabilidad trae la parte de `tarifas` |
| 2026-12-25-e12r-simulador-de-costos | H1.S2.M3 | BLOQUEADO | Código | El simulador sigue apagado en `apps/web`. La ruta pública ya está en dev: queda encenderlo y probarlo |
| 2026-12-25-e12y-cancelar-una-votacion | H2.S1.M1 | TODO | Código | Sin escribir en dev |
| 2026-12-25-e12y-cancelar-una-votacion | H2.S1.M2 | TODO | Código | Sin escribir en dev |
| 2026-12-25-e12y-cancelar-una-votacion | H2.S1.M3 | TODO | Código | Sin escribir en dev |
| 2026-12-25-e12y-cancelar-una-votacion | H2.S2.M1 | TODO | Código | Sin escribir en dev |
| 2026-12-25-e12y-cancelar-una-votacion | H2.S2.M2 | TODO | Código | Sin escribir en dev |
| 2026-12-25-e13-aviso-superusuarios | H1.S1.M4 | BLOQUEADO | Servidor | Mandar la alarma de prueba en TEST y ver el correo en una casilla. Lo hace quien despliega |
| 2026-12-25-e13-roles-segregacion | H1.S1.M2 | A MEDIAS | Código, otra sesión | Lo construye `claude/f1-cierre-roles-20261227`. |
| 2026-12-25-e13-roles-segregacion | H1.S1.M3 | TODO | Código, otra sesión | Lo construye `claude/f1-cierre-roles-20261227`. |
| 2026-12-25-e13-roles-segregacion | H1.S2.M4 | TODO | Código, otra sesión | Lo construye `claude/f1-cierre-roles-20261227`. |
| 2026-12-25-e13-roles-segregacion | H1.S2.M5 | TODO | Código, otra sesión | Lo construye `claude/f1-cierre-roles-20261227`. |
| 2026-12-25-e13-roles-segregacion | H1.S3.M18 | BLOQUEADO | Código, otra sesión | Lo construye `claude/f1-cierre-roles-20261227`. |
| 2026-12-25-e13-roles-segregacion | H1.S3.M3 | A MEDIAS | Código, otra sesión | Lo construye `claude/f1-cierre-roles-20261227`. |
| 2026-12-25-e13-roles-segregacion | H1.S4.M5 | TODO | Código, otra sesión | Lo construye `claude/f1-cierre-roles-20261227`. |
| 2026-12-25-e13-roles-segregacion | H2.S1.M3 | TODO | Código, otra sesión | Lo construye `claude/f1-cierre-roles-20261227`. |
| 2026-12-25-e13-roles-segregacion | H2.S1.M4 | TODO | Código, otra sesión | Lo construye `claude/f1-cierre-roles-20261227`. |
| 2026-12-25-e13-roles-segregacion | H2.S1.M5 | TODO | Código, otra sesión | Lo construye `claude/f1-cierre-roles-20261227`. |
| 2026-12-25-e13-roles-segregacion | H2.S1.M9 | BLOQUEADO | Decisión del dueño | La fila espera una decisión escrita del dueño |
| 2026-12-25-e13-roles-segregacion | H2.S2.M1 | TODO | Código, otra sesión | Lo construye `claude/f1-cierre-roles-20261227`. |
| 2026-12-25-e13-roles-segregacion | H3.S1.M1 | TODO | Código, otra sesión | Lo construye `claude/f1-cierre-roles-20261227`. |
| 2026-12-25-e13-roles-segregacion | H3.S1.M3 | TODO | Código, otra sesión | Lo construye `claude/f1-cierre-roles-20261227`. |
| 2026-12-25-e13-roles-segregacion | H4.S1.M1 | TODO | Código, otra sesión | Lo construye `claude/f1-cierre-roles-20261227`. |
| 2026-12-25-e13-roles-segregacion | H4.S1.M11 | TODO | Código, otra sesión | Lo construye `claude/f1-cierre-roles-20261227`. |
| 2026-12-25-e13-roles-segregacion | H4.S1.M3 | TODO | Código, otra sesión | Lo construye `claude/f1-cierre-roles-20261227`. |
| 2026-12-25-e13-roles-segregacion | H4.S1.M5 | TODO | Código, otra sesión | Lo construye `claude/f1-cierre-roles-20261227`. |
| 2026-12-25-e14-erp-comercial | H2.S2.M31 | TODO | Código, otra sesión | ERP y proveedores: fuera de esta verificación por encargo. No vi estas filas en los PLAN.md de las cuatro ramas de cierre: hay que asignarlas |
| 2026-12-25-e14-erp-comercial | H2.S2.M49 | TODO | Código, otra sesión | ERP y proveedores: fuera de esta verificación por encargo. No vi estas filas en los PLAN.md de las cuatro ramas de cierre: hay que asignarlas |
| 2026-12-25-e14-erp-comercial | H2.S2.M50 | TODO | Código, otra sesión | ERP y proveedores: fuera de esta verificación por encargo. No vi estas filas en los PLAN.md de las cuatro ramas de cierre: hay que asignarlas |
| 2026-12-25-e14-erp-comercial | H2.S2.M53 | TODO | Código, otra sesión | ERP y proveedores: fuera de esta verificación por encargo. No vi estas filas en los PLAN.md de las cuatro ramas de cierre: hay que asignarlas |
| 2026-12-25-e14-erp-comercial | H2.S2.M54 | TODO | Código, otra sesión | ERP y proveedores: fuera de esta verificación por encargo. No vi estas filas en los PLAN.md de las cuatro ramas de cierre: hay que asignarlas |
| 2026-12-25-e14-erp-comercial | H2.S2.M55 | TODO | Código, otra sesión | ERP y proveedores: fuera de esta verificación por encargo. No vi estas filas en los PLAN.md de las cuatro ramas de cierre: hay que asignarlas |
| 2026-12-25-e14-erp-comercial | H2.S3.M5 | TODO | Código, otra sesión | ERP y proveedores: fuera de esta verificación por encargo. No vi estas filas en los PLAN.md de las cuatro ramas de cierre: hay que asignarlas |
| 2026-12-25-e15-contabilidad-extracto | H2.S1.M7 | BLOQUEADO | Decisión del dueño | Contabilidad y el dueño: a qué cuenta vuelve la cuota por QR reembolsada |
| 2026-12-25-e15-contabilidad-extracto | H2.S1.M8 | A MEDIAS | Código, otra sesión | Lo construye `claude/f1-cierre-contabilidad-20261227`. |
| 2026-12-25-e15-contabilidad-extracto | H3.S1.M1 | A MEDIAS | Código, otra sesión | Lo construye `claude/f1-cierre-contabilidad-20261227`. |
| 2026-12-25-e15-contabilidad-extracto | H3.S1.M2 | A MEDIAS | Código, otra sesión | Lo construye `claude/f1-cierre-contabilidad-20261227`. |
| 2026-12-25-e15-contabilidad-extracto | H3.S1.M3 | A MEDIAS | Código, otra sesión | Lo construye `claude/f1-cierre-contabilidad-20261227`. |
| 2026-12-25-e15-contabilidad-extracto | H3.S1.M6 | A MEDIAS | Código, otra sesión | Lo construye `claude/f1-cierre-contabilidad-20261227`. |
| 2026-12-25-e15-contabilidad-extracto | H3.S1.M7 | A MEDIAS | Código, otra sesión | Lo construye `claude/f1-cierre-contabilidad-20261227`. |
| 2026-12-25-e15-contabilidad-extracto | H3.S1.M8 | A MEDIAS | Código, otra sesión | Lo construye `claude/f1-cierre-contabilidad-20261227`. |
| 2026-12-25-e15-contabilidad-extracto | H3.S1.M9 | TODO | Código, otra sesión | Lo construye `claude/f1-cierre-contabilidad-20261227`. |
| 2026-12-25-e15-contabilidad-extracto | H4.S1.M9 | TODO | Código, otra sesión | Lo construye `claude/f1-cierre-contabilidad-20261227`. |
| 2026-12-25-e15-contabilidad-extracto | H5.S1.M1 | TODO | Código, otra sesión | Lo construye `claude/f1-cierre-contabilidad-20261227`. |
| 2026-12-25-e15-contabilidad-extracto | H5.S1.M2 | TODO | Código, otra sesión | Lo construye `claude/f1-cierre-contabilidad-20261227`. |
| 2026-12-25-e15-contabilidad-extracto | H6.S1.M1 | TODO | Código, otra sesión | Lo construye `claude/f1-cierre-contabilidad-20261227`. |
| 2026-12-25-e15-contabilidad-extracto | H6.S1.M2 | TODO | Código, otra sesión | Lo construye `claude/f1-cierre-contabilidad-20261227`. |
| 2026-12-25-e15-contabilidad-extracto | H6.S1.M3 | TODO | Código, otra sesión | Lo construye `claude/f1-cierre-contabilidad-20261227`. |
| 2026-12-25-e16-declaracion-con-vencimiento | H1.S1.M17 | TODO | Código, otra sesión | Lo construye `claude/f1-cierre-tableros-20261227`. En su rama ya figura HECHO; falta que entre a dev |
| 2026-12-25-e16-motor-tableros | H1.S1.M4 | TODO | Código, otra sesión | Lo construye `claude/f1-cierre-tableros-20261227`. |
| 2026-12-25-e16-motor-tableros | H1.S2.M6 | TODO | Código, otra sesión | Lo construye `claude/f1-cierre-tableros-20261227`. |
| 2026-12-25-e16-motor-tableros | H1.S2.M9 | TODO | Código, otra sesión | Lo construye `claude/f1-cierre-tableros-20261227`. |
| 2026-12-25-e16-motor-tableros | H1.S3.M15 | TODO | Código, otra sesión | Lo construye `claude/f1-cierre-tableros-20261227`. |
| 2026-12-25-e16-motor-tableros | H2.S1.M4 | TODO | Código, otra sesión | Lo construye `claude/f1-cierre-tableros-20261227`. |
| 2026-12-25-e16-motor-tableros | H2.S1.M5 | TODO | Código, otra sesión | Lo construye `claude/f1-cierre-tableros-20261227`. |
| 2026-12-25-e16-motor-tableros | H3.S1.M1 | TODO | Código, otra sesión | Lo construye `claude/f1-cierre-tableros-20261227`. |
| 2026-12-25-e16-motor-tableros | H3.S1.M2 | TODO | Código, otra sesión | Lo construye `claude/f1-cierre-tableros-20261227`. |
| 2026-12-25-e16-motor-tableros | H3.S1.M3 | TODO | Código, otra sesión | Lo construye `claude/f1-cierre-tableros-20261227`. |
| 2026-12-25-e16-motor-tableros | H3.S1.M4 | TODO | Código, otra sesión | Lo construye `claude/f1-cierre-tableros-20261227`. |
| 2026-12-25-e16-motor-tableros | H3.S1.M5 | TODO | Código, otra sesión | Lo construye `claude/f1-cierre-tableros-20261227`. |
| 2026-12-25-e16-motor-tableros | H3.S1.M6 | TODO | Código, otra sesión | Lo construye `claude/f1-cierre-tableros-20261227`. |
| 2026-12-25-e16-motor-tableros | H3.S1.M7 | TODO | Código, otra sesión | Lo construye `claude/f1-cierre-tableros-20261227`. |
| 2026-12-25-e16-motor-tableros | H3.S1.M8 | TODO | Código, otra sesión | Lo construye `claude/f1-cierre-tableros-20261227`. |
| 2026-12-25-e16-motor-tableros | H3.S1.M9 | TODO | Código, otra sesión | Lo construye `claude/f1-cierre-tableros-20261227`. |
| 2026-12-25-e17-acceso-personas | H1.S1.M10 | TODO | Código | Falta el control que recorra todas las rutas |
| 2026-12-25-e17-acceso-personas | H1.S2.M2 | A MEDIAS | Código | El servidor ya manda la fecha (`disponibleDesde`); la app muestra un texto general, sin la fecha |
| 2026-12-25-e17-acceso-personas | H1.S2.M3 | A MEDIAS | Código | DUDOSA. La CI no publica las capturas de la app como artifact, que es lo que pide la prueba |
| 2026-12-25-e17-acceso-personas | H1.S3.M5 | A MEDIAS | Código, otra sesión | Lo construye `claude/f1-cierre-roles-20261227`. |
| 2026-12-25-e18-cribado-personas | H3.S2.M15 | TODO | Código | La prueba de punta a punta está en una rama que no entró |
| 2026-12-25-e4-app-marketplace | H7.S1.M2 | TODO | Prueba con servicios reales | Recorrer la app contra el servidor real |
| 2026-12-25-e4-cuenta-suspendida | H1.S2.M5 | TODO | Código | Escrito en una rama que no entró a dev; falta unirla y correr sus pruebas (`-h6`) |
| 2026-12-25-e4-cuenta-suspendida | H1.S2.M6 | TODO | Código | Escrito en una rama que no entró a dev; falta unirla y correr sus pruebas (`-h6`) |
| 2026-12-25-e4-cuenta-suspendida | H1.S3.M3 | TODO | Prueba con servicios reales | Repetir el recorrido sin dobles, después de unir la rama |
| 2026-12-25-e4-descargo-por-mora | H2.S2.M4 | TODO | Código | Falta «Anular» con motivo y segunda persona |
| 2026-12-25-e4-reclamo-que-frena | H1.S2.M2 | A MEDIAS | Prueba con servicios reales | Correr el ensayo con la cuenta real |
| 2026-12-25-e5-aviso-al-caso-de-origen | H1.S2.M1 | TODO | Código, otra sesión | Lo construye `claude/f1-cierre-roles-20261227`. |
| 2026-12-25-e5-aviso-al-caso-de-origen | H1.S2.M2 | TODO | Código, otra sesión | Lo construye `claude/f1-cierre-roles-20261227`. |
| 2026-12-25-e5-aviso-al-caso-de-origen | H2.S1.M1 | TODO | Código, otra sesión | Lo construye `claude/f1-cierre-roles-20261227`. |
| 2026-12-25-e5-aviso-al-caso-de-origen | H2.S1.M2 | TODO | Código, otra sesión | Lo construye `claude/f1-cierre-roles-20261227`. |
| 2026-12-25-e5-aviso-al-caso-de-origen | H2.S1.M3 | TODO | Código, otra sesión | Lo construye `claude/f1-cierre-roles-20261227`. |
| 2026-12-25-e5-aviso-al-caso-de-origen | H2.S1.M4 | TODO | Código, otra sesión | Lo construye `claude/f1-cierre-roles-20261227`. |
| 2026-12-25-e5-aviso-al-caso-de-origen | H2.S1.M5 | TODO | Código, otra sesión | Lo construye `claude/f1-cierre-roles-20261227`. |
| 2026-12-25-e5-aviso-al-caso-de-origen | H3.S1.M4 | TODO | Código, otra sesión | Lo construye `claude/f1-cierre-roles-20261227`. |
| 2026-12-25-e5-soporte | H7.S2.M5 | TODO | Prueba con servicios reales | Recorrerlo con `publicidad` y el núcleo reales |
| 2026-12-25-e5-soporte | H8.S1.M6 | TODO | Código, otra sesión | Lo construye `claude/f1-cierre-roles-20261227`. |
| 2026-12-25-e6-observabilidad-proveedores | H8.S1.M8 | BLOQUEADO | Servidor | DUDOSA. El recorrido de E13 (`2026-12-25-e13-aviso-superusuarios/evidencia/recorrido.txt`) usó identidad y notificaciones reales con un Gmail de mentira, y el código cambió después. Falta repetirlo; en TEST queda cerrado del todo |
| 2026-12-25-e7-kyp-proveedores | H5.S8.M13 | TODO | Código | Falta la vista en el caso |
| 2026-12-25-e7-kyp-proveedores | H5.S8.M14 | TODO | Código | Falta la operación; Cumplimiento además tiene que confirmar la regla |
| 2026-12-25-e7-vinculos-con-un-negocio | H1.S1.M1 | TODO | Código | Sin escribir en dev; depende de que `kyc` compare contra la lista |
| 2026-12-25-e7-vinculos-con-un-negocio | H1.S1.M3 | TODO | Código | Sin escribir en dev; depende de que `kyc` compare contra la lista |
| 2026-12-25-e7-vinculos-con-un-negocio | H1.S1.M4 | TODO | Código | Sin escribir en dev; depende de que `kyc` compare contra la lista |
| 2026-12-25-e7-vinculos-con-un-negocio | H1.S1.M5 | TODO | Código | Sin escribir en dev; depende de que `kyc` compare contra la lista |
| 2026-12-25-e7-vinculos-con-un-negocio | H1.S1.M6 | TODO | Código | Sin escribir en dev; depende de que `kyc` compare contra la lista |
| 2026-12-25-e7-vinculos-con-un-negocio | H1.S1.M7 | TODO | Código | Sin escribir en dev; depende de que `kyc` compare contra la lista |
| 2026-12-25-e7-vinculos-con-un-negocio | H1.S1.M8 | TODO | Código | Sin escribir en dev; depende de que `kyc` compare contra la lista |
| 2026-12-25-e8-push-anuncios | H3.S1.M7 | TODO | Código, otra sesión | Lo construye `claude/f1-cierre-links-20261227`. |
| 2026-12-25-e9-motor-links | H2.S1.M1 | TODO | Código, otra sesión | Lo construye `claude/f1-cierre-links-20261227`. |
| 2026-12-25-e9-motor-links | H2.S1.M2 | TODO | Código, otra sesión | Lo construye `claude/f1-cierre-links-20261227`. |
| 2026-12-25-e9-motor-links | H2.S1.M3 | TODO | Código, otra sesión | Lo construye `claude/f1-cierre-links-20261227`. |
| 2026-12-25-e9-motor-links | H2.S1.M4 | TODO | Código, otra sesión | Lo construye `claude/f1-cierre-links-20261227`. |
| 2026-12-25-e9-motor-links | H3.S1.M1 | TODO | Código, otra sesión | Lo construye `claude/f1-cierre-links-20261227`. |
| 2026-12-25-e9-motor-links | H3.S1.M2 | TODO | Código, otra sesión | Lo construye `claude/f1-cierre-links-20261227`. |
| 2026-12-25-e9-motor-links | H3.S1.M3 | TODO | Código, otra sesión | Lo construye `claude/f1-cierre-links-20261227`. |
| 2026-12-25-e9-motor-links | H3.S1.M4 | TODO | Código, otra sesión | Lo construye `claude/f1-cierre-links-20261227`. |
| 2026-12-25-e9-motor-links | H4.S1.M1 | TODO | Código, otra sesión | Lo construye `claude/f1-cierre-links-20261227`. |
| 2026-12-25-e9-motor-links | H4.S1.M2 | TODO | Código, otra sesión | Lo construye `claude/f1-cierre-links-20261227`. |
| 2026-12-25-e9-motor-links | H4.S1.M3 | TODO | Código, otra sesión | Lo construye `claude/f1-cierre-links-20261227`. |
| 2026-12-25-e9-motor-links | H4.S1.M4 | TODO | Código, otra sesión | Lo construye `claude/f1-cierre-links-20261227`. |
| 2026-12-25-r4-revision | H1.S1.M6 | TODO | Revisión de otra persona | Que R4 revise lo de producción |
| 2026-12-25-r6-revision-roles-erp-tableros | H3.S1.M1 | BLOQUEADO | Revisión de otra persona | Que R6 revise cuando E13, E14 y E16 terminen |
| 2026-12-25-r6-revision-roles-erp-tableros | H3.S1.M108 | TODO | Revisión de otra persona | Que R6 revise cuando E13, E14 y E16 terminen |
| 2026-12-25-r6-revision-roles-erp-tableros | H3.S1.M2 | BLOQUEADO | Revisión de otra persona | Que R6 revise cuando E13, E14 y E16 terminen |
| 2026-12-25-r6-revision-roles-erp-tableros | H3.S1.M3 | BLOQUEADO | Revisión de otra persona | Que R6 revise cuando E13, E14 y E16 terminen |
| 2026-12-25-s5-kong-intermitente | H1.S1.M3 | A MEDIAS | Código | Esperar que vuelva a fallar con la traza ya puesta: todavía no hay causa demostrada |
| 2026-12-25-t2-integracion | H1.S2.M4 | A MEDIAS | Decisión del dueño | DUDOSA. Las mismas pruebas pasan en dev, pero la fila habla de la unión de T2, que tiene ramas que no entraron. Si esa unión ya no se usa, corresponde descartarla |
| 2026-12-25-t2-integracion | H1.S2.M5 | A MEDIAS | Decisión del dueño | DUDOSA. Las mismas pruebas pasan en dev, pero la fila habla de la unión de T2, que tiene ramas que no entraron. Si esa unión ya no se usa, corresponde descartarla |
| 2026-12-25-t2-integracion | H1.S2.M6 | A MEDIAS | Decisión del dueño | DUDOSA. Las mismas pruebas pasan en dev, pero la fila habla de la unión de T2, que tiene ramas que no entraron. Si esa unión ya no se usa, corresponde descartarla |
| 2026-12-25-t2-integracion | H1.S2.M7 | A MEDIAS | Decisión del dueño | DUDOSA. Las mismas pruebas pasan en dev, pero la fila habla de la unión de T2, que tiene ramas que no entraron. Si esa unión ya no se usa, corresponde descartarla |
| 2026-12-25-t2-integracion | H3.S3.M7 | TODO | Prueba con servicios reales | Correrlo contra los servicios juntos |
| 2026-12-25-t2-integracion | H3.S3.M8 | A MEDIAS | Prueba con servicios reales | Correrlo contra los servicios juntos |
| 2026-12-25-t2-integracion | H3.S5.M10 | A MEDIAS | Prueba con servicios reales | Correrlo contra los servicios juntos |
| 2026-12-25-t2-integracion | H3.S5.M5 | A MEDIAS | Prueba con servicios reales | Correrlo contra los servicios juntos |
| 2026-12-26-e1-union-pagar-por-un-banco | H1.S1.M3 | A MEDIAS | Código | #1181 y #1125 siguen abiertos |
| 2026-12-26-e1-union-pagar-por-un-banco | H1.S1.M4 | TODO | Revisión de otra persona | #1181 y #1125 siguen abiertos y sin revisión final |
| 2026-12-26-e4-app-invitaciones | H1.S1.M5 | BLOQUEADO | Código | Falta la ruta que liste las invitaciones |
| 2026-12-26-e4-app-invitaciones | H1.S1.M6 | BLOQUEADO | Decisión del dueño | La fila espera una decisión de producto |
| 2026-12-26-e4-destinos-vivos | H1.S1.M3 | BLOQUEADO | Código | La prueba está en la rama `-h21`, que no entró |
| 2026-12-26-e4-textos-menores-288 | H1.S1.M6 | TODO | Código | Falta el dato en el contrato |
| 2026-12-26-e5-corrida-chica | H1.S1.M11 | A MEDIAS | Prueba con servicios reales | DUDOSA. Las tres partes del E2E pasan en la corrida 52131233996 (6, 585 y 579), pero no pude probar que la CI use la letra DejaVu Sans, que es lo que pide la fila |
| 2026-12-26-e5-mis-reclamos | H1.S1.M2 | A MEDIAS | Código, otra sesión | Lo construye `claude/f1-cierre-roles-20261227`. |
| 2026-12-26-s2-guia-pase-completo | H1.S3.M7 | A MEDIAS | Servidor | Correr las cuatro etapas del pase con servicios de verdad |
| 2026-12-26-tanda-tres | H1.S1.M4 | TODO | Decisión del dueño | DUDOSA. En la corrida 52056157359 el agregado de ADR-044 terminó en verde, que es el criterio, pero la corrida entera quedó en rojo por el simulador de iPhone. Después se arregló |
| 2026-12-26-tanda-tres | H1.S1.M5 | TODO | Prueba con servicios reales | Los cuatro commits son antecesores de dev; falta que termine en verde la corrida de dev 52143406804 |
| 2026-12-27-g3-mora | H1.S5.M7 | PENDIENTE | Código | Falta su propio plan |

## Ya estaban descartadas

La lista las contaba porque otra versión de su plan decía TODO. No se cambió nada.

- 2026-12-25-e12q-avisos-de-resoluciones H3.S1.M1
- 2026-12-25-e12q-avisos-de-resoluciones H3.S1.M2
- 2026-12-25-e12q-avisos-de-resoluciones H3.S1.M3
- 2026-12-25-e5-autorizar-reversos H1.S2.M3
- 2026-12-25-e8-push-anuncios H2.S3.M1
- 2026-12-25-e8-push-anuncios H2.S3.M2
- 2026-12-26-e5-corrida-chica H1.S1.M9

## Para que las revise otra persona

- Las que dicen DUDOSA en la tabla de arriba.
- `e11-reversar-un-reverso` H1.S1.M8: la fila pide a R1 y la revisó R5.
- `e11-turno-devuelto` H1.S2.M2: el PR se abrió, pero su código entró por otro.
- `e12-autenticador` H6.S1.M7: el correo llegó a un Gmail local, no a una casilla real.
