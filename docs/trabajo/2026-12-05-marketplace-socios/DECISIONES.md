# Decisiones de Pablo — 2026-12-05 (marketplace, socios y chat)

Respuestas literales de Pablo a las preguntas de planificación. Son la fuente de verdad del plan;
lo que no está acá es ambigüedad y se registra, no se adivina.

| # | Tema | Decisión |
|---|---|---|
| D1 | Sugerencias con estrellas | **Cliente → socio**: el cliente le sugiere al socio (producto, mejora) con 1–5 estrellas; lo ve el socio en su portal y entra en su analítica. |
| D2 | Chat | **Cliente ↔ socio**: cualquier cliente puede escribirle a un socio desde su tienda o un producto; el socio gestiona todos sus chats. Sin chat entre clientes. |
| D3 | Sentimiento | **Reglas y estrellas**, sin IA ni proveedor externo: promedios, palabras clave, tendencias. El texto no sale del sistema. |
| D4 | Billetera y retiros del socio | **Construir completo y activar en TEST**; en producción queda apagado (bandera) hasta el dictamen L-11 de ADR-057. |
| D5 | Portal del socio | **App web nueva** `apps/portal-socios` (Angular, mismo sistema de diseño del backoffice), login propio y roles de socio. |
| D6 | Íconos 3D de categorías | **Los genera Claude**: renders 3D por script (Blender) con la paleta de AportaYa, PNG/WebP @3x, versionados y declarados como assets propios. |
| D7 | Categorías | **Claude propone la lista y Pablo la confirma antes del primer merge.** Catálogo interno administrable desde el backoffice. **APROBADA por Pablo el 2026-12-06 (~03:00 UTC), tal cual, las 14: Almacén, Tecnología, Hogar, Salud, Belleza, Moda, Educación, Bebés, Mascotas, Deportes, Ferretería, Restaurantes, Movilidad, Servicios.** La semilla `27-categorias-comerciales` usa los nombres extendidos de la propuesta (p. ej. «Almacén y abarrotes») y los códigos estables del PLAN. |
| D8 | Reseñas | Califica producto y socio (1–5) **solo tras la entrega confirmada**; se publica al instante con filtro automático (groserías, datos personales), botón de denuncia, y respuesta del socio. Producto: solo si compró ese producto. Socio: solo si le compró algo. |
| D9 | Tiempo real | **Servicio nuevo `conversaciones` (con ADR)**, WebSocket por Kong y push real Firebase/APNs. Firebase lo configura Pablo con su cuenta. |
| D10 | Ubicación en el chat | **Punto en mapa** (GPS o elegido en OpenStreetMap) con texto opcional; se abre en Google/Apple Maps. |
| D11 | KYB/KYP | **Paquete estándar Bolivia**: NIT, matrícula SEPREC, razón social, domicilio, poder del representante, CI del representante (anverso/reverso + selfie con el KYC existente), cuenta bancaria del negocio, control contra listas en cumplimiento. A confirmar con legal. |
| D12 | Carga de catálogo | **Plantilla Excel/CSV** con validación por celda, ZIP o arrastre de imágenes, vista previa antes de publicar, y alta uno por uno con formulario. |
| D13 | Orden | **Ola 1 tienda → Ola 2 socios → Ola 3 chat**; cada ola termina en TEST y TestFlight. |
| D14 | Usuarios del socio | **Varios usuarios con roles**: ADMIN (todo, retiros con segundo factor), VENTAS (productos y ventas), ATENCIÓN (solo chats). |
| D15 | Reglas de retiro | Solo saldo liberado (pasados los 7 días), a cuenta verificada del negocio, 72 h de enfriamiento tras cambiar la cuenta, sin comisión, sin mínimo; **configurables y marcadas para confirmar con cumplimiento**. |
| D16 | Retención del chat | Borrar para mí siempre; **borrar para todos hasta 1 h**; conservación 2 años por disputas; denuncia de mensajes. Plazos a confirmar con legal. |

## Pedidos del 2026-12-05 sin pregunta (literales)
- Credenciales del socio enviadas por correo por el backend cuando su versión inicial está lista.
- El socio edita todo salvo datos sensibles (NIT, razón social, matrícula, representante legal).
- Portal del socio: ventas, billetera, retiros, gestión de productos (alta, baja, precio), tablero de
  analítica y sentimiento «de la mejor calidad y con el mejor diseño UX/UI posible».
- Chat tipo Messenger de marketplace: dirección, imágenes, instantáneas, audios, reacciones;
  carpetas solo para el socio; bloquear, silenciar; apagar selectivamente el «visto»; lo más
  sincronizado y fluido posible.

## Ambigüedades abiertas (con supuesto)
| # | Pregunta | Supuesto | Confirma |
|---|---|---|---|
| A1 | Lista exacta de categorías | **CERRADA 2026-12-06:** Pablo aprobó las 14 de la propuesta (D7) | Pablo |
| A2 | Lista KYB/KYP y plazos de retiro y retención | D11, D15, D16 como configuración, no constantes | Legal / cumplimiento |
| A3 | «Apagar selectivamente el visto» | Por conversación y global, para cliente y socio | Pablo |
| A4 | Firebase | Proyecto de Pablo; hasta tenerlo, push queda contra un doble declarado (regla 65) | Pablo |
| A5 | «Perfil público» del socio: ¿sin sesión? (orquestadora Ola 1) | Exige sesión de participante; «público» = respuesta mínima | Pablo |
| A6 | Qué estados de la compra habilitan reseñar y sugerir | `ENTREGA_CONFIRMADA` y `PAGADA` (no `PAGO_FALLIDO`); lo exige la base (R-PUB-10/11) | Pablo |
| A7 | Filtro automático de reseñas: ¿enmascarar o rechazar? | Enmascarar y publicar; rechazar solo si no queda texto | Pablo / legal |
| A8 | ¿La respuesta del socio se edita? | Una sola, no editable | Pablo |
| A9 | ¿Qué compra habilita una sugerencia? | El servidor elige la entregada más reciente con ese socio | Pablo |
| A10 | ¿La reseña (y la sugerencia) muestra el nombre del autor? (R0 #613, hallazgo 6; regla 90.2.8) | **Supuesto conservador de la sesión coordinadora**: `autor` = «Comprador verificado» por defecto en `ResenaPublica` y `SalidaSugerencia` (contrato 1.4.0); el nombre solo se mostraría con consentimiento explícito guardado, que hoy no existe (`consent-management`) | Pablo / legal |
| A11 | ¿La denuncia oculta la reseña en el acto? (R0 #613, hallazgo 2) | **Supuesto conservador de la sesión coordinadora**: la denuncia crea `denuncia_resena` `ABIERTA` y la reseña **sigue `PUBLICADA`** (y en los promedios) hasta que moderación resuelve; un representante del socio de esa reseña no puede denunciarla (422 `AP-CU141-08`, CU-141). Si Pablo prefiere ocultar, la alternativa del veredicto es un umbral de N denunciantes distintos excluyendo a los representantes del socio | Pablo |
