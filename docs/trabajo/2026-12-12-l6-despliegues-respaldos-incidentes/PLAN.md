# Plan — L6 · Despliegues, Respaldos e Incidentes con fuente real

- Fecha: 2026-12-12 · Repos afectados: PasanakuBackend · Rama: `claude/l6-despliegues-respaldos-incidentes-20261212` · Base: `dev`
- Predecesor: `docs/entregables/brecha-observabilidad.md` (propuesta Q-J2) · decisiones del dueño en el pedido del carril L6.
- Resultado observable: en el backoffice, Sistemas › Despliegues y Sistemas › Respaldos muestran filas que vienen de
  `auditoria` (no de `adaptadorFuenteNoDisponible`), Despliegues tiene un historial con línea de tiempo y barras por
  servicio y día, y en Sistemas › Incidentes una persona con permiso de SISTEMAS declara un incidente y lo mueve
  Detectado → Mitigado → Post mortem → Resuelto, quedando cada paso en la bitácora.
- Kill-test: `grep adaptadorFuenteNoDisponible.despliegues apps/backoffice/src/app/rutas/sistemas/dominio/proveedor-fuentes.compartido.ts`
  devuelve algo, o `POST /api/v1/auditoria/incidentes` responde 404.

## Hallazgos (fase 1)

- `auditoria.incidente_operativo` existe (`sql/10_tablas/09_auditoria_reportes/incidente_operativo.sql`) con estados
  `DETECTADO|MITIGADO|POST_MORTEM|RESUELTO`; nada escribe en ella (solo `IncidentesOperativosRepositorio`, de lectura).
- La bitácora es `comun.bitacora_evento` (encadenada por hash en base); `BitacoraRepositorio.registrarCambioDeCatalogo`
  ya inserta con `entidad`/`accion` libres (acciones válidas: `CREACION`, `CAMBIO_ESTADO`, …).
- El esquema sale de `docs/entidades/09_auditoria_reportes.puml` → `scripts/generar_ddl.py` (`scripts/modelo.py` comparte
  el modelo y la lista `APPEND_ONLY`).
- Kong se genera con `scripts/generar_gateway.py`: una ruta sin `jwt` por cada operación `@Publico` del código.
- **Coolify no firma sus webhooks**: su documentación (Notifications › Webhook › setup) dice textual que no agrega firma
  ni secreto compartido; el payload (`deployment_success` / `deployment_failed`) trae `application_name`,
  `deployment_uuid`, `project`, `environment`, sin sha ni hora de inicio, y no hay evento de inicio.
  → Se deja un **receptor genérico firmado con HMAC-SHA256** con secreto por variable, que llama el autodespliegue
  (`despliegue/host/reconstruir-si-cambio.sh`, que sí conoce el sha y los tiempos). Coolify directo queda fuera
  hasta que haya un relevo que firme (DECISION_REQUIRED, ver ambigüedades).
- `reconstruir-si-cambio.sh` **no tiene hoy paso de respaldo** (el `pg_dump` del despliegue es manual, `despliegue/TEST.md`).
- `ensayo_restauracion.sh` restaura un volcado **sintético** propio: registra una restauración probada de ese volcado.
- Permiso: no existe uno para gestionar incidentes. `TABLERO_SISTEMAS_VER` es de lectura.
- Docker no corría en el contenedor; se levantó `dockerd` a mano para Testcontainers.

## Alcance

- IN: `docs/entidades/09_auditoria_reportes.{puml,md}` (dos tablas), `scripts/modelo.py` (APPEND_ONLY) y la salida
  regenerada de `generar_ddl.py`/`generar_boveda.py`; `servicios/auditoria`: `auditoria.yaml` (solo operaciones
  nuevas), controladores NUEVOS, casos de uso, repositorios, dominio y pruebas nuevas; permiso `INCIDENTE_GESTIONAR`
  en `infra/seeders/minimos/10-roles-y-permisos.json` (+ semilla generada); `despliegue/kong/*` regenerado;
  `despliegue/host/reconstruir-si-cambio.sh`, `despliegue/host/registrar-operacion.sh` (nuevo),
  `despliegue/ensayos/restauracion/ensayo_restauracion.sh`; front `rutas/sistemas/{despliegues,respaldos,incidentes}/*`,
  `dominio/proveedor-fuentes*.ts`, adaptadores nuevos en `dominio/`, `dominio/puertos.ts` (tipo `Despliegue`/`Respaldo`).
- OUT (de L7 u otros): `IndicadoresController.java`, `SaludDeServicios`, `application.yml` de auditoria. No se toca
  `BitacoraRepositorio` (se usa tal cual). Los interruptores no se implementan en servidor.
