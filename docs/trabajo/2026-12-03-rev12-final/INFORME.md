VEREDICTO: FAIL — 0 Alta · 1 Media · 3 Baja

# INFORME — REV-12 final · EJEC-12 @ `fcb6d6b0d` (relevos g y h: D-16 y D-15)

> La Media es **R12-22**: los avisos nuevos de D-16 (`AvisosConsultados`, `RecordatoriosDeAportes`) mandan **PUSH y
> CORREO a la vez** del mismo hecho, ignorando la `cadena_respaldo` (`PUSH>CORREO`) del catálogo: es el mismo defecto
> que R12-08 (Media, cerrado en H7/H8 solo para `AvisosDelCiclo`) reintroducido en código nuevo. Reproducido con PostgreSQL
> real y rol `svc_notificaciones` (`envios_externos=2` contra `1` en el ciclo). Mitigado HOY porque el consumidor y el
> trabajo de D-16 están **apagados por omisión**; bloquea encenderlos. Todo lo demás pedido pasa: D-15 es idempotente
> (entrega doble, reintento y re-publicación ⇒ 1 fila), `CU80PuertasTest` está ajustada al requisito y no debilitada
> (control rojo reproducido), regresión notificaciones **273/0**, comun-web/aportes/entregas/identidad **1552/0**
> (`--rerun-tasks`, con `testBarrido`), `ci_pasos.sh` **15/15**. R12-19 (Baja de la 3.ª pasada) **cerrado**.

- Fecha: 2026-12-03 · Revisora: REV-12 (sesión de nube, sin intervención; no escribió el código) · Plan: [PLAN.md](./PLAN.md) ·
  Reporte: [REPORTE.md](./REPORTE.md)
- Rama revisada: `origin/claude/mvp-ejec12-notificaciones` @ `fcb6d6b0d` contra `origin/claude/nice-mayer-29szbv` @ `85c3d8e1f`
  (ancestro). Lo nuevo desde la 4.ª pasada (`735fa3136`, PASS): relevo g `ba3e31831..8635dd8e4` (D-16, H12) y relevo h
  `8635dd8e4..fcb6d6b0d` (D-15, H13). Revisiones previas leídas: `origin/claude/mvp-rev12-notificaciones` @ `435fb0e62`
  (INFORMES de la 1.ª a la 4.ª pasada).
- Método: nada se tomó del REPORTE de EJEC-12 sin reproducirlo. Las pruebas temporales de la revisora se corrieron en un
  worktree aparte (`fcb6d6b0d` detached) y **se borraron**; esta rama solo agrega `docs/trabajo/2026-12-03-rev12-final/`.
  La rama revisada no se tocó.
- Entorno: `dockerd` arrancado a mano; PostgreSQL 16 (imagen de `mirror.gcr.io`) en `localhost:5432` con `sql/aplicar.sql`
  como la CI; Testcontainers (Kafka 3.8.1, Redis) con imágenes de `mirror.gcr.io` reetiquetadas.
- Datos: sintéticos (UUID aleatorios, `@ejemplo.invalid`, «Pasanaku sintetico»).

## Hallazgos

