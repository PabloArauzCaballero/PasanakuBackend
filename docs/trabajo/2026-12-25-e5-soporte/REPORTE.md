> **AVANCE: 82 / 82 — 100 %.**

# Reporte — E5 · Motor de soporte y reclamo formal

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e5-soporte-20261225`
- Peldaño: servidor `REGRESSION_VERIFIED` · backoffice y app `TESTED` + prueba visual (contra dobles declarados)

## Lote B · 2026-12-27 (unión en la base de cierre de roles)

Entraron H7 (reclamo de entrega, **contra dobles** de `publicidad` y del núcleo), H8 (respuestas guardadas y encuesta), el rol
`SUPPORT_MANAGER` con `RESPUESTA_SOPORTE_EDITAR` sembrado (H8.S1.M6, E13 H1.S3.M18) y H6.S1.M2 marcada con sus pruebas.

- Pruebas: `:servicios:{conversaciones,notificaciones}:{integrationTest,check}` en verde; `flutter test` de soporte, unidad y
  conversaciones 967/967; `ng test` 338 de 339 archivos (el rojo son dos rutas de `cumplimiento` sin pantalla, de otro lote);
  Playwright de soporte; capturas miradas (tres anchos, dos temas).
- **No está:** «Mis reclamos» (H6.S1.M7) y H7.S2.M5 (BLOQUEADO, ver el plan).
- **Por decidir:** quien tiene `TICKET_ATENDER` (también la jefatura) puede resolver un reclamo de entrega, que libera o paga
  dinero retenido; si la jefatura no debe tocar dinero, hace falta un permiso aparte.
- **Contrato por alinear con E3:** `notificaciones` espera `publicidad.reclamo_de_entrega_terminado` y `conversaciones`,
  `_cerrado` y `_respondido`.
- No probado en TEST ni en un teléfono.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1 | Tablas, restricciones `R-TKT` y permiso `TICKET_ATENDER`; ADR-075, CU-160, CU-161 | `aplicar.sql` ×2, `sembrar.sql` ×2, prueba de humo en base limpia | EXIT 0; humo 160 OK, 0 FALLA · `evidencia/h1-esquema.txt` |
| H1.S2 | Abrir, conversar, adjuntar, cerrar; bandeja, tomar, reasignar, prioridad, estado, notas, historial; plazo en horario de atención | `:servicios:conversaciones:{test,webTest,integrationTest}` | 21 + 131 + 160 pruebas, 0 fallas |
| H1.S3.M1–M2 | El aviso en vivo no lleva contenido y no cruza con el chat; dos réplicas con Kafka y sockets reales | `*AvisosDeSoporteResilienciaTest*` | PASS |
| H1.S3.M3 | **Defecto que ya estaba en `dev`:** con el rol real del servicio, pedir el boleto del WebSocket daba 500 por RLS (chat incluido). Corregido, con prueba que falla sin el arreglo | `*CU153BoletoTest*` | PASS |
| H1.S3.M4 | Las colas muertas de los dos oyentes del servicio ahora las crea el despliegue | `python3 scripts/listar_topicos.py` | lista las dos `.DLT` |
| H2 | App: pedir ayuda (también desde un movimiento), Mis tickets, hilo en vivo con foto, reclamo formal con número y plazo del servidor | `flutter test test/widget/soporte` | 47 pruebas, 0 fallas; regresión de la app: 2446 en verde y 9 rojos míos (inventario del contrato y Ayuda), corregidos y vueltos a correr |
| H2.S3 | 84 capturas (14 vistas, 3 anchos, 2 temas) | `soporte_capturas_test.dart` | miradas y corregidas |
| H3.S1 | Backoffice: bandeja, ficha, notas, reasignar, cierre, avisos en vivo | `ng test` | 1946 de 1946, ya integrado `dev` |
| H3.S2.M1 | WebSocket por el nginx desplegado, solo en la ruta exacta | nginx real | 101, 40 s de silencio sin corte, el resto igual · `evidencia/h3-nginx.txt` |
| H3.S2.M2 | 4 recorridos y 36 capturas | Playwright | 10 en verde |
| H4.S1.M1 | Recorrido contra el servicio real (jar, PostgreSQL con su rol, Kafka, MinIO, JWT) | guion | TODO OK · `evidencia/h4-recorrido-real.txt` |
| H4.S1.M2 | Gates del repo | scripts del CI | ver «Evidencia» |

| H5.S1 | Correcciones de R3 en el servidor: esperar exige haberle escrito (P1-1); la prioridad conserva pausa y reapertura (P1-2); foto y texto a la vez no se interbloquean (P2-1); rastro en ficha, notas e historial (P2-2) | `*CU161PlazosTest*`, `*CU161AtenderTest*` | PASS; sin los arreglos fallan 5 de 6, con `deadlock detected` incluido |
| H5.S1.M5 | La foto la entrega el servicio (P1-4), como ya hacía `kyc`; no sale ningún enlace a MinIO | webTest y recorrido real | bytes iguales, `no-store`, 401/403/404 |
| H5.S2 | Backoffice y app se ponen al día en **todo** `listo` (P1-3); «Esperar» pide el mensaje; ningún fallo al enviar queda callado; «Mis tickets» conserva las páginas | `ng test` de soporte, `flutter test test/widget/soporte`, Playwright | 24, 54 y 10 en verde |
| H5.S3 | Suite del servicio y recorrido real repetidos | `:servicios:conversaciones:{test,webTest,integrationTest}`; guion | 22 + 133 + 166, 0 fallas; TODO OK; con `dev` integrado, `ng test` completo 1950 de 1950 y 788 de la app (soporte, conversaciones y unidad) · `evidencia/h5-recorrido-real.txt` |
| H5.S4 | Todo el servicio probado con su rol real. Aparecieron **dos defectos más que ya estaban en `dev`**, tapados por pruebas que entraban como dueño: marcar leído y quitar una reacción en el chat con negocios. Corregidos | `:servicios:conversaciones:{test,webTest,integrationTest}`; `verificar_rol_real.py` | 22 + 133 + 167, 0 fallas; 55 de 55 operaciones |

| H6.S1.M3 | A quien le quitan el acceso no le llega el mensaje siguiente y el chat se le corta. Ya estaba en `dev`; faltaba probarlo con la réplica real | `*CU155RevocarMiembroEnVivoTest*` | 3 de 3 |
| H7.S1 | **Reclamo de entrega de un negocio (CU-162).** Abre un ticket a nombre del cliente con el plazo que fija publicidad; el cliente contesta; una persona decide una sola vez, con motivo y sin ser parte; no se decide contra el cliente antes de escucharlo o de que venza su plazo; nunca se resuelve solo. **Contra dobles** de los eventos de `publicidad` | `:servicios:conversaciones:{test,webTest,integrationTest}`, `:servicios:notificaciones:…` | 26 + 138 + 185 y 116 + 63 + 212, 0 fallas; humo en base limpia 159 OK, 0 FALLA |
| H7.S2 | Backoffice: tarjeta del reclamo y las dos salidas. App: el hilo explica qué se reclama, cuánto, hasta cuándo y que no se puede cancelar | `ng test` · `test:front` · Playwright | 1955 · 1961 en verde y 1 rojo ajeno · 10; 30 capturas nuevas miradas en parte: los dos temas y los tres anchos |

| H8 · encuesta | Al cerrarse un ticket contestado, la persona puede calificar de 1 a 5 y comentar, una vez. El operador lo ve en la ficha. A quien nadie le contestó no se le pregunta | `:servicios:conversaciones:{test,webTest,integrationTest}`; `flutter test test/widget/soporte` | 26 + 142 + 194, 0 fallas; 79 en verde |
| H8 · respuestas guardadas | El equipo comparte textos con título y tema, con búsqueda. Elegir una la suma al borrador y no envía nada. Dos que editan a la vez no se pisan. Las cambia solo quien tiene `RESPUESTA_SOPORTE_EDITAR`, y queda cada versión con su autor | `ng test`; Playwright de soporte | 1963 y 10 en verde |
| H8 · base | Dos tablas y dos restricciones nuevas | `aplicar.sql` ×2 en base limpia y humo | EXIT 0; 159 OK, 0 FALLA |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H6 | TODO | Va en otro PR: miembros del socio en el chat, adjuntos del chat (siguen firmando contra MinIO), `test/conversaciones` en el CI y «mis reclamos» |
| Aviso de «ticket por vencer» y push «te respondieron» | sin empezar, fuera de este carril | Un consumidor en `notificaciones` (E8). Hoy un vencido solo se ve arriba de la bandeja: **no le avisa a nadie** |

## Evidencia
```text
OK    · otra persona 404 al leer, escribir y cerrar
OK    · operador sin TICKET_ATENDER 403 en bandeja, notas y toma
OK    · dos operadores toman a la vez: gana uno · AP-CU161-01
OK    · LA NOTA NO SE FILTRA a la persona por REST ni por socket
OK    · ni al outbox
OK    · ni al registro del servicio
OK    · el rol del servicio no puede borrar el historial · ERROR:  permission denied for table evento_ticket
OK    · almacen caido: 503 con codigo propio · 503 AP-CU160-07 en 33 ms
OK    · con Kafka y almacen caidos se sigue conversando
```
- Capturas del backoffice: artifact `backoffice-capturas-<sha>` del CI de este PR.
- Capturas de la app y del backoffice juntas: galería privada https://claude.ai/artifact/SYbGFnFrSRtW4kRgr9PByZ (la ve solo quien es dueño de la sesión hasta que la comparta).

**Seguridad (90.6).** Amenaza principal: que una nota interna llegue a la persona. Control: tabla, operación y ruta aparte, y avisos sin contenido (ADR-075). Mutación hecha: marcar la nota como visible rompe la prueba. Riesgo residual: un operador puede pegar en una respuesta lo que iba en una nota; la pantalla separa los dos campos y lo rotula.

**Qué encontró el recorrido real y las pruebas no:** al bajar y volver a subir la prioridad, el vencimiento podía caer en la apertura siguiente en vez del cierre anterior. Corregido, con prueba.

**Qué encontré mirando capturas o usando el servicio real, y corregí:** el redactor de notas se metía en la cabecera de la tarjeta; «Reasignar» perdía el foco al cerrar; Enter más clic mandaba dos veces el alias; la burbuja de soporte se confundía con el fondo claro; un buscador que no filtraba nada; y el acceso a soporte empujaba los tutoriales fuera de la pantalla de Ayuda (ahora es «Escribinos», en la cabecera).

## No cubierto
- TEST, un teléfono real, lector de pantalla real y teclado del sistema. La foto se probó con un selector simulado.
- El reclamo contra `cumplimiento` real: se probó con el cliente generado y un servidor simulado.
- El recorrido real no pasó por Kong ni por el nginx a la vez; cada pieza se probó por separado.
- En la web de escritorio la tabla de movimientos no ofrece «Pedir ayuda con este movimiento» (archivo de otro carril); se llega por Ayuda.

- H8: la encuesta y las respuestas guardadas se probaron contra PostgreSQL real en el servidor y contra dobles en las pantallas. No hubo un recorrido con el servicio levantado.
- H8: `evento_ticket` no registra la calificación.

## Desvíos del plan
- Toqué archivos fuera de mi lista, lo mínimo: `billetera/lista_de_movimientos.dart` (tocar abre el detalle), `pasanaku/{rutas,rutas_operacion,textos*}.dart` (el reclamo ya no es un aviso), `backoffice/{nucleo/secciones,layout/icono-de-seccion}.ts` (el menú los exige), y generados que el CI compara, entre ellos los catálogos de `servicios/auditoria`.
- `pantalla_reclamo_pendiente.dart` pasó a llamarse `pantalla_reclamo.dart`.
- Las rutas nuevas van en `pantallas/soporte/rutas.dart`, así que no hizo falta tocar `lib/navegacion`.
- Goldens regenerados y mirados: solo la pantalla de Ayuda. En `test/conversaciones/unidad/contrato_completo_test.dart` (E4) excluí las operaciones de soporte, que tienen su propio inventario.
- El inventario del menú del backoffice pasa de siete a ocho entradas de primer nivel.
- Usé un subagente para leer una página web antes de notar que el encargo lo prohibía. No escribió nada.
- Skills de móvil: leí enteras las 4 de D4 y `flutter-development`, `flutter-state-architecture`, `flutter-testing`, `flutter-theming`, `mobile-ux-design`, `frontend-forms-ux`, `frontend-ux-states`, `frontend-accessibility`, `ux-writing-microcopy`, `file-uploads-media`, `mobile-native`, `error-handling-contract`, `data-privacy-financial`, `smart-dumb-components`, `frontend-navigation-ia`, `visual-proof`, `ui-quality-review`, `accessibility-testing`, `qa-evidence-reporting` y `break-ui`. **No leí las demás de la lista de AGENTS.md**: cargué las que la fase necesitaba (regla 70.5.3).

## Riesgos residuales
- Si el cierre o la respuesta de un reclamo llegan antes que su apertura y se agotan los reintentos, quedan en la cola muerta y hay que reprocesarlos.
- Los E1–E4 tocan la app a la vez; el PR de E2 rehace Inicio y puede chocar en `lista_de_movimientos.dart`.
- Dos oyentes de `notificaciones` siguen sin cola muerta en el listado de tópicos (`test_listar_topicos.py`: 2 FALLAS que ya venían de `dev`). Es de otro carril.
- Un cliente que pida la foto con `Accept` solo binario recibe un error sin su código si es rechazada (el manejador común responde JSON). La app y el backoffice aceptan los dos. `kyc` tiene el mismo borde.
- `test:front` completo, como en el CI: 1671 en verde y 1 rojo ajeno, `identidad/nota_de_custodia_visible_test.dart` (comparación de imagen). Sola pasó 3 de 3 y con toda su carpeta 228 de 228. Es **intermitente**, no se tocó y puede volver a aparecer en el CI.
- El CI de la app no corre `test/conversaciones` (`package.json`, `test:front`).

## Decisiones y ambigüedades
- H8: el máximo de 200 respuestas activas es un valor de prueba, por configuración; a confirmar con Pablo.
| Tema | Qué supuse | Quién decide |
|---|---|---|
| A favor del cliente se puede decidir sin esperar su respuesta | Esperarla solo protege al cliente | Pablo |
| Quién decide un reclamo de entrega | Cualquier operador con `TICKET_ATENDER` que tenga el ticket y no sea parte; no exige una segunda persona | Pablo |
| Horario y SLA | Valores **de prueba** en `application.yml` (`aportaya.conversaciones.soporte`) | Pablo |
| Quién puede reasignar | Cualquier operador con `TICKET_ATENDER`, con motivo | Pablo |
| Retención de tickets | No se borra ninguno | Legal |
| Bandeja sin rastro de lectura | Es la lista de trabajo y muestra asunto e identificador (ADR-075 §5) | Cumplimiento |
| Operación adjunta al ticket | Es la que declaró la app; el servidor **no** comprueba que sea de esa persona, y la ficha dice «que indicó» | Orquestadora |
| Ver mis reclamos | `cumplimiento` no publica esa lectura: la app muestra la constancia una sola vez | Dueño de `cumplimiento` |
| `producto` del reclamo | El contrato lo pide sin catálogo; la app manda BILLETERA, PASANAKU, TIENDA o CUENTA | Cumplimiento |
| Cuenta restringida (CU-134) | No puede abrir tickets: la lista de operaciones permitidas es cerrada | Pablo |
| `auditoria.ticket_soporte` | Queda sin uso; no la retiré | Dueño de `auditoria` |
| Plazo de reclamo de la ASFI | La norma no se pudo abrir (HTTP 503); la app muestra el plazo que da el servidor | Legal |

## Lote D · 2026-12-27 (reclamo de entrega: dos personas, segundo factor y `publicidad`)

**Hecho.** Quien propone una resolución no la confirma; confirmar pide `RECLAMO_DE_ENTREGA_CONFIRMAR` (permiso propio) y el segundo factor atado al
reclamo, su importe y su moneda; rechazar la propuesta no mueve dinero y lo hace una persona. `publicidad` abre el reclamo
(congela en el núcleo y publica), consume la resolución una vez y la ejecuta.

**Apagado.** `PUBLICIDAD_RECLAMOS_HABILITADOS=false`: nadie puede abrir un reclamo hasta encenderlo.

**No cubierto.** El núcleo se probó contra un doble (regla 65): la congelación de `nucleo-financiero` vive en
`claude/f1-cierre-ramas-20261227` y no se hizo el recorrido con los tres servicios. No hay pantalla del portal de negocios
para abrir el reclamo ni recorrido en navegador de la confirmación. No se implementó `publicidad.reclamo_de_entrega_respondido`.

**Falta para encender.** Unir la congelación del núcleo; aplicar la semilla con el permiso nuevo; recorrido con los servicios reales.

**Orden de despliegue.** 1) `sql/aplicar.sql`; 2) `identidad` 2.42.0; 3) `conversaciones` y backoffice; 4) núcleo con la congelación, en todas las réplicas;
5) `publicidad`; 6) encender ([detalle y vuelta atrás](../../operacion/Encendido%20del%20reclamo%20de%20entrega.md)).

**Ajuste del permiso (mismo día).** Confirmar pide `RECLAMO_DE_ENTREGA_CONFIRMAR`; con ese permiso se lee la ficha de un
ticket con reclamo y nada más. Probado en navegador (escritorio y móvil, backend e identidad simulados); la prueba encontró
que la guardia de la bandeja redirigía la ficha a quien no atiende, y quedó corregido. La fila ya está sembrada (`c53b0641e8`).
Queda en rojo `tareas-por-rol` por tres rutas de excepciones de segregación de `identidad`, sin pantalla.

## Cierre del 2026-12-30

«Mis reclamos» ya está en `dev` y sus pruebas pasan; el reclamo de entrega se recorrió con publicidad, conversaciones y
nucleo-financiero reales. Esto reemplaza lo que arriba figura como pendiente de esas dos filas y «no se implementó
`publicidad.reclamo_de_entrega_respondido`». Sigue sin existir la pantalla del portal para que el negocio abra el reclamo. Detalle y salidas: [`../2026-12-30-cien-por-ciento/compras/REPORTE.md`](../2026-12-30-cien-por-ciento/compras/REPORTE.md).
