# Plan — E8: push que dice lo que pasó, campañas con medición y anuncios

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: `2026-12-25-brechas-experiencia` (inventario, sección 6; rama `claude/happy-hopper-tvzma3`)
- Resultado observable: la persona recibe avisos que dicen qué pasó sin mostrar importes y que abren su pantalla; alguien que no es de sistemas arma, prueba, hace aprobar y mide una campaña push o un anuncio desde el backoffice; la app muestra el anuncio marcado como publicidad.
- Kill-test: dos hechos distintos (chat y aporte acreditado) salen con el mismo texto o la misma ruta.

## Alcance
- IN: envío y campañas en `servicios/notificaciones`; anuncios en `servicios/publicidad`; `apps/backoffice/src/app/rutas/publicidad` salvo `socios` y `chat`; anuncio y consentimiento en `apps/movil`; catálogo de permisos y espacios; ADR-086/087; CU-180 a 184.
- OUT: `lib/navegacion` (E2), `nucleo/menu.ts` (E5), proveedores de mensajería (E6), tienda y socios (E3/E7), links (E9). Credenciales reales de Firebase y Apple. Entornos TEST y PROD.
- Los cambios en archivos ajenos se piden a su dueña y se sigue contra un doble.

### Hallazgos (con ruta)
- `infraestructura/push/EnrutadorDePush.java`: título y cuerpo fijos y `ruta=/conversaciones` para todo.
- `apps/movil/lib/navegacion/ruta_del_aviso.dart`: solo acepta cuatro destinos y `/conversaciones` no está, así que **tocar el push de chat no abre nada**.
- `dominio/VentanaDeEnvio.java` compara la hora del `OffsetDateTime` que recibe y CU-80 le pasa UTC: 08:00–21:00 rige como 04:00–17:00 de La Paz.
- Las plantillas PUSH sembradas llevan importes, saldos y códigos en el cuerpo (`infra/seeders/minimos/15-eventos-y-plantillas.json`): no pueden ir a la pantalla bloqueada.
- `crearCampana` exige `PUBLICIDAD_CAMPANA_GESTIONAR` (solo rol `ANUNCIANTE`) y la pantalla `PUBLICIDAD_ANUNCIANTES`; quien crea tampoco puede listar. `ADMIN_PLATAFORMA` no tiene ningún permiso de publicidad.
- `bandeja_entrada.url_accion` siempre es nula y ningún endpoint sirve la bandeja: la app la muestra vacía.

### Ambigüedades y supuestos
- El administrador recibe `PUBLICIDAD_ADMINISTRAR`, un permiso nuevo que no abre altas ni cuentas de socios (pedido de la orquestadora y de R3).
- El consentimiento de marketing vive en `identidad.consentimiento` (tipo `MARKETING`), en un PR propio (pedido de la orquestadora).
- Límite de frecuencia y horario de descanso de marketing: provisorios (20:00 a 09:00, 2 cada 7 días). Informados al usuario; falta confirmación expresa.
- Factura de publicidad ya cobrada: qué hacer con el importe (propuesta: saldo a favor). La orquestadora se lo lleva al usuario; mientras, se rechaza.
- El asiento del ingreso nace al cobrar (CU-104). Para Contabilidad: si además se devenga al facturar.
- Conversión de una campaña push: definición provisoria en ADR-086. Confirmar con el usuario.

## H1 — Lo roto (PR 1)
**CA:** Dado un aporte acreditado y un mensaje de chat, cuando salen por push, entonces cada uno dice qué pasó, sin importes ni datos, y lleva su propia ruta; y dado el administrador, cuando entra al backoffice, entonces ve Publicidad y puede crear una campaña.
**DoD:** pruebas de `notificaciones` y `publicidad` en verde con rol `svc_*`, seeds regenerados, specs del backoffice.
**Estado:** HECHO

