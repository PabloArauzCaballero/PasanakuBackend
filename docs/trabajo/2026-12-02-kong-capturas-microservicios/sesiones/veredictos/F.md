# Veredicto del revisor — Lote F (PR #593)

## Ronda 1

> **REVISOR: PASS** — H4.S3.M1 PASS. El inventario es correcto y no le falta ninguna pieza material. Hay 5 observaciones que **no bloquean**.

- Revisado: `5ac245fcd` (rama `claude/kong-f-limite-kyc`), 2026-12-03. Lo revisó REV-F1, un revisor independiente que no escribió la entrega.
- Peldaño de la entrega: `DISCOVERED` (es solo análisis). Todos los comandos se volvieron a correr con `git grep` y `git ls-files` sobre la rama. No se usó Gradle ni Docker.

### Tabla

| ID | Veredicto | Comando del revisor | Salida (recortada) | Motivo |
|---|---|---|---|---|
| H4.S3.M1 · 1 clases | **PASS** | `git ls-files servicios/identidad/src/main` + búsqueda de cada una de las 27 clases de §1 (18 que pasan enteras y 9 que se parten) · `git grep -c -w -E "(class\|record\|enum\|interface) (<las 40 de §2>)"` | 27/27 `OK`; las 40 de §2 aparecen en 40 archivos | Se comprobaron las 27 de §1 una por una y las 40 de §2. Las rutas `A/…` son correctas. |
| H4.S3.M1 · 1 líneas citadas | **PASS** | `git grep -n` sobre `RevisionRepositorio` (`UPDATE identidad.usuario`, `INSERT INTO identidad.asignacion_rol`, `claveDeFoto`), `CU02RevisarExpediente` (`almacen.leer/urlTemporal`), `CU01RegistrarUsuario` (`@Transactional`, `documentoYaRegistrado`, `guardarDocumento`, `usuario_registrado`), `VerificacionesController` (`VERIFICACION_RESOLVER`), `VerificacionCorreoRepositorio` (`borradores.`), `IndicadoresDeIdentidadRepositorio` | `:207`, `:225`, `:128`; `:71`, `:78`; `:103`, `:132`, `:226-227`, `:243`; `:51,64,83,100`; `:185,221,226,230`; `:44` | Todas las líneas que se citan coinciden con el código. |
| H4.S3.M1 · 1 tablas | **PASS** | `sed -n '1025p;1032p;1044p' docs/entidades/01_identidad_usuarios.puml` · `git grep -n borrador_onboarding -- scripts/generar_ddl.py sql/15_infra/borradores.sql` · `sed -n 4,5p sql/README.md` | `entity "documento_identidad"`, `hash_numero … <<UQ+lugar_expedicion>>`, `entity "verificacion_kyc"` · `generar_ddl.py:1585` · `La fuente de verdad son los diagramas de docs/entidades/*.puml` | Las 3 tablas salen de la fuente de verdad que se declara. |
| H4.S3.M1 · 1 FK | **PASS** | `git grep -n -E "documento_identidad\|verificacion_kyc" -- 'sql/20_claves/*'` | `01_identidad_usuarios.sql:99,304,309`; `07_organizador_automatizacion.sql:75`; `12_cumplimiento_asfi.sql:210` | Las 5 FK que cruzan el corte son reales. La interna `fk_verificacion_kyc_documento_id` (`:300`) queda del mismo lado, en kyc. |
| H4.S3.M1 · 1 endpoints | **PASS** | `git grep -n operationId -- …/openapi/identidad.yaml` | `76 guardarBorradorOnboarding`, `556/578/603/635` (los 4 del backoffice), `667 subirDocumento`, `720`, `751`, `786`, `829 verificarTitularidad`, `1096 consultarNivelKyc` | Los 10 endpoints que pasan a kyc y los que se quedan existen, en las líneas citadas. |
| H4.S3.M1 · 2 completitud | **PASS** (con observaciones) | `git grep -l -i -E "documento_identidad\|verificacion_kyc\|borrador_onboarding" -- servicios/ plataforma/` · `git grep -c … -- 'servicios/*/src/main/java/**'` · búsqueda por nombre (`Expediente`, `Kyc`, `Verificac`, `Documento`, `Foto`, `Borrador`, `Onboarding`, `Almacen`, `Archivo`, `Titular`) | El código `main` que usa las tablas son los mismos 10 archivos, con los mismos conteos de la evidencia §4 (`RevisionRepositorio:95` … `IndicadoresDeIdentidadRepositorio:1`). Fuera de `identidad` no las usa ningún código `main` | Todos los archivos que tocan las tablas están en el inventario. Las demás clases que aparecieron por nombre (`CU134ConsultarParticipante`, `ParticipantesRepositorio`, `AperturaDeCuenta`, `RegistroDeParticipante`) solo leen `usuario.nivel_kyc` y se quedan en identidad (cubierto por AMB-F7). Las omisiones menores están en O3 y O4. |
| H4.S3.M1 · 3 dependencias | **PASS** (con observaciones) | `git grep -n` de `"/usuarios/`, `/identidad/verificaciones`, `titularidad` y `kyc` fuera de identidad · `git grep -o "identidad\.[a-z_]+"` (eventos) · `git grep -i "verificacion_(aprobada\|resuelta)\|kyc_aprobado"` | `TitularPorHttp.java:68`, `PersonasPorHttp.java:25`, `IdentidadPorHttp.java:35`; ningún evento de identidad es de KYC; FK de `organizador` y `cumplimiento`; catálogo de `auditoria` `:27635` (titularidad) y `:28819` (`/kyc`) | Las 9 dependencias son reales y sus líneas coinciden. No apareció otro llamador entre los servicios ni otro evento KYC (`cumplimiento.kyc_revisado` es de cumplimiento y ya lo cubre AMB-F6). Faltan algunos consumidores del cliente y de artefactos de contrato (O1, O2). |
| H4.S3.M1 · 4 backoffice | **PASS** | `git grep -n -E "verificaciones\|gateway" -- apps/backoffice/src/app/rutas/cumplimiento/dominio/cu02-expedientes.ts` | `:29-30`, `:41`, `:131`, `:149`, `:163` → `${gateway}/identidad/verificaciones…` | `VerificacionesController` y su consumidor `cu02-expedientes.ts` están bien identificados. |
| H4.S3.M1 · 5 ambigüedades | **PASS** | Lectura de §7 y búsqueda propia de la bitácora de lectura (`git grep -l -i "bitacora_?lectura\|BitacoraDeLectura\|lectura_dato"`) | 8 ambigüedades (AMB-F1 a F8), cada una con su supuesto y a quién confirmarla. La búsqueda de la bitácora tampoco encuentra nada | No resuelven nada por conveniencia. AMB-F8 no afirma que la bitácora falte y la deja para H4.S3.M5, que es lo correcto. |
| H4.S3.M1 · 6 alcance | **PASS** | `git diff --stat origin/dev...HEAD` · grep de PII en las líneas `+` del diff (correos, números de 7 o más dígitos, JWT, `password\|secret\|token=`) | 3 archivos `.md`/`.txt` bajo `docs/trabajo/…`, 489 líneas agregadas; PII: 0 coincidencias | El PR no toca código, esquema ni lockfiles, y no tiene PII. |

