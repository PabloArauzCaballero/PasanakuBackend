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
| D3 | ¿Quién confirma en el mostrador? | `ADMIN` y `VENTAS`; `ATENCION` no, porque libera dinero |
| D4 | ¿Qué pasa si el negocio entrega y el cliente no muestra el código? | Queda sin definir: hoy vence a los 7 días y vuelve al cliente. Hace falta un camino de disputa (regla 91.4) |
| D5 | ¿Se pueden versionar fotos de demostración? El guard `sin_capturas.sh` las rechaza | No se toca el guard: se bajan de su fuente al sembrar, con licencia y suma de verificación |

## H1 — Contrato publicado y base lista
**CA:** Dado el contrato en la rama, cuando E4 genera su cliente, entonces tiene sucursales, ubicación, fotos, guardados y código.
**DoD:** contrato válido, esquema aplicado dos veces, verificadores en verde.
**Estado:** EN CURSO

### H1.S1 — Contrato y esquema
**CA:** el contrato y el modelo describen lo mismo. **DoD:** los comandos de la tabla. **Estado:** EN CURSO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Contrato `publicidad.yaml` 3.0.0 | genera interfaz y clientes sin error | `./gradlew :servicios:publicidad:openApiGenerate` → éxito | HECHO |
| H1.S1.M2 | Tablas `sucursal_socio`, `publicacion_imagen`, `publicacion_guardada`, `codigo_de_entrega` y columnas de la compra | esquema aplicado dos veces sin error | `psql -f sql/aplicar.sql` ×2 → 0 | TODO |
| H1.S1.M3 | Restricciones R-PUB-17 a R-PUB-21 y RLS (F3, F4) | la base rechaza lo prohibido | prueba de rechazos → verde | TODO |
| H1.S1.M4 | CU-160, CU-161, CU-162 y actualización de CU-139/140/147 | bóveda coherente | `python3 scripts/verificar_boveda.py` → `TODO OK` | TODO |

## H2 — El negocio cobra lo que entrega
**CA:** Dada una compra retenida, cuando el negocio ingresa el código que muestra el cliente, entonces se paga una sola vez.
**DoD:** pruebas de integración con `svc_publicidad`, idempotencia y carrera; asientos en el reporte. **Estado:** TODO

### H2.S1 — Entrega con código
**CA:** ver H2. **DoD:** los comandos de la tabla. **Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Comprar, cancelar y ver compras con el rol real de base | la compra llega a `RETENIDA` con `svc_publicidad` | `integrationTest --tests '*CU139*'` → verde | TODO |
| H2.S1.M2 | Elegir sucursal al comprar | una sucursal ajena o inactiva se rechaza con AP-CU139-11 | `integrationTest --tests '*CU139Sucursal*'` → verde | TODO |
| H2.S1.M3 | Emitir y verificar el código | incorrecto, vencido, usado y agotado se rechazan; el correcto paga una vez | `integrationTest --tests '*CU160*'` → verde | TODO |
| H2.S1.M4 | Ruta del portal y ruta vieja con código; matriz negativa | otro negocio 404, ATENCION 403, sin sesión 401 | `webTest --tests '*Entrega*'` → verde | TODO |
| H2.S1.M5 | Trabajo que retoma pagos pendientes (F5) | con núcleo caído y repuesto, la compra termina `PAGADA` sin intervención | `integrationTest --tests '*PagosPendientes*'` → verde | TODO |

## H3 — Tienda con sucursales, fotos, distancia y guardados
**CA:** Dada una ubicación, cuando la persona ordena por cercanía, entonces ve primero lo más cercano sin repetidos entre páginas.
**DoD:** integración y web en verde. **Estado:** TODO

### H3.S1 — Servidor de la tienda
**CA:** ver H3. **DoD:** los comandos de la tabla. **Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Sucursales: alta, edición, listado público | el alta repetida con la misma clave no duplica | `integrationTest --tests '*CU161*'` → verde | TODO |
| H3.S1.M2 | Varias fotos: subir, ordenar, quitar | la décima adicional se rechaza; una sin aprobar no se ve en la tienda | `integrationTest --tests '*CU147Fotos*'` → verde | TODO |
| H3.S1.M3 | Servir imágenes sin metadatos | una pieza sin aprobar da 404; el GPS no sale | `test --tests '*Metadatos*'` + web → verde | TODO |
| H3.S1.M4 | Filtro y orden por distancia | recorrer todas las páginas da cada oferta una vez | `integrationTest --tests '*CU140Cercania*'` → verde | TODO |
| H3.S1.M5 | Guardados | cada persona ve solo los suyos con el rol real de base | `integrationTest --tests '*CU162*'` → verde | TODO |

## H4 — Portal del proveedor
**CA:** Dado un usuario de ventas, cuando el cliente muestra su código, entonces confirma la entrega y ve el pago.
**DoD:** lint, unitarios, axe, E2E simulado y capturas miradas en 3 anchos y 2 temas. **Estado:** TODO

### H4.S1 — Vistas
**CA:** ver H4. **DoD:** los comandos de la tabla. **Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Confirmar entrega en Ventas | código incorrecto se explica en su campo y no se pierde | `ng test --include '**/ventas/**'` → verde | TODO |
| H4.S1.M2 | Sucursales: lista, alta y edición | horario inválido se señala en su tramo | `ng test --include '**/sucursales/**'` → verde | TODO |
| H4.S1.M3 | Fotos del producto | subir, ordenar y quitar | `ng test --include '**/productos/**'` → verde | TODO |
| H4.S1.M4 | Chat con clientes montado | ADMIN y ATENCIÓN lo ven; VENTAS no | `ng test --include '**/layout/**'` + build → verde | TODO |
| H4.S1.M5 | Prueba visual | 3 anchos × 2 temas, consola sin errores | `playwright test capturas` → revisadas | TODO |

### H4.S2 — Despliegue y demostración
**CA:** el portal arranca en su contenedor y las fotos de demostración cargan. **DoD:** los comandos de la tabla. **Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H4.S2.M1 | Dockerfile y nginx del portal | la imagen responde 200 y reenvía `/api/` | `docker build` + `curl` → 200 | TODO |
| H4.S2.M2 | Portal en el compose generado | regenerar no deja diferencias | `python3 scripts/generar_compose.py --coolify` + `test_generar_compose.py` → verde | TODO |
| H4.S2.M3 | Demostración sintética con fotos y licencia | la segunda siembra no inserta nada y cada foto responde 200 | siembra ×2 + `curl` → 200 | TODO |

## H5 — Cierre
**CA:** el PR a `dev` queda abierto con los gates en verde. **DoD:** los comandos de la tabla. **Estado:** TODO

### H5.S1 — Regresión y entrega
**CA:** ver H5. **DoD:** los comandos de la tabla. **Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H5.S1.M1 | Regresión y gates | todo en verde | `./gradlew :servicios:publicidad:check` + verificadores → verde | TODO |
| H5.S1.M2 | REPORTE.md y PR a `dev` | PR abierto, sin fusionar | `gh api .../pulls` → abierto | TODO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Otras sesiones tocan `docs/Restricciones.md`, `sql/` y `scripts/` | conflictos al fusionar | cambios acotados; `sql/` se regenera |
| Núcleo real no se levanta en esta sesión | la entrega queda probada contra el doble del contrato | se declara y se prueba el adaptador HTTP |
