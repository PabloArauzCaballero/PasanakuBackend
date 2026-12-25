# Encargo — Pasada visual y ergonómica, y prueba en tres escenarios

Pedido del usuario (2026-12-25, textual): «en todas faltan muchos iconos y usar la skill /impecable que
habíamos dicho […] en las pantallas del celular le falta muchísimo los visuales. […] que todo lo que me
estás mostrando esté funcionando tal como se espera […] que lo pruebes en los tres escenarios: ideal,
límite, errores. Necesito código robusto […] listo para producción. Cuando digo listo me refiero a que el
código, si la configuración fuera la ideal, funcionaría. […] mejoremos estos visuales. Su ergonomía».

## La skill

`pbakaus/impeccable`, Apache 2.0, commit fijo `baf94cc174f06237455ae511b7c0fff5ee38390f` (4.13.21).

- Se usa como **guía de texto**: `SKILL.md` y `reference/` (`audit.native`, `critique`, `operate`,
  `android`, `ios`, `craft-floor`, `layout`, `polish`, `harden`, `adapt.native`, `clarify`).
- **No se ejecuta** su lanzador, no se instalan sus hooks y no se usa `npx impeccable`: baja un binario y
  estas sesiones tienen permisos de trabajo. La propia skill prevé ese camino («Launcher unavailable»).
- Modo **Operate**: es una app de dinero. Claridad y confianza antes que adorno.
- Se **refina**, no se rediseña: marca, tokens, tipografía y componentes de la casa se mantienen
  (`pasanaku-diseno`, `pasanaku-app-movil-ux`, `iconography-imagery`, `fintech-ux`). Si chocan, ganan las
  reglas de la casa.

## Lo que se vio mal en las capturas

App, dinero:
1. Retirar: el teclado, el resumen y el código viven en una sola página larga; al confirmar queda el
   teclado cortado arriba. Pasos separados: monto → revisar → código → resultado.
2. El botón principal cambia de lugar. Va fijo abajo, al alcance del pulgar, en todos los estados.
3. Rechazada y vencida: media pantalla vacía, sin salida a Soporte ni a la billetera.
4. Cargar y Retirar sin botón de volver visible: comprobar si falta en la app o solo en la captura.
5. El número de cuenta se corta en dos renglones; banco sin icono ni inicial.
6. Resumen, avisos y pasos sin iconos; casillas del código y teclado con muy poco contraste.

App, tienda y chat:
7. Todas las categorías muestran el mismo icono (`carrusel_de_categorias.dart`, valor fijo).
8. Productos sin foto: un rectángulo casi invisible. Falta un respaldo digno por categoría.
9. El logo del negocio sin foto es blanco sobre casi blanco.
10. Mis compras: «Calificar» y «Ya la calificaste» quedan sueltos, fuera de su compra.
11. Tarjetas, separaciones y jerarquía flojas; mucha pantalla vacía sin guiar el paso siguiente.
12. Permiso de avisos: sin distinguir qué tipo de avisos se elige y cuáles llegan siempre.

Portal del negocio en el celular:
13. Filtros en tres renglones: van en una fila desplazable o en un selector.
14. Tablas convertidas en listas de etiqueta y valor larguísimas: van tarjetas con lo importante arriba.
15. Dos colores distintos para la acción principal; el «+» es un carácter, no un icono.
16. Navegación escondida en el menú; las acciones más usadas no están a mano.
17. Las capturas no muestran la tipografía de la marca: comprobar si es solo del entorno o del producto.

Es un piso, no el total: cada sesión hace su propia crítica de TODAS las pantallas de su lote.

## Listo significa

- Icono con sentido en cada acción, estado, categoría y fila de lista, de **un solo set**, con nombre
  accesible. Nunca icono de adorno ni significado solo por color o icono.
- Acción principal alcanzable con el pulgar; objetivos de 48 dp o más; teclado y barra del sistema no
  tapan nada; volver siempre visible; lo escrito no se pierde.
- 360, 412 y 768 de ancho, claro y oscuro, texto al 200 %, movimiento reducido, lector de pantalla.
- Estados: cargando, con datos, vacío, error, sin conexión, sin permiso y en proceso.
- Puntaje de `audit.native`/`critique` antes y después; ningún P0 ni P1 abierto.
- Imágenes de referencia regeneradas **y miradas una por una**. Las capturas no van al repositorio.

## Los tres escenarios

| Escenario | Qué se ejercita |
|---|---|
| Ideal | El flujo completo contra los servicios reales, con lo guardado y el asiento comprobados |
| Límite | Monto mínimo, máximo y un centavo de más; saldo justo; textos largos; listas de 0, 1 y muchas; vencimientos al borde; dos toques a la vez |
| Errores | Sin conexión, respuesta perdida después de cobrar, servicio apagado, 401, 403, 409, 422, 429, 500, código equivocado, sesión vencida |

Una pantalla con respuestas simuladas prueba la pantalla, no el flujo: se informa por separado.
