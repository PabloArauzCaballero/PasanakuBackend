# Plan — Marketplace, socios, calificaciones y chat (3 olas)

- Fecha: 2026-12-05 · Repos: PasanakuBackend (origin) + espejo frontend · Predecesor: CORR-C (catálogo y compra H5, en test por #610)
- Insumos: [INVENTARIO.md](./INVENTARIO.md) · [DECISIONES.md](./DECISIONES.md)
- Resultado observable: en el celular la tienda se recorre por categorías con íconos 3D, se busca y
  filtra, se entra a la página de cada socio con sus productos y estadísticas, y quien compró
  califica con estrellas, reseña y sugiere; los socios son dados de alta por nosotros con KYB/KYP,
  reciben credenciales por correo y operan su portal web (ventas, billetera, retiros, productos,
  analítica de sentimiento); clientes y socios chatean en tiempo real tipo Messenger.
- Kill-test: en TestFlight, tocar una categoría del carrusel no filtra el catálogo; o un usuario que
  no compró puede publicar una reseña (409 esperado).

## Alcance
- IN: Ola 1 (tienda), Ola 2 (socios), Ola 3 (chat), sus CU en la bóveda, ADR del servicio
  `conversaciones`, contratos OpenAPI, DDL por el generador, pantallas móvil/portal/backoffice,
  pruebas (unitarias, integración con PostgreSQL real, contrato, E2E), despliegue en TEST, TestFlight.
- OUT: producción de retiros (bandera apagada hasta L-11, D4); IA o proveedor externo de
  sentimiento (D3); chat entre clientes (D2); reescritura de historial y Kong (otros trabajos).
- Ambigüedades: A1–A4 en DECISIONES.md.

## Organización de sesiones (pedido de Pablo)
- **Orquestadora** (nube, una por ola): escribe CU, ADR, modelo y contratos de la ola, parte en lotes
  disjuntos por archivos y deja `LOTES-OLA-n.md` con el prompt exacto de cada ejecutora.
- **Ejecutoras** (nube, hasta 4 en paralelo, archivos disjuntos): una por lote, PR a dev sin merge.
- **Revisoras ultra estrictas** (nube, una por PR, independientes de quien ejecutó): reproducen rojo→verde,
  mutantes, autorización negativa, idempotencia, regla 91 si toca dinero; veredicto PASS/FAIL en el PR.
- **Mergeadora** (nube): solo mergea PR con revisión PASS sobre el head actual y CI verde completa
  (sin checks en rojo; los macOS en curso se esperan), promueve a test por cherry-pick y sincroniza espejo.
- **Despachadora**: esta sesión (pasanaku-49) lanza los disparadores y releva lo que se traba.

## H1 — Ola 1: la tienda del celular
**CA:** Dado un participante con TestFlight de la Ola 1, cuando abre la tienda, entonces ve el carrusel
de categorías 3D, busca por texto, filtra, entra a la página del socio con sus tarjetas y estadísticas,
y solo si recibió una compra puede calificar con estrellas, reseñar y sugerir.
**DoD:** CI verde en dev y test · revisión PASS por PR · E2E del recorrido contra TEST · capturas en 3 viewports y 2 temas · TestFlight VALID.
**Estado:** TODO

### H1.S0 — Orquestadora de la Ola 1 (contrato primero)
**CA:** Dado el PLAN y las decisiones de Pablo, cuando la orquestadora termina, entonces existen los CU-140/141/142, el modelo y el DDL generado, la semilla interna de categorías, el contrato OpenAPI aditivo con clientes y Postman regenerados, y `LOTES-OLA-1.md` con cuatro lotes disjuntos en archivos y su prompt listo.
**DoD:** `verificar_boveda.py` EXIT=0 · `generar_ddl.py` sin diff · `sql/aplicar.sql` EXIT=0 en PostgreSQL 16 real · 2.ª corrida de semilla sin inserts · `./gradlew :servicios:publicidad:compileJava` EXIT=0 · `generateOpenApiClients` EXIT=0 · `generar_postman.py` sin diff tras commit · CI del PR sin rojos reales.
**Estado:** HECHO — PR #613 con CI verde, sin merge (lo hace la mergeadora)

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S0.M1 | `LOTES-OLA-1.md`: L1–L4 con archivos exactos, microtareas, CA, DoD y prompt completo | ningún archivo aparece en dos lotes | script de disjunción sobre las listas → 0 repetidos | HECHO — `evidencia/h1-s0-m1-disjuncion.txt` |
| H1.S0.M2 | PR a dev «MKT Ola 1: contratos, modelo y CU (orquestadora)» con CI esperada | CI sin rojos atribuibles al cambio | `gh api …/check-runs` pegado | HECHO — PR #613, CI verde en `2db7ca0f7` · `evidencia/h1-ci.txt` |

### H1.S1 — Categorías (modelo, semilla, íconos 3D)
**CA:** El catálogo de categorías existe como concepto codificado administrable y cada publicación tiene una.
**DoD:** `python3 scripts/generar_ddl.py` + `sql/aplicar.sql` en PostgreSQL real EXIT=0, deriva en verde, semilla idempotente (2.ª corrida 0 filas).
**Estado:** EN CURSO — M1–M3 HECHO (orquestadora); M4 en L4. `categoria_id` nace NULL (expandir): «cada publicación tiene una» se cumple cuando L1 asigna las de demo y la Ola 2 obliga la columna (contraer). — lista propuesta a confirmar por Pablo (A1): Almacén y abarrotes · Tecnología · Hogar · Salud y farmacia · Belleza y cuidado personal · Moda y calzado · Educación y librería · Bebés y niños · Mascotas · Deportes · Ferretería y construcción · Restaurantes y comida · Movilidad y repuestos · Servicios.

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | CU-140 «Explorar la tienda por categorías, búsqueda y filtros» en la bóveda | CU con flujo, errores y reglas; índice de casos completo | `python3 -I scripts/verificar_boveda.py` EXIT=0 | HECHO — `evidencia/h1-gates-ci-locales.txt` (verificar_boveda: 0 fallas) |
| H1.S1.M2 | Entidad `categoria_comercial` (código estable, nombre, orden, ícono, activa) + `publicacion_comercial.categoria_id` en el modelo | DDL generado con FK e índice con nombre | generar_ddl + aplicar en PG real EXIT=0, deriva OK | HECHO — `evidencia/h1-esquema-aplicar.txt`, `evidencia/h1-invariantes-resena-sugerencia.txt` |
| H1.S1.M3 | Semilla interna de las 14 categorías (catálogo interno declarado, D7) | 2.ª corrida no inserta | salida de las dos corridas | HECHO — `evidencia/h1-semilla-categorias-dos-corridas.txt` (merge sujeto al OK de Pablo, A1) |
| H1.S1.M4 | Íconos 3D por script Blender, PNG/WebP @1x/@2x/@3x, licencia propia declarada | 14 íconos ≥ 1080 px, peso ≤ 60 KB WebP | script + `identify` de cada archivo | TODO — lote L4, sesión `claude/mkt-iconos-3d` (contrato de assets en LOTES-OLA-1.md) |

### H1.S2 — Búsqueda y filtros en el catálogo (publicidad)
**CA:** `GET /publicidad/catalogo` acepta `q`, `categoria`, `socio`, `precioMin`, `precioMax`, `calificacionMin`, `orden` (lista blanca) con paginación por cursor estable.
**DoD:** contrato OpenAPI + tests web/integración en PG real + contractTest verdes.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Contrato OpenAPI de filtros y `q` (versión menor, aditiva) | lint del contrato y clientes generados | `./gradlew generateOpenApiClients` EXIT=0 | HECHO — `evidencia/h1-clientes-generados.txt` |
| H1.S2.M2 | Búsqueda normalizada (unaccent + lower) sobre título, texto, socio y categoría con índice trigram con nombre | `q=cafe` encuentra «Café» | integrationTest dirigido verde | TODO — lote L1 (LOTES-OLA-1.md) |
| H1.S2.M3 | Filtros y orden por lista blanca con desempate por id | orden inválido → 400 del contrato | webTest dirigido verde | TODO — lote L1 (LOTES-OLA-1.md) |

### H1.S3 — Página del socio y estadísticas
**CA:** `GET /publicidad/socios/{id}` devuelve perfil público (nombre, logo, descripción, categoría, calificación, ventas confirmadas, tiempo de entrega promedio) y sus publicaciones paginadas; sin datos sensibles.
**DoD:** tests verdes + respuesta mínima revisada (regla 90.1.8).
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S3.M1 | Campos públicos del socio (logo, descripción) en el modelo | DDL y deriva OK | generar_ddl + aplicar EXIT=0 | HECHO — `evidencia/h1-esquema-aplicar.txt` |
| H1.S3.M2 | Endpoint perfil público + estadísticas desde datos propios de publicidad | socio inexistente → 404; suspendido → 404 | webTest + integrationTest verdes | TODO — lote L1 (LOTES-OLA-1.md) |
| H1.S3.M3 | Catálogo filtrado por socio (reusa H1.S2) | solo publicaciones PUBLICADAS y vigentes del socio | integrationTest verde | TODO — lote L1 (LOTES-OLA-1.md) |

### H1.S4 — Calificaciones, reseñas y sugerencias (verificadas)
**CA:** Solo quien tiene una compra con entrega confirmada califica ese producto (y al socio), una vez por compra; se publica con filtro automático; el socio responde; cualquiera denuncia. Sugerencias cliente→socio con 1–5 estrellas solo si le compró algo.
**DoD:** autorización negativa (sin compra, compra no entregada, otro usuario, sin token) → 403/409 del contrato; idempotencia por clave; tests en PG real.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S4.M1 | CU-141 «Calificar y reseñar una compra» y CU-142 «Sugerir al socio» en la bóveda | verificador de bóveda verde | `verificar_boveda.py` EXIT=0 | HECHO — `evidencia/h1-gates-ci-locales.txt` (verificar_boveda: 0 fallas) |
| H1.S4.M2 | Tablas `resena_compra` (producto 1–5, socio 1–5, texto, estado de moderación, respuesta del socio) y `sugerencia_socio` en publicidad; UNIQUE por compra | sin compra no hay fila posible (FK a `compra_a_aliado`) | generar_ddl + aplicar + deriva OK | HECHO — `evidencia/h1-invariantes-resena-sugerencia.txt` (23 PASS / 0 FAIL) |
| H1.S4.M3 | Elegibilidad en la escritura (`compra.estado = ENTREGA_CONFIRMADA AND comprada_por = actor`) | compra ajena o no entregada → 409 | integrationTest rojo→verde | TODO — lote L2 (LOTES-OLA-1.md) |
| H1.S4.M4 | Filtro automático (groserías, teléfonos, correos, documentos) y denuncia | texto con teléfono → se publica enmascarado o rechazado según regla | unitarios verdes | TODO — lote L2 (LOTES-OLA-1.md) |
| H1.S4.M5 | Agregados de calificación por producto y socio (promedio, conteo, distribución) | coinciden con las reseñas publicadas | integrationTest verde | TODO — lote L2 (LOTES-OLA-1.md) |
| H1.S4.M6 | `GET /publicidad/compras/mias` para «Mis compras» (punto de entrada a calificar) | solo las del actor, paginado | webTest con matriz negativa verde | TODO — lote L2 (LOTES-OLA-1.md) |

### H1.S5 — App: la tienda nueva
**CA:** Carrusel horizontal de categorías 3D arriba, buscador multicampo, chips de filtros, tarjetas con imagen y estrellas, página del socio con tarjetas y estadísticas, Mis compras, calificar/reseñar/sugerir con estrellas; 4 estados por vista; claro/oscuro; reduce motion.
**DoD:** `flutter test` dirigido + goldens Linux (docker, memoria goldens-linux-docker) + capturas 3 viewports × 2 temas inspeccionadas + E2E contra TEST.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S5.M1 | Componente `CarruselDeCategorias` en diseno_flutter (scroll X, ícono 3D, seleccionado accesible) | golden + semántica de botón | widget test + golden verdes | TODO — lote L3 (LOTES-OLA-1.md) |
| H1.S5.M2 | Buscador con debounce y filtros (chips + hoja) conectados al cliente generado | consulta enviada con `q` y filtros | widget test verde | TODO — lote L3 (LOTES-OLA-1.md) |
| H1.S5.M3 | Tarjeta de producto con imagen, precio, estrellas y socio tocable | golden claro/oscuro | goldens verdes | TODO — lote L3 (LOTES-OLA-1.md) |
| H1.S5.M4 | Página del socio (cabecera, estadísticas, grilla de productos) | 4 estados | widget tests verdes | TODO — lote L3 (LOTES-OLA-1.md) |
| H1.S5.M5 | Mis compras + calificar/reseñar (estrellas producto y socio) + sugerir | sin compra entregada el botón no aparece y el servidor igual rechaza | widget test + E2E contra TEST | TODO — lote L3 (LOTES-OLA-1.md) |
| H1.S5.M6 | Despliegue en TEST + TestFlight de la Ola 1 | build VALID en App Store Connect | consulta ASC con `processingState=VALID` | TODO |

## H2 — Ola 2: socios (alta KYB/KYP, portal, billetera, retiros, analítica)
**CA:** Un operador da de alta un socio con KYB/KYP y su catálogo desde el backoffice; el backend envía las credenciales por correo; el socio entra a `apps/portal-socios`, edita lo no sensible, gestiona productos, ve ventas, saldo liberado y retira (TEST), y ve un tablero de calificaciones y sentimiento.
**DoD:** igual que H1 + evidencia regla 91 (asientos, idempotencia, cuadre, reversa, redondeo) para saldo y retiros.
**Estado:** TODO — la orquestadora de la Ola 2 descompone en microtareas antes de ejecutar.

| ID | Subtarea | CA | Estado |
|---|---|---|---|
| H2.S1 | Alta KYB/KYP del socio (publicidad + identidad + cumplimiento, documentos en MinIO) y pantalla en backoffice | operador completa el expediente; socio queda ACTIVO solo con screening OK | TODO |
| H2.S2 | Carga de catálogo (formulario + Excel/CSV + imágenes, vista previa) | errores por celda; nada se publica sin confirmar | TODO |
| H2.S3 | Invitación por correo con roles ADMIN/VENTAS/ATENCIÓN (extiende `INVITACION_OPERADOR`) | token de un uso con vencimiento | TODO |
| H2.S4 | `apps/portal-socios`: login, perfil editable salvo sensibles, productos (alta, baja, precio, stock) | campo sensible → 422 del contrato | TODO |
| H2.S5 | Ventas y billetera del socio desde el mayor (subcuenta por socio en vez de la común `OBLIGACION_ALIADOS`) | saldo = mayor; cuadre | TODO |
| H2.S6 | Retiros a cuenta verificada con 72 h de enfriamiento, segundo factor, bandera de producción apagada | doble envío no duplica | TODO |
| H2.S7 | Tablero de analítica y sentimiento por reglas (D3) con el mejor diseño | métricas cuadran con reseñas | TODO |

## H3 — Ola 3: chat tipo Messenger
**CA:** Cliente y socio conversan en tiempo real con texto, imágenes, instantáneas, audio, ubicación en mapa y reacciones; el socio ordena en carpetas; ambos bloquean, silencian y apagan el «visto»; push cuando la app está cerrada.
**DoD:** igual que H1 + prueba de caída del servicio (regla 98.8) + latencia medida.
**Estado:** TODO — la orquestadora de la Ola 3 descompone en microtareas antes de ejecutar.

| ID | Subtarea | CA | Estado |
|---|---|---|---|
| H3.S1 | ADR del servicio `conversaciones` (regla 98.7) + esqueleto + Kong (WebSocket) | ADR aceptado por Pablo | TODO |
| H3.S2 | Modelo: conversación, participante, mensaje, adjunto, reacción, carpeta (solo socio), bloqueo, silencio, preferencia de visto | DDL + deriva OK | TODO |
| H3.S3 | Transporte en tiempo real + entrega/visto + reconexión sin pérdida | mensaje llega una vez tras reconectar | TODO |
| H3.S4 | Adjuntos (MinIO, tipo real y tamaño validados), audio, ubicación OSM | archivo inválido → 422 | TODO |
| H3.S5 | Push Firebase/APNs (doble declarado hasta tener el proyecto de Pablo, A4) | notificación con la app cerrada | TODO |
| H3.S6 | UI móvil y portal: lista, conversación, carpetas, bloquear, silenciar, visto | 4 estados, a11y, goldens | TODO |
| H3.S7 | Borrado para mí / para todos 1 h, retención 2 años, denuncia (D16) | borrar para todos a los 61 min → 409 | TODO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Categorías sin confirmar (A1) | bloquea merge de H1.S1.M3 | se trabaja contra la lista propuesta; merge tras el OK |
| L-11 sin dictamen | retiros en producción | bandera apagada; TEST completo (D4) |
| Firebase sin proyecto (A4) | push real | doble declarado en 3 niveles (regla 65) |
| Conflictos con Kong (pasanaku-75) y la carpeta `infra/` en dev | merges | la mergeadora avisa a pasanaku-75 antes de cada merge a dev |
| Íconos 3D por script de calidad insuficiente | UX | revisión visual con capturas antes del merge; Pablo aprueba |
