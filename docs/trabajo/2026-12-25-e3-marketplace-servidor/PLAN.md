# Plan — E3 · Marketplace: servidor y portal del proveedor

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: `2026-12-05-marketplace-socios` (Olas 1 a 3)
- Rama: `claude/e3-marketplace-servidor-20261225` (desde `dev` @ `a1839f59`)
- Resultado observable: quien compra elige en qué sucursal retirar, muestra un código de un solo uso y el negocio, desde
  el portal, confirma la entrega con ese código y cobra; el negocio administra sucursales, fotos y chats en un portal desplegable.
- Kill-test: con el rol real de base (`svc_publicidad`), comprar → pedir código → confirmar desde el portal. Si la compra
  no llega a `PAGADA`, no está hecho.

## Alcance
- IN: `servicios/publicidad` (contrato, SQL generado, código), `apps/portal-socios`, montaje de `packages/chat-socios`,
  semillas de demostración de la tienda, bloque del portal en `scripts/generar_compose.py`, CU y restricciones de la bóveda.
- OUT: `apps/movil` (E2, E4), `apps/backoffice`, `servicios/nucleo-financiero` (E1), `despliegue/observabilidad` (E6), entrega
  de anuncios y sus permisos, `servicios/conversaciones` salvo un defecto que impida el chat del negocio.

## Hallazgos (hechos, con su prueba)
| # | Hecho | Dónde |
|---|---|---|
| F1 | Ninguna pantalla llama a `confirmarEntregaDeCompra`: solo aparece en Postman, el simulado y un JSON del backoffice | `grep confirmarEntregaDeCompra apps packages` |
| F2 | Además esa ruta exige `PARTICIPANTE`: un usuario del portal (`PORTAL_SOCIO`) recibiría 403 | `RutasDeComprasAAliados.java` |
| F3 | **P0** La política de fila de `compra_a_aliado` solo admite sistema o privilegiado. Con `svc_publicidad` y sesión `PARTICIPANTE`, el alta falla con «new row violates row-level security policy»: **nadie puede comprar** en un entorno real. Las pruebas corren como dueño de la base y no lo ven | `sql/40_reglas` `fn_seg_aplicar_rls`, `evidencia/f3-rls-antes.txt` |
| F4 | **P0** Igual con `representante_socio_comercial`: el rol `ANUNCIANTE` abre sesión como `OPERADOR` (no privilegiado), así que el portal ve cero negocios | `PerfilDeAcceso.java`, semilla `10-roles-y-permisos` |
| F5 | Si núcleo no responde al pagar, la compra queda `ENTREGA_CONFIRMADA` y nadie la reintenta: el negocio entregó y puede vencer sin cobrar | `EntregaDeCompra.java`; `trabajos/` vacío |
| F6 | Las imágenes subidas no cargan: el catálogo devuelve la clave interna del objeto y no hay ruta que la sirva | `CatalogoDeAliadosRepositorio.java`, brecha L1-B5 |
| F7 | El filtro de plataforma guarda en claro toda respuesta 2xx con `Idempotency-Key` | `FiltroDeIdempotenciaPersistida.java` |
| F8 | La entrega de anuncios (CU-113, CU-114) también falla con el rol real de base por la política de fila. Fuera de alcance: solo se informa | pruebas de CU-113/114 con `svc_publicidad` |
| F9 | **P0** Nadie publicaba quién representa a cada negocio: la réplica `miembro_socio_chat` estaba vacía y la bandeja del negocio daba 404 | `MiembrosDelSocioPorReplica.java` |
| F10 | El enlace temporal de un adjunto del chat apunta a `http://minio:9000`, que solo resuelve dentro de la red: las fotos del chat no cargan en un entorno desplegado. Es de E5: se informa | `AlmacenS3Adaptador.urlTemporal` |

