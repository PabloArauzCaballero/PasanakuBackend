# Plan — Ola 3 del marketplace: chat cliente ↔ socio (servicio `conversaciones`)

- Fecha: 2026-12-05 · Repo: PasanakuBackend · Rama: `claude/marketplace-ola3-plan` (desde `origin/claude/marketplace-ola1-plan`, PR #613 sin mergear)
- Predecesor: Ola 1 (PR #613, contrato `publicidad` 1.3.0). En paralelo: Ola 2 (carpeta `OLA-2/`, no se toca) y el lote F de Kong (PR #596, servicio `kyc` = módulo 16).
- Insumos: [../DECISIONES.md](../DECISIONES.md) (D2, D9, D10, D14, D16, A3, A4) · [../INVENTARIO.md](../INVENTARIO.md) (B15–B17) · [../PLAN.md](../PLAN.md) §H3 (no se edita)
- **Resultado observable:** un cliente abre la tienda o un producto, toca «Escribir al socio» y conversa en tiempo real
  (texto, fotos, instantáneas, audios, ubicación en mapa, reacciones); el socio (ADMIN o ATENCIÓN) atiende desde su
  portal con carpetas; ambos bloquean, silencian y apagan el «visto»; los mensajes llegan una sola vez y en orden aunque
  se corte la red, y con la app cerrada llega un push.
- **Kill-test:** con la app en modo avión se envía un mensaje, se recupera la red y el socio lo ve **dos veces** o
  **fuera de orden**; o un participante cambia el `conversacionId` en la URL y lee una conversación ajena (404 esperado).

## Reservas de numeración (para no chocar con sesiones paralelas)
| Qué | Reserva de la Ola 3 | Por qué |
|---|---|---|
| Módulo del modelo | **17** (`17_conversaciones`) | el 16 lo toma `kyc` (PR #596 abierto) |
| Casos de uso | **CU-151 … CU-159** (se usan 151–158) | la Ola 2 toma desde CU-143 |
| ADR | **ADR-070** (servicio) y **ADR-071** (protocolo) | la Ola 2 y Kong toman desde ADR-065 |
| Restricciones | **R-CHT-01 … R-CHT-05** | prefijo nuevo |

## Alcance
- **IN (esta orquestadora):** ADR-070 y ADR-071; CU-151…158 con gherkin; modelo `docs/entidades/17_conversaciones.{puml,md}` y DDL
  regenerado; restricciones R-CHT en la base; contrato `openapi/conversaciones.yaml` 0.1.0 + protocolo de tiempo real
  (`docs/Arquitectura/Protocolos/Tiempo real de conversaciones.md`, equivalente AsyncAPI: el repo no usa AsyncAPI);
  esqueleto `servicios/conversaciones` que compila y arranca con 501 transitorios; cableado generado (Kong, compose,
  catálogos, postman, simulado); `LOTES-OLA-3.md` con 4 lotes disjuntos; evidencia y reporte.
- **IN (ejecutoras, por lotes):** REST + adjuntos + moderación + retención (L1); WebSocket, reanudación, fan-out y push
  (L2); app Flutter (L3); bandeja del portal del socio (L4).
- **OUT:** chat entre clientes (D2); IA o proveedor externo para moderar (D3, regla 90.2.4); videollamadas, video y
  documentos PDF en el chat (no pedidos); pantalla de moderación en el backoffice (queda PENDIENTE declarado, no entra
  en el tope de 4 lotes); el proyecto Firebase/APNs real (A4, lo da Pablo); archivos de `LOTES-OLA-1.md`, de `OLA-2/` y
  el `PLAN.md`/`DECISIONES.md` compartidos.

## Ambigüedades registradas (supuesto tomado · a quién confirmar)
| # | Pregunta | Supuesto | Confirma |
|---|---|---|---|
| C1 | ¿Qué roles del socio atienden chats? | ADMIN y ATENCIÓN (D14); VENTAS no ve chats. Mientras la Ola 2 no publique el contrato de miembros, puerto `MiembrosDelSocio` contra un **doble declarado en 3 niveles** (regla 65) | Pablo / orquestadora Ola 2 |
| C2 | ¿Las carpetas son del socio o de cada usuario del socio? | Del **socio** (bandeja compartida del equipo); una conversación está en 0 o 1 carpeta | Pablo |
| C3 | «Apagar el visto» (A3) ¿es recíproco? | Sí, como en las mensajerías conocidas: quien lo apaga no emite ni recibe «visto»; «entregado» siempre viaja | Pablo |
| C4 | ¿El push lleva el texto del mensaje? | **No.** El payload pasa por Google/Apple (regla 90.2.4): «Tenés un mensaje nuevo» + ruta; el contenido se lee en la app | Pablo / legal |
| C5 | Retención 2 años y borrar para todos 1 h (D16) | Parámetros de configuración (`aportaya.conversaciones.retencion-dias: 730`, `ventana-borrado-para-todos: PT1H`), no constantes ni CHECK; «borrar para todos» oculta a ambos pero conserva el contenido para disputas hasta la retención | Legal |
| C6 | ¿Quién modera las denuncias? | Operador con permiso nuevo `CONVERSACIONES_MODERAR`; ve **solo** el mensaje denunciado y su contexto inmediato, y la lectura queda en `registro_acceso_datos` | Pablo / cumplimiento |
| C7 | Nombre visible del cliente para el socio | Nombre de pila + inicial del apellido (como CU-141). Lo resuelve identidad; hasta tener contrato, puerto `NombresVisibles` contra un doble | Pablo / orquestadora identidad |
| C8 | Límite de envío | 30 mensajes/min y 10 adjuntos/min por persona (configurables) + `rate-limiting` de Kong en el prefijo | Pablo |
| C9 | Tipos y tamaños de adjunto | Imagen/instantánea JPEG, PNG, WebP ≤ 10 MB; audio AAC/M4A u Ogg/Opus ≤ 5 MB y ≤ 5 min | Pablo |
| C10 | Mapa | Teselas de OpenStreetMap con atribución y respetando su política de uso; «Abrir en…» con `geo:`/Apple Maps/Google Maps; la ubicación se guarda con 5 decimales (~1 m) solo en el mensaje | Pablo |

## H3 — Ola 3: chat tipo Messenger
**CA:** Dado un cliente con sesión y un socio ACTIVO, cuando conversan desde la app y el portal, entonces los mensajes de
los seis tipos llegan en tiempo real, una vez y en orden tras reconexión; el socio usa carpetas; ambos bloquean,
silencian, apagan el visto, borran y denuncian; con la app cerrada llega un push.
**DoD:** CI verde · revisión PASS por PR · prueba de caída del servicio y de Kafka (regla 98.8) · latencia p95 medida ·
capturas 3 viewports × 2 temas · E2E contra TEST.
**Estado:** EN CURSO — S0, S3 y S4 HECHO; S1 A MEDIAS (M3); S2 en PR #642 abierto; S5 pendiente.

### H3.S0 — Orquestadora: contrato primero
**CA:** Dado este plan, cuando la orquestadora termina, entonces existen ADR-070/071, CU-151…158, el modelo 17 con DDL sin
deriva aplicado en PostgreSQL 16 real, el contrato 0.1.0, el esqueleto que compila y arranca con 501, el cableado
generado sin diff, y `LOTES-OLA-3.md` con lotes disjuntos.
**DoD:** comandos de cada microtarea con salida literal en `evidencia/` · CI del PR sin rojos reales.
**Estado:** HECHO — M1–M9 HECHO

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H3.S0.M1 | ADR-070 «Servicio conversaciones» (justificación 98.7) y ADR-071 «Protocolo de tiempo real», indexados | 6 secciones, índice al día | `python3 -I scripts/verificar_boveda.py` → 0 fallas | HECHO — `evidencia/h3-verificar-boveda.txt` (0 fallas) |
| H3.S0.M2 | CU-151…158 con flujos, errores `AP-CU15x-nn` y gherkin; índice `_CasosDeUso.md` | verificador de bóveda sin fallas | `python3 -I scripts/verificar_boveda.py` → 0 fallas | HECHO — `evidencia/h3-verificar-boveda.txt` (0 fallas, 129 CU) |
| H3.S0.M3 | Modelo `17_conversaciones.puml/.md` + `modelo.py` (MODULOS, FOCO, ESQUEMA, PREFIJOS) + R-CHT en `Restricciones.md` | DDL generado, sin pendientes | `python3 scripts/generar_ddl.py` → «Sin pendientes»; 2.ª corrida sin diff | HECHO — `evidencia/h3-deriva.txt` (2.ª corrida sin diff, «Sin pendientes») |
| H3.S0.M4 | Aplicar el esquema en PostgreSQL 16 real y probar las R-CHT | aplicar EXIT=0; invariantes PASS | `psql -f aplicar.sql` EXIT=0 · `evidencia/h3-invariantes.sql` | HECHO — `evidencia/h3-esquema-aplicar.txt` (EXIT=0) · `evidencia/h3-invariantes-resultado.txt` (44 PASS / 0 FAIL) |
| H3.S0.M5 | Contrato `conversaciones.yaml` 0.1.0 + protocolo de tiempo real | lint OK, clientes generados | `./gradlew :servicios:conversaciones:generarClientes` EXIT=0 | HECHO — contrato 0.1.0 + `protocolo/tiempo-real-v1.md`; interfaz generada en `compileJava` (`evidencia/h3-esqueleto-gradle.txt`) |
| H3.S0.M6 | Esqueleto `servicios/conversaciones` (nuevo_servicio.py + rutas 501 + SeguridadWebTest) | compila y arranca; cada operación responde 501 con sesión y 401 sin ella | `compileJava` EXIT=0 · `test webTest` verdes · arranque con `/actuator/health` UP | HECHO — `evidencia/h3-esqueleto-gradle.txt` (54 webTest + 5 arquitectura + 2 barrido) · `evidencia/h3-esqueleto-arranque.txt` (ArranqueTest 2/2, sondas 200 UP) |
| H3.S0.M7 | Cableado generado: Kong, compose, catálogos, postman, simulado, metadata, carriles | generadores `--verificar` sin diff | salidas de `generar_gateway.py --verificar`, `verificar_limites_compose.py`, `verificar_carriles.py` | HECHO — `evidencia/h3-cableado-kong-compose.txt` · `evidencia/h3-cableado-catalogos.txt` · `evidencia/h3-gates-ci-locales.txt` |
| H3.S0.M8 | `LOTES-OLA-3.md`: L1–L4 con archivos exactos, CA, DoD y prompt | 0 archivos repetidos entre lotes | script de disjunción → `repetidos: {}` | HECHO — `evidencia/h3-s0-m8-disjuncion.txt` (0 repetidos, 0 cruces con la Ola 1) |
| H3.S0.M9 | PR a dev con CI esperada y comentario final | CI sin rojos atribuibles | `gh api …/check-runs` pegado | HECHO — PR #619 MERGEABLE; CI del head R0 sin rojos atribuibles (`evidencia/r0-arreglos-ci.txt`) |

### H3.S6 — Arreglos R0 (veredicto FAIL sobre el head `3fd76d94c`)
Insumo: `origin/claude/mkt-rev-619:docs/trabajo/2026-12-05-marketplace-socios/veredictos/R0-619.md`.
Decisiones de la coordinadora (2026-12-05): H-2 → la Ola 2 conserva CU-143…CU-150; la Ola 3 se renumera **en bloque**
CU-150…157 → **CU-151…158** (+1 en archivos, índice, `AP-CU15x-nn`, gherkin, contrato, ADR, PLAN, LOTES y generados).
H-1 → `git merge origin/dev` (sin rebase) y conflictos de generados resueltos **regenerando**. H-9 → ADR-070/071 en
`propuesta`.
**CA:** Dado el veredicto R0, cuando se aplican los arreglos, entonces cada hallazgo H-1…H-9 tiene su commit y su evidencia,
el PR #619 es MERGEABLE y la CI de GitHub sobre el head nuevo termina sin rojos atribuibles.
**DoD:** `verificar_boveda` EXIT 0 · `generar_ddl` sin diff · invariantes R-CHT (H-5/H-6/H-8) en tres niveles con mutantes
muertos · `:servicios:conversaciones:test webTest integrationTest` verdes · `verificar_criterios`/`verificar_narrativas`
verdes · `mergeable_state` ≠ `dirty` · check-runs del head pegados · evidencia en `evidencia/r0-arreglos-*.txt`.
**Estado:** HECHO — M1–M10 HECHO (pendiente revisión R1)

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H3.S6.M1 | H-1: merge de `origin/dev`; generados regenerados con sus generadores; `PREFIJOS` = 17 en las pruebas de contrato | merge sin marcadores; generadores sin diff; pruebas de contrato verdes | `git diff --check` · `generar_ddl.py`/`generar_gateway.py --verificar`/`generar_compose.py --coolify` sin diff · `:plataforma:comun-pruebas:contractTest` | HECHO — `evidencia/r0-arreglos-h1-merge.txt` (28 conflictos resueltos; generadores EXIT=0 sin diff) · contractTest 22/22 en `evidencia/r0-arreglos-regresion.txt` |
| H3.S6.M2 | H-2: renumeración CU-150…157 → CU-151…158 y `AP-CU15x-nn` → +1 | 0 referencias a CU-150/`AP-CU150` en la rama; numeración de la Ola 2 intacta | `git grep -n "CU-150\|AP-CU150"` → sólo el texto de este bloque H3.S6 · `verificar_boveda.py` EXIT 0 | HECHO — `evidencia/r0-arreglos-h2-renumeracion.txt` (0 refs a CU-150 fuera de la decisión; verificar_boveda/criterios/narrativas EXIT=0) |
| H3.S6.M3 | H-3: quitar `--verificar` y `errores-reglas.properties` de la raíz | 0 archivos | `git ls-files \| grep -c "^--\|^errores-reglas"` → 0 | HECHO — `evidencia/r0-arreglos-h3-h4-h9.txt` (`grep -c` → 0) |
| H3.S6.M4 | H-4: códigos de error de ADR-071 y PLAN alineados al contrato | 4 reemplazos (con la numeración nueva) | `git grep -n "AP-CU152-0"` en ADR-071 y PLAN coincide con `conversaciones.yaml` | HECHO — `evidencia/r0-arreglos-h3-h4-h9.txt` (ADR-071 y PLAN = contrato) |
| H3.S6.M5 | H-5: purga sólo con `retener_hasta` vencido y sin denuncia ABIERTA; `CHECK (retener_hasta > enviado_en)` | purga 1 s antes → rechazo; en el instante exacto → acepta; con denuncia abierta → rechazo | `psql -f evidencia/h3-invariantes.sql` 0 FAIL + mutante muerto | HECHO — `evidencia/r0-arreglos-h5-h6-h8-invariantes.txt` (72 PASS / 0 FAIL; M12–M14 muertos) |
| H3.S6.M6 | H-6: carpeta de una conversación sólo del mismo socio (FK compuesta en el modelo) | `UPDATE` a carpeta de otro socio → rechazo | `psql -f evidencia/h3-invariantes.sql` 0 FAIL + mutante muerto | HECHO — `evidencia/r0-arreglos-h5-h6-h8-invariantes.txt` (trigger R-CHT-06; M15–M16 muertos) |
| H3.S6.M7 | H-7: autorización por conversación en cada marco C→S y cada evento S→C; `AP-RT-02` cubre `escribiendo`; caso en H3.S2.M2 | texto en ADR-071 §2/§6 y protocolo | `git grep -n "escribiendo" ` en ADR-071 y `tiempo-real-v1.md` · `verificar_boveda.py` EXIT 0 | HECHO — `evidencia/r0-arreglos-h7-autorizacion-marcos.txt` (verificar_boveda/seguridad EXIT=0; runtime lo cierra L2) |
| H3.S6.M8 | H-8: boleto de tiempo real de un uso y vigencia ≤ 5 min en la base | re-armar → rechazo; vence 365 d o vencido al emitir → rechazo; 5 min exactos → acepta | `psql -f evidencia/h3-invariantes.sql` 0 FAIL + mutante muerto | HECHO — `evidencia/r0-arreglos-h5-h6-h8-invariantes.txt` (R-CHT-07; M17–M18 muertos) |
| H3.S6.M9 | H-9: ADR-070/071 `estado: propuesta` | encabezado = cuerpo | `git grep -n "^estado:" ADR-070/071` → propuesta · `verificar_boveda.py` EXIT 0 | HECHO — `evidencia/r0-arreglos-h3-h4-h9.txt` (propuesta → OK; mutante «borrador» → FALLA) |
| H3.S6.M10 | Regresión del servicio, verificadores y CI del head nuevo; aviso a L1–L4 y comentario «LISTO PARA R1» | todo verde | `:servicios:conversaciones:test webTest integrationTest` · `verificar_criterios.py` · `verificar_narrativas.py` · check-runs | HECHO — local verde (`evidencia/r0-arreglos-regresion.txt`); CI de `3d9511d4e`: 14 success / 5 skipped / 0 rojos tras re-ejecutar un intermitente preexistente no atribuible (`evidencia/r0-arreglos-ci.txt`); comentario LISTO PARA R1 en #619 |

### H3.S7 — Arreglos R1 (veredicto FAIL sobre el head `03e2c98cc`)
Insumo: `origin/claude/mkt-rev-619:docs/trabajo/2026-12-05-marketplace-socios/veredictos/R1-619.md`. Antes: `git merge
origin/dev` (#613 y #609 ya en `dev`; merge, sin rebase), generados regenerados con su generador.
**CA:** Dado el veredicto R1, cuando se aplican los arreglos, entonces N-1 (bloqueante) queda cerrado con su prueba de dos
conexiones y su mutante muerto, N-2…N-4 quedan arreglados, y la CI del head nuevo termina sin rojos atribuibles.
**DoD:** `evidencia/r1-n1-carrera-purga-denuncia.sh` PASS y `MUTANTE=1` FAIL · `h3-invariantes.sql` 0 FAIL ·
`generar_ddl` sin diff · `verificar_boveda` EXIT 0 · `:servicios:conversaciones:test webTest integrationTest` verdes ·
check-runs del head pegados · evidencia en `evidencia/r1-arreglos-*.txt`.
**Estado:** HECHO — M0–M5 HECHO (pendiente revisión R2)

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H3.S7.M0 | Merge de `origin/dev` (#613, #609) con generados regenerados | sin marcadores; `git status` limpio; `verificar_boveda` OK | `generar_ddl`·`inyectar_metadata`·`catalogo_de_datos --escribir` EXIT 0 · `verificar_boveda.py` TODO OK | HECHO — commit `051cdcbc1`, `evidencia/r1-arreglos-merge.txt` |
| H3.S7.M1 | N-1: la denuncia toma `FOR UPDATE` sobre el mensaje (`tg_denuncia_mensaje_bloquea_purga`) y se serializa con la purga | dos conexiones, ambos órdenes: nunca `purgado=true` con denuncia ABIERTA; sin el trigger, FAIL | `bash evidencia/r1-n1-carrera-purga-denuncia.sh` EXIT 0 · `MUTANTE=1 …` EXIT 1 · `h3-invariantes.sql` 0 FAIL | HECHO — `evidencia/r1-arreglos-n1-carrera.txt` (2 órdenes PASS; mutante FAIL en los dos; invariantes 74 PASS / 0 FAIL). Supuesto R1-A1 (denuncia sobre mensaje purgado se rechaza) a confirmar con Pablo |
| H3.S7.M2 | N-2: el boleto no se consume vencido ni se emite en el futuro | consumo tras `vence_en` → rechazo; `emitido_en` +1 día → rechazo; `emitido_en = now()` → acepta | `psql -f evidencia/h3-invariantes.sql` 0 FAIL + mutante muerto | HECHO — `evidencia/r1-arreglos-n2-boleto.txt` (81 PASS / 0 FAIL; M19, M20 y M21 muertos con `r1-mutantes.py`) |
| H3.S7.M3 | N-3: evidencia literal restaurada (`h3-cableado-catalogos.txt`, `h3-gates-ci-locales.txt`) | las líneas coinciden con `3fd76d94c` | `diff <(git show 3fd76d94c:<ruta>) <ruta>` → solo la nota | HECHO — `evidencia/r1-arreglos-n3-evidencia-literal.txt` (los dos archivos IDENTICOS a 3fd76d94c salvo la nota de la línea 1) |
| H3.S7.M4 | N-4: multipart 10 MB / 11 MB en el lote L1 y en el DoD de H3.S1.M3 | `grep multipart` en LOTES y PLAN ≥ 1 | `grep -n "max-file-size" LOTES-OLA-3.md PLAN.md` | HECHO — `evidencia/r1-arreglos-n4-multipart.txt` (texto en LOTES L1 y DoD de H3.S1.M3; `application.yml` es de L1, se le avisa en #638) |
| H3.S7.M5 | Regresión del servicio, gates y CI del head nuevo; comentario «LISTO PARA R2» | todo verde | `:servicios:conversaciones:test webTest integrationTest` · `verificar_*` · check-runs | HECHO — local `evidencia/r1-arreglos-regresion.txt` (5/5 · 60/60 · 2/2 · contractTest 22/22 · humo 0 FALLA en base nueva); CI de `0e8f38a1a`: 14 success / 5 skipped / 0 rojos (`evidencia/r1-arreglos-ci.txt`); comentario LISTO PARA R2 en #619 |

### H3.S8 — Arreglos R2 (veredicto FAIL sobre el head `a88524248`)
**CA:** Dado una denuncia de mensaje, cuando alguien intenta reabrirla, moverla a otro mensaje o cambiar denunciante o motivo por `UPDATE`, entonces la base lo rechaza y nunca hay `purgado=true` con una denuncia ABIERTA.
**DoD:** `h3-invariantes.sql` 0 FAIL · mutantes M21–M24 muertos · carrera de dos conexiones PASS · generados sin deriva.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H3.S8.M1 | R2 H-1: `tg_denuncia_mensaje_bloquea_purga` pasa a `BEFORE INSERT OR UPDATE`; el UPDATE no cambia mensaje, denunciante ni motivo y el estado solo pasa de ABIERTA a PROCEDENTE/IMPROCEDENTE (fuente `docs/Restricciones.md`, regenerado con `generar_ddl`) | reabrir, mover, cambiar denunciante y cambiar motivo → rechazo; editar detalle y resolver → acepta | `psql -f evidencia/h3-invariantes.sql` 0 FAIL (88 PASS) · `python3 -I evidencia/r1-mutantes.py …` M21–M24 MUERTOS · `bash evidencia/r1-n1-carrera-purga-denuncia.sh` EXIT 0 | HECHO — `evidencia/r2-arreglos-h1-denuncia-update.txt` |
| H3.S8.M2 | R2 H-2 (BAJA): deuda registrada, `modelo.py` 763→776, `inyectar_metadata.py` 355→361, `nuevo_servicio.py` 564→565 líneas (ya pasaban de 300 en dev; son altas de registro del servicio) | la deuda figura en REPORTE «Riesgos residuales» | `grep -n "R2 H-2" REPORTE.md` ≥ 1 | HECHO |

### H3.S1 — Conversaciones REST, adjuntos, moderación y retención (lote L1)
**CA:** las operaciones REST de CU-151, 152, 154, 155, 156, 157 y 158 implementadas con autorización por objeto, idempotencia y adjuntos validados.
**DoD:** webTest con matriz negativa + integrationTest en PostgreSQL real + MinIO real en integración. **Estado:** A MEDIAS — M1, M2, M4–M9 HECHO (PR #638); M3 A MEDIAS: MinIO solo contra doble

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Iniciar conversación idempotente por (cliente, socio) con contexto de producto (CU-151) | 2.º inicio devuelve la misma; socio inexistente → 404 | integrationTest | HECHO — PR #638, `L1/evidencia/L1.M1-cu151.txt` |
| H3.S1.M2 | Enviar mensaje texto/ubicación con `idCliente` idempotente y secuencia por conversación (CU-152) | reintento = mismo `mensajeId`; 2 envíos concurrentes → secuencias 1 y 2 | integrationTest de concurrencia | HECHO — PR #638, `L1/evidencia/L1.M2-cu152-enviar.txt` (+ `L1/evidencia/L1.R0.M2-limite-concurrente.txt`) |
| H3.S1.M3 | Adjuntos en MinIO: tipo real, tamaño, SHA-256, URL temporal (CU-152); `spring.servlet.multipart.max-file-size: 10MB` y `max-request-size: 11MB` (R1 N-4) | `.exe` renombrado a `.jpg` → 422 `AP-CU152-03`; imagen de 10 MB llega a la validación y se acepta; 10 MB + 1 B → 422 `AP-CU152-03` (no 413/500) | integrationTest con MinIO (Testcontainers) con los tres tamaños | HECHO — PR #690 (mergeado en dev, 37a719563, revisión R2 PASS sobre 0ed01feb7): MinIO real con Testcontainers, los tres tamaños, `integrationTest` de conversaciones 132 / 0 fallos y la clase de MinIO en verde 5 veces seguidas; plan y reporte en `docs/trabajo/2026-12-06-adjuntos-minio-real/` (8 / 8), evidencia `evidencia/conteos-cu152.txt`, `evidencia/cinco-corridas-minio.txt` |
| H3.S1.M4 | Reacciones (CU-154) | una por persona y mensaje; cambiar reemplaza | webTest + integrationTest | HECHO — PR #638, `L1/evidencia/L1.M4-reacciones.txt` |
| H3.S1.M5 | Carpetas del socio (CU-155) | cliente → 403/404; VENTAS → 404 | webTest matriz | HECHO — PR #638, `L1/evidencia/L1.M5-carpetas.txt` (miembros del socio contra réplica sembrada, doble de la Ola 2) |
| H3.S1.M6 | Bloquear, silenciar y visto por conversación y global (CU-156) | bloqueada → enviar 409 `AP-CU152-01` | integrationTest | HECHO — PR #638, `L1/evidencia/L1.M6-bloqueo-visto.txt` |
| H3.S1.M7 | Borrar para mí / para todos ≤ 1 h; trabajo de retención 2 años (CU-157) | a los 61 min → 409 `AP-CU157-01` | integrationTest con reloj fijo | HECHO — PR #638, `L1/evidencia/L1.M7-borrado-retencion.txt` |
| H3.S1.M8 | Denuncia y moderación con rastro de lectura (CU-158) | doble denuncia → 409; operador sin permiso → 403 | webTest + integrationTest | HECHO — PR #638, `L1/evidencia/L1.M8-denuncias.txt` |
| H3.S1.M9 | Rate limit de envío | el mensaje 31 del minuto → 429 `AP-CU152-05` | webTest | HECHO — PR #638, `L1/evidencia/L1.M9-limite.txt` |

### H3.S2 — Tiempo real, reanudación y push (lote L2)
**CA:** WebSocket por Kong autenticado con boleto de un uso; eventos ordenados por versión; reanudación sin pérdida ni duplicado; fan-out entre réplicas; push por notificaciones contra doble (A4).
**DoD:** integrationTest del socket + prueba de 2 réplicas + caída de Kafka + latencia p95. **Estado:** HECHO — PR #642 (L2), M1–M7 con evidencia en `L2/evidencia/`; push contra doble declarado

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H3.S2.M1 | Boleto de tiempo real (hash, un uso, 60 s) | boleto reusado → cierre 4401 | integrationTest | HECHO — PR #642, `L2/evidencia/H3.S2.M1.txt` |
| H3.S2.M2 | Handler WebSocket (`aportaya.chat.v1`): autenticar, enviar, ack, ping, límites | frame inválido → `error` sin cerrar; > 64 KB → cierre 1009; `escribiendo`/`enviar`/`leido` en conversación ajena → `error AP-RT-02`; miembro desactivado → 0 eventos tras el cambio de réplica (cierre 4403 si no le queda ninguna) | integrationTest con cliente WS real | HECHO — PR #642, `L2/evidencia/H3.S2.M2.txt` |
| H3.S2.M3 | Reanudación por versión de conversación (CU-153) | cortar a mitad y reanudar → 0 perdidos, 0 duplicados | integrationTest | HECHO — PR #642, `L2/evidencia/H3.S2.M3.txt` |
| H3.S2.M4 | Fan-out entre réplicas por Kafka (`aportaya.conversaciones.evento_publicado`) | mensaje en réplica A llega a socket en réplica B | prueba con 2 instancias | HECHO — PR #642, `L2/evidencia/H3.S2.M4.txt` |
| H3.S2.M5 | Entregado/visto con preferencia selectiva (A3) | visto apagado → el otro lado no recibe `visto` | integrationTest | HECHO — PR #642, `L2/evidencia/H3.S2.M5.txt` |
| H3.S2.M6 | Ruta WebSocket en Kong (sin `jwt` de borde, autenticación en el servicio) | upgrade 101 por Kong; sin boleto → 4401 | `generar_gateway.py --verificar` + humo contra Kong | HECHO — PR #642, `L2/evidencia/H3.S2.M6.txt` |
| H3.S2.M7 | Push en notificaciones: consumidor + puerto `ProveedorDePush` (FCM/APNs) con doble 3 niveles | silenciada → sin push; token inválido → se marca, no reintenta infinito | test de notificaciones | HECHO — PR #642, `L2/evidencia/H3.S2.M7.txt` (contra el doble declarado de `ProveedorDePush`, no contra FCM/APNs reales; la entrega real queda en H3.S5.M1) |

### H3.S3 — App Flutter (lote L3)
**CA:** lista de chats, conversación, adjuntos (galería, cámara), audio, mapa OSM, reacciones, bloquear/silenciar/visto, borrar, denunciar; 4 estados; claro/oscuro; reduce motion.
**DoD:** `flutter test` + goldens Linux + capturas 3×2 inspeccionadas. **Estado:** HECHO — M1–M6 HECHO (PR #640; contra dobles, push real pendiente de A4)

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H3.S3.M1 | Puerto y cliente de conversaciones (REST generado + socket con reanudación) | reconexión con backoff y dedupe por (conversación, versión) | unit tests con doble 3 niveles | HECHO — PR #640, `L3/evidencia/l3-s1-m6-api.txt` · `L3/evidencia/l3-s1-m4-automata.txt` · `L3/evidencia/l3-s1-m5-canal.txt` (contra doble 3 niveles) |
| H3.S3.M2 | Lista de chats y entrada «Escribir al socio» desde tienda/producto | 4 estados | widget tests | HECHO — PR #640, `L3/evidencia/l3-s2-m2-lista.txt` · `L3/evidencia/l3-s2-m3-boton.txt` |
| H3.S3.M3 | Conversación: burbujas, estados enviado/entregado/visto, reacciones, borrar | sin solo-color; ≥ 48 dp | widget + golden | HECHO — PR #640, `L3/evidencia/l3-s3-m1-burbuja.txt` · `L3/evidencia/l3-s3-m2-reacciones.txt` · `L3/evidencia/l3-s7-m1-goldens.txt` |
| H3.S3.M4 | Adjuntos: galería, cámara (instantánea), audio (grabar/escuchar) | permiso denegado → explica y ofrece Ajustes | widget tests | HECHO — PR #640, `L3/evidencia/l3-s4-m4-adjuntos.txt` · `L3/evidencia/l3-s4-m3-grabacion.txt` · `L3/evidencia/l3-s4-m2-reproductor.txt` |
| H3.S3.M5 | Ubicación: mapa OSM, punto GPS o elegido, texto, abrir en Maps | sin permiso → elegir en mapa | widget tests | HECHO — PR #640, `L3/evidencia/l3-s5-m3-mapa.txt` · `L3/evidencia/l3-s5-m2-ubicacion.txt` |
| H3.S3.M6 | Preferencias: bloquear, silenciar, visto (conversación y global), denunciar | estados reflejan el servidor | widget tests | HECHO — PR #640, `L3/evidencia/l3-s6-m1-preferencias.txt` · `L3/evidencia/l3-s6-m2-denuncia.txt` |

### H3.S4 — Portal del socio: bandeja con carpetas (lote L4)
**CA:** bandeja del socio con carpetas, conversación y tiempo real en `apps/portal-socios` (o carpeta propia si la Ola 2 no publicó el esqueleto).
**DoD:** `ng test` + build + capturas 3×2 inspeccionadas + axe. **Estado:** HECHO — M1–M3 HECHO (PR #633; contra el doble de L1/L2)

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H3.S4.M1 | Servicio de datos y socket del portal (boleto, reanudación) | dedupe por versión | unit tests | HECHO — PR #633, `L4/evidencia/h3-s4-m1-dominio.txt` (contra el doble) |
| H3.S4.M2 | Bandeja con carpetas (crear, renombrar, mover, filtrar) | VENTAS no ve la bandeja | component tests | HECHO — PR #633, `L4/evidencia/h3-s4-m2-bandeja.txt` |
| H3.S4.M3 | Conversación del socio (texto, adjuntos, ubicación, reacciones, bloquear, silenciar, visto) | 4 estados, a11y | component tests + capturas | HECHO — PR #633, `L4/evidencia/h3-s4-m3-conversacion.txt` · `L4/evidencia/h3-s4-m4-a11y.txt` · `L4/evidencia/h3-s4-m5-capturas.txt` |

### H3.S5 — Integración y despliegue (mergeadora/despachadora, fuera de los lotes)
| ID | Microtarea | Estado |
|---|---|---|
| H3.S5.M1 | Despliegue en TEST, push real con el proyecto Firebase de Pablo (A4) | BLOQUEADO — `DECISION_REQUIRED`: el proyecto Firebase de Pablo ya existe (`pasanaku-4ca43`), la app tiene Firebase en el PR #685 y el alta del token del dispositivo se está haciendo; la cuenta de servicio de Firebase ya está cargada en Coolify (FCM, 2026-12-06) y el alta del token entró con el PR #686; sigue bloqueado por la clave APNs (.p8) de Pablo para iOS; mientras tanto push contra el doble declarado (L2, H3.S2.M7) |
| H3.S5.M2 | Pantalla de moderación en el backoffice | HECHO — PR #691 (mergeado en dev, 11bd773df); plan y reporte en `docs/trabajo/2026-12-06-moderacion-backoffice/` (11 / 11), evidencia `evidencia/e2e-moderacion.txt`, `evidencia/e2e-visual.txt`, `evidencia/regresion-e2e.txt` |
| H3.S5.M3 | TestFlight de la Ola 3 | HECHO — build 202612070941 desde origin/test c7b1c59d8 (app igual a dev, con la Ola 3), `processingState=VALID` en App Store Connect (`evidencia/h3s5m3-testflight-202612070941.txt`) |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| PR #596 (`kyc`, módulo 16) y este PR tocan los mismos generados (`sql/00_base`, `kong*.yml`, compose, `RutaEnPrefijoContratoTest`) | conflicto de merge | el que mergea segundo **regenera** (`generar_ddl`, `generar_gateway`, `generar_compose --coolify`) y sube el tamaño esperado de PREFIJOS; no se edita a mano |
| Contrato de miembros del socio (Ola 2) sin publicar | autorización del lado socio | puerto + doble 3 niveles; brecha registrada |
| Sin clave APNs ni cuenta de servicio de Pablo (A4) | push real | doble declarado; H3.S5.M1 bloqueado por decisión (proyecto Firebase `pasanaku-4ca43` ya existe) |
| Teselas OSM con uso intensivo | bloqueo del proveedor | atribución, caché, y ADR de proveedor si crece |
| `compileJava` de jOOQ necesita la base viva | build | PostgreSQL 16 local con el esquema aplicado antes de compilar |
