# Inventario y catálogo de brechas — Marketplace, socios, calificaciones y chat

- Fecha: 2026-12-05 · Fuente: `origin/dev` (la rama local está 1254 commits atrás) · Peldaño: DISCOVERED
- Pedido de Pablo (2026-12-05): marketplace tipo tienda en el celular, calificaciones con estrellas,
  reseñas solo de compradores, sugerencias con estrellas, alta de socios por nosotros (KYB/KYP),
  portal del socio (ventas, billetera, retiros, productos, analítica de sentimiento) y chat tipo
  Messenger entre clientes y socios.

## 1. Lo que existe hoy

| Área | Existe | Dónde |
|---|---|---|
| Catálogo en el celular | Lista vertical de tarjetas solo texto, detalle con imagen 16:9, paginación por cursor | `apps/movil/lib/pantallas/alianzas/` (`pantalla_tienda.dart`, `tarjeta_de_publicacion.dart`, `pantalla_publicacion.dart`) |
| Compra con retención 7 días | CU-139 completo (app + publicidad + núcleo), en dev; promoción a test #610 | `dominio/cu139_comprar_a_aliado.dart`, `hoja_de_compra.dart` |
| API del catálogo | `GET /publicidad/catalogo` (solo `limite` + cursor), `GET /publicidad/catalogo/{id}`, `POST /publicidad/compras`, entrega/cancelación | `servicios/publicidad/src/main/resources/openapi/publicidad.yaml` |
| Socio | `socio_comercial` (razón social, número de documento, `rubro` texto libre, contacto, estado), `representante_socio_comercial` | `sql/10_tablas/14_publicidad_campanas/` |
| Alta de socio | `POST /publicidad/socios-comerciales` + `/verificacion`, solo operador `PUBLICIDAD_ANUNCIANTES`; sin pantalla en el backoffice | `CU110AltaDeAnunciante.java`, `apps/backoffice/src/app/rutas/publicidad/` |
| Invitación por correo | Solo para operadores internos (`INVITACION_OPERADOR`, Gmail API) — patrón reutilizable | `servicios/identidad` `GestionarUsuariosInternos.crear` |
| Pago al socio | Crédito a una cuenta de sistema común `OBLIGACION_ALIADOS` (sin saldo por socio) | `nucleo-financiero` `CU13PagarAlAliado`, `CuentasDeSistemaRepositorio.java:37` |
| Reseñas | Solo de participantes del pasanaku (`resena_participante`, 1..5, moderación) — alimenta reputación, no se reutiliza la tabla | `servicios/transparencia` CU76 |
| Reclamos | Reclamos del consumidor en cumplimiento (CU52/53) | `servicios/cumplimiento` |
| Archivos | MinIO bucket privado `aportaya-archivos`, puerto `AlmacenDeArchivos` (ADR-034); multipart solo en identidad | `despliegue/compose/base.yml` |
| Notificaciones | Bandeja in-app, correo, push (stub sin Firebase), SMS | `servicios/notificaciones`, `apps/movil/lib/dominio/puertos/avisos_push.dart` |
| Maquetas | Portal del socio solo en HTML | `docs/Views/Maqueta-Crecimiento/partner/` |
| Decisiones | ADR-057: módulo `alianzas` dentro de publicidad; desembolso al comercio por `entregas`; construcción condicionada al dictamen legal L-11 y a un comercio firmado | `docs/Arquitectura/ADR-057 …` |

## 2. Catálogo de brechas

| # | Brecha | Capas faltantes |
|---|---|---|
| B1 | Categorías con carrusel horizontal e íconos 3D | entidad + semilla de categorías, categoría en la publicación, filtro en API, assets, widget |
| B2 | Buscador multicampo | parámetro `q`, búsqueda normalizada (acentos) con índice, caja de búsqueda |
| B3 | Filtros (precio, categoría, socio, entrega, calificación) | API + UI |
| B4 | Calificación con estrellas de socios y productos | tablas propias (no `resena_participante`), endpoints, agregados, UI |
| B5 | Página del socio con tarjetas de sus productos y estadísticas | `GET` socio + catálogo por socio, logo/descripción, estadísticas, ruta en la app |
| B6 | Reseñas solo si compró ese producto / a ese socio | regla de elegibilidad sobre `compra_a_aliado`, «mis compras» en la app |
| B7 | Sugerencias con estrellas | todo (ver ambigüedad A1) |
| B8 | Alta del socio por nosotros con KYB + KYP | campos legales, documentos (MinIO), screening en cumplimiento, usuario en identidad, pantalla en backoffice |
| B9 | Carga de catálogo desde el portal admin | API de publicaciones (crear/editar/precio/pausar/retirar), importación masiva, subida de imágenes |
| B10 | Credenciales por correo al socio | rol de socio + invitación (extender `INVITACION_OPERADOR`) |
| B11 | Edición por el socio salvo datos sensibles | endpoints con lista blanca, campos protegidos (NIT, razón social…) |
| B12 | Portal del socio: ventas, billetera, retiros | app nueva, saldo por socio en el mayor, desembolso a cuenta verificada con enfriamiento (entregas) |
| B13 | Gestión de productos por el socio | igual que B9 desde el portal del socio |
| B14 | Analítica y sentimiento de lo que dicen de la tienda | agregados, motor de sentimiento, tablero |
| B15 | Chat tipo Messenger cliente↔socio (dirección, imágenes, instantáneas, audios, reacciones) | servicio + ADR, tiempo real (no existe WebSocket/SSE), adjuntos, audio y ubicación (paquetes nuevos), push real |
| B16 | Carpetas de chat solo para el socio; bloquear, silenciar, apagar «visto» | modelo y UI |
| B17 | Moderación y denuncias de contenido de chat y reseñas | todo |

## 3. Restricciones que pesan
- ADR-014: servicios fijos; un servicio de chat nuevo exige ADR (regla 98.7).
- ADR-057: el comercio aliado vive en publicidad; el desembolso al comercio está condicionado a L-11.
- Regla 91: saldo del socio desde el mayor, desembolso a cuenta verificada con enfriamiento, idempotencia.
- Regla 90.2.4: mandar reseñas o mensajes a un modelo externo (sentimiento) exige acuerdo explícito.
- ADR-060: toda ruta nueva (incluida WebSocket) pasa por Kong.

## 4. Ambigüedades para Pablo
Ver las preguntas del 2026-12-05 y sus respuestas en `DECISIONES.md` (se escribe al recibirlas).