## Estándares consultados y cómo cambiaron el diseño
| Fuente oficial (leída 2026-12-25) | Qué dice | Qué cambió |
|---|---|---|
| NIST SP 800-63B-4 §3.1.3 (out-of-band) y §3.1.2 (look-up secrets), pages.nist.gov/800-63-4/sp800-63b.html | Secreto de ≥ 6 dígitos de un generador aprobado, válido ≤ 10 min, aceptado una sola vez, guardado con hash, y límite de intentos si tiene < 64 bits | Código de 8 dígitos (`SecureRandom`), 10 min, un uso, HMAC-SHA-256 con *pepper*, 5 intentos. Se descartó un código fijo por toda la compra |
| RFC 7946 §4 y §11.2 | WGS 84 en grados; 6 decimales ≈ 10 cm | `latitud`/`longitud` con 6 decimales |
| schema.org `OpeningHoursSpecification` | Día + `opens`/`closes`; un día sin tramo está cerrado | Horario como lista de tramos `{dia, abre, cierra}`, varios por día (corte de mediodía) |
| OWASP File Upload Cheat Sheet | Tipo real, nombre propio, tope, y servir por un manejador id → archivo | Las imágenes se sirven por id de pieza, solo aprobadas, con `nosniff`; se quitan los metadatos (GPS) |
| Android, permisos de ubicación: aproximada ≈ 3 km² | La precisión se pide según la necesidad | La consulta admite 2 decimales (≈ 1,1 km): la ubicación exacta de una persona no viaja en una URL (regla 90.2.2) |

## Decisiones técnicas
1. **El código sale por una ruta sin `Idempotency-Key`** (por F7): repetirla emite otro código y anula el anterior. Si llega la cabecera, 400.
2. **Cada foto adicional es su propia `pieza_creativa`** (patrón existente, R-PUB-04/05): se modera con la cola que ya existe y una foto nueva no baja el producto.
3. **La ruta vieja de entrega se conserva pero exige el código**: sin él sería una forma de cobrar sin entregar.
4. **RLS**: el titular lee lo suyo; toda escritura y toda lectura del negocio pasa por `Datos.comoSistema` después de autorizar.
5. Imágenes como URL relativa al gateway (`/api/v1/publicidad/imagenes/{piezaId}`): funcionan sin configurar nada; el cliente antepone su origen.

## Ambigüedades y decisiones de negocio (supuesto tomado; confirma el usuario)
| # | Pregunta | Supuesto |
|---|---|---|
| D1 | ¿El stock es por sucursal? | No: toda sucursal activa entrega todos los productos del negocio |
| D2 | ¿Es obligatorio elegir sucursal? | No: si no se elige, se coordina por chat (no rompe la app actual) |
| D3 | ¿Quién confirma en el mostrador? | Quien tenga `VENTAS_ENTREGAR` en esa sucursal: `ADMIN` y `VENTAS`; `ATENCION` no, porque libera dinero |
| D4 | ¿Qué pasa si el negocio entrega y el cliente no muestra el código? | Queda sin definir: hoy vence a los 7 días y vuelve al cliente. Hace falta un camino de disputa (regla 91.4) |
| D5 | ¿Fotos reales de producto para la demo? | Se usan las ilustraciones 3D propias que ya están en el repositorio, con su licencia. Bajarlas de un tercero al sembrar era frágil (Wikimedia respondió 429) |

## H1 — Contrato publicado y base lista
**CA:** Dado el contrato en la rama, cuando E4 genera su cliente, entonces tiene sucursales, ubicación, fotos, guardados y código.
**DoD:** contrato válido, esquema aplicado dos veces, verificadores en verde.
**Estado:** HECHO

### H1.S1 — Contrato y esquema
**CA:** el contrato y el modelo describen lo mismo. **DoD:** los comandos de la tabla. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Contrato `publicidad.yaml` 4.0.0 (encima de la 3.0.0 de E7) | genera interfaz y clientes sin error | `./gradlew :servicios:publicidad:openApiGenerate` → éxito | HECHO |
| H1.S1.M2 | Tablas `sucursal_socio`, `publicacion_imagen`, `publicacion_guardada`, `codigo_de_entrega` y columnas de la compra | esquema aplicado dos veces sin error | `psql -f sql/aplicar.sql` ×2 → 0 | HECHO |
| H1.S1.M3 | Restricciones R-PUB-17 a R-PUB-21 y RLS (F3, F4) | la base rechaza lo prohibido | prueba de rechazos → verde | HECHO |
| H1.S1.M4 | CU-167, CU-168, CU-169 y actualización de CU-139/140/147 | bóveda coherente | `python3 scripts/verificar_boveda.py` → `TODO OK` | HECHO |

