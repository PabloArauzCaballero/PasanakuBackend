> **AVANCE: 13 / 26 — 50,0 %.**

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

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S2 (app web) | TODO | Que entre el #980 de E2, dueña de ese archivo |
| H2.S2.M2 y M3 (app y métricas) | TODO | Nada: es lo próximo |
| H3 a H5 | TODO | Siguen en los próximos PR |

## Evidencia
- Pruebas y su salida: [h1-pruebas.txt](./evidencia/h1-pruebas.txt). Artifact de capturas: ninguno, sin cambio visual.
- Prototipo de la app web, medido en local con 150 ms y 4 Mbit/s, sin subir: primera visita de 17,4 a 9,0 s y segunda de 2,8 a 2,1 s; captura del primer cuadro idéntica byte a byte. Más de la mitad de la mejora sale de no bajar fuentes sobrantes (18 Poppins de `widgetbook` y seis grosores de Lucide).

## No cubierto
- El recorrido entero navegador → Kong → `auditoria` → base: cada tramo se probó por separado, y el de Chromium contra un servidor doble.
- Las métricas `aportaya.errores_cliente.*` vistas en Prometheus.
- TEST: no se midió ni se tocó. El borde de TEST se imitó con un nginx con HTTP/2 y gzip.
- Firefox y Safari: los mensajes con que avisan que falta un módulo se probaron como texto, no en esos navegadores.
- La primera visita al backoffice no mejora (1.477 contra 1.483 ms): sigue bajando 59 archivos.
- La portada del sitio la arma el servidor en cada pedido, sin `Cache-Control`; no se cambió.

## Desvíos del plan
- La app web salió de este PR: E2 ya había cambiado ese nginx en el #980.

- El guardián `sin-acciones-ajenas.spec.ts` del sitio ahora admite una escritura, con archivo y ruta exactos: el registro de errores.

## Riesgos residuales
- Los códigos compilados abrevian nombres y sin su build no se leen los pasos.
- Dos fallas de la misma clase en la misma pantalla y archivo quedan en un grupo.
- Si un despliegue quedara con dos versiones atendiendo a la vez, un pedido puede caer en la que no tiene el archivo: da 404 sin guardar y la página se recarga una vez. Más allá de eso se ve el error.
- nginx arma el ETag con fecha y tamaño. Dos `index.html` distintos con el mismo tamaño y el mismo segundo se verían iguales; dos builds no coinciden en eso, pero una prueba sí (pasó acá).

## Decisiones y ambigüedades
- **A confirmar por el usuario (ADR-090):** el mensaje del error no se guarda, y el detalle por sesión dura 90 días.
- «Sin huella no se guarda» se aplicó también a las fuentes del sitio; para que no se pregunten en cada visita, ahora las procesa el build y llevan huella.
- Una carga fallida recarga como mucho una vez por minuto y destino. El plazo es un supuesto; confirma el usuario.