### Observaciones (no bloquean)

- **O1 — Faltan consumidores del cliente y artefactos de contrato.** La app móvil consume los endpoints que se mueven (`apps/movil/lib/pantallas/identidad/dominio/cu02_*.dart`, `verificacion_diferida.dart`, `estado_de_verificacion.dart`, `pantalla_completar_kyc.dart`, `pantalla_verificar_identidad.dart`). En §4 solo aparece como el salto «app → kyc», sin los archivos. Tampoco se listan estos artefactos, que H4.S3.M4 y M6 van a tener que tocar: `packages/simulado/ejemplos/identidad/{subirDocumento,iniciarVerificacion,guardarBorradorOnboarding,…}.json` (los ejemplos de Prism), `postman/coleccion/identidad.postman_collection.json`, `postman/humo/identidad.humo.postman_collection.json`, `scripts/ciclo_central_recorrido.py` y `apps/backoffice/src/app/rutas/sistemas/operaciones/dominio/operaciones.json`.
- **O2 — Kong y el prefijo `/usuarios`.** §5 advierte que el prefijo `/identidad` ya no alcanza para enrutar. Lo mismo pasa con `/usuarios/{id}/documentos`, `/verificacion`, `/documento/fecha-expiracion`, `/titularidad/verificacion` y `/usuarios/verificaciones/correo/{id}/borrador`: van a kyc, mientras `/usuarios/{id}/kyc`, `/usuarios/yo/perfil` y `/usuarios/tokens/*` se quedan en identidad. Hay que tenerlo en cuenta en H4.S3.M4.
- **O3 — Piezas menores sin nombrar.** No figuran `aplicacion/IndicadoresDeIdentidad.java:33` (`EMBUDO_KYC_APROBADO` → `kycAprobados`), que va junto con 4.7, ni `dominio/ResultadoConfirmacionCorreo.java:5` (lleva un `BorradorOnboardingDatos`), que va junto con 4.4 y AMB-F5.
- **O4 — Fixtures de otros servicios que escriben en tablas que pasan a kyc.** `servicios/notificaciones/src/test/…/CU82RechazosTest.java:67` (`INSERT INTO identidad.documento_identidad`) y `servicios/organizador/src/test/…/FixturaDeOrganizador.java:43,214` (`identidad.verificacion_kyc`) se van a romper con H4.S3.M3. El «No cubierto» solo menciona los tests de identidad.
- **O5 — Permisos.** Kyc va a tener que resolver `VERIFICACION_RESOLVER` y `DATOS_SENSIBLES_LEER` (`TitularPorHttp.java:27`), pero el catálogo de permisos vive en identidad. El inventario no lo dice explícitamente. Va en H4.S3.M4 y M5.