## H2 — El negocio cobra lo que entrega
**CA:** Dada una compra retenida, cuando el negocio ingresa el código que muestra el cliente, entonces se paga una sola vez.
**DoD:** pruebas de integración con `svc_publicidad`, idempotencia y carrera; asientos en el reporte. **Estado:** HECHO

### H2.S1 — Entrega con código
**CA:** ver H2. **DoD:** los comandos de la tabla. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Comprar, cancelar y ver compras con el rol real de base | la compra llega a `RETENIDA` con `svc_publicidad` | `integrationTest --tests '*CU139*'` → verde | HECHO |
| H2.S1.M2 | Elegir sucursal al comprar | una sucursal ajena o inactiva se rechaza con AP-CU139-11 | `integrationTest --tests '*CU139Sucursal*'` → verde | HECHO |
| H2.S1.M3 | Emitir y verificar el código | incorrecto, vencido, usado y agotado se rechazan; el correcto paga una vez | `integrationTest --tests '*CU167*'` → verde | HECHO |
| H2.S1.M4 | Ruta del portal y ruta vieja con código; matriz negativa | otro negocio 404, ATENCION 403, sin sesión 401 | `webTest --tests '*Entrega*'` → verde | HECHO |
| H2.S1.M5 | Trabajo que retoma pagos pendientes (F5) | con núcleo caído y repuesto, la compra termina `PAGADA` sin intervención | `integrationTest --tests '*PagosPendientes*'` → verde | HECHO |

## H3 — Tienda con sucursales, fotos, distancia y guardados
**CA:** Dada una ubicación, cuando la persona ordena por cercanía, entonces ve primero lo más cercano sin repetidos entre páginas.
**DoD:** integración y web en verde. **Estado:** HECHO

### H3.S1 — Servidor de la tienda
**CA:** ver H3. **DoD:** los comandos de la tabla. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Sucursales: alta, edición, listado público | el alta repetida con la misma clave no duplica | `integrationTest --tests '*CU168*'` → verde | HECHO |
| H3.S1.M2 | Varias fotos: subir, ordenar, quitar | la décima adicional se rechaza; una sin aprobar no se ve en la tienda | `integrationTest --tests '*CU147Fotos*'` → verde | HECHO |
| H3.S1.M3 | Servir imágenes sin metadatos | una pieza sin aprobar da 404; el GPS no sale | `test --tests '*Metadatos*'` + web → verde | HECHO |
| H3.S1.M4 | Filtro y orden por distancia | recorrer todas las páginas da cada oferta una vez | `integrationTest --tests '*CU140Cercania*'` → verde | HECHO |
| H3.S1.M5 | Guardados | cada persona ve solo los suyos con el rol real de base | `integrationTest --tests '*CU169*'` → verde | HECHO |

## H4 — Portal del proveedor
**CA:** Dado un usuario de ventas, cuando el cliente muestra su código, entonces confirma la entrega y ve el pago.
**DoD:** lint, unitarios, axe, E2E simulado y capturas miradas en 3 anchos y 2 temas. **Estado:** HECHO