### H1.S1 — Push por hecho
**CA:** cada tipo de evento del catálogo tiene texto seguro y destino. **DoD:** `./gradlew :servicios:notificaciones:test`. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Catálogo de texto seguro y destino por tipo de evento | todo evento sembrado con PUSH tiene entrada; ningún texto tiene variables ni cifras | `./gradlew :servicios:notificaciones:test --tests '*AvisoEnPantallaBloqueada*'` | HECHO (`evidencia/h1.txt`) |
| H1.S1.M2 | CU-83 lleva el hecho al adaptador y el push sale con su texto y ruta | chat y aporte salen distintos | `--tests '*PushDelChat*' --tests '*PushPorHecho*'` | HECHO (`evidencia/h1.txt`) |
| H1.S1.M3 | La bandeja guarda la misma ruta | `url_accion` igual a la ruta del push | `--tests '*PushDelChat*'` | HECHO (`evidencia/h1.txt`) |
| H1.S1.M4 | La ventana de envío rige en hora de La Paz | 07:59 y 21:00 locales se reprograman; 08:00 sale | `--tests '*VentanaDeEnvio*'` | HECHO (`evidencia/h1.txt`) |
| H1.S1.M5 | Despacho con rol `svc_notificaciones` | sale con el rol real | `--tests '*PushPorHechoRolReal*'` | HECHO (`evidencia/h1.txt`) |
| H1.S1.M6 | La app abre los destinos de los avisos (archivo cedido por E2) | cada destino del catálogo pasa por `rutaDelAviso` | `flutter test test/unidad/ruta_del_aviso_test.dart` | HECHO (`evidencia/h1.txt`) |

### H1.S2 — Permisos de Publicidad
**CA:** el permiso de la pantalla es el del servidor. **DoD:** specs y pruebas web. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Crear y listar campañas con el permiso de quien gestiona | operador 201/200; participante 403 | `./gradlew :servicios:publicidad:webTest` | HECHO (`evidencia/h1.txt`) |
| H1.S2.M2 | El administrador ve Publicidad | `matriz-de-roles.spec` lo declara y el par incompatible se respeta | `yarn workspace @aportaya/backoffice test:front` | HECHO (`evidencia/h1.txt`) |
| H1.S2.M4 | Permiso propio del administrador, sin rutas de socios | 26 rutas de socios y cuentas bancarias responden 403 | `webTest --tests '*AdministrarPublicidad*'` | HECHO (`evidencia/h1.txt`) |
| H1.S2.M5 | Capturas de campañas por permiso | tres anchos y dos temas, miradas | `playwright test e2e/visual-campanas-por-permiso.e2e.ts` | HECHO (`evidencia/h1.txt`) |
| H1.S2.M3 | La lista de campañas se muestra a quien crea | spec con el permiso del operador | ídem | HECHO (`evidencia/h1.txt`) |

## H2 — Campañas push con medición (PR 2 servidor, PR 3 backoffice)
**CA:** Dado un operador de marketing, cuando elige público, escribe, prueba y pide aprobación, y otra persona aprueba, entonces el envío sale una vez por persona con consentimiento, respeta descanso y frecuencia, se reanuda tras un corte y muestra sus números con definición.
**DoD:** pruebas con PostgreSQL real y rol `svc_notificaciones`; capturas en tres anchos y dos temas.
**Estado:** TODO

