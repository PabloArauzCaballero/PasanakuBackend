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
**Estado:** A MEDIAS — S0, S1–S4, S6 cerradas o con su salvedad; S5 A MEDIAS. Faltan E2E contra TEST, despliegue en TEST y TestFlight (H1.S5.M6)

### H1.S0 — Orquestadora de la Ola 1 (contrato primero)
**CA:** Dado el PLAN y las decisiones de Pablo, cuando la orquestadora termina, entonces existen los CU-140/141/142, el modelo y el DDL generado, la semilla interna de categorías, el contrato OpenAPI aditivo con clientes y Postman regenerados, y `LOTES-OLA-1.md` con cuatro lotes disjuntos en archivos y su prompt listo.
**DoD:** `verificar_boveda.py` EXIT=0 · `generar_ddl.py` sin diff · `sql/aplicar.sql` EXIT=0 en PostgreSQL 16 real · 2.ª corrida de semilla sin inserts · `./gradlew :servicios:publicidad:compileJava` EXIT=0 · `generateOpenApiClients` EXIT=0 · `generar_postman.py` sin diff tras commit · CI del PR sin rojos reales.
**Estado:** HECHO — PR #613 con CI verde, sin merge (lo hace la mergeadora)

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S0.M1 | `LOTES-OLA-1.md`: L1–L4 con archivos exactos, microtareas, CA, DoD y prompt completo | ningún archivo aparece en dos lotes | script de disjunción sobre las listas → 0 repetidos | HECHO — `evidencia/h1-s0-m1-disjuncion.txt` |
| H1.S0.M2 | PR a dev «MKT Ola 1: contratos, modelo y CU (orquestadora)» con CI esperada | CI sin rojos atribuibles al cambio | `gh api …/check-runs` pegado | HECHO — PR #613, CI verde en `2db7ca0f7` · `evidencia/h1-ci.txt` |

### H1.S6 — Arreglos R0 (veredicto FAIL del PR #613)
**Origen:** `docs/trabajo/2026-12-05-marketplace-socios/veredictos/R0-613.md` (rama `claude/mkt-rev-613`, head revisado `70e287c7d`). Decisiones de la sesión coordinadora con supuesto conservador hasta que Pablo confirme (A10, A11 en DECISIONES.md).
**CA:** Dado el veredicto R0 con 9 hallazgos a resolver, cuando la ejecutora termina, entonces cada hallazgo tiene su commit, su evidencia `evidencia/r0-arreglos-*.txt` y el PR queda listo para R1 sin merge.
**DoD:** `python3 -I scripts/verificar_boveda.py` EXIT=0 · `generar_ddl.py` sin diff tras regenerar · `h1-invariantes.sql` todos PASS y mutantes M1–M7 muertos · `./gradlew :servicios:publicidad:test :servicios:publicidad:webTest :servicios:publicidad:integrationTest` verde · `verificar_criterios.py` y `verificar_pruebas_web.py` EXIT=0.
**Estado:** HECHO — los 10 DoD con salida en `evidencia/r0-arreglos-*.txt`; espera la revisión R1 (sin merge)