### H4.S1 — Vistas
**CA:** ver H4. **DoD:** los comandos de la tabla. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Confirmar entrega en Ventas | código incorrecto se explica en su campo y no se pierde | `ng test --include '**/ventas/**'` → verde | HECHO |
| H4.S1.M2 | Sucursales: lista, alta y edición | horario inválido se señala en su tramo | `ng test --include '**/sucursales/**'` → verde | HECHO |
| H4.S1.M3 | Fotos del producto | subir, ordenar y quitar | `ng test --include '**/productos/**'` → verde | HECHO |
| H4.S1.M4 | Chat con clientes montado | ADMIN y ATENCIÓN lo ven; VENTAS no | `ng test --include '**/layout/**'` + build → verde | HECHO |
| H4.S1.M5 | Prueba visual | 3 anchos × 2 temas, consola sin errores | `playwright test capturas` → revisadas | HECHO |
| H4.S1.M6 | Agregada: avisar quién representa a cada negocio (F9), sin lo cual la bandeja del chat responde siempre 404 | el aviso repetido o viejo no cambia la réplica | `integrationTest --tests '*CU145*'` (publicidad) y `--tests '*CU155*'` (conversaciones) → verde | DESCARTADO: pasó a E7 (evento) y E5 (consumidor) por decisión de la orquestadora; el código quedó en 43cd9caa0 |

### H4.S2 — Despliegue y demostración
**CA:** el portal arranca en su contenedor y las fotos de demostración cargan. **DoD:** los comandos de la tabla. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H4.S2.M1 | Dockerfile y nginx del portal | la imagen responde 200 y reenvía `/api/` | `docker build` + `curl` → 200 | HECHO |
| H4.S2.M2 | Portal en el compose generado | regenerar no deja diferencias | `python3 scripts/generar_compose.py --coolify` + `test_generar_compose.py` → verde | HECHO |
| H4.S2.M3 | Demostración sintética con fotos y licencia | la segunda siembra no inserta nada y cada foto responde 200 | siembra ×2 + `curl` → 200 | HECHO |

## H6 — Correcciones de la revisión independiente (R2) y segunda confirmación
**CA:** ningún P0 ni P1 de R2 abierto en esta rama. **DoD:** una prueba por hallazgo que falla sin el arreglo (`evidencia/contraprueba-r2.txt`). **Estado:** A MEDIAS (falta M12)

### H6.S1 — Compra, entrega y tienda
**CA:** ver H6. **DoD:** los comandos de la tabla. **Estado:** A MEDIAS

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H6.S1.M1 | P0 · la evidencia de la compra viaja a núcleo sin guardarse | sin ella, vencida, ajena o con otro importe: 422 y sin saldo apartado | `integrationTest --tests '*CU139Confirmacion*'` → verde | HECHO |
| H6.S1.M2 | P1-2 · una compra trabada no frena a las demás | la sana se paga; la trabada espera 1, 2, 4 minutos | `integrationTest --tests '*ComprasAMedias*'` → verde | HECHO |
| H6.S1.M3 | P1-3 · una compra pendiente sin respuesta se cierra | vuelve el stock una vez | mismo comando → verde | HECHO |
| H6.S1.M4 | P1-4 · repetir una compra rechazada | el mismo 422, no un 201 | `--tests '*CU139Confirmacion*'` → verde | HECHO |
| H6.S1.M5 | P1-5 · la ruta vieja pide lo mismo que el portal | ATENCION recibe 403 en las dos | `--tests '*CU167QuienConfirma*'` → verde | HECHO |
| H6.S1.M6 | P2-7 · cancelar contra confirmar | con la cancelación pedida no se entrega; motivo real | `--tests '*ComprasAMedias*'` → verde | HECHO |
| H6.S1.M7 | P2-8 · fotos de lo retirado o suspendido | dejan de servirse | `--tests '*CU140SoloVerificados*'` → verde | HECHO |
| H6.S1.M8 | P2-9 · bomba de imagen | se rechaza por la cabecera, y lo que no abre también | `test --tests '*MedidasDeImagen*'` → verde | HECHO |
| H6.S1.M9 | P2-11 · código y claves solo para el sistema | con la sesión de la persona se leen 0 filas | `--tests '*CU140SoloVerificados*'` → verde | HECHO |
| H6.S1.M10 | P2-12 · solo vende un negocio verificado | sin expediente aprobado no se muestra ni se le compra | mismo comando → verde | HECHO |
| H6.S1.M11 | En producción no arranca sin `PUBLICIDAD_ENTREGA_PEPPER` | el proceso termina con error que nombra la variable | arranque del jar con `production` → salida 1 | HECHO |
| H6.S1.M12 | La compra contra el núcleo real de E1 | el 201 y los dos 422 salen de núcleo, no del doble | compra con los dos servicios levantados → 201, AP-CU13-12, AP-CU13-13 | HECHO |
| H6.S1.M13 | Compras entregadas y trabadas en `PAGO_FALLIDO` | se pagan una sola vez aunque las retomen varios a la vez; un rechazo definitivo no se reintenta | `--tests '*ComprasAMedias*'` → verde | HECHO |
| H6.S1.M14 | Cuentas de demostración del portal con su rol | en una base nueva, las tres cuentas traen `ANUNCIANTE` | siembra en base nueva → 3 cuentas | HECHO |
| H6.S1.M15 | Métrica de compras trabadas para la alarma de Operaciones | cuenta las que ya no se arreglan solas | `--tests '*ComprasAMedias*'` → verde | HECHO |
| H6.S1.M16 | Unión con #978 (`77d790a5e`), que trae #993, #1007, #1063 y #1048, y con #1070 (`8730d28ad`) | esquema y semillas dos veces sobre bases de `dev` y de `test`, sin deriva contra una base nueva; suites en verde | comparación de esquemas y suites de publicidad, identidad, núcleo, contratos y portal → 0 fallos | HECHO |