### H2.S1 — Servidor
**CA:** ciclo completo por API. **DoD:** `./gradlew :servicios:notificaciones:check`. **Estado:** TODO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | ADR-086 con el estándar investigado, y CU-180 a 182 | el ADR nombra fuentes y qué cambió en el diseño | `python3 scripts/verificar_boveda.py` | HECHO (`evidencia/h2-avisos.txt`, commit local) |
| H2.S1.M2 | Modelo: campaña, destinatario, consentimiento, política y evento de apertura | esquema aplica dos veces y sin deriva | `psql -f aplicar.sql` + verificaciones | HECHO (`evidencia/h2-avisos.txt`, commit local) |
| H2.S1.M3 | Consentimiento de marketing separado, con baja | sin consentimiento no recibe; la baja no toca lo transaccional | `--tests '*ConsentimientoDeMarketing*'` | HECHO en el servidor (`evidencia/h2-permiso.txt`, commit local); la pantalla es H4.S1.M2 |
| H2.S1.M4 | Ciclo de la campaña con cuatro ojos | quien la creó no la aprueba; editar vuelve a borrador | `--tests '*CU180*'` | HECHO (`evidencia/h2-avisos.txt`, commit local) |
| H2.S1.M5 | Envío reanudable y sin duplicados | corte a mitad y dos réplicas: una por persona | `--tests '*CU181*'` | HECHO (`evidencia/h2-avisos.txt`, commit local) |
| H2.S1.M6 | Frecuencia y descanso configurables | límite, borde y exceso | `--tests '*PoliticaDeMarketing*'` | HECHO (`evidencia/h2-avisos.txt`, commit local) |
| H2.S1.M7 | Medición con definiciones; lo no medible, nulo | aceptado ≠ entregado; apertura única por envío | `--tests '*CU182*'` | HECHO (`evidencia/h2-avisos.txt`, commit local) |
| H2.S1.M8 | Matriz negativa por endpoint | 401 y 403 por operación | `./gradlew :servicios:notificaciones:webTest` | HECHO (`evidencia/h2-avisos.txt`, commit local) |
| H2.S1.M9 | El aviso comercial vence al empezar el próximo descanso; el de dinero no (R5 P1-1) | `ttl` y `apns-expiration` solo en el comercial | `--tests '*ProveedoresDePush*' '*AnteLaDuda*' '*PoliticaDeMarketingTest*'` | HECHO (`evidencia/h2-revision-r5.txt`) |
| H2.S1.M10 | El tope cuenta todo intento que pudo llegar (R5 P1-2) | sin respuesta del proveedor, nunca más de 2 | `--tests '*AnteLaDuda*'` | HECHO (`evidencia/h2-revision-r5.txt`) |
| H2.S1.M11 | `identidad` confirma el permiso antes de mandar (R5 P1-3) | retiro demorado o `identidad` caída: no sale | `--tests '*AnteLaDuda*' '*PermisosDeAvisosPorHttp*'` y `identidad` `*CU181*` | HECHO (`evidencia/h2-revision-r5.txt`) |
| H2.S1.M12 | Horario y tope se cambian entre dos, controlado en la base (R5, segunda persona) | una sola persona no puede, ni por SQL con el rol del servicio | `--tests '*PoliticaDeDos*' '*PoliticaDeAvisosWeb*'` | HECHO (`evidencia/h2-revision-r5.txt`) |
| H2.S1.M13 | Reloj atrasado, medición aparte y fila huérfana (R5 P2) | el retiro vale siempre; medir no frena el aviso de dinero | `--tests '*CU181*' '*CU182*'` | HECHO (`evidencia/h2-revision-r5.txt`) |
| H2.S1.M14 | Pantallas: cambio pedido y aprobación en el backoffice; permiso apagado y error en la app | sin identificadores; tres anchos y dos temas mirados | spec, `visual-avisos.e2e.ts` y goldens | HECHO (`evidencia/h2-revision-r5.txt`) |

### H2.S3 — Pedidos de E5 (#983)
**CA:** la respuesta de soporte avisa y ningún oyente pierde mensajes en silencio. **DoD:** pruebas de `notificaciones` y `scripts/listar_topicos.py`. **Estado:** TODO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S3.M1 | Push «te respondieron» de soporte | texto neutro, sin el mensaje, con la ruta al ticket; un evento repetido avisa una vez | `integrationTest --tests '*Soporte*'` | DESCARTADO: pasó a E5 por decisión de la orquestadora |
| H2.S3.M2 | Cola muerta de los dos oyentes que faltan | los dos figuran en el listado de tópicos | `python3 scripts/listar_topicos.py` | DESCARTADO: lo resolvió E12 en `listar_topicos.py` |

### H2.S2 — Backoffice
**CA:** lo usa alguien que no es de sistemas. **DoD:** specs, a11y y capturas miradas. **Estado:** TODO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S2.M1 | Lista y editor con público en palabras y vista previa del teléfono | sin identificadores técnicos a la vista | spec + a11y | HECHO (`evidencia/h2-avisos.txt`, commit local) |
| H2.S2.M2 | Prueba, pedido de aprobación, aprobación y pausa | quien creó no ve aprobar | spec | HECHO (`evidencia/h2-avisos.txt`, commit local) |
| H2.S2.M3 | Resultados con definición y «sin medición» | nulo nunca se ve como cero | spec | HECHO (`evidencia/h2-avisos.txt`, commit local) |
| H2.S2.M4 | Entrada de menú (pedida a E5) y capturas | tres anchos y dos temas miradas | e2e de capturas | HECHO (`evidencia/h2-avisos.txt`, commit local) |

## H3 — Anuncios (PR 4 servidor y backoffice)
**CA:** Dado un operador, cuando sube la imagen, elige lugar, público, fechas y tope, entonces el anuncio aprobado sale en ese lugar y se ven impresiones, clics y porcentaje.
**DoD:** pruebas de `publicidad` con rol `svc_publicidad` y capturas.
**Estado:** TODO