| ID | Sev. | Dónde | Qué | Evidencia | Corrección sugerida |
|---|---|---|---|---|---|
| R12-22 | **Media** | `servicios/notificaciones/.../aplicacion/AvisosConsultados.java:53-55,196-200`; `RecordatoriosDeAportes.java:54,158-160` | Despachan **cada canal encendido y permitido** con `cu80.despacharEn` en la misma transacción. Con PUSH y CORREO verificados y proveedor activo, salen **los dos** externos del mismo hecho (`GRUPO_COMPLETO`, cadena `PUSH>CORREO` en `sql/60_semillas/15-eventos-y-plantillas.sql:54`): la persona recibe dos mensajes y el correo cuesta (0,02 por mensaje). `AvisosDelCiclo` sí respeta la cadena (`prepararEn`/`confirmarEn`, `CU80DespacharNotificacion.java:147`, R12-08/R12-15): mismo hecho de negocio, dos semánticas. Es la regresión de R12-08 (Media) en código nuevo; el REPORTE no lo declara. | [m4](./evidencia/m4-bandeja-idempotencia-y-d16.txt): GRUPO_COMPLETO → `CORREO EN_COLA`, `IN_APP EN_COLA`, `PUSH EN_COLA`, `envios_externos=2`; ciclo → `IN_APP`, `PUSH`, `envios_externos=1` | Que D-16 use el mismo camino que el ciclo (`prepararEn` por canal + `confirmarEn` del hecho), o que `despacharEn` aplique la cadena; prueba con PUSH y CORREO viables que exija 1 externo. |
| R12-23 | Baja | `DespachoDeAviso.java:114-122` (comentario «IN_APP primero»); orden alfabético de `CANALES` en los dos archivos de R12-22 | D-15/D-20 «una fila por hecho, la del primer canal que salió»: en los caminos D-16 el primero es **CORREO** (orden por nombre), no IN_APP. La bandeja de la app muestra el cuerpo del correo («…AportaYa · Este es un mensaje automático; no respondas a esta dirección.») y la notificación `IN_APP` queda **sin** fila de bandeja (antes de D-15 siempre la tenía). `CU80BandejaSiempreTest` no lo ve: sus despachos pasan `List.of("IN_APP", "PUSH")` en ese orden (líneas 171-172). Se corrige con R12-22 (IN_APP primero, como `confirmarEn`). | m4: `CORREO … bandeja=true`, `IN_APP … bandeja=false`, `resumen_bandeja=[…no respondas a esta dirección.]` | Ordenar IN_APP primero (o resolver con R12-22) y agregar el caso CORREO+IN_APP+PUSH en el orden real. |
| R12-24 | Baja | `DespachoDeAviso.java:119-131`; `NotificacionRepositorio.hayBandejaDelHecho` (`:98-107`); `PLAN.md` H13.S1.M1 | «Una fila por hecho» es un `SELECT` previo + `INSERT` (regla 96.3.2: la precondición va en la escritura). Hoy se sostiene indirectamente (los avisos de un hecho van en UNA transacción; `confirmarEn` bloquea con `FOR UPDATE`; la clave de deduplicación es única), y no se encontró carrera reproducible. Pero el PLAN dice «candado de transacción por hecho» y no hay tal candado ni restricción en la base. | lectura; m4 (re-publicación con otro `event_id` ⇒ sigue 1 fila) | Corregir la frase del PLAN/REPORTE, o un índice/candado que sostenga la invariante si se confirma D-20. |
| R12-25 | Baja | `servicios/notificaciones/src/main/resources/application.yml:43` | El comentario dice que D-16 está «a confirmar por Pablo»; el REPORTE (H12) y nice-mayer (`REPORTE` del ciclo central:237) dicen que está **confirmada**. Comentario vencido. | `grep -n "a confirmar por Pablo" application.yml` → `43:` | Actualizar el comentario. |

Sin Altas. Ningún hallazgo toca dinero, PII ni autorización.

## Veredicto por ítem pedido