## H7 — Permisos por acción y sucursal, sobre el trabajo de E7
**CA:** quien está limitado a una sucursal no ve ni confirma ventas de otra. **DoD:** los comandos de la tabla. **Estado:** HECHO

### H7.S1 — Integración
**CA:** ver H7. **DoD:** los comandos de la tabla. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H7.S1.M1 | Integrar la rama de E7 y renumerar a CU-167/168/169 | sin conflictos y con los verificadores en verde | `verificar_boveda.py` y los otros cuatro → salida 0 | HECHO |
| H7.S1.M2 | Ventas y entregas por permiso y sucursal | la de otra sucursal: no aparece y da 404 | `--tests '*CU167QuienConfirma*'` → verde | HECHO |
| H7.S1.M3 | Sucursales por permiso, con el tope del paquete | 404 la ajena, 403 abrir otra, 409 pasar el tope | `--tests '*CU168Sucursales*'` → verde | HECHO |
| H7.S1.M4 | Productos y fotos por permiso puntual | ver, editar y publicar se piden por separado | `--tests '*CU147*' --tests '*CU144*'` → verde | HECHO |
| H7.S1.M5 | El portal decide por permisos y abre `/acceso/invitacion` | un acceso a medida entra a lo suyo; sin permisos no abre nada | `yarn test` + `playwright test` → verde | HECHO |
| H7.S1.M6 | Dividir el PR: servidor primero, portal después | dos PR, cada uno con su commit revisado | `gh api .../pulls` → dos abiertos | DESCARTADO: la orquestadora decidió un PR único, con lo de E7 adentro |

## H8 — Segunda revisión (R2, R4) y rol real de la base (T1)
**CA:** ningún P1 abierto de R2 ni R4, y toda operación nueva probada con el rol de su servicio. **DoD:** los comandos de la tabla. **Estado:** HECHO