- Ambigüedades registradas:
  1. Coolify sin firma → receptor HMAC llamado por el autodespliegue. Supuesto: el registro de despliegue lo escribe
     el autodespliegue. Confirmar con Pablo si quiere un relevo firmante para el webhook de Coolify.
  2. Paso de respaldo nuevo en el autodespliegue: un `pg_dump` falla → se registra `FALLIDO` y **no bloquea** el
     despliegue (comportamiento actual: no hay respaldo). Confirmar con Pablo si debe bloquear.
  3. «Última restauración probada» de un respaldo = el ensayo más reciente cuyo `sha256` coincide. El ensayo actual
     prueba su volcado sintético, así que los respaldos del despliegue van a decir «nunca probada» hasta que el ensayo
     restaure uno real. Confirmar con Pablo.
  4. `INCIDENTE_GESTIONAR` se otorga a `ADMIN_PLATAFORMA`, `SYSTEMS_ADMIN` y `SUPER_ADMIN` (roles de SISTEMAS con
     `TABLERO_SISTEMAS_VER`). Confirmar con Pablo.
  5. Transiciones: solo hacia adelante y de a un paso; pasar a Post mortem exige causa raíz; Resuelto fija `resuelto_en`.

## H1 — Despliegues y respaldos registrados y publicados por auditoria
**CA:** Dado un evento de despliegue o respaldo firmado con el secreto, cuando llega al receptor, entonces queda una
fila (una sola aunque llegue dos veces) y `GET /indicadores/operacion/{despliegues,respaldos}` la devuelve; sin firma
válida responde 401 y no escribe.
**DoD:** `./gradlew :servicios:auditoria:test` (incluye integración con Testcontainers) en verde · deriva 0 · kong regenerado.
**Estado:** TODO

### H1.S1 — Esquema
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | `despliegue_registrado` y `respaldo_registrado` en el `.puml` (clases + relacional), APPEND_ONLY, ficha `.md` | el generador emite las dos tablas con `UNIQUE(clave_evento)` y sin UPDATE/DELETE | `python3 scripts/generar_ddl.py` → «Sin pendientes a nivel de datos.» · `generar_boveda.py` `sin_resolver: []` · `verificar_boveda.py` TODO OK | HECHO (evidencia/h1s1m1-generadores.txt) |
| H1.S1.M2 | Aplicar contra PostgreSQL 16 real | `aplicar.sql` aplica y las tablas existen | `psql -f sql/aplicar.sql` rc 0 + `\d` de las dos tablas | HECHO (evidencia/h1s1m2-esquema-aplicado.txt) |

### H1.S2 — Contrato y receptor firmado
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Operaciones nuevas en `auditoria.yaml` (tag `operacionDePlataforma`) | el generador produce `OperacionDePlataformaApi` | `./gradlew :servicios:auditoria:compileJava` rc 0 | HECHO (evidencia/h1h2-pruebas-backend-dirigidas.txt) |
| H1.S2.M2 | `FirmaDeRegistro` (HMAC-SHA256, comparación en tiempo constante, ventana de 10 min) | firma válida pasa; inválida, vencida o sin secreto no | prueba unitaria `FirmaDeRegistroTest` PASS | HECHO (evidencia/h1h2-pruebas-backend-dirigidas.txt) |
| H1.S2.M3 | Casos de uso + repositorios: registrar despliegue/respaldo idempotente por `clave_evento` | duplicado devuelve la misma fila | `RegistroDeOperacionesRepositorioTest` (Testcontainers) PASS | HECHO (evidencia/h1h2-pruebas-backend-dirigidas.txt) |
| H1.S2.M4 | `OperacionDePlataformaController` (receptores `@Publico` + GET con `TABLERO_SISTEMAS_VER`) | 401 sin firma, 201 nuevo, 200 duplicado; GET 403 sin permiso | `OperacionDePlataformaWebTest` PASS | HECHO (evidencia/h1h2-pruebas-backend-dirigidas.txt) |
| H1.S2.M5 | Kong regenerado con las rutas públicas | `kong*.yml` contienen las dos rutas sin `jwt` | `python3 scripts/generar_gateway.py` + `grep` | HECHO (evidencia/verificadores-ci.txt: generar_gateway --verificar rc=0) |

### H1.S3 — Quien escribe
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S3.M1 | `despliegue/host/registrar-operacion.sh` firma y envía (curl + openssl) | la firma que produce la acepta `FirmaDeRegistro` | `bash -n` + prueba cruzada de firma (bash vs Java) PASS | HECHO (evidencia/h1s3-e2e-script-receptor-base.txt) |
| H1.S3.M2 | Autodespliegue: paso de respaldo + registro de despliegue | registra respaldo antes del esquema y despliegue al final, sin cortar el despliegue si el registro falla | `bash -n` + `shellcheck` si está | HECHO por su DoD (bash -n + shellcheck sin advertencias nuevas). No cubierto: correr en el host real |
| H1.S3.M3 | Ensayo: registra la restauración probada | al final del ensayo envía `RESTAURACION_PROBADA` con el sha del volcado | `bash -n` | HECHO (evidencia/h1s3m3-ensayo-registra.txt) |