### Rechazo automático (REVISOR.md)

| Criterio | Resultado |
|---|---|
| Archivo fuera del lote | PASS: solo `inventario/limite-kyc.md`, `evidencia/H4.S3.M1.txt` y `sesiones/entregas/F.md`. |
| Test borrado, skip u only, o aserción debilitada | PASS: el diff no toca ningún test. |
| Binario de captura | PASS: 0. |
| PII, secretos o tokens | PASS: 0 coincidencias. |
| Palabra de estado más fuerte que la evidencia | PASS: declara `DISCOVERED` y `HECHO` con el DoD «inventario + grep». El revisor volvió a correr el grep y obtuvo el mismo resultado. |

## REV-F — H4.S3.M2 a M4 (PR #596 head `a083c4c42`, PR #601 head `91b6f931a`) — 2026-12-04

**Veredicto del lote: FAIL (rechazo automático por test borrado). Re-ejecución en runtime: BLOCKED por disco.**

| ID | veredicto | tu comando | tu salida (recortada) | motivo |
|---|---|---|---|---|
| H4.S3.M2 | BLOCKED | `df -h /` tras `git worktree add` | `4.9Gi` libres | El contrato del revisor manda parar si el disco baja de 5 GB. No se corrió Gradle ni PostgreSQL. |
| H4.S3.M3 | BLOCKED | ídem | ídem | No se corrieron integrationTest, deriva, conteos del migrate, semillas ni `CONTRAER_H4S3M3`. |
| H4.S3.M4 | FAIL | `git diff -M --name-status origin/dev...origin/claude/kong-f-separacion \| grep -i NivelKyc` | `D servicios/identidad/src/test/java/bo/aportaya/identidad/CU02NivelKycTest.java` | Se borró un test que no tiene reemplazo. `ConsultarNivelKyc.java` sigue en identidad, sin test. |

### FAIL-1 — Se borró `CU02NivelKycTest` y no se movió

- Ese archivo tenía 3 tests: `cadaPersonaLeeSuPropioNivel`, `unParticipanteNoLeeElNivelDeOtraPersona` (la matriz de autorización negativa con PARTICIPANTE y ORGANIZADOR) y `personaInexistenteNoDevuelveUnNivelInventado`.
- `git grep -niE 'nivelDeOtra|PropioNivel|nivelInventado' origin/claude/kong-f-separacion -- 'servicios/*/src/test'` no devuelve nada.
- `git grep -n CU02NivelKyc origin/claude/kong-f-separacion` solo encuentra un log viejo de 2026-10-08. Ni `F.md` ni la evidencia justifican el borrado.
- El caso de uso `servicios/identidad/src/main/java/bo/aportaya/identidad/aplicacion/ConsultarNivelKyc.java` sigue en el código, así que el test protegía un control que todavía existe. Viola la regla 00 §4.1 y la regla 80.5.5.
- Hay otros 3 tests borrados de identidad, pero tienen su equivalente con el mismo nombre en `servicios/kyc/src/test`: `BorradorOnboardingGuardadoRepositorioTest`, `CUVerificarTitularidadTest` y `UsuariosFechaExpiracionWebTest`. Aparecen como D+A porque git no los detectó como renombre. No se comparó si sus aserciones cambiaron.

### Controles estáticos sin runtime

| Criterio | Resultado |
|---|---|
| `@Disabled`, `skip` u `only` en el diff de tests | PASS. El grep solo encontró timeouts de Kong (`connect_timeout`/`read_timeout`), que no son plazos de test. Se agrega `timeout: 1000`. |
| Lecturas de esquema ajeno (98.1) | PASS. `git grep 'identidad\.<tabla>'` en `servicios/kyc` da 0 coincidencias, y `kyc\.<tabla>` en `servicios/identidad` también da 0. |
| Binario de captura | PASS: 0. |

### Sin ejercitar (BLOCKED por disco)

- Compilación, test, webTest, integrationTest y contractTest de `identidad` y `kyc`.
- `generar_gateway.py --verificar`, la deriva, los conteos del migrate, la idempotencia de las semillas y `CONTRAER_H4S3M3` en tres niveles.
- La matriz negativa por endpoint, la comparación del OpenAPI de dev contra la rama, la búsqueda de datos personales en evidencia y logs, la idempotencia del consumidor y de AMB-F11, y el timeout y circuit breaker de `URL_KYC` y de kyc→identidad.
- Los mutantes y el análisis de AMB-F12 a F14.

Docker ocupa 50 GB: 30,5 GB son volúmenes recuperables y 7,7 GB imágenes recuperables. Ninguno es del revisor, así que no se borró nada. Para destrabar, Pablo o el dueño de esos volúmenes tiene que liberar espacio, y después hay que volver a lanzar REV-F.
