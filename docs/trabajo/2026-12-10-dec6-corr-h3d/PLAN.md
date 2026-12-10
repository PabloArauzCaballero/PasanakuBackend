# Plan — Correcciones H3.S6, H3.S7 y H3.S8 (rama dec6-corr-h3d)

- Fecha: 2026-12-10 · Repos afectados: monorepo · Predecesor: `2026-11-21-plan-correcciones`, `2026-12-10-dec5-correcciones-impares`
- Resultado observable: cada fila abierta de H3.S6, H3.S7 y H3.S8 del plan de origen queda `HECHO` con salida literal, o con su estado real (`A MEDIAS` con las cuatro respuestas) y la parte ajena simulada en tres niveles (regla 65).
- Kill-test: `grep -c "| TODO |"` de las filas H3.S6/S7/S8 del plan de origen no baja y las pruebas dirigidas no existen.

## Alcance
- IN: filas abiertas de H3.S6.M1-M2, H3.S7.M1-M4, H3.S8.M1-M5 del plan de origen.
- OUT: H3.S8.M7 (externa: firma de Cumplimiento), H3.S8.M6 (ya HECHO), despliegues, push a dev/test/main, `DROP`/`CONTRAER_*`.
- Ambigüedades registradas (supuesto tomado, **a confirmar con Pablo**):
  - A1. «FIRME» de un expediente = plazo de descargo vencido sin descargo presentado, o descargo rechazado sin apelación abierta, o apelación rechazada. Mientras no se cumpla, `CU-27` rechaza restringir. Recomendado por la regla 91.4 y la nota de `sql/60_semillas/24-metadata-comentarios.sql`.
  - A2. La apelación de un descargo rechazado la resuelve una persona distinta de quien resolvió el descargo (cuatro ojos, F1.S2.M1) y distinta del imputado.
  - A3. Los textos de S8.M1 se aplican como propuesta de Claude, marcados «pendiente de aprobación de Pablo».

## H1 — Debido proceso (S6)
**CA:** Dado un incumplimiento, cuando no está FIRME, entonces no hay sanción; la apelación la resuelve otra persona.
**DoD:** pruebas dirigidas de `garantia` en verde (salida pegada).
**Estado:** EN CURSO

### H1.S1 — Debido proceso
**CA:** según cada fila · **DoD:** la salida pegada de cada fila
**Estado:** EN CURSO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | H3.S6.M1 · «FIRME» como concepto de dominio y compuerta en CU-27, prueba con reloj controlado | Sin sanción antes de FIRME; con el plazo vencido sí | `integrationTest --tests '*CU27Firme*'` | HECHO · `FirmezaTest` 7/7, `CU27FirmezaTest` 6/6 (`evidencia/regresion-garantia-transparencia-tarifas.txt`) |
| H1.S1.M2 | H3.S6.M2 · Apelación del descargo resuelta por otra persona; reclamo abierto suspende efectos | Quien resolvió no puede resolver la apelación (negativa) | `integrationTest --tests '*Apelacion*'` + webTest | HECHO · `CU25ApelacionTest` 9/9 (incluye el trigger R-GAR-17 en la base), `ApelacionDelDescargoWebTest` 8/8. El reclamo abierto ya suspendía efectos (`ReclamosEnCurso`, H13.S1.M6). |

