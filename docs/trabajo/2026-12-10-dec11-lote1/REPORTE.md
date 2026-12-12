> **AVANCE: 4 / 4 — 100,0 %.**

# Reporte — dec11 lote1 · `Idempotency-Key` de verdad en los servicios de apoyo

- Fecha: 2026-12-10 · Plan: [PLAN.md](./PLAN.md) (sin filas propias; cierra filas de otros planes) · Rama: `claude/dec11-lote1-20261210`
- Peldaño de evidencia alcanzado: `TESTED` en el filtro y los ocho servicios (pruebas dirigidas contra PostgreSQL real y webTest completo en verde); `VERIFIED` solo para la tabla y su RLS con el rol real del servicio. No se declara `REGRESSION_VERIFIED`: no se corrió la regresión completa de integración de los ocho servicios.

## Completado

| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| l3l5 H1.S2.M11 (F1.L5.M09) | Filtro de plataforma `FiltroDeIdempotenciaPersistida`; tabla `respuesta_idempotente` por esquema desde el modelo; prueba por servicio sobre todas sus mutaciones | `./gradlew :servicios:<svc>:integrationTest --tests '*IdempotenciaPersistidaTest'` ×8 | PASS 4/4 por servicio; kill-test en rojo con el filtro apagado — `evidencia/idempotencia-persistida-8-servicios.txt`, `evidencia/kill-test-filtro-apagado.txt` |
| l2 H1.S2.M8 | M12: la misma prueba en garantia y entregas; M01: rol ORGANIZADOR según D25 (el creador administra) | `…:garantia:integrationTest --tests '*CUAdministradorDelGrupoTest'` + las dos pruebas de idempotencia | PASS 5/0 y 4/4 — `evidencia/webtests-y-gates.txt` |
| dec6-tanda2-a H1.S1.M6 | Espejo de l3l5 H1.S2.M11 | ver fila de origen | HECHO por la de origen |
| dec6-tanda2-a H1.S1.M14 | Espejo de l2 H1.S2.M8 | ver fila de origen | HECHO por la de origen |

### Qué cambió (resumen)
- `plataforma/comun-web/.../idempotencia/FiltroDeIdempotenciaPersistida.java` (nuevo), `Idempotencia.liberar` (nuevo), bean condicional en `ConfiguracionComunWeb`.
- Esquema: `scripts/modelo.py` (`ESQUEMAS_CON_IDEMPOTENCIA`, `INFRA_IDEMPOTENCIA`) + `scripts/generar_ddl.py` → `sql/15_infra/mensajeria.sql` regenerado (8 tablas). RLS: la aplica `fn_seg_aplicar_rls` por tener `usuario_id`; permisos: SELECT/INSERT/UPDATE, sin DELETE.
- `application.yml` de los ocho servicios: `aportaya.idempotencia.persistida: true`. `PruebaWeb` lo apaga para el corte MVC (sin base).
- `buildSrc`: patrón `**/IdempotenciaPersistida*Test.class` en `integrationTest`.
- Catálogo de datos regenerado (`docs/catalogo-de-datos.md`, `catalogo-datos.json`: 439 tablas).

## A medias

ninguna

## Pendiente

ninguno

## Evidencia
- `evidencia/idempotencia-persistida-8-servicios.txt` — salida de JUnit por servicio.
- `evidencia/kill-test-filtro-apagado.txt` — la prueba falla si el filtro no actúa.
- `evidencia/ddl-2da-aplicacion-y-consultas.txt` — segunda aplicación de `sql/aplicar.sql` con salida 0; RLS/FORCE y índice único en las 9 tablas; duplicados 0.
- `evidencia/rls-con-rol-de-servicio.txt` — como `svc_tarifas` (sin superusuario): el titular reserva, guarda y lee; otro usuario ve 0; `DELETE` → `permission denied`.
- `evidencia/webtests-y-gates.txt` — webTest de los ocho servicios y de comun-web, `ArranqueTest` ×8, gates de scripts.

## No cubierto
- **Controlador real:** la prueba parametrizada usa un doble del controlador (regla 65) que escribe una fila real en `evento_dominio`. Demuestra el mecanismo sobre cada ruta real y la tabla real de cada esquema; NO demuestra el efecto de cada caso de uso real (lo cubren sus pruebas de integración previas, sin cambios).
- **Kafka/outbox real:** el relevo no publicó los eventos de prueba (no hay broker); se cuenta la fila del outbox.
- **Regresión completa** de `integrationTest` de los ocho servicios y E2E/cross-browser: no corridos.
- **Servicios fuera de la lista** (identidad, grupos, aportes, kyc, cumplimiento, conversaciones, inversiones, organizador, nucleo-financiero): sin filtro; nucleo-financiero ya tenía su `RegistroDeIdempotencia`. Quedan fuera de este lote.
- Rutas que NO declaran `Idempotency-Key` en el contrato: el filtro solo actúa si llega la cabecera; que el contrato la exija no cambió.
- Dinero (regla 91.6): el lote no cambia importes ni asientos; no se generaron asientos ni cuadre. Las pruebas de idempotencia de dinero reales siguen siendo las de cada CU.

## Desvíos del plan
- La fila pedía «el filtro/componente… copiá el patrón de `RegistroDeIdempotencia`»: se reutilizó `Idempotencia` (plataforma), que ya tenía el patrón de reserva por índice único, y se le agregó `liberar`.
- La tabla se agregó como **infraestructura por esquema** (plantilla, como `evento_consumido`) y no como entidad del modelo `.puml`, porque es la misma tabla en cada servicio; nucleo-financiero conserva la suya como entidad.

## Riesgos residuales
- Si el proceso muere entre el efecto y el guardado de la respuesta, la clave queda reservada hasta expirar (24 h, `aportaya.idempotencia.vigencia`) y el reintento recibe 409: se prefirió no repetir antes que repetir.
- Solo se repiten código y cuerpo JSON; no las cabeceras de la respuesta original (p. ej. `Location`).
- Una respuesta 2xx no JSON no se guarda (la reserva se libera y un reintento se ejecuta de nuevo). No hay mutaciones así en los contratos de los ocho servicios (todas devuelven JSON o vacío).
- No hay barrido de filas vencidas de `respuesta_idempotente` (sin DELETE para el rol): la fila vencida se reutiliza al reintentar; la tabla crece una fila por (usuario, operación, clave). Retención: deuda declarada.

## Decisiones y ambigüedades
- **Supuesto a confirmar con Pablo:** D25 reemplaza a P-11 para el rol ORGANIZADOR: se mantiene `GRUPO_ADMINISTRAR` + chequeo de objeto del grupo para aprobar/ejecutar reemplazo y disolver (el organizador de otro grupo recibe 404). Si Pablo prefiere retirar el permiso del rol, esas operaciones quedan sin quien las dispare hasta F3.L2.M06.
- **Supuesto:** solo las respuestas 2xx se repiten; un 4xx/5xx libera la reserva (una clave derivada del hecho no queda atada a un rechazo de ayer). A confirmar con Pablo.
- **Supuesto:** misma clave con otro cuerpo o ruta responde 409 `AP-CU00-01` (ya era el contrato de `Idempotencia`), no 422.
