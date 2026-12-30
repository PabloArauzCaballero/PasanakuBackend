> **AVANCE: 30 / 31 — 96,8 %.**

Contado sobre las filas del PLAN.md (`plan_status.py`, 2026-12-30). Las secciones de abajo describen el PR original, salvo «A medias» y «Pendiente».

# Reporte — Errores de los clientes, pendientes y latencia (E10)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e10-errores-latencia-20261225`
- Peldaño: caché del backoffice y del sitio, `VERIFIED` en contenedor (nginx y Chromium reales). Nada probado en TEST. El resto, `UNKNOWN`.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 y M6 | La segunda visita al backoffice baja de 1.483 a 491 ms, y de 57 preguntas a 2 | `medir-carga.mjs` | [salida](./evidencia/h1-antes-despues-backoffice.txt) |
| H1.S1.M2 y M3 | Lo que lleva huella se guarda un año; la página, lo que no lleva huella, los errores y la API, no. Las cabeceras de seguridad siguen | `probar-nginx.sh` | PASS en las dos conf · [salida](./evidencia/h1-nginx.txt) |
| H1.S1.M4 | El sitio guardaba un año hasta `robots.txt` y las páginas: ahora solo código, estilos y fuentes con huella | pedidos al servidor real | PASS · [salida](./evidencia/h1-sitio.txt) |
| H1.S1.M5 | Quien tenía la pestaña abierta durante un despliegue llega a la sección pedida, con la versión nueva y una sola recarga | `probar-despliegue.mjs` | PASS · [salida](./evidencia/h1-despliegue.txt) |
| H1.S1.M7 | Sin conexión, abrir una sección avisa y ofrece reintentar (P2 de R3) | Chromium sin conexión | PASS · [salida](./evidencia/h2-clientes-web.txt) |
| H2.S1 | `auditoria` recibe, limpia, agrupa y vence los errores de los clientes | `webTest integrationTest` | PASS 111 y 121, con `svc_auditoria` · [salida](./evidencia/h2-servidor.txt) |
| H2.S2.M1 | Backoffice y sitio registran lo que ninguna pantalla atrapó | Chromium y Vitest | PASS · [salida](./evidencia/h2-clientes-web.txt) |
| H2.S2.M2 | La app registra sus errores, sin el mensaje ni la ruta abierta | `test:front` | PASS 1.630 · [salida](./evidencia/h2-app-y-h3.txt) |
| H2.S2.M3 | Las métricas llegan al Collector del despliegue | recorrido entero | PASS · [salida](./evidencia/h2-recorrido-entero.txt) |
| H3.S1 | Sistemas › Errores: lista, ficha, cambio de estado con nota y rastro, y «reapareció» solo desde una versión nueva | suites y Playwright | PASS · [salida](./evidencia/h2-app-y-h3.txt) |
| H3.S2 | Una IP ya no agota el registro (40 por minuto y 120 por hora), la pantalla dice cuánto se descartó, y una versión conocida no hace reaparecer un error | `CU189Test`, `test_generar_gateway.py`, backoffice y Playwright | PASS: auditoria completa, 341 de Sistemas, 1 visual |
| H6.S1 | La falla intermitente de `CU10ConsultaConcurrenciaTest` es de la prueba y dev ya la tiene arreglada | `integrationTest` repetido | dev 0 de 4.000 · [salida](./evidencia/cu10-consulta-intermitente.txt) |
| H6.S1.M3 | Siete servicios ya no corren sus trabajos programados durante las pruebas | suites de los siete | PASS · [salida](./evidencia/cu10-consulta-intermitente.txt) |

## A medias
### H4.S1.M1 — Lista de colas muertas y envíos fallidos
- Qué anda: cada mensaje en cola muerta se lista con su motivo en palabras y sin su contenido (`a27ae66ba5`, `CU191Test`).
- Qué no anda: los envíos fallidos del outbox no se listan uno por uno; solo se cuentan por servicio.
- Qué falta exactamente: que cada servicio exponga sus fallidos por su API y `auditoria` los junte (o un ADR que autorice la lectura
  entre esquemas), y probarlo con un envío que falle de verdad contra Kafka.
