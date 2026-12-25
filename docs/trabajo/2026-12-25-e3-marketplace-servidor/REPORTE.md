# Reporte — E3 · Marketplace: servidor y portal del proveedor

> **AVANCE: 24 / 25 — 96,0 %.**

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e3-marketplace-servidor-20261225`
- Peldaño de evidencia alcanzado: `TESTED`. El pago se probó contra un doble declarado de núcleo y el portal contra un
  backend simulado: falta el recorrido con todos los servicios reales.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Contrato de publicidad 3.0.0 | `./gradlew generateOpenApiClients` | PASS |
| H1.S1.M2 | Cuatro tablas y columnas nuevas; el esquema se aplica dos veces y sobre una base existente | `psql -f sql/aplicar.sql` ×2 | PASS, salida 0 |
| H1.S1.M3 | R-PUB-17 a R-PUB-22 y política de fila; las pruebas de la tienda corren con `svc_publicidad` | `integrationTest` | PASS, ver Evidencia |
| H1.S1.M4 | CU-160, CU-161 y CU-162 nuevos; CU-139, 140, 145 y 147 actualizados | `verificar_boveda.py`, `verificar_criterios.py` | PASS |
| H2.S1.M1 | Se puede comprar, ver y cancelar con el rol real de base (antes fallaba) | `--tests '*CU139*'` | PASS |
| H2.S1.M2 | Sucursal de retiro; una inactiva o ajena da AP-CU139-11 sin reservar nada | `--tests '*CU139CompraAAliado*' --tests '*CU161Retiro*'` | PASS |
| H2.S1.M3 | Código de un solo uso: incorrecto, vencido, usado y agotado se rechazan | `--tests '*CU160*'` | PASS |
| H2.S1.M4 | Confirmación desde el portal: ADMIN y VENTAS sí, ATENCIÓN 403, otro negocio 404, sin sesión 401 | `--tests '*CU160QuienConfirma*'`, `webTest --tests '*Entregas*'` | PASS |
| H2.S1.M5 | El pago que quedó pendiente se completa solo cuando núcleo vuelve | `--tests '*CU160*'` | PASS |
| H3.S1.M1 | Sucursales: alta, edición y cierre, con horario por tramos | `--tests '*CU161*'` | PASS |
| H3.S1.M2 | Hasta diez fotos por producto, cada una moderada, sin sacarlo de la venta | `--tests '*CU147Fotos*'` | PASS |
| H3.S1.M3 | Las imágenes se sirven por id, solo aprobadas y sin metadatos | `test --tests '*Metadatos*'`, `webTest --tests '*Imagenes*'` | PASS |
| H3.S1.M4 | Orden y radio por distancia, sin repetir entre páginas | `--tests '*CU140Cercania*'` | PASS |
| H3.S1.M5 | Guardados; cada persona ve solo los suyos | `--tests '*CU162*'` | PASS |
| H4.S1.M1 a M4 | Portal: confirmar entrega, sucursales, fotos y chat | `yarn test`, `yarn lint`, `yarn build` | PASS, 149 pruebas |
| H4.S1.M5 | Doce vistas en 3 anchos × 2 temas, con datos, vacío y error; axe sin faltas serias | `playwright test` | PASS, capturas miradas |
| H4.S1.M6 | Aviso de miembros: abre la bandeja del negocio | `--tests '*CU145*'`, `--tests '*CU155*'` | PASS |
| H4.S2.M1 | Imagen del portal: responde 200, reenvía `/api/` y sostiene el WebSocket | `docker build` + `curl` + cliente WebSocket | PASS |
| H4.S2.M2 | Portal en el compose generado | `generar_compose.py --coolify`, `test_generar_compose.py` | PASS |
| H5.S1.M1 | Regresión y verificadores | ver Evidencia | PASS |
| H5.S1.M2 | Este reporte y el PR a `dev` | `gh api …/pulls` | PASS |

## A medias
### H4.S2.M3 — Demostración con imágenes
- Qué anda: la segunda siembra no cambia nada. Con el servicio real y la base sembrada, las nueve imágenes aprobadas
  responden 200 con los mismos bytes que el original, y la que no está aprobada da 404 (`evidencia/imagenes-demo.txt`).
- Qué no anda: no se comprobó la copia al almacén en `despliegue/compose/base.yml` (`minio_bucket`). El almacén de esa
  verificación fue un doble de S3.
- Qué falta exactamente: levantar `minio` y `minio_bucket`, y ver los tres objetos `demo/`. Desde esta sesión `quay.io`
  respondió 401 y Docker Hub denegó la descarga.
- Dónde quedó: en la rama; compila y siembra.

## Pendiente
Ninguna.

## Evidencia
```text
$ ./gradlew --continue :servicios:publicidad:{test,webTest,integrationTest,testBarrido,check} :servicios:conversaciones:{…}
BUILD SUCCESSFUL in 4m 5s (incluye jacocoTestCoverageVerification)
publicidad test: 118 pruebas, 0 fallos, 0 omitidas
publicidad webTest: 171 pruebas, 0 fallos, 0 omitidas
publicidad integrationTest: 281 pruebas, 0 fallos, 0 omitidas
publicidad testBarrido: 2 pruebas, 0 fallos, 0 omitidas
conversaciones test: 10 pruebas, 0 fallos, 0 omitidas
conversaciones webTest: 122 pruebas, 0 fallos, 0 omitidas
conversaciones integrationTest: 143 pruebas, 0 fallos, 0 omitidas
conversaciones testBarrido: 2 pruebas, 0 fallos, 0 omitidas
verificar_boveda, criterios, seguridad, matriz_negativa (publicidad con=65 huecos=0), pruebas_web, narrativas, validar_flujos: salida 0
```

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

Portal: `149 passed` (Vitest), `80 passed` (chat-socios), 13 E2E de flujo y accesibilidad, 42 de capturas. En la primera
pasada fallaron tres capturas porque Ventas desbordaba en tablet; se corrigió y se repitieron las afectadas (8 de 8).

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
| El negocio cobra sin entregar | Código que solo ve quien compró, exigido también por la base (R-PUB-21) | `CU160EntregarConCodigoTest`, `CU139EntregaDeCompraTest` |
| Adivinar el código | Ocho dígitos, 10 minutos, cinco intentos, y pedir otro anula el anterior | «ingresa uno distinto cinco veces» |
| Leer el código de la base o de un log | Solo su HMAC con secreto; la ruta rechaza `Idempotency-Key` para que no se guarde la respuesta | «el código no queda guardado en la base»; web, 400 |
| Tocar compras, sucursales o fotos ajenas | Rol en ese negocio, resuelto en cada operación | matriz negativa 65/65 |
| Servir un documento privado como imagen | Solo claves de producto, piezas aprobadas y a la vista | «rechaza servir un documento del expediente» |
| Filtrar la casa de quien sacó la foto | Se quitan EXIF, XMP, IPTC y la cola del archivo | `ImagenSinMetadatosTest` |

Riesgo residual: la imagen pública queda hasta una hora en cachés después de que moderación la retira.

### Entre servicios (regla 98.8)
- Saltos: portal → publicidad → núcleo (pago); publicidad → Kafka → conversaciones (miembros).
- Duplicado y desorden: el mismo aviso dos veces cambia la réplica una vez, y uno viejo no devuelve un acceso quitado.
- Caída: con núcleo sin responder, la entrega queda confirmada y el trabajo programado la paga después.
- Inconsistencia posible: hasta unos 5 segundos entre quitar a alguien del negocio y que pierda el chat.

## No cubierto
- El recorrido completo con núcleo, Kafka, Kong y conversaciones reales a la vez, ni la traza que los cruza.
- Los asientos y el cuadre contra el mayor de una compra confirmada con código.
- El despliegue en TEST: no se accedió al servidor, por instrucción.
- Lector de pantalla real, y el portal en Firefox y Safari.
- Leer el QR con la cámara: se escriben los dígitos o se usa un lector que escribe el texto.

## Desvíos del plan
- Quitar fotos y guardados es una baja lógica, porque ningún servicio tiene permiso de borrar.
- Se agregó el aviso de miembros (H4.S1.M6), que tocó tres archivos existentes o nuevos de `servicios/conversaciones`.
- Se corrigieron los bordes del chat en tema oscuro (`packages/chat-socios`), que salían blancos.
- La demo usa ilustraciones propias en lugar de fotos de un tercero.

## Riesgos residuales y deuda
- **F8 · importante, fuera de alcance**: la entrega de anuncios falla con el rol real de base. Va en la tanda siguiente.
- **F10 · de E5**: las fotos del chat no cargan en un entorno desplegado, porque su enlace apunta a una dirección interna.
- El backoffice muestra la clave del objeto al moderar. Ya existe `GET /publicidad/piezas-creativas/{id}/contenido` para mostrar la foto.
- Una compra que quedó `PENDIENTE_RETENCION` sin reintento conserva su stock reservado; ya era así.
- Si núcleo sigue caído hasta que vence la retención, una entrega confirmada puede terminar liberada al cliente.
- Al desplegar hay que cargar `PUBLICIDAD_ENTREGA_PEPPER`; sin ella nadie puede entregar (`despliegue/TEST.md`).
- E5 usa los mismos números CU-160 y CU-161: hay que renumerar uno de los dos antes de fusionar ambos.
- `contratos/esquemas-eventos` tiene 32 esquemas desactualizados de otros servicios; solo se agregó el propio.

## Decisiones y ambigüedades
| # | Pregunta para el usuario | Supuesto tomado |
|---|---|---|
| D1 | ¿El stock es por sucursal? | No, es del negocio |
| D2 | ¿Es obligatorio elegir sucursal al comprar? | No |
| D3 | ¿Quién confirma entregas? | Administración y Ventas |
| D4 | ¿Qué pasa si el negocio entregó y el cliente no muestra el código? | Sin definir: a los 7 días el dinero vuelve al cliente |