### H8.S1 — Correcciones
**CA:** ver H8. **DoD:** los comandos de la tabla. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H8.S1.M1 | WebP con largos imposibles o animado | se rechaza en menos de 2 segundos | `test --tests '*MedidasDeImagen*'` → verde | HECHO |
| H8.S1.M2 | La importación por ZIP mide las imágenes | la bomba da `IMAGEN_NO_ADMITIDA` | `test --tests '*PlanillaHostil*'` → verde | HECHO |
| H8.S1.M3 | Dos invitaciones a la vez a la misma persona | queda el acceso de una y la otra recibe 409 | `integrationTest --tests '*CU145EdicionDeAcceso*'` → verde | HECHO |
| H8.S1.M4 | Aprobar exige la versión, y reemplazar un documento la cambia | con la versión vieja, 409; sin versión, 400 | `--tests '*CU143Documentos*'` y `webTest --tests '*ExpedienteDeSocio*'` → verde | HECHO |
| H8.S1.M5 | Reseñas y sugerencias piden su permiso por las rutas viejas | 403 sin el permiso | `--tests '*CU141CU142ActorAjeno*'` → verde | HECHO |
| H8.S1.M6 | Integrar la rama de T1 y su control de rol real | sin operaciones nuevas sin probar | `python3 scripts/verificar_rol_real.py` → salida 0 | HECHO |
| H8.S1.M7 | CU-165 pasa a CU-175 | bóveda coherente | `python3 scripts/verificar_boveda.py` → `TODO OK` | HECHO |
| H8.S1.M8 | Comprar sin confirmar: decide núcleo | se acepta con la convivencia prendida; si no, AP-CU13-12 sin saldo apartado, y la misma clave sirve al confirmar | `--tests '*CU139Confirmacion*'` y los cuatro casos contra el código de E1 → verde | HECHO |
| H8.S1.M9 | Las tres subidas de archivos por HTTP real | entran, repetidas no se duplican, otro archivo da 409 | `--tests '*SubidasPorHttpReal*'` → verde | HECHO |
| H8.S1.M10 | El portal no desborda en tablet con la fuente del CI | 0 px de sobra en las doce vistas | `playwright test` con DejaVu Sans → verde | HECHO |
| H8.S1.M11 | Barridos del CI: 300 líneas y salidas sensibles | sin excepciones nuevas | `./gradlew testBarrido` de los cuatro módulos → verde | HECHO |
| H8.S1.M12 | Invitar con un teléfono ajeno no lo delata | aviso neutro, sin señalar el campo | `:servicios:identidad:integrationTest --tests '*CU145Invitar*'` → verde | HECHO |
| H8.S1.M13 | La prueba del almacén colgado no depende de la carga | baja de 3,5 s a 2,0 s con las mismas aserciones | `test --tests '*AlmacenDelSocioPorMinio*'` → verde | HECHO |
| H8.S1.M14 | Una falta de configuración no deja al negocio sin cobrar, y la métrica no nace en 0 | AP-CU13-06 y 07 se reintentan; la métrica aparece con la primera medición | `test --tests '*BilleteraPorHttp*'` y `integrationTest --tests '*ComprasAMedias*'` → verde | HECHO |
| H8.S1.M16 | El reintento de una compra pide exactamente lo mismo | mismos bytes, también desde otro proceso; un 409 no la cierra | `test --tests '*CuerpoDeLaRetencion*'` → verde | HECHO |
| H8.S1.M17 | Volver a confirmar una compra hecha la devuelve | la original; con otro importe, producto o sucursal, 409 | `integrationTest --tests '*CompraPorHttpReal*'` → verde | HECHO |
| H8.S1.M18 | Dos avisos de liberación a la vez durante la compra | el stock vuelve una vez | `--tests '*ComprasAMedias*'` → verde | HECHO |
| H8.S1.M19 | Pacto de publicidad con núcleo por la compra, lado consumidor | las cinco llamadas, con la confirmación y sus rechazos | `./gradlew :servicios:publicidad:contractTest` → verde | HECHO |
| H8.S1.M20 | Si publicidad muere a mitad de una compra, el reintento la retoma al minuto | una compra, una retención y una unidad; quien perdió la reserva no escribe | `:plataforma:comun-web:integrationTest --tests '*Retomable*'` y `:servicios:publicidad:integrationTest --tests '*CompraPorHttpReal*'` → verde | HECHO |
| H8.S1.M21 | A quien quedó vinculado sin rol se le dice qué pedir | 403 AP-CU145-16, y la entrega no se confirma | `--tests '*CU167QuienConfirma*'` → verde | HECHO |
| H8.S1.M15 | La app móvil compila con el contrato 4.0.0 | análisis y pruebas de la app en verde con el renombre de E4 | `flutter analyze` y `yarn workspace @aportaya/movil test:suite` → verde | HECHO |
| H8.S1.M22 | El beneficiario final se criba con su nombre y su documento, sin pasar por representante | dado un beneficiario sin cuenta, cumplimiento lo coteja y guarda el resultado, también con pasaporte | `:servicios:cumplimiento:integrationTest --tests '*CU143Pacto*'` y `:servicios:publicidad:integrationTest --tests '*CU143*'` → verde | HECHO |
| H8.S1.M23 | Un negocio nuevo llega a aprobado con los servicios reales | expediente, documentos, beneficiario, cribado, cuenta y decisión de otra persona, con cumplimiento, identidad y núcleo reales | recorrido `d` de T2 → `negocio activo` | HECHO |
| H8.S1.M24 | publicidad avisa al arrancar si se exige un nivel de identidad que nadie puede alcanzar | con `INTERMEDIO` arranca y avisa; con `BASICO` no avisa | `:servicios:publicidad:test --tests '*ConfiguracionDeSocios*'` → verde | HECHO |
| H8.S1.M25 | Unión con #1080 y pruebas de pantalla del alta al día | backoffice y portal completos, esquema sin deriva desde `dev` y `test`, los servicios que tocan los choques | `yarn workspace @aportaya/backoffice test:e2e`, el del portal y las suites → verde | HECHO |