- Dónde quedó: `CU191AtenderColasMuertas` en `dev`. El intento de la rama `claude/f1-erp-cierre-20261230` (`8685db2bbf`) fue rechazado
  en revisión (ADR-017 y ADR-031 no cubren esa lectura) y no está en `dev`.

## Pendiente
ninguna según el PLAN.md (las demás filas se cerraron después del PR que describe este reporte).

## Evidencia
- Pruebas y su salida: [h1-pruebas.txt](./evidencia/h1-pruebas.txt). Capturas: miradas en local; no se subieron a ningún lado todavía. Las genera `e2e/sistemas-errores.e2e.ts`.
- Prototipo de la app web, medido en local con 150 ms y 4 Mbit/s, sin subir: primera visita de 17,4 a 9,0 s y segunda de 2,8 a 2,1 s; captura del primer cuadro idéntica byte a byte. Más de la mitad de la mejora sale de no bajar fuentes sobrantes (18 Poppins de `widgetbook` y seis grosores de Lucide).

## No cubierto
- La captura en un teléfono real; en la app se probó con dobles de red.
- La entrada «Errores» del menú: `menu.ts` es de E5 y se le pidió. Hasta entonces se llega por la dirección.
- La versión en la app web: falta pasar `VERSION_APP` en su Dockerfile, que E2 tiene abierto en el #980; hoy manda `sin-version`.
- TEST: no se midió ni se tocó. El borde de TEST se imitó con un nginx con HTTP/2 y gzip.
- Firefox y Safari: los mensajes con que avisan que falta un módulo se probaron como texto, no en esos navegadores.
- La primera visita al backoffice no mejora (1.477 contra 1.483 ms): sigue bajando 59 archivos.
- La portada del sitio la arma el servidor en cada pedido, sin `Cache-Control`; no se cambió.

- Después de integrar `dev` (2346ff724) se repitieron: auditoria 108, 115 y 128; backoffice 1.936; sitio 104; dominio-cliente 82; app 1.630, todas en verde. El control de rol real de T1 (#989) no marca ninguna de las cuatro operaciones nuevas.

## Desvíos del plan
- La app web salió de este PR: E2 ya había cambiado ese nginx en el #980.

- El guardián `sin-acciones-ajenas.spec.ts` del sitio ahora admite una escritura, con archivo y ruta exactos: el registro de errores.

## Riesgos residuales
- Los errores que Kong corta por IP se pierden **sin contarse**: no entran en la métrica ni en el aviso de la pantalla.
- Se recuerdan 50 versiones por error. Quien mande 50 inventadas puede provocar un «Reapareció» de más.
- El tope por IP se verificó en la configuración generada, no con Kong corriendo. Una red compartida reparte ese tope entre todos.
- Con la base caída, cada envío ocupa al servidor 30 s antes de fallar. Lo acotan los topes de frecuencia; se revisa en H5.
- Los códigos compilados abrevian nombres y sin su build no se leen los pasos.
- Dos fallas de la misma clase en la misma pantalla y archivo quedan en un grupo.
- Si un despliegue quedara con dos versiones atendiendo a la vez, un pedido puede caer en la que no tiene el archivo: da 404 sin guardar y la página se recarga una vez. Más allá de eso se ve el error.
- nginx arma el ETag con fecha y tamaño. Dos `index.html` distintos con el mismo tamaño y el mismo segundo se verían iguales; dos builds no coinciden en eso, pero una prueba sí (pasó acá).

## Decisiones y ambigüedades
- **A confirmar por el usuario (ADR-090):** el mensaje del error no se guarda, y el detalle por sesión dura 90 días.
- «Sin huella no se guarda» se aplicó también a las fuentes del sitio; para que no se pregunten en cada visita, ahora las procesa el build y llevan huella.
- Una carga fallida recarga como mucho una vez por minuto y destino. El plazo es un supuesto; confirma el usuario.
