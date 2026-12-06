# Reporte — Ola 3 · Lote L1: conversaciones REST, adjuntos, moderación y retención

> **AVANCE: 11 / 12 — 91,7 %.**

- Fecha: 2026-12-05 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mkt-ola3-L1-conversaciones` (desde `origin/claude/marketplace-ola3-plan`, PR #619)
- Peldaño de evidencia alcanzado: **backend `TESTED`** (pruebas dirigidas verdes contra PostgreSQL real, Testcontainers) · `VERIFIED` **no** alcanzado: falta el servicio arrancado con publicidad, MinIO y Kafka reales (ver «No cubierto»).
- Relevo: tercera sesión del lote (las dos anteriores se cortaron por límite de uso a las 07:23 y 14:36 UTC y solo habían empujado el PLAN). Todo el código de este reporte se escribió en esta sesión, con commit + push tras cada microtarea.
- Constancia (encargo): la Ola 2 (#620) numeraba CU-150 igual que la Ola 3; la orquestadora lo resolvió en R0 H-2 (la Ola 3 usa CU-151…158, la Ola 2 conserva 143…150). Este lote **no renombra nada**.

## Completado

| ID | Qué se logró (observable) | Comando | Resultado |
|---|---|---|---|
| L1.M1 | CU-151: iniciar (201/200 la misma), listar y ver; 404 ajena; 503 AP-CU151-03 sin filas; cliente HTTP a publicidad con timeout y circuito | `integrationTest --tests '*CU151*'` + `test` + `webTest` | PASS · [L1.M1-cu151.txt](evidencia/L1.M1-cu151.txt) |
| L1.M2 | CU-152: enviar (idempotente por idCliente, secuencias consecutivas con dos hilos reales), listar por secuencia; implementa `EnvioDeMensajes` | `integrationTest --tests '*CU152*'` + `webTest` | PASS · [L1.M2-cu152-enviar.txt](evidencia/L1.M2-cu152-enviar.txt) |
| L1.M3 | Adjuntos: `AmbitoArchivo.CHAT`, tipo por contenido (WebP/M4A/AAC/Ogg), `.exe` como `.jpg` → 422 AP-CU152-03, topes exactos, 503 AP-CU152-07, URL de 5 min con `registro_acceso_datos` | `:plataforma:comun-archivos:test` + `integrationTest --tests '*CU152*'` | PASS (MinIO contra doble) · [L1.M3-adjuntos.txt](evidencia/L1.M3-adjuntos.txt) |
| L1.M4 | CU-154: una reacción por persona; quitar sin reacción → 204 sin evento; 409 AP-CU154-01/02 | `integrationTest --tests '*CU154*'` | PASS · [L1.M4-reacciones.txt](evidencia/L1.M4-reacciones.txt) |
| L1.M5 | CU-155: bandeja con filtros y cursor; carpetas (409/422/409); VENTAS y cliente → 404 | `integrationTest --tests '*CU155*'` + `webTest` | PASS (miembros contra réplica sembrada) · [L1.M5-carpetas.txt](evidencia/L1.M5-carpetas.txt) |
| L1.M6 | CU-156: bloqueo por lado (409 AP-CU156-01), silencio (422 AP-CU156-02 en el caso de uso), visto recíproco | `integrationTest --tests '*CU156*'` | PASS · [L1.M6-bloqueo-visto.txt](evidencia/L1.M6-bloqueo-visto.txt) |
| L1.M7 | CU-157: borrar para mí / para todos (61 min → 409 AP-CU157-01; ajeno → 422 AP-CU157-02; dos veces → un evento) y `TrabajoDeRetencion` (purga sin borrar la fila, respeta denuncia abierta, baja de adjuntos) | `integrationTest --tests '*CU157*'` | PASS · [L1.M7-borrado-retencion.txt](evidencia/L1.M7-borrado-retencion.txt) |
| L1.M8 | CU-158: denuncia doble → 409 AP-CU158-02; propia → 422; procedente → RETIRADO + MENSAJE_RETIRADO; moderador con rastro; 403 sin permiso | `integrationTest --tests '*CU158*'` + `webTest` | PASS · [L1.M8-denuncias.txt](evidencia/L1.M8-denuncias.txt) |
| L1.M9 | Límite por persona: el 31.º del minuto → 429 AP-CU152-05 con Retry-After (30 s exactos en la prueba); 11.º adjunto → 429 | `integrationTest --tests '*CU152*'` + `webTest` | PASS · [L1.M9-limite.txt](evidencia/L1.M9-limite.txt) |
| L1.M11 | DoD completo: Gradle (`comun-archivos:test`, `test`, `webTest`, `integrationTest`, `testBarrido`) EXIT=0 con 127 pruebas del servicio y 0 fallos; verificadores Python verdes; concurrencia y caida de publicidad de punta a punta; prueba `rls` | comandos del DoD de LOTES | PASS · [L1.M11-dod-gradle.txt](evidencia/L1.M11-dod-gradle.txt) · [L1.M11-verificadores.txt](evidencia/L1.M11-verificadores.txt) |
| L1.M10 | Esquemas `conversaciones.*.json` (4) extraídos del código; compose desplegado con `ARCHIVOS_*`; límites de compose verdes; postman sin cambios | `registrar_esquemas.py extraer` · `generar_compose.py --coolify` · `verificar_limites_compose.py` | PASS para el lote (ver Desvíos: 3 derivas preexistentes de nucleo_financiero) · [L1.M10-esquemas-compose-postman.txt](evidencia/L1.M10-esquemas-compose-postman.txt) |

## Arreglos R0 (veredicto #649)

H-1…H-8 corregidos de raíz, un commit por hallazgo (`255927f06`, `4bedab9c5`, `a25876a5e`, `223ff2b3a`, `4e69c0215`, `fe1c853cd`, `9bc4c2eac`, `009985349`); gates locales en [evidencia/L1.R0.M9-gates-locales.txt](evidencia/L1.R0.M9-gates-locales.txt). CI del head: todo verde salvo OSV-Scanner (minimatch GHSA-3924-r96c-gp9w, presente en `dev`; [evidencia](evidencia/L1.R0.M9-ci-head.txt)). Pendiente: R1.

## A medias

ninguna

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| L1.M12 | EN CURSO | PR #638 abierto a `dev` (no draft) y aviso en #619. La CI no corre: el PR hereda 10 conflictos con `dev` de la base #619 (mismos archivos al mergear `dev` en `origin/claude/marketplace-ola3-plan`), ninguno del lote. Lo destraba la orquestadora mergeando `dev` en #619; despues, `git merge` de la base aca |

## Evidencia

Índice de `evidencia/` (salidas literales recortadas): `L1.M1-cu151.txt` · `L1.M2-cu152-enviar.txt` · `L1.M3-adjuntos.txt` ·
`L1.M4-reacciones.txt` · `L1.M5-carpetas.txt` · `L1.M6-bloqueo-visto.txt` · `L1.M7-borrado-retencion.txt` ·
`L1.M8-denuncias.txt` · `L1.M9-limite.txt` · `L1.M10-esquemas-compose-postman.txt` · `L1.M11-verificadores.txt` · `L1.M11-dod-gradle.txt`.

Esquema aplicado en la base del DoD:

```text
$ (cd sql && PGPASSWORD=*** psql -h 127.0.0.1 -U pasanaku -d pasanaku -v ON_ERROR_STOP=1 -q -f aplicar.sql)
EXIT=0
```

### Reporte de seguridad (regla 90.6)

| Amenaza | Control (archivo) | Test negativo | Resultado |
|---|---|---|---|
| BOLA: leer o escribir una conversación ajena cambiando el id | `AccesoPorBase.exigir/exigirBloqueando` (`aplicacion/chat/AccesoPorBase.java`) en TODA operación; 404 sin contar por qué (`web/chat/ErroresDelChatHttp.java`) | `CU151…ajenaEs404`, `CU152…ajena`, `CU154…unicidadEnLaBase`, `CU156…ajena`, `CU158…yaResuelta` (extraño) y los 404 de cada WebTest | PASS |
| BFLA: moderar sin permiso | `@Permiso("CONVERSACIONES_MODERAR")` en `web/RutasDeModeracion.java` | `CU158PermisoDeModerarWebTest`, `ModeracionWebTest.matrizNegativa` | PASS (403, el caso de uso no se invoca) |
| VENTAS o el cliente ven la bandeja del socio | `AccesoPorBase.exigirQueAtiende` (ADMIN/ATENCION activos) | `CU155…ventasNoVe`, `CU155…clienteNoVeCarpetas` | PASS (404) |
| Archivo malicioso renombrado | `CU152Adjuntos.admitido` + `TipoPorContenido` (primeros bytes) | `CU152AdjuntosTest.ejecutableRenombrado`, `AmbitoChatTest.rechaza` | PASS (422, nada guardado) |
| Mass assignment (campos no declarados, `autorId`, `clienteId`) | `additionalProperties:false` del contrato + identidad desde el token | `ConversacionesWebTest.validacion`, `MensajesWebTest.esquema` | PASS (400) |
| Doble envío / reintento | UNIQUE (autor, idCliente) + conversación `FOR UPDATE` | `CU152…reintentoIdempotente`, `CU152…concurrentes` | PASS |
| Inundación de mensajes | `LimiteDeEnvio` contado en la base | `CU152LimiteDeEnvioTest` | PASS (429 + Retry-After) |
| Fuga de contenido en logs o eventos | Logs solo con ids y estados; payloads de outbox sin texto/ubicación/nombre de archivo; detalle de denuncia fuera del evento | `CU158…dobleDenuncia` (payload sin el detalle) | PASS en lo probado; revisión de código para el resto |
| Lectura de datos sin rastro | `RastroDeLecturas` en `verAdjunto` y en `listarDenunciasDeMensajes` | `CU152…verConRastro`, `CU158…procedente` | PASS |
| RLS saltada | Autorización en la app ANTES de `Datos.comoSistema` | `AislamientoDelChatTest` (rol del servicio ve 0 filas; no reescribe el feed) | PASS |

Riesgo residual: el rol de sistema dentro de los casos de uso hace que la base no sea una segunda barrera para las
tablas del chat (L1-A8); el control real es `AccesoPorBase`. Recomendado: políticas de fila por participante (pedido a la orquestadora).

## No cubierto

- **MinIO real**: imagen bloqueada en el entorno (4 orígenes rechazados, L1-A5). Adjuntos y retención verificados SOLO contra `AlmacenDeEnsayo` (doble en tres niveles). El adaptador `AlmacenS3Adaptador` (fuera de la lista del lote) no se ejercitó con el ámbito CHAT.
- **Miembros del socio**: la bandeja y el lado SOCIO quedan verificados SOLO contra la réplica `miembro_socio_chat` sembrada por la prueba; la Ola 2 no publica todavía el evento de miembros (L1-A6). `MiembrosDelSocioPorReplica.aplicar` (upsert por `version_origen`) está escrito pero sin consumidor ni prueba dedicada.
- **Nombres visibles**: doble declarado `NombresVisiblesProvisorios` («Cliente» para todos) hasta el contrato de identidad.
- **Publicidad real**: probada contra servidor HTTP local (correcto/límite/inválido/circuito) y en punta a punta con puerto cerrado y lento; no contra el servicio publicidad 1.3.0 arrancado. Sin prueba de contrato consumer-driven (regla 98.1.4).
- **Kafka**: los eventos se verifican en el outbox (`evento_dominio`); el relevo a Kafka y el consumo (L2) no se ejercitaron.
- **VISTO por tiempo real**: CU-156 «el cliente no recibe VISTO» se verificó en la vista REST (`visto=false` recíproco); el evento VISTO es de L2 (`marcarLectura`).
- **Silencio inválido por HTTP**: es 400 por el enum del contrato; el 422 AP-CU156-02 solo por el caso de uso (L1-A9).
- **Sesión por cookie**: la llamada a publicidad reenvía el bearer; con cookie no hay bearer y falla cerrado (L1-B2).
- **Prueba visual**: no aplica (backend).

## Desvíos del plan

- L1.M10: el CA decía `registrar_esquemas.py --verificar` EXIT=0. Da EXIT=1 por **3 derivas preexistentes** de `nucleo_financiero` (la misma corrida en un worktree de la base sin L1 da el mismo resultado, pegado en la evidencia). Se corrigió el CA a «sin deriva en `conversaciones.*`»: arreglar esquemas de otro servicio está fuera del alcance del lote (regla 00 §3).
- Se agregaron pruebas no previstas en el PLAN: `PublicidadCaidaResilienciaTest` (regla 98.8 de punta a punta) y `AislamientoDelChatTest` (la prueba `rls` que el PLAN prometía en L1-A8). La primera corrida de `AislamientoDelChatTest` falló por `TEST_BUG` (suponía que el titular veía su fila; la política deniega por omisión incluso al titular): se corrigió la expectativa, no el requisito.
- DoD de Gradle: dos rojos intermedios clasificados y corregidos antes del verde final: `ArranqueTest` (PRODUCT_BUG, nombre de bean `configuracionDeClientes` repetido con plataforma → `ClientesDelChat`) y `BarridoTest` (MensajesWebTest con 335 lineas → partido en `chat/ReaccionesYBorradoWebTest`).
- `EsqueletoWebTest`: las filas «501 sin efecto» se fueron reemplazando por las pruebas de cada área; al final queda solo la matriz 401 de todas las operaciones L1.

- `blocker_gate.py` (Stop) bloquea el cierre por `H9.S1.M5 [BLOQUEADO]` de `docs/trabajo/2026-12-04-corr-b-alta/PLAN.md`, un trabajo AJENO a este lote. No se edita (regla 00 §3, lista de archivos L1 y encargo: no commitear cambios ajenos a pedido de un hook). Queda registrado aca para su dueño. Las dependencias de L1 si estan simuladas en tres niveles (PLAN §Simulacion).

## Riesgos residuales

- Sin evento de miembros de la Ola 2, en producción la réplica está vacía: **nadie del lado del socio puede atender** hasta que exista ese evento (impacto alto en el producto, no en la seguridad: falla cerrado con 404).
- `LimiteDeEnvio` cuenta en la base: dos envíos concurrentes de la misma persona en conversaciones distintas pueden pasar el tope por uno (no hay bloqueo por persona).
- El motivo de la resolución de una denuncia no se persiste (L1-B3).

## Decisiones y ambigüedades

Registradas en el [PLAN](./PLAN.md) §Ambigüedades: L1-A1 … L1-A9 y L1-B1 … L1-B3, cada una con el supuesto tomado y a quién confirmarla
(orquestadora, Pablo, Ola 2, identidad). Las que piden cambio de contrato o de esquema (L1-A2, L1-A3, L1-A9, L1-B1, L1-B3) quedan para el PR de contrato de la orquestadora.

## Ronda R1 (arreglos)

- R1-1 (CI «Contratos y clientes generados»): los 27 ejemplos de `packages/simulado/ejemplos/conversaciones/` no estaban versionados. Se regeneraron con `yarn workspace @aportaya/simulado build` y se commitearon (8da59b79f). `clientes/` no cambia (es artefacto de CI, no versionado).
- R1-3 (contrato): `conversaciones.yaml` describe ahora los dos casos de `AP-CU158-01` (mensaje propio y de un colega del mismo lado).
- **Desvío declarado R1-4 (costo, aceptado):** el tope de adjuntos por conversación se verifica antes de subir (sin candado, barato) y de nuevo bajo candado al registrar. Con subidas concurrentes por encima del tope, todas pueden llegar al almacén (hasta 10 MB cada una) y las que exceden se dan de baja después (`darDeBaja`). El tope de FILAS es exacto (`CU152LimiteConcurrenteTest`); lo no acotado es solo el tráfico transitorio hacia el almacén. Reservar el cupo antes de subir exigiría una fila PENDIENTE de reserva: cambio de modelo fuera de alcance; se anota como deuda.
- R1-2 (OSV-Scanner minimatch): rojo del mismo advisory en `dev`; lo arregla otra sesión; no se toca la guarda.
