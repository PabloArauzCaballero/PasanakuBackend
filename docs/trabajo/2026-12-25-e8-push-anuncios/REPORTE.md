> **AVANCE: 53 / 56 — 94.6 %.** #978, #998 y #999 están en `dev`; la bandeja y los anuncios, unidos en esta rama.

# Reporte — E8: push que dice lo que pasó, campañas con medición y anuncios

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e8-push-anuncios-20261225-h2`, con #998 unido
- Peldaño alcanzado: H1 en `TESTED`, con capturas miradas, contra un proveedor de push doble. Nada llegó a un teléfono. H2 en `TESTED`: backend con PostgreSQL real, pantallas contra un doble de la API. De H3, la entrega, la liquidación, la factura y los topes en `TESTED` con PostgreSQL y Kafka reales.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Cada hecho del catálogo con push tiene texto propio, sin cifras ni variables; deuda y sanciones van en neutro | `gradlew :servicios:notificaciones:test` | PASS · `evidencia/h1.txt` |
| H1.S1.M2 | El push sale con el texto y la pantalla de su hecho | `integrationTest --tests '*PushDelChat*' --tests '*PushPorHecho*'` | PASS |
| H1.S1.M3 | La bandeja guarda la misma pantalla en `url_accion` | `PushDelChatResilienciaTest` | PASS |
| H1.S1.M4 | La franja de envío rige en hora de La Paz | `VentanaDeEnvioTest` | PASS |
| H1.S1.M5 | Lo mismo con el rol `svc_notificaciones`, con `ComoElServicio` y `dev` unido (#989 incluido) | `PushPorHechoRolRealResilienciaTest` | PASS |
| H1.S2.M1 | Crear y listar campañas aceptan el permiso de quien gestiona | `:servicios:publicidad:webTest` | PASS |
| H1.S1.M6 | La app abre los diez destinos que manda el servidor y rechaza desconocidos o manipulados | `flutter test test/unidad/ruta_del_aviso_test.dart` | PASS |
| H1.S2.M4 | El permiso del administrador no abre altas, expedientes, usuarios ni cuentas de socios | `webTest --tests '*AdministrarPublicidad*'` | PASS, 26 rutas en 403 |
| H1.S2.M5 | Capturas por permiso, en tres anchos y dos temas | `visual-campanas-por-permiso.e2e.ts` | PASS, miradas |
| H1.S2.M2 | El administrador ve Publicidad; no aprueba ni modera | `matriz-de-roles.spec` + siembra dos veces | PASS |
| H1.S2.M3 | Quien crea ve sus campañas, sin «Revisar» | `pantalla-de-campanas.spec` | PASS |
| H2.S1.M1 | ADR-086 y CU-180 a CU-182 | `verificar_boveda.py` | PASS · `evidencia/h2-avisos.txt` |
| H2.S1.M2 | Modelo de campaña, destinatario, permiso y política | `aplicar.sql` dos veces | PASS |
| H2.S1.M4 | Quien escribe el aviso no lo aprueba; corregirlo lo vuelve a borrador | `--tests '*CU180*'` | PASS |
| H2.S1.M5 | Una vez por persona, con dos réplicas y con corte a la mitad | `--tests '*CU181*'` | PASS |
| H2.S1.M6 | Descanso y tope configurables | `PoliticaDeMarketing` | PASS |
| H2.S1.M7 | Números con definición; la conversión se cuenta con el pago aplicado en el mayor | `--tests '*CU182*' '*PermisoYConversion*'` | PASS |
| H2.S1.M8 | 401 y 403 por operación | `CampanasPushWebTest` | PASS, 24 |
| H2.S2.M1 a M4 | Lista, editor con vista previa, prueba, aprobación, resultados, menú y capturas | specs + `visual-avisos.e2e.ts` | PASS |
| H2.S1.M3 | La persona da y retira el permiso; queda versión, huella, fecha y origen, y `notificaciones` se entera por evento | `--tests '*CU181*'` | PASS · `evidencia/h2-permiso.txt` |
| H4.S1.M4 | La persona lee sus avisos en la app, con la publicidad aparte y el contador en la campana, aunque el push no haya salido (CU-184) | `integrationTest --tests '*CU184*'` + `flutter test test/notificaciones` | PASS · `evidencia/h4-bandeja.txt` |
| H4.S1.M2 | La app permite y retira el permiso con un interruptor, apagado por omisión | `flutter test test/identidad/permiso_de_avisos_test.dart` | PASS |
| H4.S1.M1 | La app muestra el anuncio marcado «Publicidad» en Inicio y Grupos, lo pide recién a la vista, una vez por sesión, y cuenta el toque; si falla no se ve nada | `flutter test test/anuncios test/goldens/e8_anuncio_visual_test.dart` | PASS contra dobles, goldens miradas · `evidencia/h4-anuncio-y-toque.txt` |
| H4.S1.M3 | La app informa el toque de un aviso comercial, una vez y con sesión | `flutter test test/unidad/toques_de_campana_test.dart` | PASS contra dobles |
| H3.S1.M1 y M2 | Lugares y públicos en palabras; imagen validada por contenido | `--tests '*CU183*'` | PASS · `evidencia/h3-anuncios-gestion.txt` |
| H3.S1.M3 | Vistas, personas, toques y porcentaje; sin vistas dice «sin medición» | `--tests '*CU183*' '*Desempeno*'` | PASS |
| H3.S1.M4 | Lista, armado con vista previa y ficha en el backoffice | specs + `visual-anuncios.e2e.ts` | PASS, capturas miradas |
| H3.S1.M13 | El alta de campaña ya no pide identificadores: «Crear campaña» abre el armado en palabras, con ejemplo y tamaño aproximado por público | `--tests '*TamanoAproximado*' '*CU183TamanoDePublico*'` + specs + `visual-anuncios.e2e.ts` | PASS, capturas miradas · `evidencia/h3-anuncios-gestion.txt` |
| H3.S1.M14 | Las imágenes de un anuncio se suben, se listan y se ven contra el servicio real. Antes fallaban siempre: ninguna prueba lo veía porque abrían ellas la transacción | recorrido por HTTP | PASS junto con el filtro de #977 · `evidencia/h3-recorrido-de-roles.txt` |
| H3.S1.M15 | Quien crea una campaña no la aprueba, y quien sube una imagen no la modera. Antes una persona con los dos roles podía aprobar lo suyo | `--tests '*CU111*' '*CU112*'` + `prueba_humo.sql` | PASS, primero visto fallar |
| H3.S1.M16 | MARKETING crea, MODERADOR_CONTENIDO revisa la imagen y MARKETING_MANAGER aprueba, por API y por pantalla | recorrido contra `publicidad` real | PASS, capturas miradas · `evidencia/h3-recorrido-de-roles.txt` |
| H3.S1.M17 | Los topes de gasto se cumplen. Antes lo gastado se redondeaba a centavos, el límite mensual no se aplicaba y un resto chico trababa el lugar | `--tests '*TopesDeGasto*'` | PASS, 5 de 6 vistas fallar antes · `evidencia/h3-topes-de-gasto.txt` |
| H3.S1.M18 | La ficha y la lista dicen «Espera lugar», «Todavía no empieza», «Sin saldo este mes» o «Terminado» en vez de «Saliendo» | `--tests '*PorQueNoSale*'` + specs + E2E | PASS, capturas miradas |
| H3.S1.M5, M6 y M8 | Entrega y liquidación con el rol real, factura con líneas y cuenta por cobrar en `erp` | `publicidad` y `erp` completos | PASS · #998 |
| H3.S1.M9 a M12 | Arreglos de la revisión de R5: una sola moneda por cuenta, solo meses terminados, una cuenta por cobrar por factura y líneas que suman el total. Los tres primeros cobraban mal; las pruebas se vieron en rojo antes | `integrationTest` de `publicidad` y `erp` + `prueba_humo.sql` | PASS · `evidencia/h3-revision-r5.txt` |
| H2.S1.M9 a M14 | Arreglos de la revisión de R5: vencimiento, tope que cuenta la duda, `identidad` confirma el permiso, dos personas para el horario y el tope, y lo menor | `check` + `integrationTest` de `notificaciones` e `identidad` + `prueba_humo.sql` | PASS · `evidencia/h2-revision-r5.txt` |
| H3.S1.M6 | La factura tiene una línea por campaña y suma el total al centavo | `--tests '*LineasDeFactura*' '*CU114*'` | PASS · `evidencia/h3-factura-publicidad.txt` |
| H3.S1.M5 | P0: con `svc_publicidad`, entregar, medir y liquidar dan lo correcto; las 4 pruebas fallan sin el arreglo. En `dev` sigue roto hasta fusionar | `integrationTest --tests '*CU113CU114RolReal*'` | PASS · `evidencia/h3-anuncios-rol-real.txt` |
| H3.S1.M8 | `erp` abre una sola cuenta por cobrar por factura | `:servicios:erp:integrationTest --tests '*CU114*'` | PASS |
| H3.S1.M17 | Los topes de gasto del anunciante se cumplen y la factura del mes no pasa el límite | `--tests '*TopesDeGasto*'` | PASS, 8 · `evidencia/h3-topes-de-gasto.txt` |
| H3.S1.M9 a M12 | Arreglos de la revisión de R5: una sola moneda por cuenta, solo meses terminados, una cuenta por cobrar por factura y líneas que suman el total. Los tres primeros cobraban mal; las pruebas se vieron en rojo antes | `integrationTest` de `publicidad` y `erp` + `prueba_humo.sql` | PASS · `evidencia/h3-revision-r5.txt` |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H3.S1.M1 a M4, H3.S1.M7, H4.S1.M1 y M3 (7 microtareas) | TODO | nada externo, salvo M7, que depende de Contabilidad; van en PR separados |
| H2.S3.M1 y M2 | DESCARTADO | pasaron a E5 y E12 |

## Evidencia
- Recorrido contra los servicios reales sobre la unión 8+9: `evidencia/h3-recorrido-union.txt`. Capturas miradas en 3 anchos y 2 temas; se generan con `visual-anuncios.e2e.ts` y `visual-campanas-por-permiso.e2e.ts`, no van al repositorio.
- Anuncios unidos a la unión 8+9 (`c801b368c`), 2026-12-26: `publicidad` 903 pruebas sin fallas (529 de integración, 218 web, 154 unitarias, 2 de barrido); humo 184 de 184; esquema y siembra dos veces. Los topes de gasto son los de `dev` (#998): día, total y mes, también por toque.
- **La bandeja contra los 17 servicios reales, con la app en la web (2026-12-25):** el contador de la campana coincide con la base; tocar un aviso lo marca y abre su pantalla; «Marcar todos» sin red no marca nada y con red sí; al reabrir la app se conserva. **Encontró un error que ninguna prueba con dobles mostraba:** tocar cualquier aviso dejaba la app en blanco, y lo mismo podía pasar al tocar una notificación del teléfono (código que ya está en `dev`). Corregido en `abrir_destino.dart`; sus 12 pruebas usan el árbol de rutas verdadero y 11 fallan sin el arreglo. «Ver mis grupos» llevaba a «no está disponible en esta versión»: también corregido.
- Unida con la corrida 5 de TEST (`3d06cb021`): `notificaciones` 658 pruebas, 0 fallas; contrato 1.6.0; esquema dos veces sobre `test` y `dev`; humo 173 de 173 y siembra dos veces después; accesibilidad de la app 32; `dart analyze` limpio.
- **Con #1114 unido (`21e11fb22`, que trae #977, #1065, #1113, #1120 y #1069):** `publicidad` 764, `erp` 212, `identidad` 1094 y `notificaciones` 642, con `testClasses`, `contractTest` de todos y barrido de plataforma, 0 fallas y 0 salteadas. El control nuevo de esquema sobre base existente pasa contra `test` y contra `dev`; humo, 168 de 168. `yarn test:front`: 16 de 17 tareas en verde (backoffice 1911, app 2273, `diseno_flutter` 465). **La que falla es `packages/simulado`, por el ejemplo `garantia/listarExpedientesSinAviso`: viene de esa punta y lo corrige E4; este PR no lo toca.** Los dos eventos de campañas y política quedan declarados como rastro en `eventos-sin-oyente.json`.
- Con #998 y la punta definitiva de #977 (`9f85a84bc`) unidos, 0 fallas y 0 salteadas: `publicidad` 763, `erp` 210, `notificaciones` 591, `identidad` 1089; `testClasses` completo, `contractTest` de todos y barrido de plataforma. Con la punta anterior de #977, que no difiere en estas partes: `cumplimiento` 615, backoffice 2000 con tipos y lint, y app 2225 con `analyze`.
- Esquema y semillas dos veces sobre bases creadas con `dev`, con `test` e74ddb1b6 y una nueva: 0 errores. Humo 167 OK, 0 FALLA en las tres.
- `evidencia/h1.txt`, `evidencia/h2-avisos.txt`, `evidencia/h3-anuncios-rol-real.txt`. Artifact de capturas: `backoffice-capturas-<sha>` del CI de #978.
- Con `dev` unido: `erp` 206 pruebas y `publicidad` 561, sin fallas ni salteadas; `prueba_humo.sql` 162 OK, 0 FALLA; esquema aplicado dos veces sobre la misma base.
- `evidencia/h1.txt`. Artifact de capturas: `backoffice-capturas-<sha>` del CI de #978.
- Fuentes para H2 y H3: [entrega en FCM](https://firebase.google.com/docs/cloud-messaging/understand-delivery) («recibido» solo en Android), [App Review 4.5.4](https://developer.apple.com/app-store/review/guidelines/) (consentimiento y baja dentro de la app) y [norma MRC móvil](https://mediaratingcouncil.org/sites/default/files/Standards/062816%20Mobile%20Viewable%20Guidelines%20Final.pdf) (50 % visible durante 1 s).

- Unión con `61372503e`: `evidencia/h5-union-definitiva.txt`
- Correcciones de la revisión de R2, sobre `16d7ae1b8`: `evidencia/h6-correcciones-r2.txt`
- Correcciones de la revisión de R3, sobre `5abea7ed5`: `evidencia/h7-correcciones-r3.txt`

## No cubierto
- Sobre la unión definitiva no se repitieron los recorridos contra servicios reales, ni las suites de los demás servicios.
- El recorrido de anuncios por pantalla se hizo contra `publicidad` real en un solo ancho y tema, con el ingreso y el almacén de archivos como dobles; no pasó por el gateway.
- El tamaño aproximado de un público con datos se probó en el servidor y en las specs; en las capturas solo se ve el caso «Todavía no sabemos cuántas personas son».
- La app con anuncios se probó contra `publicidad` de verdad, salvo la imagen (sin almacén de archivos). No se probó a través del gateway, con un token de `identidad` ni en un teléfono; tampoco el toque de un aviso con Firebase de verdad.
- El recorrido completo de un aviso (pantalla, API, base y proveedor juntos): las pantallas se probaron contra un doble.
- FCM y APNs reales y un teléfono: no hay credenciales.
- Las capturas usan un doble de `publicidad`; el permiso real lo prueban las pruebas web.
- Tocar un aviso real en la app: se probó la validación de la ruta, no el toque.
- La bandeja a través del gateway, con un token de `identidad`, y en un teléfono. Contra `notificaciones` de verdad sí se probó.

## Desvíos del plan
- Se retiraron el formulario viejo de «Crear campaña», que pedía identificadores, y las pruebas que lo cubrían: la pantalla ya no existe. Las reemplazan las del armado de anuncios.
- Las rutas de los avisos (revisar, pausar, reanudar, cancelar) se escribieron una por una en `cu180-avisos.ts`: antes el control de rutas fallaba en local porque no podía leerlas. Ese archivo también está en #999, donde falta el mismo cambio.
- Los clientes generados y `packages/simulado` se construyeron en el contenedor; no se versionan.

## Riesgos residuales
- La ficha no dice desde cuándo espera un anuncio: no se guarda la hora de la aprobación.
- Lo gastado antes de este cambio quedó guardado con dos decimales y no se recalcula.
- **Los anuncios tienen que entrar después de #977.** En `dev`, el filtro de idempotencia consume el cuerpo de toda subida de archivos con `Idempotency-Key`: no se pueden subir imágenes de anuncios, y tampoco documentos del socio, imágenes de producto ni catálogos. Lo corrigió E7 y viaja en #977. Sin eso, `IdempotenciaPersistidaEnSubidasTest` falla.
- Las campañas anteriores no guardaron quién las creó: no se aprueban ni se reanudan, se duplican. Para las imágenes anteriores, la regla de dos personas sigue sin poder comprobarse.
- Si el proveedor no contesta o el proceso muere en el medio, el aviso no se repite: alguien puede quedarse sin recibirlo. Se informa como «sin confirmar».
- Con `identidad` caída no sale ninguna campaña. Para encender el envío hace falta la cuenta `SERVICIO_NOTIFICACIONES`, que hoy no existe.
- El interruptor apagado se distingue poco en modo oscuro. Es del sistema de diseño; el texto «No las recibís» lo aclara.
- Una cuenta por cobrar abierta a mano por otro importe ya no tapa la factura, pero `erp` no tiene cómo anularla: la diferencia queda en la cola muerta hasta que Contabilidad defina el documento (`docs/operacion/facturacion-de-publicidad.md`). El cliente no se compara: el evento no lo trae.
- Un evento nuevo sin texto seguro sale con el general. La prueba contra el catálogo lo detecta en CI.
- Con el horario corregido, los avisos no obligatorios entre las 17:00 y las 21:00 salen en el día y los de 4:00 a 8:00 esperan. Es lo que la configuración ya decía.

## Decisiones y ambigüedades
- **Falta que Legal confirme** elegir el público de un anuncio por historial de compras: está hecho y apagado (`PUBLICIDAD_PUBLICOS_POR_COMPRAS`).
- Un anuncio abre la página del socio en la tienda, nunca un enlace externo (ADR-087).
- La pestaña Desempeño salió del menú: el resultado se ve en cada anuncio. La pantalla sigue en Anunciantes y Liquidación.
- **Falta que Legal confirme** el texto del permiso (versión 1). Cambiarlo es una versión nueva.
- Del retiro queda la fecha, no el origen (IP y equipo): la base solo deja escribir la fecha.
- El descanso (20:00 a 09:00) y el tope (2 cada 7 días) figuran confirmados: la orquestadora informó que el usuario los confirmó. No lo recibí directamente.
- **Falta que Contabilidad decida** el plazo de vencimiento de la factura de publicidad (sin él, `erp` no la consume) y si el ingreso se devenga al facturar.
- Las preguntas para Contabilidad están en [decision-contabilidad-publicidad.md](./decision-contabilidad-publicidad.md). Cobrar no genera asiento hoy, también en `dev`: nadie consume `erp.cobro_registrado`.
- La cuenta por cobrar nace sin tercero: `publicidad` y `erp` no comparten todavía la identidad comercial del anunciante.
- `ADMIN_PLATAFORMA` y `SUPER_ADMIN` reciben `PUBLICIDAD_ADMINISTRAR`, que no abre nada de socios.
- Deuda, sanción, restricción, entrega de la bolsa y transferencia recibida van en neutro en la pantalla bloqueada (acordado con la orquestadora y R3).
- `menu.ts` es de E5: la orquestadora autorizó cambiar tres `requiere`.