| ID | Microtarea (hallazgo) | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S6.M1 | #1 Sacar la semilla 27 de categorías de este PR a la rama `claude/mkt-semilla-categorias` con PR DRAFT a dev; REPORTE dice «primer merge» | el diff de #613 contra dev no contiene `27-categorias-comerciales.*` ni su `\ir`; existe el PR draft | `git diff --name-only origin/dev...HEAD \| grep -c 27-categorias` → 0 · `gh api …/pulls?head=…` draft=true | HECHO — commit `6dfeba061`; semilla en `claude/mkt-semilla-categorias`, PR #622 DRAFT · `evidencia/r0-arreglos-gates.txt` (deriva) y `git diff --name-only` sin `27-categorias` |
| H1.S6.M2 | #2 A11 en DECISIONES: la denuncia no oculta; el representante del socio no denuncia (422 `AP-CU141-08`) en CU-141, contrato y prompt L2 | CU-141 paso 6 y flujo 6c, `denunciarResena` y LOTES dicen lo mismo | `verificar_criterios.py` EXIT=0 · `grep -c AP-CU141-08` en los tres archivos ≥ 1 | HECHO — `d4c89504f` · `evidencia/r0-arreglos-gates.txt` (verificar_criterios EXIT=0) |
| H1.S6.M3 | #3 `denuncia_resena.clave_idempotencia` NOT NULL + UQ y `resena_compra.clave_respuesta` NULL + índice único parcial; `ck_resena_compra_respuesta` con cuatro columnas; DDL regenerado | `\d` muestra las columnas e índices; respuesta sin clave → rechazo del CHECK | `generar_ddl.py` + `git status` · `aplicar.sql` EXIT=0 · casos en `h1-invariantes.sql` PASS | HECHO — `71fa76f7e` · `evidencia/r0-arreglos-esquema-aplicar.txt`, casos 21–24 y 28–31 de `evidencia/r0-arreglos-invariantes.txt` |
| H1.S6.M4 | #4 `fn_pub_sugerencia_inmutable` BEFORE UPDATE en `docs/Restricciones.md` (R-PUB-11) | los 3 UPDATE del hallazgo se rechazan con `R-PUB-11` | casos en `h1-invariantes.sql` PASS | HECHO — `71fa76f7e` · casos 45–49 de `evidencia/r0-arreglos-invariantes.txt` |
| H1.S6.M5 | #5 `h1-invariantes.sql` con los casos exactos del hallazgo y corrida de los mutantes M1–M7 | 0 FAIL y los 7 mutantes mueren (cada uno ≥ 1 FAIL) | `psql -f h1-invariantes.sql` + script de mutantes → `evidencia/r0-arreglos-invariantes.txt`, `r0-arreglos-mutantes.txt` | HECHO — `71fa76f7e` · 52 PASS / 0 FAIL `evidencia/r0-arreglos-invariantes.txt`; 12/12 mutantes mueren `evidencia/r0-arreglos-mutantes.txt` |
| H1.S6.M6 | #6 A10 en DECISIONES; `autor` = «Comprador verificado» por defecto en `ResenaPublica` y `SalidaSugerencia`, CU-141/142 | ninguna description del contrato ni CU promete nombre de pila | `grep -c 'nombre de pila'` en contrato y CU-141/142 → 0 | HECHO — `d4c89504f` · `grep 'nombre de pila'` → 0 en contrato y CU-141/142 |
| H1.S6.M7 | #7 `fn_pub_resena_inmutable` impide sobrescribir la respuesta (y su clave) | UPDATE de una respuesta ya escrita → `R-PUB-10` | caso en `h1-invariantes.sql` PASS | HECHO — `71fa76f7e` · casos 25–27 de `evidencia/r0-arreglos-invariantes.txt`; mutante M9 muere |
| H1.S6.M8 | #8 Quitar `activa` de `actualizar` en el JSON de la semilla (en la rama de la semilla) | resiembra no reactiva una categoría desactivada | en `claude/mkt-semilla-categorias`: desactivar, resembrar, `activa=false` → `evidencia/r0-arreglos-semilla.txt` | HECHO — `e03c7d258` en `claude/mkt-semilla-categorias` (PR #622) · `evidencia/r0-arreglos-semilla.txt` |
| H1.S6.M9 | #9 `listarSugerenciasDelSocio` (GET) sin efecto + `POST /publicidad/socios/{socioId}/sugerencias/leidas` (ids, idempotente por estado); contrato 1.4.0, clientes/Postman/catálogo regenerados | el GET no promete cambio; la operación nueva existe con `@Permiso` y 501 hasta L2 | `generateOpenApiClients` EXIT=0 · webTest verde | HECHO — `d4c89504f` · `evidencia/r0-arreglos-clientes.txt`, `evidencia/r0-arreglos-publicidad-gradle.txt` (webTest 37/0) |
| H1.S6.M10 | Gates, regresión de publicidad, REPORTE, push y comentarios en #613 (y en el PR de L2 si existe) | todos los DoD de H1.S6 en verde; comentario «LISTO PARA R1» con el SHA | salidas en `evidencia/r0-arreglos-gates.txt` | HECHO — `evidencia/r0-arreglos-gates.txt`, `evidencia/r0-arreglos-publicidad-gradle.txt` (test 19/0, webTest 37/0, integrationTest 81/0); comentario «LISTO PARA R1» en #613 |