## H5 — Cierre
**CA:** el PR a `dev` queda abierto con los gates en verde. **DoD:** los comandos de la tabla. **Estado:** HECHO

### H5.S1 — Regresión y entrega
**CA:** ver H5. **DoD:** los comandos de la tabla. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H5.S1.M1 | Regresión y gates | todo en verde | `./gradlew :servicios:publicidad:check` + verificadores → verde | HECHO |
| H5.S1.M2 | REPORTE.md y PR a `dev` | PR abierto, sin fusionar | `gh api .../pulls` → abierto | HECHO |

## Cambios al plan durante la ejecución
- Ningún servicio tiene permiso de borrar: quitar una foto o un guardado es una baja lógica (`quitada_en`), no un `DELETE`.
- Se agregó H4.S1.M6 (F9) y la restricción R-PUB-22. Tocó dos clases y un puerto de `servicios/conversaciones`, con aviso a la orquestadora.
- El aviso de miembros (F9) y R-PUB-22 salieron de esta rama: los hacen E7 y E5.
- Se agregaron H6 y H7 por la revisión de R2, la decisión del usuario sobre el segundo factor y el modelo de permisos de E7.
- ATENCION perdió `VENTAS_ENTREGAR` en la plantilla de E7: confirmaba, cobraba y recién entonces recibía 403.
- Se agregaron H8.S1.M8 a M18 por los rojos del CI, las pruebas de T2 y E4, y la revisión de R4.
- Se agregaron H8.S1.M22 y M23 por el P1 de T2: ningún negocio nuevo podía aprobarse. Toca cumplimiento (2.1.0): agrega el campo `beneficiario`. La primera versión ampliaba el patrón de `nit`; una prueba existente mostró que así entraba un NIT con letras, y se cambió.
- Se agregó H8.S1.M24, pedido por la orquestadora. El producto aprobado que no vuelve a la venta (T2, ya estaba en `dev`) va en un PR aparte de E16.
- Se agregó H8.S1.M25: el CI mostró 7 pruebas del alta del backoffice que esperaban la ficha anterior (las puso al día E7), y F1 pidió unir #1080. El producto corregido llegó con `dev` (E16).
- El reclamo de entrega (D4) no entra acá: el usuario lo definió y va en un trabajo aparte, después de este PR.
- Los nombres de algunas pruebas cambiaron para seguir `verificar_criterios.py`; los filtros reales están en `REPORTE.md`.

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Otras sesiones tocan `docs/Restricciones.md`, `sql/` y `scripts/` | conflictos al fusionar | cambios acotados; `sql/` se regenera |
| Núcleo real no se levanta en esta sesión | la entrega queda probada contra el doble del contrato | se declara y se prueba el adaptador HTTP |
