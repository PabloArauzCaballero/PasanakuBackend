# Crítica con puntaje — antes y después

Guía: `reference/audit.native.md` de la skill impeccable, que no está en el repositorio (0 a 4 por dimensión). La hizo V1 sobre su propio
trabajo, mirando capturas de prueba con datos sintéticos y leyendo el código. No reemplaza la revisión de R2.
Antes: `5112544c0`. Después: la punta de `claude/v1-visual-app-20261225`.

| Dimensión | Antes | Después | Qué cambió | Qué impide un punto más |
|---|---|---|---|---|
| Accesibilidad | 2 | 3 | Contorno de controles de 1,5:1 a más de 3:1; perilla apagada visible; pie de burbuja a 4,5:1 en oscuro; nombres que ya no se parten al 200 % | Falta TalkBack y VoiceOver en un teléfono |
| Rendimiento | 3 | 3 | Nada medido | Falta medir en un teléfono; cada fila de la grilla ahora iguala sus altos (`IntrinsicHeight`) |
| Tema | 2 | 3 | Superficies y contornos por rol, sin valores sueltos | `surface2` sigue a 1,02:1 del fondo en claro: su valor lo fija la bóveda |
| Plataforma | 2 | 3 | Un solo set de iconos; acción principal fija en «Tu compra» y en las hojas de confirmación | Tres accesos de la tienda siguen siendo solo icono (tienen nombre y tooltip) |
| Adaptación | 2 | 3 | Compras y negocio reacomodan al 200 %; categorías crecen con la letra | En tablet y escritorio, compras y negocio ocupan todo el ancho |
| **Total** | **11/20** | **15/20** | | |

## Hallazgos del antes

| Nivel | Hallazgo | Estado |
|---|---|---|
| P1 | Tarjeta, foto, avatar y burbuja recibida se confunden con el fondo (1,02:1) | Corregido |
| P1 | Sin dibujo 3D, todas las categorías muestran la misma tienda | Corregido |
| P1 | Campos, casillas y radios vacíos con contorno de 1,5:1 | Corregido |
| P1 | «Calificar» y «Ya la calificaste» fuera de su compra | Corregido |
| P1 | El permiso de avisos no separa lo que se elige de lo que llega siempre | Corregido |
| P1 | Interruptor apagado sin perilla visible (visto al revisar las imágenes) | Corregido |
| P1 | Pie de burbuja propia bajo 4,5:1 en oscuro (visto al revisar las imágenes) | Corregido |
| P1 | Al 200 % los nombres de categoría se parten por el medio | Corregido |
| P1 | «Mostrar código de entrega» a mitad de la página | Corregido: fijo abajo |
| P2 | Material y Lucide mezclados | Corregido; las estrellas de calificación quedan de Material porque Lucide no tiene la llena |
| P2 | Alfiler del mapa en rosa sobre teselas claras, en oscuro | Corregido |
| P2 | Buscador al 200 %: el ejemplo se corta («Buscar en l…») | Abierto; el lector lee el nombre completo |
| P2 | Compras y negocio a todo el ancho en tablet y escritorio | Abierto |
| P3 | La ubicación del chat muestra coordenadas crudas | Abierto |

Después: ningún P0 ni P1 conocido abierto en las pantallas miradas.

## Segundo lote (Inicio, grupos, perfil, campana)

Mirado por V1 sobre su propio trabajo, sin puntaje nuevo: los criterios son los mismos.

| Nivel | Hallazgo | Estado |
|---|---|---|
| P1 | Lista y detalle de grupos: bloques y acciones sin ninguna señal de qué tratan | Corregido |
| P1 | Todos los avisos de la campana con el mismo icono | Corregido |
| P2 | En la tarjeta de grupo, nombre y rol se partían por compartir renglón con el estado | Corregido |
| P2 | Títulos largos partidos con letra al 200 % («Notificaciones», «Movimientos») | Corregido |
| P2 | Vacíos y errores desbordados con alto justo (hallazgo de R2) | Corregido |
| P2 | «Cerrar sesión» sin icono: el archivo lo cambia otra rama | Abierto |
| P2 | El vacío de «Movimientos» es solo texto: el archivo es de E2 | Abierto |