Fuera de alcance de R0 (registrados como deuda, el veredicto los admite): #10 (códigos 422 en comentarios YAML, salvo en las operaciones que esta subtarea toca) y #11 (texto de H1.S4.M3, corregido abajo por ser una palabra).

### H1.S1 — Categorías (modelo, semilla, íconos 3D)
**CA:** El catálogo de categorías existe como concepto codificado administrable y cada publicación tiene una.
**DoD:** `python3 scripts/generar_ddl.py` + `sql/aplicar.sql` en PostgreSQL real EXIT=0, deriva en verde, semilla idempotente (2.ª corrida 0 filas).
**Estado:** A MEDIAS — M1–M4 HECHO (PRs #613, #622, #614). Falta que «cada publicación tenga una» categoría: `categoria_id` nace NULL (expandir) y la Ola 2 lo obliga (contraer). Lista A1 cerrada: OK de Pablo 2026-12-06 (D7).

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | CU-140 «Explorar la tienda por categorías, búsqueda y filtros» en la bóveda | CU con flujo, errores y reglas; índice de casos completo | `python3 -I scripts/verificar_boveda.py` EXIT=0 | HECHO — `evidencia/h1-gates-ci-locales.txt` (verificar_boveda: 0 fallas) |
| H1.S1.M2 | Entidad `categoria_comercial` (código estable, nombre, orden, ícono, activa) + `publicacion_comercial.categoria_id` en el modelo | DDL generado con FK e índice con nombre | generar_ddl + aplicar en PG real EXIT=0, deriva OK | HECHO — `evidencia/h1-esquema-aplicar.txt`, `evidencia/h1-invariantes-resena-sugerencia.txt` |
| H1.S1.M3 | Semilla interna de las 14 categorías (catálogo interno declarado, D7) | 2.ª corrida no inserta | salida de las dos corridas | HECHO — `evidencia/h1-semilla-categorias-dos-corridas.txt`; desde R0 vive en `claude/mkt-semilla-categorias`, PR #622 DRAFT, OK de Pablo 2026-12-06 (D7; A1 cerrada), pendiente R1 y merge |
| H1.S1.M4 | Íconos 3D por script Blender, PNG/WebP @1x/@2x/@3x, licencia propia declarada | 14 íconos ≥ 1080 px, peso ≤ 60 KB WebP | script + `identify` de cada archivo | HECHO — PR #614, `L4/evidencia/identify.txt` (42 WebP 96/192/288 ≤ 60 KB) y `L4/evidencia/r0-pil.txt` (PASS 42 / FAIL 0); 14 maestros 1080 px en `herramientas/iconos-3d/maestros/` |

### H1.S2 — Búsqueda y filtros en el catálogo (publicidad)
**CA:** `GET /publicidad/catalogo` acepta `q`, `categoria`, `socio`, `precioMin`, `precioMax`, `calificacionMin`, `orden` (lista blanca) con paginación por cursor estable.
**DoD:** contrato OpenAPI + tests web/integración en PG real + contractTest verdes.
**Estado:** HECHO — M1–M3 HECHO (PR #616)

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Contrato OpenAPI de filtros y `q` (versión menor, aditiva) | lint del contrato y clientes generados | `./gradlew generateOpenApiClients` EXIT=0 | HECHO — `evidencia/h1-clientes-generados.txt` |
| H1.S2.M2 | Búsqueda normalizada (unaccent + lower) sobre título, texto, socio y categoría con índice trigram con nombre | `q=cafe` encuentra «Café» | integrationTest dirigido verde | HECHO — PR #616, `L1/evidencia/l1-s5-m1-gradle.txt` (CU140TiendaTest) y `L1/evidencia/l1-s2-m5-explain-busqueda.txt` |
| H1.S2.M3 | Filtros y orden por lista blanca con desempate por id | orden inválido → 400 del contrato | webTest dirigido verde | HECHO — PR #616, `L1/evidencia/l1-s5-m1-gradle.txt` (CatalogoDeAliadosWebTest, TiendaWebTest, CU140RechazosTest) |

### H1.S3 — Página del socio y estadísticas
**CA:** `GET /publicidad/socios/{id}` devuelve perfil público (nombre, logo, descripción, categoría, calificación, ventas confirmadas, tiempo de entrega promedio) y sus publicaciones paginadas; sin datos sensibles.
**DoD:** tests verdes + respuesta mínima revisada (regla 90.1.8).
**Estado:** HECHO — M1–M3 HECHO (PR #616)

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S3.M1 | Campos públicos del socio (logo, descripción) en el modelo | DDL y deriva OK | generar_ddl + aplicar EXIT=0 | HECHO — `evidencia/h1-esquema-aplicar.txt` |
| H1.S3.M2 | Endpoint perfil público + estadísticas desde datos propios de publicidad | socio inexistente → 404; suspendido → 404 | webTest + integrationTest verdes | HECHO — PR #616, `L1/evidencia/l1-s5-m1-gradle.txt` y `L1/evidencia/l1-s3-m2-rls-ventas-comoSistema.txt` |
| H1.S3.M3 | Catálogo filtrado por socio (reusa H1.S2) | solo publicaciones PUBLICADAS y vigentes del socio | integrationTest verde | HECHO — PR #616, `L1/evidencia/l1-s5-m1-gradle.txt` (TiendaWebTest 404 igual; CU140TiendaTest) |

### H1.S4 — Calificaciones, reseñas y sugerencias (verificadas)
**CA:** Solo quien tiene una compra con entrega confirmada califica ese producto (y al socio), una vez por compra; se publica con filtro automático; el socio responde; cualquiera denuncia. Sugerencias cliente→socio con 1–5 estrellas solo si le compró algo.
**DoD:** autorización negativa (sin compra, compra no entregada, otro usuario, sin token) → 403/409 del contrato; idempotencia por clave; tests en PG real.
**Estado:** HECHO — M1–M6 HECHO (PRs #613 y #630)

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S4.M1 | CU-141 «Calificar y reseñar una compra» y CU-142 «Sugerir al socio» en la bóveda | verificador de bóveda verde | `verificar_boveda.py` EXIT=0 | HECHO — `evidencia/h1-gates-ci-locales.txt` (verificar_boveda: 0 fallas) |
| H1.S4.M2 | Tablas `resena_compra` (producto 1–5, socio 1–5, texto, estado de moderación, respuesta del socio) y `sugerencia_socio` en publicidad; UNIQUE por compra | sin compra no hay fila posible (FK a `compra_a_aliado`) | generar_ddl + aplicar + deriva OK | HECHO — `evidencia/h1-invariantes-resena-sugerencia.txt` (23 PASS / 0 FAIL) |
| H1.S4.M3 | Elegibilidad en la escritura (`compra.estado IN ('ENTREGA_CONFIRMADA','PAGADA') AND comprada_por = actor`, A6) | compra ajena o no entregada → 409 | integrationTest rojo→verde | HECHO — PR #630, `L2/evidencia/h1-s2-s3-integracion-cu141-cu142.txt` (L2.H1.S2.M1, H1.S3.M1) |
| H1.S4.M4 | Filtro automático (groserías, teléfonos, correos, documentos) y denuncia | texto con teléfono → se publica enmascarado o rechazado según regla | unitarios verdes | HECHO — PR #630, `L2/evidencia/h1-s1-m1-filtro-de-texto.txt` y `L2/evidencia/r0-h5-filtro-7-digitos.txt`; denuncia: `L2/evidencia/r0-h3-clave-denuncia-ajena.txt` |
| H1.S4.M5 | Agregados de calificación por producto y socio (promedio, conteo, distribución) | coinciden con las reseñas publicadas | integrationTest verde | HECHO — PR #630, `L2/evidencia/h1-s2-s3-integracion-cu141-cu142.txt` («cuadre: agregado = conteo PUBLICADAS») |
| H1.S4.M6 | `GET /publicidad/compras/mias` para «Mis compras» (punto de entrada a calificar) | solo las del actor, paginado | webTest con matriz negativa verde | HECHO — PR #630, `L2/evidencia/h1-s4-webtest.txt` (MisComprasWebTest, matriz negativa) y `L2/evidencia/h1-s2-s3-integracion-cu141-cu142.txt` |

### H1.S5 — App: la tienda nueva
**CA:** Carrusel horizontal de categorías 3D arriba, buscador multicampo, chips de filtros, tarjetas con imagen y estrellas, página del socio con tarjetas y estadísticas, Mis compras, calificar/reseñar/sugerir con estrellas; 4 estados por vista; claro/oscuro; reduce motion.
**DoD:** `flutter test` dirigido + goldens Linux (docker, memoria goldens-linux-docker) + capturas 3 viewports × 2 temas inspeccionadas + E2E contra TEST.
**Estado:** A MEDIAS — M1–M4 HECHO contra doble (PR #618); M5 sin E2E contra TEST; M6 TODO (dev→test y TestFlight pendientes)

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S5.M1 | Componente `CarruselDeCategorias` en diseno_flutter (scroll X, ícono 3D, seleccionado accesible) | golden + semántica de botón | widget test + golden verdes | HECHO — PR #618, `L3/evidencia/l3-s1-moleculas-widget.txt`, `l3-s1-m3-goldens-moleculas.txt` (contra doble del contrato 1.3.0) |
| H1.S5.M2 | Buscador con debounce y filtros (chips + hoja) conectados al cliente generado | consulta enviada con `q` y filtros | widget test verde | HECHO — PR #618, `L3/evidencia/l3-dod-app.txt` (tienda_filtros_test; contra doble) |
| H1.S5.M3 | Tarjeta de producto con imagen, precio, estrellas y socio tocable | golden claro/oscuro | goldens verdes | HECHO — PR #618, `L3/evidencia/l3-dod-app.txt`, `l3-s5-m2-regresion-app.txt` (contra doble) |
| H1.S5.M4 | Página del socio (cabecera, estadísticas, grilla de productos) | 4 estados | widget tests verdes | HECHO — PR #618, `L3/evidencia/l3-dod-app.txt` (socio_test; contra doble) |
| H1.S5.M5 | Mis compras + calificar/reseñar (estrellas producto y socio) + sugerir | sin compra entregada el botón no aparece y el servidor igual rechaza | widget test + E2E contra TEST | HECHO — widget tests verdes contra doble (`L3/evidencia/l3-dod-app.txt`) y E2E contra TEST el 2026-12-07 con la cuenta sintética SINT-E2E-A: «Mis compras» vacío y sin botón de calificar (captura inspeccionada; las PNG de `evidencia/` no se versionan, `.gitignore:97`: el árbol de accesibilidad queda en el `.txt`), `GET /publicidad/compras/mias` 200 con 0 ítems, `POST /publicidad/compras/<id>/resena` 404 AP-VAL-05 para una compra inexistente y 401 sin sesión (`evidencia/h1s5m5-e2e-test.txt`). No cubierto contra TEST: compra existente no entregada (409), que exige billetera con saldo |
| H1.S5.M6 | Despliegue en TEST + TestFlight de la Ola 1 | build VALID en App Store Connect | consulta ASC con `processingState=VALID` | HECHO — TEST desplegado en 551ffc8; build 202612070941 desde origin/test c7b1c59d8 subido y `processingState=VALID` en App Store Connect (`evidencia/h1s5m6-testflight-202612070941.txt`) |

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
| Categorías sin confirmar (A1) | bloquea el merge de PR #622 (la semilla salió de #613) y la demo de L1, que referencia `ALMACEN` | PR #622 en DRAFT hasta el OK; L1 usa categorías sintéticas o espera #622 |
| L-11 sin dictamen | retiros en producción | bandera apagada; TEST completo (D4) |
| Firebase sin proyecto (A4) | push real | doble declarado en 3 niveles (regla 65) |
| Conflictos con Kong (pasanaku-75) y la carpeta `infra/` en dev | merges | la mergeadora avisa a pasanaku-75 antes de cada merge a dev |
| Íconos 3D por script de calidad insuficiente | UX | revisión visual con capturas antes del merge; Pablo aprueba |