### H3.S1 — Servidor y backoffice
**CA:** ciclo completo. **DoD:** `./gradlew :servicios:publicidad:check` + specs. **Estado:** TODO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | ADR-087, CU-183 y catálogo de espacios y públicos en palabras | listables por API | `verificar_boveda.py` + prueba web | HECHO (`evidencia/h3-anuncios-gestion.txt`, commit local) |
| H3.S1.M2 | Subida de imagen validada por contenido | tipo falso y exceso de tamaño rechazados | `--tests '*ImagenDePieza*'` | HECHO (`evidencia/h3-anuncios-gestion.txt`, commit local) |
| H3.S1.M3 | Desempeño con impresiones, clics y porcentaje | cero impresiones da «sin medición» | `--tests '*Desempeno*'` | HECHO (`evidencia/h3-anuncios-gestion.txt`, commit local) |
| H3.S1.M5 | Entregar, medir y liquidar anuncios con el rol real de la base (P0) | impresión registrada, tope diario y consumo correctos con `svc_publicidad` | `integrationTest --tests '*CU113CU114RolReal*'` | HECHO (`evidencia/h3-anuncios-rol-real.txt`) |
| H3.S1.M6 | La factura mensual tiene líneas y el residuo se asigna a una, de forma determinista (patrón `ResiduoDeRedondeo` de `garantia`) | la suma de líneas es igual al total, también con residuo | `test --tests '*LineasDeFactura*'` | HECHO (`evidencia/h3-factura-publicidad.txt`) |
| H3.S1.M7 | Corregir una factura NO cobrada con un documento inverso (patrón `nota_credito_debito`), con dos personas. La nota de crédito resta en `FacturacionRepositorio.facturados()`: si no, la cuenta con un mes facturado de más sigue frenada (AP-CU114-11, de E14) | la original no cambia; repetir no duplica; quien la pide no la aprueba; una ya cobrada se rechaza con motivo claro | `integrationTest --tests '*CorreccionDeFactura*'` | HECHO: `57c80f9787` y `9f47ac061f`, `CU114CorreccionDeFacturaTest` |
| H3.S1.M8 | `erp` crea la cuenta por cobrar al consumir `publicidad.factura_publicidad_generada`; CU-114 corregido a evento con outbox | el mismo mensaje, o la misma factura en otro mensaje, deja una sola cuenta por cobrar | `:servicios:erp:integrationTest --tests '*FacturaDePublicidad*'` + prueba de contrato | HECHO (`evidencia/h3-factura-publicidad.txt`) |
| H3.S1.M9 | Una sola moneda por cuenta: ni campaña ni factura en otra (R5 P1-1) | se rechaza al crear, al aprobar y al liquidar; nunca se convierte | `integrationTest --tests '*CU114CierreYMoneda*' --tests '*CU111Rechazos*'` | HECHO (`evidencia/h3-revision-r5.txt`) |
| H3.S1.M10 | Solo se liquida un mes terminado y existente (R5 P1-2) | el mes en curso se rechaza y nada queda sin cobrar | `integrationTest --tests '*CU114CierreYMoneda*'` | HECHO (`evidencia/h3-revision-r5.txt`) |
| H3.S1.M11 | Una cuenta por cobrar por factura, decidida por la base (R5 P1-3 y P1-4) | a mano y por evento a la vez, 20 veces, queda una | `:servicios:erp:integrationTest --tests '*CU114CuentaPorFactura*'` | HECHO (`evidencia/h3-revision-r5.txt`) |
| H3.S1.M12 | Las líneas suman el total y van en su moneda, controlado en la base (R5 P2) | una línea de más se rechaza al confirmar | `prueba_humo.sql` + `--tests '*CU114CierreYMoneda*'` | HECHO (`evidencia/h3-revision-r5.txt`) |
| H3.S1.M17 | Los topes de quien anuncia se cumplen: total de la campaña, día y límite mensual de la cuenta (condición 113) | ninguna vista pasa un tope, tampoco con vistas simultáneas, y la factura del mes no pasa el límite | `integrationTest --tests '*TopesDeGasto*'` | HECHO (`evidencia/h3-topes-de-gasto.txt`) |
| H3.S1.M13 | El alta de campaña no pide identificadores: lugar y público se eligen de una lista con nombre, ejemplo y tamaño aproximado (pedido de la orquestadora) | ningún campo pide un identificador; con pocos datos dice «Todavía no sabemos cuántas personas son» | `test --tests '*TamanoAproximado*'` + `integrationTest --tests '*CU183TamanoDePublico*'` + specs + `visual-anuncios.e2e.ts` | HECHO (`evidencia/h3-anuncios-gestion.txt`, commit local) |
| H3.S1.M14 | Listar, subir y ver imágenes abren su transacción: contra el servicio real respondían 422 | la imagen se sube, se lista y la persona la descarga | recorrido por HTTP + `integrationTest --tests '*EnSubidas*'` | HECHO (`evidencia/h3-recorrido-de-roles.txt`, commit local; la subida necesita #977) |
| H3.S1.M15 | Quien crea una campaña no la aprueba y quien sube una imagen no la modera, aunque tenga los dos roles (R-PUB-43, R-PUB-05) | el servicio responde 422 y la base lo rechaza | `integrationTest --tests '*CU111*' --tests '*CU112*'` + `prueba_humo.sql` | HECHO (`evidencia/h3-recorrido-de-roles.txt`, commit local) |
| H3.S1.M16 | Repetir el recorrido con los roles MARKETING y MARKETING_MANAGER de E13 | crear → revisar imagen → aprobar → publicada, con sus permisos leídos de la semilla | recorrido por HTTP | HECHO (`evidencia/h3-recorrido-de-roles.txt`, con la semilla de E13 en 6fa88d77b) |
| H3.S1.M18 | La ficha dice por qué un anuncio aprobado no está saliendo | lleno, sin empezar, sin saldo del mes o terminado no se leen «Saliendo» | `integrationTest --tests '*PorQueNoSale*'` + specs + `visual-anuncios.e2e.ts` | HECHO (`evidencia/h3-topes-de-gasto.txt`, commit local) |
| H3.S1.M19 | Una campaña sin autor registrado no se aprueba ni se reanuda; se duplica (R-PUB-43) | la que ya salía sigue hasta su fecha; Marketing la ve en una lista | `--tests '*CU111*' '*CU183*'` + `prueba_humo.sql` + E2E | HECHO |
| H3.S1.M20 | Un negocio cuyo paquete no incluye publicidad lo dice en palabras (R-PUB-32) | 422 AP-CU175-06, sin crear nada | `--tests '*CU183Anuncio*'` | HECHO |
| H3.S1.M21 | Recorrido por pantalla contra los servicios reales sobre la unión 8+9 | ideal, límite y error | recorrido en `evidencia/h3-recorrido-union.txt` | HECHO |
| H3.S1.M4 | Pantallas del backoffice con vista previa | sin identificadores técnicos | spec + capturas | HECHO (`evidencia/h3-anuncios-gestion.txt`, capturas miradas, commit local) |

## H4 — La app (PR 5)
**CA:** Dada una persona con sesión, cuando abre Inicio, entonces ve a lo sumo un anuncio marcado «Publicidad», y nunca en pagar, retirar o confirmar; y puede prender o apagar los avisos comerciales.
**DoD:** `flutter test` y goldens en dos temas.
**Estado:** TODO

### H4.S1 — Anuncio, consentimiento y apertura
**CA:** los tres funcionan con error, vacío y sin conexión. **DoD:** `flutter test`. **Estado:** TODO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Anuncio marcado, con impresión y clic | lista cerrada de lugares; falla en silencio sin hueco | `flutter test test/anuncios` | HECHO contra dobles (`evidencia/h4-anuncio-y-toque.txt`, commit local) |
| H4.S1.M2 | Consentimiento de avisos comerciales | apagado por omisión; el fallo no lo da por guardado | `flutter test test/notificaciones` | HECHO (`evidencia/h2-permiso.txt`, commit local) |
| H4.S1.M3 | Registrar la apertura del push | una por envío | `flutter test test/unidad` | HECHO contra dobles (`evidencia/h4-anuncio-y-toque.txt`, commit local) |
| H4.S1.M4 | CU-184: la bandeja muestra los avisos del servidor | cuatro estados | `flutter test test/notificaciones` | HECHO contra dobles en la app y con PostgreSQL real en el servidor (`evidencia/h4-bandeja.txt`, commit local) |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Sin credenciales de Firebase ni Apple | no se prueba en un teléfono | doble declarado en tres niveles; ADR-086 dice qué cargar y dónde |
| `menu.ts` y `lib/navegacion` son de otras sesiones | pantalla o destino sin llegar | pedido con el cambio exacto; ruta directa mientras tanto |
| Semillas `DO NOTHING` | una base ya sembrada no cambia textos | el texto seguro vive en código, no en la semilla |
