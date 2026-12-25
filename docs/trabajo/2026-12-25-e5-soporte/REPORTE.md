> **AVANCE: 29 / 29 — 100 %.** Verificado contra dobles y contra el servicio real en el contenedor; **no** se probó en TEST ni en un teléfono.

# Reporte — E5 · Motor de soporte y reclamo formal

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e5-soporte-20261225`
- Peldaño: servidor `REGRESSION_VERIFIED` · backoffice y app `TESTED` + prueba visual (contra dobles declarados)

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

## A medias
ninguna

## Pendiente
ninguna microtarea del plan. Lo que depende de decisiones está en «Decisiones y ambigüedades».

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

**Qué encontré mirando capturas o usando el servicio real, y corregí:** el redactor de notas se metía en la cabecera de la tarjeta; «Reasignar» perdía el foco al cerrar; Enter más clic mandaba dos veces el alias; la burbuja de soporte se confundía con el fondo claro; un buscador que no filtraba nada; y el acceso a soporte empujaba los tutoriales fuera de la pantalla de Ayuda (ahora es «Escribinos», en la cabecera).

## No cubierto
- TEST, un teléfono real, lector de pantalla real y teclado del sistema. La foto se probó con un selector simulado.
- El reclamo contra `cumplimiento` real: se probó con el cliente generado y un servidor simulado.
- El recorrido real no pasó por Kong ni por el nginx a la vez; cada pieza se probó por separado.
- En la web de escritorio la tabla de movimientos no ofrece «Pedir ayuda con este movimiento» (archivo de otro carril); se llega por Ayuda.

## Desvíos del plan
- Toqué archivos fuera de mi lista, lo mínimo: `billetera/lista_de_movimientos.dart` (tocar abre el detalle), `pasanaku/{rutas,rutas_operacion,textos*}.dart` (el reclamo ya no es un aviso), `backoffice/{nucleo/secciones,layout/icono-de-seccion}.ts` (el menú los exige), y generados que el CI compara, entre ellos los catálogos de `servicios/auditoria`.
- `pantalla_reclamo_pendiente.dart` pasó a llamarse `pantalla_reclamo.dart`.
- Las rutas nuevas van en `pantallas/soporte/rutas.dart`, así que no hizo falta tocar `lib/navegacion`.
- Goldens regenerados y mirados: solo la pantalla de Ayuda. En `test/conversaciones/unidad/contrato_completo_test.dart` (E4) excluí las operaciones de soporte, que tienen su propio inventario.
- El inventario del menú del backoffice pasa de siete a ocho entradas de primer nivel.
- Usé un subagente para leer una página web antes de notar que el encargo lo prohibía. No escribió nada.
- Skills de móvil: leí enteras las 4 de D4 y `flutter-development`, `flutter-state-architecture`, `flutter-testing`, `flutter-theming`, `mobile-ux-design`, `frontend-forms-ux`, `frontend-ux-states`, `frontend-accessibility`, `ux-writing-microcopy`, `file-uploads-media`, `mobile-native`, `error-handling-contract`, `data-privacy-financial`, `smart-dumb-components`, `frontend-navigation-ia`, `visual-proof`, `ui-quality-review`, `accessibility-testing`, `qa-evidence-reporting` y `break-ui`. **No leí las demás de la lista de AGENTS.md**: cargué las que la fase necesitaba (regla 70.5.3).

## Riesgos residuales
- Los E1–E4 tocan la app a la vez; el PR de E2 rehace Inicio y puede chocar en `lista_de_movimientos.dart`.
- Dos oyentes de `notificaciones` siguen sin cola muerta en el listado de tópicos (`test_listar_topicos.py`: 2 FALLAS que ya venían de `dev`). Es de otro carril.
- El CI de la app no corre `test/conversaciones` (`package.json`, `test:front`).

## Decisiones y ambigüedades
| Tema | Qué supuse | Quién decide |
|---|---|---|
| Horario y SLA | Valores **de prueba** en `application.yml` (`aportaya.conversaciones.soporte`) | Pablo |
| Quién puede reasignar | Cualquier operador con `TICKET_ATENDER`, con motivo | Pablo |
| Retención de tickets | No se borra ninguno | Legal |
| Aviso push «te respondieron» | No existe: falta un consumidor en `notificaciones` | Orquestadora |
| Ver mis reclamos | `cumplimiento` no publica esa lectura: la app muestra la constancia una sola vez | Dueño de `cumplimiento` |
| `producto` del reclamo | El contrato lo pide sin catálogo; la app manda BILLETERA, PASANAKU, TIENDA o CUENTA | Cumplimiento |
| Cuenta restringida (CU-134) | No puede abrir tickets: la lista de operaciones permitidas es cerrada | Pablo |
| `auditoria.ticket_soporte` | Queda sin uso; no la retiré | Dueño de `auditoria` |
| Plazo de reclamo de la ASFI | La norma no se pudo abrir (HTTP 503); la app muestra el plazo que da el servidor | Legal |
| ADR-075, CU-160 y CU-161 | Números tomados sin confirmación | Orquestadora |
