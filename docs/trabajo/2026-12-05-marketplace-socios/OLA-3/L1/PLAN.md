# Plan — Ola 3 · Lote L1: conversaciones REST, adjuntos, moderación y retención

- Fecha: 2026-12-05 · Repo: PasanakuBackend · Rama: `claude/mkt-ola3-L1-conversaciones` (desde `origin/claude/marketplace-ola3-plan`, PR #619 sin mergear)
- Predecesor: H3.S0 de la orquestadora (contrato `conversaciones.yaml` 0.1.0, esqueleto con 501, modelo 17, R-CHT)
- Cierra: H3.S1.M1 – H3.S1.M9 de [OLA-3/PLAN.md](../PLAN.md) (no se edita ese archivo; el estado vive acá)
- Lista exacta de archivos: «archivos L1» de [LOTES-OLA-3.md](../LOTES-OLA-3.md). Nada fuera de ella.
- **Resultado observable:** un cliente con sesión inicia (o recupera) su conversación con un socio ACTIVO, envía texto,
  ubicación y adjuntos con reintento idempotente y orden por secuencia, reacciona, bloquea, silencia, apaga el visto,
  borra para sí o para todos y denuncia; un miembro ADMIN/ATENCIÓN del socio atiende desde su bandeja con carpetas;
  un moderador resuelve denuncias; todo cambio deja su `evento_conversacion` y su outbox en la misma transacción.
- **Kill-test:** dos `enviarMensaje` concurrentes en la misma conversación dejan un hueco o la misma secuencia, o un
  participante ajeno lee una conversación cambiando el `conversacionId` (esperado 404).

## Alcance
- **IN:** las rutas de `RutasDe{Conversaciones,Mensajes,Carpetas,Moderacion}` (reemplazan cada 501); casos de uso en
  `aplicacion/chat/`; dominio en `dominio/chat/`; repositorios en `infraestructura/chat/`; cliente HTTP a publicidad en
  `infraestructura/clientes/`; mapeos y errores HTTP en `web/chat/`; `TrabajoDeRetencion`; ámbito `CHAT` y tipos
  WebP/M4A/AAC/Ogg en `plataforma/comun-archivos`; `application*.yml`; variables de archivos en
  `scripts/generar_compose.py` (+ regenerados); esquemas de eventos; postman; pruebas web e integración.
- **OUT:** todo lo de L2 (boleto, WebSocket, `marcarLectura`, `listarEventosDeConversacion`, `RutasDeTiempoReal`,
  `tiempo_real/**`), puertos congelados, contrato, DDL, `build.gradle.kts`, `ConversacionesController`,
  `ArquitecturaTest`/`BarridoTest`/`ArranqueTest`, `OLA-3/PLAN.md`, `AlmacenS3Adaptador`.

## Ambigüedades y brechas registradas (supuesto tomado · a quién confirmar)
| # | Pregunta / brecha | Supuesto tomado | Confirma |
|---|---|---|---|
| L1-A1 | `OLA-3/PLAN.md` H3.S1.M3/M6/M9 cita `AP-CU151-04`, `-02`, `-06`; el contrato 0.1.0 y el CA de LOTES dicen `-03`, `-01`, `-05` | Manda el contrato (regla 00 §8) | Orquestadora (corregir su PLAN) |
| L1-A2 | `comun.registro_acceso_datos.tipo_dato` no admite un valor de chat y su RLS solo deja insertar al privilegiado o a quien se lee a sí mismo | Rastro con `tipo_dato='FICHA_PARTICIPANTE'`, `operacion='LECTURA'`, justificación con los ids; participante: consultor = afectado = quien lee; moderador privilegiado: afectado = autor del mensaje. Cambio exacto pedido: sumar `MENSAJE_CHAT` y `ADJUNTO_CHAT` al CK (modelo 09) y una política de INSERT para el participante de la conversación | Orquestadora / Pablo |
| L1-A3 | Los payloads de outbox con claves opcionales (`mensajeId?`, `publicacionOrigenId?`) no se pueden expresar con `registrar_esquemas.py` (Map.of exige todas) | La clave viaja siempre; ausente = cadena vacía `""`. Brecha: el extractor no soporta opcionales | Orquestadora |
| L1-A4 | `carpeta_chat` tiene UNIQUE (socio, nombre) aun para inactivas | Crear con el nombre de una carpeta desactivada la reactiva (409 solo si está activa) | Pablo |
| L1-A5 | MinIO real: la imagen (`quay.io`, Docker Hub, mirror) y el binario están bloqueados en este entorno (403/denied) | `AlmacenDeArchivos` contra un doble declarado en 3 niveles (regla 65); MinIO real queda **No cubierto** | Entorno / CI |
| L1-A5b | RESUELTA (2026-12-06, `docs/trabajo/2026-12-06-adjuntos-minio-real/`): `bitnamilegacy/minio:2025.5.24-debian-12-r5` (servidor MinIO empaquetado por Bitnami) baja por `mirror.gcr.io`; las imágenes oficiales siguen bloqueadas | `CU152AdjuntosMinioRealTest` contra MinIO real con Testcontainers | Quien mantenga el CI: confirmar si `quay.io` está disponible ahí |
| L1-A6 | Miembros del socio (Ola 2) y nombres (identidad) sin contrato | Réplica `miembro_socio_chat` lista (upsert por `version_origen`) + doble en perfiles local/test; nombres: doble que muestra «Cliente». La bandeja del socio queda verificada **solo contra el doble/réplica sembrada** | Ola 2 / identidad |
| L1-A7 | La Ola 2 (#620) también numera CU-150 | Resuelto por la orquestadora en R0 H-2: la Ola 3 usa CU-151…158 (la Ola 2 conserva 143…150). Este lote no renombra nada; constancia en el REPORTE | Mergeadora |
| L1-B1 | `SociosDelMarketplace.publicacionDelSocio` (puerto congelado) devuelve solo boolean: no da el titulo del producto para el mensaje SISTEMA «Consulta sobre: <titulo>» | El texto dice «Consulta sobre un producto del catalogo» y el evento guarda el `publicacionId`. Cambio pedido: que el puerto devuelva `Optional<String> tituloDeLaPublicacion` | Orquestadora |
| L1-B2 | Publicidad exige sesion PARTICIPANTE en `verPerfilDeSocio`/`verPublicacionDeAliado` | Se reenvia el bearer de la persona que inicia (cabecera `Authorization`); con sesion por cookie no hay bearer y falla cerrado (503) | Orquestadora / Pablo |
| L1-A9 | CU-156 2a pide 422 AP-CU156-02 para un silencio fuera de la lista, pero el contrato 0.1.0 tipa `silencio` como enum: por HTTP la deserializacion lo corta con 400 antes del caso de uso | El caso de uso devuelve 422 AP-CU156-02 (probado); por REST queda 400. Cambio pedido: `silencio` como string con el enum en la descripcion, o aceptar 400 en el CU | Orquestadora |
| L1-B3 | `denuncia_mensaje` no tiene columna para el motivo de la resolucion (el contrato lo exige) | Se valida (400 sin motivo) pero no se persiste. Cambio pedido: `motivo_resolucion VARCHAR(500)` en el modelo 17 | Orquestadora |
| L1-A8 | RLS «denegar por omisión» en las tablas del módulo con `usuario_id` (participante, preferencia, reacción, oculto, miembro) | Cada caso de uso autoriza por objeto en la app y recién después escribe/lee con `Datos.comoSistema` (patrón de plataforma); prueba `rls` con `SET ROLE svc_conversaciones` | Pablo |

## H1 — Backend REST del chat (lote L1)
**CA:** Dado un cliente con sesión y un socio ACTIVO, cuando usan las operaciones de CU-151, 152, 154–158, entonces
cada una responde según el contrato 0.1.0, con autorización por objeto (404 ajeno), idempotencia y su evento de outbox.
**DoD:** comandos «DoD» de L1 en LOTES-OLA-3.md con salida literal en `evidencia/` · PR a dev con CI.
**Estado:** EN CURSO (falta L1.M12: PR y CI)

### H1.S1 — Casos de uso y rutas
**CA:** cada operación L1 del contrato deja de responder 501 y cumple su CU. **DoD:** webTest + integrationTest verdes.
**Estado:** HECHO

| ID | Microtarea (≙ OLA-3) | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| L1.M1 | Iniciar/listar/ver conversación + acceso por objeto + cliente a publicidad (H3.S1.M1, CU-151) | 2.º inicio → mismo id (201/200); publicidad caída → 503 `AP-CU151-03` y 0 filas; ajeno → 404 | `./gradlew :servicios:conversaciones:integrationTest --tests '*CU151*' webTest` → verde | HECHO ([evidencia](evidencia/L1.M1-cu151.txt)) |
| L1.M2 | Enviar/listar mensajes texto y ubicación, idempotente, secuencia (H3.S1.M2, CU-152) | reintento = mismo `mensajeId`; 2 concurrentes → secuencias consecutivas | `integrationTest --tests '*CU152*'` → verde | HECHO ([evidencia](evidencia/L1.M2-cu152-enviar.txt)) |
| L1.M3 | Adjuntos: ámbito CHAT, tipo por contenido, subir/ver con URL temporal y rastro (H3.S1.M3, CU-152) | `.exe` como `.jpg` → 422 `AP-CU152-03`; audio > 5 MB → 422 | `:plataforma:comun-archivos:test` + `integrationTest --tests '*CU152*'` → verde | HECHO ([evidencia](evidencia/L1.M3-adjuntos.txt)); MinIO real: `integrationTest --tests '*CU152AdjuntosMinioReal*'` 6/6 verde ([evidencia](../../../2026-12-06-adjuntos-minio-real/evidencia/conteos-cu152.txt)); defecto 503 vs 422 corregido |
| L1.M4 | Reacciones (H3.S1.M4, CU-154) | una por persona; quitar sin reacción → 204 sin evento | `integrationTest --tests '*CU154*'` → verde | HECHO ([evidencia](evidencia/L1.M4-reacciones.txt)) |
| L1.M5 | Bandeja y carpetas del socio (H3.S1.M5, CU-155) | VENTAS → 404; cliente → 404; duplicada → 409 | `integrationTest --tests '*CU155*'` + `webTest` → verde | HECHO ([evidencia](evidencia/L1.M5-carpetas.txt); miembros solo contra replica sembrada) |
| L1.M6 | Bloqueo, silencio y visto (H3.S1.M6, CU-156) | bloqueada → enviar 409 `AP-CU152-01`; desbloquear ajeno → 409 `AP-CU156-01` | `integrationTest --tests '*CU156*'` → verde | HECHO ([evidencia](evidencia/L1.M6-bloqueo-visto.txt)) |
| L1.M7 | Borrar para mí / para todos + `TrabajoDeRetencion` (H3.S1.M7, CU-157) | 61 min → 409 `AP-CU157-01`; retención purga sin borrar la fila | `integrationTest --tests '*CU157*'` → verde | HECHO ([evidencia](evidencia/L1.M7-borrado-retencion.txt)) |
| L1.M8 | Denuncia y moderación con rastro (H3.S1.M8, CU-158) | doble denuncia → 409; procedente → RETIRADO + evento | `integrationTest --tests '*CU158*'` + `webTest` → verde | HECHO ([evidencia](evidencia/L1.M8-denuncias.txt)) |
| L1.M9 | Límite de envío por persona (H3.S1.M9, CU-152) | 31.º del minuto → 429 `AP-CU152-05` con `Retry-After` | `integrationTest --tests '*CU152*'` + `webTest` → verde | HECHO ([evidencia](evidencia/L1.M9-limite.txt)) |

### H1.S2 — Contratos generados, cableado y cierre
**CA:** esquemas de eventos, compose, postman e inventario sin deriva; DoD completo de LOTES. **DoD:** salidas en `evidencia/`.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| L1.M10 | Esquemas de eventos `conversaciones.*.json` + compose (archivos) + postman | `registrar_esquemas.py --verificar` y `verificar_limites_compose.py` EXIT=0 | comandos de LOTES (línea 6 y 7 del DoD) | HECHO ([evidencia](evidencia/L1.M10-esquemas-compose-postman.txt); `--verificar` EXIT=1 por 3 derivas PREEXISTENTES de nucleo_financiero, ninguna de conversaciones) |
| L1.M11 | DoD completo de LOTES + caída de publicidad + concurrencia + REPORTE | todos los comandos EXIT=0 o fallo clasificado | salidas literales en `evidencia/` | HECHO ([gradle](evidencia/L1.M11-dod-gradle.txt), [verificadores](evidencia/L1.M11-verificadores.txt)) |
| L1.M12 | PR a dev «MKT Ola 3 · L1: …», CI esperada, comentario final | CI sin rojos atribuibles | `gh api …/check-runs` pegado | EN CURSO (PR #638 abierto; CI sin correr por conflicto heredado de #619 con `dev`, ver REPORTE) |

### H1.S3 — Arreglos de la revisión R0 (#638, veredicto `veredictos/R0-638.md` en #649)
**CA:** Dado el veredicto R0 FAIL sobre `40cbca4b1`, cuando se aplican los arreglos, entonces cada hallazgo H-1…H-8
tiene su prueba que falla antes y pasa después, la rama mergea `dev` y la orquestadora sin conflicto y la CI del head
queda verde. **DoD:** pruebas dirigidas + `spotlessApply`/`testBarrido`/`verificar_criterios` + suite del servicio en
verde, CI del head verde, comentario `## LISTO PARA R1` en #638. **Estado:** EN CURSO

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| L1.R0.M0 | Merge de `origin/claude/marketplace-ola3-plan` y `origin/dev` (merge, no rebase); generados regenerados | 0 conflictos; `generar_ddl.py`, `catalogo_de_datos.py --escribir`, `inyectar_metadata.py`, `generar_compose.py --coolify`, `generar_gateway.py --verificar` sin diff | `git status --short` vacío tras regenerar | HECHO ([evidencia](evidencia/L1.R0.M0-merge.txt)) |
| L1.R0.M1 | H-1 (ALTA): multipart > 10 MB por HTTP real | 10 MB + 1 B por servidor real → 422 `AP-CU152-03` (antes 500 `AP-INT-01`); 10 MB exactos llegan al caso de uso | prueba `RANDOM_PORT` en `chat/` → verde; sin el handler → rojo | HECHO ([evidencia](evidencia/L1.R0.M1-multipart.txt)) |
| L1.R0.M2 | H-2 (ALTA): el tope de adjuntos/min no se evade con concurrencia; el límite de mensajes serializado por persona entre conversaciones | 25 subidas concurrentes de la misma persona → 10 aceptadas, 15 × 429 `AP-CU152-05`; 31 mensajes concurrentes en conversaciones distintas → 30 + 1 × 429 | `integrationTest --tests '*CU152*'` verde; sin el candado → rojo | HECHO ([evidencia](evidencia/L1.R0.M2-limite-concurrente.txt); desvío: sin fila de reserva, ver REPORTE) |
| L1.R0.M3 | H-3 (MEDIA): iniciar con producto respeta bloqueo y límite | bloqueada → 0 mensajes nuevos y 0 outbox; 31.º contexto del minuto → 429 | `integrationTest --tests '*CU151*'` verde; antes rojo | HECHO ([evidencia](evidencia/L1.R0.M3-contexto.txt)) |
| L1.R0.M4 | H-4 (MEDIA): solo denuncia quien recibió el mensaje (+ adaptación R1 N-1: denuncia sobre purgado) | colega del mismo lado → 422 `AP-CU158-01` y el mensaje sigue `VISIBLE`; mensaje purgado → rechazo sin denuncia | `integrationTest --tests '*CU158*'` verde; antes rojo | HECHO ([evidencia](evidencia/L1.R0.M4-denuncia-mismo-lado.txt)) |
| L1.R0.M5 | H-5 (MEDIA): matriz negativa de CU-157 | cliente ajeno y VENTAS: PARA_MI y PARA_TODOS → 404 y 0 filas en `mensaje_oculto`; mutante M9 muere | `integrationTest --tests '*CU157*'` verde; con M9 → rojo | HECHO ([evidencia](evidencia/L1.R0.M5-cu157-matriz-negativa.txt)) |
| L1.R0.M6 | H-6 (BAJA): carpeta con nombre en blanco | crear/editar con `"   "` → 400 `AP-VAL-01` (campo `nombre`) y 0 carpetas | `integrationTest --tests '*CU155*'` + `webTest` verde; antes rojo | HECHO ([evidencia](evidencia/L1.R0.M6-carpeta-en-blanco.txt); 400 y no 422: ver ambigüedad L1-A10) |
| L1.R0.M7 | H-7 (BAJA): mismo `idCliente` en dos conversaciones a la vez | 2 concurrentes → 1 ok + 1 × 422 `AP-CU152-04` (nunca `IntegrityConstraintViolationException`) | `integrationTest --tests '*CU152*'` verde; antes rojo | HECHO ([evidencia](evidencia/L1.R0.M7-idcliente-dos-conversaciones.txt)) |
| L1.R0.M8 | H-8 (BAJA): la purga lleva «sin denuncia ABIERTA» en la escritura | `purgar` de un vencido con denuncia ABIERTA → `false` sin excepción; `correr()` no aborta | `integrationTest --tests '*CU157*'` verde; antes rojo | HECHO ([evidencia](evidencia/L1.R0.M8-purga-precondicion.txt)) |
| L1.R0.M9 | Gates locales + CI del head + comentario `## LISTO PARA R1` | `spotlessApply` sin diff, `testBarrido`, `verificar_criterios`, suite del servicio, CI verde | salidas en `evidencia/L1.R0-*.txt`; `gh api …/check-runs` | TODO |

## Simulación de dependencias (regla 65) — tres niveles por contrato
| Dependencia | Doble | Correcto | Límite | Inválido |
|---|---|---|---|---|
| publicidad 1.3.0 (`SociosDelMarketplace`) | servidor HTTP local en la prueba del adaptador + doble en memoria en las de CU | socio ACTIVO con nombre y logo; producto del socio | producto de otro socio; logo nulo; lento > timeout | 404; 500; cuerpo ilegible; caído → `DependenciaNoDisponible` |
| miembros del socio (Ola 2) | réplica `miembro_socio_chat` sembrada + `MiembrosDelSocioDeEnsayo` | ADMIN/ATENCION atienden | VENTAS no atiende; inactivo; versión vieja no pisa | no miembro → vacío |
| nombres (identidad) | `NombresVisiblesDeEnsayo` | nombre configurado | desconocido → «Cliente» | id nulo → «Cliente» |
| MinIO (`AlmacenDeArchivos`) | `AlmacenDeEnsayo` (pruebas) | guarda y da URL | imagen de 10 MB exactos; audio de 5 MB exactos | almacén caído → 503 `AP-CU152-07` |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| MinIO real inalcanzable en el entorno | adjuntos sin prueba contra almacén real | doble 3 niveles + No cubierto declarado |
| L2 en paralelo consume `EnvioDeMensajes`/`AccesoAConversaciones` | contrato congelado | se implementan sin cambiar la firma |
| Conflictos con la Ola 2 en compose | merge | regenerar con el script, nunca a mano |

## Bitácora de relevos
- 2026-12-05 (relevo 2, tras el corte de 14:36 UTC): la rama solo tenia este PLAN; no habia codigo empujado. Se
  rehace todo desde L1.M1. Commit + push tras cada microtarea.
- 2026-12-05 07:23 UTC: la sesión anterior se cortó por límite de uso; solo había empujado este PLAN (59e799193).
  Se retoma en la misma rama: `git merge origin/claude/marketplace-ola3-plan` (R0: CU renumerados a 151…158, kyc,
  invariantes nuevas de retención y carpeta). Este PLAN se reescribió con la numeración nueva. Commit + push tras
  cada microtarea.