## H2 — Incidentes: declarar y avanzar por etapas
**CA:** Dado un usuario con `INCIDENTE_GESTIONAR`, cuando declara un incidente, entonces queda en DETECTADO con un
código y una entrada en la bitácora; cuando lo avanza, solo puede ir a la etapa siguiente y cada paso deja bitácora;
sin el permiso recibe 403; un salto o una carrera recibe 422/409.
**DoD:** pruebas de caso de uso (Testcontainers) y web en verde, matriz de autorización negativa.
**Estado:** TODO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Permiso `INCIDENTE_GESTIONAR` en la semilla mínima + roles | la semilla generada lo incluye | `python3 scripts/generar_ddl.py` + grep en `sql/60_semillas` | HECHO (sql/60_semillas/10-roles-y-permisos.sql: 4 menciones) |
| H2.S1.M2 | Contrato `declararIncidente` / `avanzarEtapaDeIncidente` | compila | `compileJava` rc 0 | HECHO (evidencia/h1h2-pruebas-backend-dirigidas.txt) |
| H2.S1.M3 | `EtapaDeIncidente` (máquina de estados pura) | solo avanza un paso; Post mortem exige causa raíz | `EtapaDeIncidenteTest` PASS | HECHO (evidencia/h1h2-pruebas-backend-dirigidas.txt) |
| H2.S1.M4 | Casos de uso `DeclararIncidente` / `AvanzarEtapaDeIncidente` con UPDATE condicionado + bitácora | carrera → 409; bitácora con 1 fila por paso | `GestionDeIncidentesTest` (Testcontainers) PASS | HECHO (evidencia/h1h2-pruebas-backend-dirigidas.txt) |
| H2.S1.M5 | `IncidentesController` | 201/200, 403 sin permiso, 401 sin token | `IncidentesWebTest` PASS | HECHO (evidencia/h1h2-pruebas-backend-dirigidas.txt) |

## H3 — Backoffice
**CA:** Dado el modo producción, Despliegues y Respaldos leen sus adaptadores reales; Despliegues muestra línea de
tiempo + barras por servicio/día y los interruptores dicen «no disponible» sin simular; Incidentes tiene formulario
para declarar y acción para avanzar, con los cuatro estados de red y errores en su campo.
**DoD:** `ng test` dirigido en verde · Playwright con capturas 3 viewports × 2 temas mirado · ningún .ts/.html > 200 líneas.
**Estado:** TODO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Adaptadores `despliegues.ts` y `respaldos.ts` + `proveedor-fuentes.compartido.ts` | producción usa el adaptador real | spec de adaptadores + `proveedor-fuentes.spec.ts` PASS | HECHO (evidencia/h3-front-lint-y-ng-test.txt) |
| H3.S1.M2 | Historial tipo Grafana (`historial-de-despliegues.ts`) | barras por servicio y día + línea de tiempo, accesible y en ambos temas | spec PASS | HECHO (evidencia/h3-front-lint-y-ng-test.txt) |
| H3.S1.M3 | Pantalla Despliegues sin interruptores simulados | no hay `ap-interruptor` activo; aviso «no disponible» | `pantalla-despliegues.spec.ts` PASS | HECHO (evidencia/h3-front-lint-y-ng-test.txt) |
| H3.S1.M4 | Respaldos: tamaño, sha y resultado | columnas nuevas visibles | `pantalla-respaldos.spec.ts` PASS | HECHO (evidencia/h3-front-lint-y-ng-test.txt) |
| H3.S2.M1 | Adaptador de gestión de incidentes (POST) | errores del servidor mapeados a campo | spec PASS | HECHO (evidencia/h3-front-lint-y-ng-test.txt) |
| H3.S2.M2 | Formulario declarar + avanzar etapa | sin doble envío, datos preservados ante fallo | `pantalla-incidentes.spec.ts` PASS | HECHO (evidencia/h3-front-lint-y-ng-test.txt) |
| H3.S3.M1 | Prueba visual Playwright | capturas mirados, consola sin errores | artifact de CI / adjunto PR | HECHO (evidencia/h3s3-playwright-visual.txt; capturas no versionadas) |

## H4 — Cierre
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Regresión `./gradlew :servicios:auditoria:test` completa | verde | salida pegada | HECHO (evidencia/h4s1m1-regresion-auditoria.txt, h4s1m1-regresion-front.txt) |
| H4.S1.M2 | `REPORTE.md` + PR listo para revisión | existe | archivo + PR | HECHO (REPORTE.md + PR #948 listo para revisión) |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Archivos generados compartidos (`sql/aplicar.sql`, `docs/Modelos`, `kong*.yml`, semillas) chocan con otros carriles | conflicto de merge | regenerar al integrar; declarar en el PR |
| `puertos.ts` lo pueden tocar otros carriles de sistemas | conflicto | cambio mínimo en `Despliegue`/`Respaldo` |
| Sin Docker en CI local | integración no corre | `dockerd` levantado a mano en este contenedor |