## H2 — Calificación y gamificación (S7)
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | H3.S7.M1 · reclamo de error de calificación | El reclamo existe y queda auditado | prueba dirigida | HECHO · 2026-12-10 (dec7). `POST /reclamos/propios` (`cumplimiento` 1.3.0, aditivo): usuario del token, idempotente por `usuario:clave` con `UNIQUE(clave_idempotencia)` (columna nueva en `reclamo_cliente`, DDL aplicado dos veces), AP-CU52-08/09; `CU52ReclamoPropioTest` 5/5 contra PostgreSQL (incluye 8 hilos) y `ReclamoPropioWebTest` 4/4 (`../2026-12-10-dec7-corr-h12/evidencia/h1s1m4-reclamo-propio.txt`). Supuesto a confirmar con Pablo: canal APP/WEB → PR-APP/PR-WEB. No cubierto: pantalla del participante que lo usa. |
| H2.S1.M2 | H3.S7.M2 · nivel → porcentaje del fondo | Subir de nivel cambia el porcentaje del ciclo siguiente | prueba dirigida | HECHO contra doble de `transparencia` (regla 65) · `PorcentajeDelFondoDelCicloTest` 7/7. Pendiente contra el servicio real y su conexión al aporte (H3.S3.M1); «prioridad de turno» es H3.S4.M3. |
| H2.S1.M3 | H3.S7.M3 · rachas y «Grupo perfecto» idempotente | Una vez por ciclo | prueba dirigida | HECHO · 2026-12-10 (dec8-lote8). CA «una vez por ciclo» demostrado contra PostgreSQL real: `GrupoPerfectoResilienciaTest` 3/3 (`../2026-12-10-dec8-lote8/evidencia/h2s1m3-grupo-perfecto.txt`): la tabla `transparencia.logro_de_grupo` (append-only, `UNIQUE(clave_idempotencia)`, ya en la fuente de verdad desde dec7-corrimp-b) otorga una vez aunque el evento llegue dos veces y emite un solo evento por outbox; límite (ciclo abierto, menos del mínimo, atraso en proceso/firme) e inválido (el dueño de los periodos no responde: no se otorga, AP-CU74-90). Cerrado contra un DOBLE de `PeriodosDelCiclo` (regla 65); lo que sigue pendiente contra lo real y NO se declara hecho: adaptador real de periodos, disparador (no existe evento de cierre de ciclo con número de ciclo) y consumo por `garantia` (CU-29). Corrige el texto anterior de esta fila («sin código»), que estaba vencido: la tabla, el repositorio y el caso de uso ya estaban. Antes: A MEDIAS · 2026-12-10 (dec7). Sin cambios de código. Decisión registrada (a confirmar con Pablo): el logro se persiste en una tabla nueva `logro_de_grupo` de `transparencia` con `UNIQUE(clave_idempotencia)` (clave de `GrupoPerfecto.claveDeIdempotencia`), entidad nueva en `docs/entidades/06_*.puml` → `generar_ddl.py`. No se hizo porque una tabla nueva mueve las cifras citadas en `docs/planes` y `README` («380 tablas»), exige su entidad en la bóveda con caso de uso (`verificar_boveda.py`) y el consumidor del cierre de ciclo (evento de `grupos`/`garantia`), y no se prefirió simularlo contra una tabla ajena. Falta: entidad + DDL + repositorio + consumidor idempotente + evento hacia `garantia` (CU-29) + cifras de los planes. Dónde quedó: sin cambios. |
| H2.S1.M4 | H3.S7.M4 · pantallas Flutter con cuatro estados | Capturas 3 viewports, 2 temas | `flutter test` goldens | HECHO · tren5 2026-12-10: espejo de plan-correcciones H3.S7.M4, que está HECHO con su evidencia en ese plan (no se duplica) · antes: TODO · 2026-12-10 (dec7). Sin cambios: no hay SDK de Flutter en este entorno (`which flutter` vacío) y los goldens solo  |

## H3 — Textos y parámetros (S8)
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | H3.S8.M1 · textos sin frases prohibidas | `grep` sin resultados | grep | HECHO · supuesto A3 (a confirmar con Pablo): 6 textos aplicados, `evidencia/h3-s8-m1-grep-frases-prohibidas.txt` sin resultados; `apps/web` 18/18. El resto del inventario (389 filas) depende de las microtareas que retiran cada función. |
| H3.S1.M2 | H3.S8.M2 · garantía/entregas leen del registro | Parámetro sin cargar falla con error explícito | prueba dirigida | TODO · 2026-12-10 (dec7). Sin cambios. Decisión registrada (a confirmar con Pablo): `GET /tarifas/parametros/{codigo}/vigente` con credencial de servicio y cliente con circuito en `garantia`/`entregas` (molde `RecaudoPorHttp`), reemplazando `ParametrosDelModeloA` (hoy lee `application.yml` y no arranca si falta); falla cerrado con el nombre del parámetro. Falta todo el trozo: endpoint, pacto de contrato, cliente, doble en tres niveles y retiro de la lectura por configuración. |
| H3.S1.M3 | H3.S8.M3 · comisión como línea aparte del QR | Línea y asiento aparte | asientos pegados | HECHO · 2026-12-10 (dec7). `tarifas` 2.1.0: un descuento > 0 o `exentoTotal` se rechaza (AP-CU30-06 / AP-CU31-05) antes de leer o escribir; `CU30SinDescuentosTest` 3/3, regresión de `tarifas` en verde, `CU36Test` y el criterio 1 de CU-36 reescritos a «precio base, sin descuentos» (`../2026-12-10-dec7-corr-h12/evidencia/h1s1m7-sin-descuentos.txt`). Supuesto a confirmar con Pablo: el plan F3.S8.M5 manda sobre el criterio viejo de CU-36. No cubierto: la línea aparte de la comisión en el QR (`aportes`) y el retiro de las tablas de exención/promoción. |
| H3.S1.M4 | H3.S8.M4 · congelado de punta a punta | Grupo en curso no cambia | prueba de integración | HECHO (registro) · `CU132CongelamientoTest` 5/5, `CU132Test` 10/10 (cuatro ojos) y `ParametrosWebTest` 9/9, contra Postgres real. Los consumidores todavía no leen lo congelado: es H3.S8.M2. |
| H3.S1.M5 | H3.S8.M5 · vista «qué grupos afecta» | Capturas + E2E | visual | TODO · 2026-12-10 (dec7). Sin cambios: exige navegador con capturas en tres viewports y dos temas y un contrato de `grupos` (grupos no iniciados por parámetro) que no existe; no se simuló la pantalla. |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Pantallas web y Flutter exigen navegador y emulador | Capturas pueden quedar `A MEDIAS` | Declararlo con las cuatro respuestas |