| # | Ítem | Veredicto | Evidencia |
|---|---|---|---|
| 1 | Idempotencia de la bandeja: reintento y entrega doble del evento no duplican filas | **PASS** | [m4](./evidencia/m4-bandeja-idempotencia-y-d16.txt): ciclo (cobro ×2 + aplicado ×2) ⇒ `filas_bandeja=1`; D-16 (mismo `event_id` ×2 ⇒ `YA_PROCESADO`; otro `event_id` del mismo hecho ⇒ `AVISADO` sin envíos nuevos) ⇒ `filas_bandeja=1`; más `CU80BandejaSiempreTest#elReintentoNoDuplica` en la regresión |
| 2 | D-15 «el aviso que sale solo por correo también queda SIEMPRE en la bandeja» | **PASS** con R12-23/R12-24 | `CU80BandejaSiempreTest#unHechoQueSaleSoloPorCorreoDejaFila`, `CU80AvisoDeAccesoTest#avisoConCorreoVerificado` verdes en m3; control rojo m5 |
| 3 | `CU80PuertasTest` ajustada al requisito, no debilitada | **PASS** | Diff `8635dd8e4..fcb6d6b0d`: `isZero()` → `isEqualTo(1)` **más** una aserción nueva por `notificacion_id`+`usuario_id`; cae con el código previo ([m5](./evidencia/m5-control-cu80puertas.txt): 5 rojas, las mismas que declara el REPORTE). Requisito: D-15 de Pablo (`nice-mayer:docs/trabajo/2026-12-01-mvp-ciclo-central/REPORTE.md:234`). El supuesto «una por hecho» está registrado como D-20 con a quién confirmarlo. |
| 4 | D-16: avisos consultando al servicio dueño | **FAIL** (R12-22) | Lo demás de D-16 pasa en lectura: tiempo máximo explícito (conexión 1 s, lectura `PT2S`), reintento solo GET con backoff+jitter y tope, circuito por destino, 404 ⇒ vacío, 5xx/401/403/429/red ⇒ reintentable, otro 4xx/cuerpo ilegible ⇒ cola muerta (`RespuestaFueraDeContrato extends IllegalArgumentException`, no reintentable en `ConfiguracionMensajeria.java:94`); consulta fuera de la transacción; marca + avisos en UNA transacción; neto de entregas cruzado con el evento (`compareTo` + moneda) y saldo del mayor (91.1.5); importes con `BigDecimal.toPlainString()`; credencial de servicio sin valor por omisión. Apagado por omisión (`application.yml:46-58`). |
| 5 | Sin PII en logs/bandeja más allá de lo necesario | **PASS** | Los `BITACORA` nuevos registran solo identificadores, destino, plantilla de ruta y estado HTTP (no cuerpo ni token). La bandeja guarda el texto renderizado del aviso al propio destinatario (monto, grupo, comprobante = `pagoId`). En las salidas XML de las 273 pruebas: 0 correos no sintéticos, 0 teléfonos `+591…`, 0 `%n` literales (m3). |
| 6 | comun-web (`Traza.normalizar`, patrón de logback) no rompe otros servicios | **PASS** | `plataforma/comun-web` sin cambios desde `735fa3136` (`git diff --stat 735fa3136 fcb6d6b0d -- plataforma/comun-web` vacío; el único cambio en `plataforma/` es una entrada de `comun-pruebas/.../PoliticaDeAcceso.java` idéntica a nice-mayer); `Traza.normalizar` (R5-12) y el patrón de logback (B-41/R12-07) son los revisados en la 2.ª pasada; regresión comun-web 142/0, aportes 449/0, entregas 193/0, identidad 768/0 con `--rerun-tasks` ([m6](./evidencia/m6-regresion-comunweb-aportes-entregas-identidad.txt)) |
| 7 | Regresión notificaciones `--rerun-tasks` | **PASS** 273/0 (test 89, webTest 47, integrationTest 135, testBarrido 2; contractTest/sagaTest NO-SOURCE) | [m3](./evidencia/m3-regresion-notificaciones.txt) |
| 8 | `testBarrido` | **PASS** en los 5 módulos (notificaciones 2, comun-web 3, aportes 4, entregas 2, identidad 3) | m3, m6 |
| 9 | `ci_pasos.sh` 15/15 | **PASS** — «FALLOS: ninguno» | [m7](./evidencia/m7-ci-pasos.txt) |

## Cierre de lo señalado en pasadas anteriores

| ID | Estado previo | Hoy |
|---|---|---|
| R12-01 … R12-18, R12-20, R12-21 | Cerrados y reproducidos en la 2.ª–4.ª pasada | `comun-web`/`comun-mensajeria` sin cambios desde `735fa3136`; las pruebas que los cubren siguen verdes en la regresión (m3, m6). Nota: R12-08 se reintroduce en los caminos nuevos de D-16 → **R12-22**. |
| R12-19 (Baja) | Abierto, dueño EJEC-8 | **Cerrado**: `CU21EventoDeAporteTest` «pacto con notificaciones (R8-26) · productor: … rótulo v2» existe en aportes (llegó por nice-mayer) y pasa en la regresión (m6, 7/7). |

## No cubierto

- D-16 contra los servicios dueños **reales**: los endpoints consultados no existen todavía (pactos propuestos); todo lo
  de D-16 se ejercitó contra los dobles del repositorio. Tampoco se ejercitó D-16 en el stack.
- Concurrencia real de dos réplicas sobre el mismo hecho para la invariante «una fila por hecho» (R12-24): solo lectura.
- `RecordatoriosDeAportes` con PUSH+CORREO viables: se infiere R12-22 por el mismo bucle (`RecordatoriosDeAportes.java:158-160`),
  no se corrió.
- comun-mensajeria y los demás servicios (fuera de lo pedido; sin cambios de plataforma desde la 4.ª pasada).
- Frontend: no hay cambios de UI en la rama.

## Notificación

Se notificó a Pablo con el veredicto y R12-22.
