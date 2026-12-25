# Reporte — E3 · Marketplace: servidor y portal del proveedor

> **AVANCE: 70 / 72 — 97,2 %.**

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e3-marketplace-servidor-20261225`
- Peldaño de evidencia alcanzado: `TESTED`. El alta de un negocio, la compra y la entrega se recorrieron con los 17
  servicios reales; el portal se probó contra un backend simulado.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Contrato de publicidad 4.0.0, encima de la 3.0.0 de E7 | `./gradlew generateOpenApiClients` | PASS |
| H1.S1.M2 | Cuatro tablas y columnas nuevas; el esquema se aplica dos veces y sobre una base existente | `psql -f sql/aplicar.sql` ×2 | PASS, salida 0 |
| H1.S1.M3 | R-PUB-17 a R-PUB-21 y política de fila; las pruebas de la tienda corren con `svc_publicidad` | `integrationTest` | PASS, ver Evidencia |
| H1.S1.M4 | CU-167, CU-168 y CU-169 nuevos; CU-139, 140, 145 y 147 actualizados | `verificar_boveda.py`, `verificar_criterios.py` | PASS |
| H2.S1.M1 | Se puede comprar, ver y cancelar con el rol real de base (antes fallaba) | `--tests '*CU139*'` | PASS |
| H2.S1.M2 | Sucursal de retiro; una inactiva o ajena da AP-CU139-11 sin reservar nada | `--tests '*CU139CompraAAliado*' --tests '*CU168Retiro*'` | PASS |
| H2.S1.M3 | Código de un solo uso: incorrecto, vencido, usado y agotado se rechazan | `--tests '*CU167*'` | PASS |
| H2.S1.M4 | Confirmación desde el portal: ADMIN y VENTAS sí, ATENCIÓN 403, otro negocio 404, sin sesión 401 | `--tests '*CU167QuienConfirma*'`, `webTest --tests '*Entregas*'` | PASS |
| H2.S1.M5 | El pago que quedó pendiente se completa solo cuando núcleo vuelve | `--tests '*CU167*'` | PASS |
| H3.S1.M1 | Sucursales: alta, edición y cierre, con horario por tramos | `--tests '*CU168*'` | PASS |
| H3.S1.M2 | Hasta diez fotos por producto, cada una moderada, sin sacarlo de la venta | `--tests '*CU147Fotos*'` | PASS |
| H3.S1.M3 | Las imágenes se sirven por id, solo aprobadas y sin metadatos | `test --tests '*Metadatos*'`, `webTest --tests '*Imagenes*'` | PASS |
| H3.S1.M4 | Orden y radio por distancia, sin repetir entre páginas | `--tests '*CU140Cercania*'` | PASS |
| H3.S1.M5 | Guardados; cada persona ve solo los suyos | `--tests '*CU169*'` | PASS |
| H4.S1.M1 a M4 | Portal: confirmar entrega, sucursales, fotos y chat | `yarn test`, `yarn lint`, `yarn build` | PASS, 157 pruebas |
| H4.S1.M5 | Doce vistas en 3 anchos × 2 temas, con datos, vacío y error; axe sin faltas serias | `playwright test` | PASS, capturas miradas |
| H4.S2.M1 | Imagen del portal: responde 200, reenvía `/api/` y sostiene el WebSocket | `docker build` + `curl` + cliente WebSocket | PASS |
| H4.S2.M2 | Portal en el compose generado | `generar_compose.py --coolify`, `test_generar_compose.py` | PASS |
| H4.S2.M3 | Demostración con imágenes: la copia al almacén corre dos veces contra MinIO real sin duplicar, y las nueve aprobadas responden 200 con los mismos bytes | `minio_bucket` del compose + `curl` al jar real | PASS, `evidencia/minio-real.txt` y `semillas-verificadas.txt` |
| H6.S1.M1 | Toda compra lleva la confirmación con segundo factor a núcleo, sin guardarla ni registrarla | `--tests '*CU139Confirmacion*'` | PASS |
| H6.S1.M2 y M3 | Una compra trabada no frena a las demás, y las pendientes se cierran solas | `--tests '*ComprasAMedias*'` | PASS |
| H6.S1.M4 | Repetir una compra rechazada da el mismo 422 | `--tests '*CU139Confirmacion*'` | PASS |
| H6.S1.M5 | La ruta vieja de entrega pide el mismo permiso que el portal | `--tests '*CU167QuienConfirma*'` | PASS |
| H6.S1.M6 | Cancelar y confirmar a la vez: gana uno solo y queda el motivo real | `--tests '*ComprasAMedias*'` | PASS |
| H6.S1.M7, M9 y M10 | Fotos de lo retirado, códigos reservados al sistema y solo negocios verificados | `--tests '*CU140SoloVerificados*'` | PASS |
| H6.S1.M8 | Bomba de imagen y archivos que no abren | `test --tests '*MedidasDeImagen*'` | PASS |
| H6.S1.M11 | En producción no arranca sin el secreto de los códigos | jar con `production` | PASS, salida 1, `evidencia/pepper-produccion.txt` |
| H6.S1.M13 | Las compras trabadas en `PAGO_FALLIDO` se pagan una sola vez; un rechazo definitivo queda para una persona | `--tests '*ComprasAMedias*'` | PASS, 5 vueltas con 4 hilos |
| H6.S1.M14 | Las tres cuentas de demostración del portal tienen su rol | siembra en base nueva | PASS |
| H7.S1.M1 a M4 | Permisos por acción y sucursal en ventas, entregas, sucursales, productos y fotos | `integrationTest` completo | PASS |
| H7.S1.M5 | El portal decide por permisos | `yarn test`, `playwright test` | PASS |
| H6.S1.M15 | Métrica `aportaya.publicidad.compras.trabadas` para la alarma de Operaciones | `--tests '*ComprasAMedias*'` | PASS |
| H8.S1.M1 y M2 | WebP imposible o animado y bomba por ZIP, rechazados en el acto | `test --tests '*MedidasDeImagen*' --tests '*PlanillaHostil*'` | PASS |
| H8.S1.M3 | Dos invitaciones a la vez: queda el acceso de una sola | `--tests '*CU145EdicionDeAcceso*'` | PASS, 6 vueltas |
| H8.S1.M4 | Aprobar un expediente exige la versión mirada, documentos incluidos | `--tests '*CU143Documentos*'` | PASS |
| H8.S1.M5 | Reseñas y sugerencias piden su permiso también por las rutas viejas | `--tests '*CU141CU142ActorAjeno*'` | PASS |
| H8.S1.M6 | Rama de T1 integrada; identidad y publicidad se prueban con su rol real | `verificar_rol_real.py` | PASS |
| H8.S1.M7 | CU-165 pasó a CU-175 | `verificar_boveda.py` | PASS |
| H8.S1.M8 | Comprar sin confirmar lo decide núcleo: se acepta en convivencia, o AP-CU13-12 y la misma clave sirve al confirmar | `--tests '*CU139Confirmacion*'` | PASS; también contra el código de E1, `evidencia/confirmacion-nucleo-real.txt` |
| H8.S1.M9 | Las tres subidas de archivos, por HTTP real y con el rol de base | `--tests '*SubidasPorHttpReal*'` | PASS; sin el arreglo del filtro dan 400, 500 y 500 |
| H8.S1.M10 | El portal no desborda en tablet con la fuente del CI | `playwright test` con DejaVu Sans | PASS, 60 de 60; antes sobraban 9 px |
| H8.S1.M11 | Los barridos del CI pasan sin excepciones nuevas | `testBarrido` | PASS |
| H8.S1.M12 | Invitar con un teléfono ajeno no confirma que tiene cuenta | `--tests '*CU145Invitar*'` | PASS |
| H8.S1.M13 | La prueba del almacén colgado ya no depende de la carga | `--tests '*AlmacenDelSocioPorMinio*'` | PASS, de 3,5 s a 2,0 s |
| H8.S1.M14 | Una comisión o una cuenta mal cargada se reintenta, y la métrica no nace en 0 | `--tests '*BilleteraPorHttp*' --tests '*ComprasAMedias*'` | PASS |
| H8.S1.M15 | La app móvil compila con el contrato 4.0.0 y el renombre de E4 | `flutter analyze`, `flutter test --dart-define=PAGOS_DE_PRUEBA=true` | PASS, 2534 pruebas |
| H8.S1.M16 | El reintento de una compra manda los mismos bytes; un 409 de núcleo ya no la cierra | `--tests '*CuerpoDeLaRetencion*'` | PASS en tres procesos distintos |
| H8.S1.M17 | Volver a confirmar una compra ya hecha devuelve la compra | `--tests '*CompraPorHttpReal*'` | PASS; sin el arreglo, 409 AP-CU00-01 |
| H8.S1.M18 | Dos avisos de liberación a la vez durante la compra devuelven el stock una vez | `--tests '*ComprasAMedias*'` | PASS |
| H8.S1.M19 | Pacto de publicidad con núcleo por la compra y la cuenta del negocio, lado consumidor | `contractTest` | PASS, 17 interacciones; con la confirmación vacía fallan |
| H8.S1.M20 | Si publicidad muere a mitad de una compra, el reintento la retoma al minuto (antes, 409 por 24 horas) | `--tests '*Retomable*'`, `--tests '*CompraPorHttpReal*'` | PASS: antes de registrarla, antes y después de apartar el saldo, y después de hacerla; con el pedido original vivo y dos reintentos a la vez |
| H8.S1.M21 | A quien quedó vinculado sin rol se le dice qué pedir (403 AP-CU145-16) | `--tests '*CU167QuienConfirma*'` | PASS |
| H8.S1.M22 | El beneficiario final se criba con su nombre y su documento, también con pasaporte | `--tests '*CU143Pacto*'` en publicidad y en cumplimiento | PASS; antes, 503 AP-CU143-08 y ningún negocio nuevo se aprobaba |
| H8.S1.M23 | Un negocio nuevo se aprueba con los servicios reales | recorrido `d` y `e` de T2 | PASS, ver `evidencia/alta-de-negocio-real.txt` |
| H8.S1.M24 | publicidad avisa al arrancar si se exige un nivel de identidad que nadie puede alcanzar | `:servicios:publicidad:test --tests '*ConfiguracionDeSocios*'` | PASS; guía en `despliegue/TEST.md` |
| H8.S1.M25 | Unión con #1080 (`3a9f8a04e`) y pruebas de pantalla del alta al día | los e2e completos y las suites | PASS, ver Evidencia |
| H5.S1.M1 | Regresión, barrido y verificadores | ver Evidencia | PASS |
| H5.S1.M2 | Este reporte y el PR a `dev` | `gh api …/pulls` | PASS |
| H6.S1.M12 | La compra contra el núcleo real, también si publicidad muere a mitad | recorrido con servicios reales de T2 y R2 sobre `d4613912c` | PASS: 3 de 3 cortes, una compra y una retención; AP-CU13-12 y AP-CU13-13; asiento 80 = 80 |
| H6.S1.M16 | Unión con #978, #993, #1007, #1063, #1048 y #1070 | comparación de esquemas y suites | PASS, ver Evidencia |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H7.S1.M6 · dividir el PR | DESCARTADO | La orquestadora decidió un PR único, con lo de E7 adentro |
| H4.S1.M6 · aviso de miembros del chat | DESCARTADO | Lo hacen E7 (evento) y E5 (consumidor), por decisión de la orquestadora |

## Evidencia
Sobre la unión con #1080 (`3a9f8a04e`), que trae `dev` `fe36bf9ca`:
```text
testClasses de todo el repositorio y spotlessCheck: BUILD SUCCESSFUL
esquema: SIN DERIVA desde dev (fe36bf9ca) y desde test, 77297 objetos · semillas dos veces: filas 1504 -> 1504
prueba_humo.sql: 159 OK, 0 FALLA, 0 errores de sintaxis · scripts/test_*.py: salida 0
publicidad:     integración 373 · web 202 · unitarias 129 · contrato 17 · barrido 2
identidad:      integración 534 · web 243 · unitarias 272 · contrato 22 · barrido 3
cumplimiento:   integración 428 · web 138 · unitarias 49 · barrido 2
notificaciones: integración 266 · web 63 · unitarias 167 · barrido 2
contratos de todos los servicios y barrido general: en verde · seis verificadores: 0
app móvil: 2219 pruebas y 32 de accesibilidad
```
Sobre `9d4c2386b` (la unión con la punta anterior de #1080; la nueva no cambia ni esas pantallas ni sus contratos):
```text
backoffice: e2e 693 passed, lint 0 · portal: e2e 60 passed, vitest 0, lint 0 · typecheck de las webs 0
```
En la primera pasada, seis pruebas unitarias vencieron su tope de 5 segundos (o de 3) mientras corría la app móvil en la misma
máquina. Repetidas sin esa carga, las tres suites completas pasan: 568 de 568. No se tocó ningún tope.
Sobre `b1ce5beca`, después del arreglo del cribado y con la punta final de #978:
```text
publicidad:   integración 364 · web 202 · unitarias 129 · contrato 17 · barrido 2
cumplimiento: integración 428 · web 138 · unitarias 49 · barrido 2
contratos de todos los servicios, con --rerun · comun-web: check · barrido general de comun-pruebas: en verde
fallos 0, omitidos 0 · los seis verificadores: 0
```
Alta, compra y entrega con los 17 servicios reales: `evidencia/alta-de-negocio-real.txt`.

Sobre la unión con `77d790a5e` (#978) y `8730d28ad` (#1070), en `c4701b605`:
```text
esquema: dev (971a29d0a) → unión ×2 y test (e74ddb1b6) → unión ×2, contra una base nueva: SIN DERIVA, 77296 objetos
semillas: dos veces sobre cada una, salida 0; filas 1321 -> 1321
publicidad:        integración 361 · web 202 · unitarias 128 · contrato 17 · barrido 2
identidad:         integración 505 · web 237 · unitarias 271 · contrato 22 · barrido 3
núcleo-financiero: integración 922 · web 189 · unitarias 172 · contrato 16 · barrido 4
contratos de todos los servicios, con --rerun: 127 · comun-web: check en verde
ArranqueConEventosPreviosTest: 1 de 1 en auditoria, entregas, garantia, publicidad y transparencia
portal: 157 (Vitest) · 60 de 60 (Playwright) · typecheck y lint en 0
fallos 0, omitidos 0 · verificadores (bóveda, criterios, seguridad, matriz negativa, narrativas, rol real): 0
```

```text
$ ./gradlew :servicios:publicidad:{check,integrationTest,webTest} :plataforma:comun-web:{check,integrationTest}
BUILD SUCCESSFUL in 4m 18s
integrationTest tests 360 fallos 0 omitidos 0
test tests 128 fallos 0 omitidos 0
testBarrido tests 2 fallos 0 omitidos 0
webTest tests 179 fallos 0 omitidos 0
idempotencia en auditoria, entregas, erp, garantia, notificaciones, tarifas y transparencia: 50 pruebas, fallos 0
identidad: integrationTest 468 · test 260 · webTest 230 · testBarrido 3, fallos 0
flutter test: +2534 ~1: All tests passed!   (~1: una prueba que el proyecto ya omite)
verificar_boveda, criterios, seguridad, matriz_negativa, narrativas, rol_real: salida 0
```

Contraprueba: con diez arreglos deshechos a propósito fallaron 11 pruebas de integración y 2 unitarias, las que
corresponden (`evidencia/contraprueba-r2.txt`). Después se restauró el código.

Entrega con código, con las salidas de las propias pruebas:
```text
CAIDA | nucleo NO_DISPONIBLE -> ENTREGA_CONFIRMADA; el trabajo la termina -> PAGADA con la misma clave hacia nucleo
CAIDA | nucleo NO_DISPONIBLE -> compra PENDIENTE_RETENCION, stock reservado 1; reintento misma clave -> RETENIDA, clave hacia nucleo identica en los 2 intentos: [d958449c-e746-30e2-be2b-7a8bff29f229, d958449c-e746-30e2-be2b-7a8bff29f229]
CARRERA | vuelta 0 confirmar=AP-CU139-07 liberacion=true final=LIBERADA stock devuelto=1
CARRERA | vuelta 1 confirmar=AP-CU139-07 liberacion=true final=LIBERADA stock devuelto=1
CARRERA | vuelta 2 confirmar=AP-CU139-07 liberacion=true final=LIBERADA stock devuelto=1
CARRERA | vuelta 3 confirmar=AP-CU139-07 liberacion=true final=LIBERADA stock devuelto=1
CARRERA | vuelta 4 confirmar=AP-CU139-07 liberacion=true final=LIBERADA stock devuelto=1
CONCURRENCIA | comprarAAliado x2 simultaneo -> [ea6b3d44-0672-4e87-84c2-465094c3e756, org.jooq.exception.IntegrityConstraintViolationException: SQL [INSERT INTO publicidad.compra_a_aliado
IDEMPOTENCIA | comprarAAliado x2 misma clave -> compraId=f78abd2a-3db4-478c-ba29-0d0b25fdf9c2 / f78abd2a-3db4-478c-ba29-0d0b25fdf9c2 retenciones en nucleo=1
IDEMPOTENCIA | confirmarEntrega x2 misma clave -> PAGADA/PAGADA pagos en nucleo=1
```

Portal: `157 passed` (Vitest). Playwright: 59 de 60 en la pasada completa. Falló axe en tema claro, con los cajones recién
abiertos: medía antes de que empezara la animación de entrada (con la vista quieta, 0 faltas en 4 mediciones). Se corrigió la
espera, sin tocar la aserción, y las dos pruebas de axe pasaron 3 de 3; después la suite completa dio `60 passed`. Capturas de Ventas,
Usuarios, Sucursales y Productos miradas de nuevo en 3 anchos y 2 temas. `80 passed` (chat-socios), sin cambios desde entonces.
En una pasada anterior fallaron tres capturas porque Ventas desbordaba en tablet; se corrigió y se repitieron las afectadas (8 de 8).

Imagen del portal (`CONF_NGINX=nginx.desplegado.conf`), contra un gateway de prueba:
```text
HTTP/1.1 200 OK · nosniff · DENY · CSP default-src 'self' · Permissions-Policy geolocation=(self)
/api/v1/socios/mios -> {"ruta":"/api/v1/socios/mios"}
ws: hola aportaya.chat.v1 · usuario 101 (sin root) · 74,8 MB
```

- Artifact de capturas: `portal-socios-capturas`, del job «Portal del socio» del CI del PR.

### Dinero (regla 91.6)
1. **Asientos**: los genera núcleo y no se levantó en esta sesión. Acá se probó que se le pide **un** pago por retención.
2. **Idempotencia**: confirmar dos veces con la misma clave deja `PAGADA/PAGADA` y un pago; diez confirmaciones a la vez, un pago.
3. **Cuadre**: no aplica a este servicio, que no lleva mayor. Queda en «No cubierto».
4. **Reversa**: sin cambios respecto de CU-139: vencer o cancelar libera la retención y devuelve el stock una vez.
5. **Redondeo**: no hay divisiones; el importe es el precio publicado, `DECIMAL`, y viaja como texto.

### Seguridad (regla 90.6)
| Amenaza | Control | Prueba |
|---|---|---|
| El negocio cobra sin entregar | Código que solo ve quien compró, exigido también por la base (R-PUB-21) | `CU167EntregarConCodigoTest`, `CU139EntregaDeCompraTest` |
| Adivinar el código | Ocho dígitos, 10 minutos, cinco intentos, y pedir otro anula el anterior | «ingresa uno distinto cinco veces» |
| Leer el código de la base o de un log | Solo su HMAC con secreto; la ruta rechaza `Idempotency-Key` para que no se guarde la respuesta | «el código no queda guardado en la base»; web, 400 |
| Comprar con una sesión robada | Confirmación con segundo factor ligada a publicación, clave e importe; la verifica núcleo | `CU139ConfirmacionDeCompraTest` |
| Un empleado de otra sucursal cobra una venta que no es suya | Permiso y sucursal resueltos dentro de la transacción que usa el código | `CU167QuienConfirmaTest` |
| Agotar la memoria con una imagen | Medidas leídas de la cabecera antes de abrirla: 8000 px y 25 megapíxeles | `MedidasDeImagenTest` |
| Tocar compras, sucursales o fotos ajenas | Permiso en ese negocio, resuelto en cada operación | matriz negativa 65/65 |
| Servir un documento privado como imagen | Solo claves de producto, piezas aprobadas y a la vista | «rechaza servir un documento del expediente» |
| Filtrar la casa de quien sacó la foto | Se quitan EXIF, XMP, IPTC y la cola del archivo | `ImagenSinMetadatosTest` |

Riesgo residual: la imagen pública queda hasta una hora en cachés después de que moderación la retira.

### Entre servicios (regla 98.8)
- Saltos: portal → publicidad → núcleo (pago).
- Duplicado: el mismo aviso de liberación dos veces cierra la compra y devuelve el stock una sola vez.
- Caída: con núcleo sin responder, la entrega queda confirmada y el trabajo programado la paga después.
- Inconsistencia posible: con núcleo caído, una compra confirmada o cancelada queda a medias hasta el próximo intento (de 1 a 30 minutos).

## No cubierto
- El lado productor del pacto `publicidad-nucleo-financiero`: lo escribe E1. Tiene que estar antes de exigir la confirmación en TEST.
- El chat del negocio con conversaciones real (falta el aviso de miembros de E7) y la traza que cruza los servicios.
- El despliegue en TEST: no se accedió al servidor, por instrucción.
- Lector de pantalla real, y el portal en Firefox y Safari.
- Leer el QR con la cámara: se escriben los dígitos o se usa un lector que escribe el texto.

## Desvíos del plan
- Quitar fotos y guardados es una baja lógica, porque ningún servicio tiene permiso de borrar.
- El aviso de miembros del chat salió de esta rama: el chat del portal sigue probado contra un doble.
- Los siete avisos del barrido en archivos de E7 se corrigieron acá, por pedido de la orquestadora: se partieron archivos y las pruebas se movieron enteras.
- Del commit 79c3c1b35 de E7 se tomaron dos arreglos (conteo de usuarios del paquete y resolución del expediente con el rol real); el resto ya estaba resuelto.
- Se le quitó `VENTAS_ENTREGAR` a la plantilla ATENCION de E7: confirmaba, cobraba y recién después recibía 403.
- Se corrigieron los bordes del chat en tema oscuro (`packages/chat-socios`), que salían blancos.
- La demo usa ilustraciones propias en lugar de fotos de un tercero.

## Riesgos residuales y deuda
- **Antes de desplegar sin la rama de E7**: poner `SOCIOS_KYB_NIVEL_KYC_MINIMO=BASICO`. El valor por defecto, `INTERMEDIO`, no lo otorga ningún proceso y nadie puede ser representante legal. Ya pasa en `dev`.
- Si el negocio edita un producto que todavía nadie revisó, quien modera puede aprobar un contenido distinto del que leyó. Ya pasaba en `dev`; va en el PR siguiente.
- Reversar una compra ya pagada (CU-14) corrige el dinero y el mayor, pero publicidad la sigue mostrando `PAGADA`: el negocio la ve cobrada. Lo encontró T2; va en el PR siguiente.
- Si la persona compra con otra clave mientras la primera está cortada, son dos compras y se apartan dos saldos: la app tiene que conservar la clave (E4).
- **F8 · importante, fuera de alcance**: la entrega de anuncios falla con el rol real de base. Va en la tanda siguiente.
- **F10 · de E5**: las fotos del chat no cargan en un entorno desplegado, porque su enlace apunta a una dirección interna.
- El backoffice muestra la clave del objeto al moderar. Ya existe `GET /publicidad/piezas-creativas/{id}/contenido` para mostrar la foto.
- La alarma sobre `aportaya.publicidad.compras.trabadas` está lista en la rama de E6 (ALR-09) y entra después de este PR.
- No hay pantalla ni operación para volver a intentar una compra en `PAGO_FALLIDO` por un rechazo definitivo: el dinero queda apartado hasta que intervenga el equipo.
- El reporte de E7 se tomó de su rama en 03f8d5450 y describe su rama completa; parte de lo que cuenta entra en su PR siguiente.
- Una compra que nunca supo si su saldo se apartó conserva su unidad hasta 8 días. Cerrarla antes exige que núcleo deje consultar una retención por compra; hoy no existe esa operación.
- `designarRepresentante` no pide la versión: si dos personas designan a la vez, queda la última. Quien aprueba se entera, porque la versión cambia (P2 de R4).
- **Orden con E1**: si esta rama llega a un entorno antes que el núcleo de E1, comprar falla. Núcleo rechaza los campos que no conoce, y `confirmacionDeCompra` es nuevo.
- Al desplegar, un reintento que cruce el cambio de versión puede recibir un 409 una vez: la huella de idempotencia se calcula distinto. No se cobra dos veces.
- WebP no se decodifica (Java no trae decodificador): solo se verifican sus medidas y su estructura.
- El CI va a mostrar en rojo el escaneo de Trivy de las imágenes Java: es externo y ya conocido.
- Si núcleo sigue caído hasta que vence la retención, una entrega confirmada puede terminar liberada al cliente.
- Al desplegar hay que cargar `PUBLICIDAD_ENTREGA_PEPPER`; en producción publicidad no arranca sin ella (`despliegue/TEST.md`).
- `contratos/esquemas-eventos` tiene 32 esquemas desactualizados de otros servicios; solo se agregó el propio.

## Decisiones y ambigüedades
| # | Pregunta para el usuario | Supuesto tomado |
|---|---|---|
| D1 | ¿El stock es por sucursal? | No, es del negocio |
| D2 | ¿Es obligatorio elegir sucursal al comprar? | No |
| D3 | ¿Quién confirma entregas? | Quien tenga ese permiso en la sucursal: Administración y Ventas |
| D4 | ¿Qué pasa si el negocio entregó y el cliente no muestra el código? | Según la orquestadora, el usuario ya lo definió: el negocio reclama antes de los 7 días y el dinero queda retenido hasta que resuelva soporte. Va en un trabajo aparte; en este PR, a los 7 días el dinero vuelve al cliente |
