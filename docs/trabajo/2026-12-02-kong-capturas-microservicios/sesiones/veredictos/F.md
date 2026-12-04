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

## Ronda 2 — REV-F2 (PR #596 head `a083c4c42`, PR #601 head `f37cf2ebc`) — 2026-12-04

**Veredicto del lote: FAIL. Hay un solo motivo, FAIL-2: `:servicios:identidad:check` está en rojo por `spotlessJavaCheck` en los dos archivos de test que restituyó EJEC-F5.** Todo lo demás se re-ejecutó y dio PASS: las ocho suites, los gates, la deriva, la migración, las semillas, el contract y 4 mutantes.

- Revisor: REV-F2, sesión de nube independiente. No escribió nada del código del lote. Corrió en Linux con Docker, PostgreSQL 16 (`postgres:16` de `mirror.gcr.io`) y Testcontainers, con 60 GB libres. Todo corrió en serie.
- **FAIL-1 de la ronda 1: corregido.** `CU02NivelKycTest` volvió a identidad y pasa (está dentro de integrationTest 320/0). El barrido propio por método da 0 faltantes (ver «Tests»).
- `generateJooq` necesita una base viva en `127.0.0.1:5433`, que no está en el clon. La primera corrida falló por eso (`Connection to 127.0.0.1:5433 refused`). Es un tema de ENTORNO, no del producto. Se levantó `postgres:16` en `:5433` con `sql/aplicar.sql` de la rama, igual que hace `ci.yml` en su paso 0, y se volvió a correr.

### Tabla

| ID | veredicto | comando del revisor | salida (recortada) | motivo |
|---|---|---|---|---|
| H4.S3.M2 | **PASS** | worktree en `a083c4c42`: `./gradlew :servicios:kyc:build -x test` · `./gradlew :servicios:kyc:integrationTest --rerun` | `> Task :servicios:kyc:spotlessCheck` · `> Task :servicios:kyc:check` · `BUILD SUCCESSFUL in 16s` `EXIT=0` · `ArranqueTest tests="3" failures="0" errors="0"` | El módulo compila y pasa `check`. ArranqueTest da 3/3. |
| H4.S3.M3 · migrate | **PASS** | Base con el esquema de `origin/dev`, semillas mínimas y dev, más 1 borrador sintético (`…@ejemplo.test`). Después, `aplicar.sql` de la rama dos veces. | 1.ª: `documento_identidad: origen=8 … copiadas=8 … faltan=0`; `verificacion_kyc: origen=8 … copiadas=8`; `borrador_onboarding: origen=1 … copiadas=1`; `aplicar(head) exit=0` · 2.ª: `copiadas=0` ×3, `exit=0` | Los conteos son iguales (8/8/1). `EXCEPT` en los dos sentidos da 0 filas en las 3 tablas, así que el contenido es idéntico y no solo los conteos. Hay 0 huérfanas `verificacion→documento` y 0 duplicados en (`lugar_expedicion`,`hash_numero`). |
| H4.S3.M3 · deriva 97.2 | **PASS** | Script propio: `modelo.cargar()` (los `.puml`) contra `information_schema` y contra las clases jOOQ generadas, sobre una base nueva y sobre la migrada · `generar_ddl.py` y `generar_semillas.py` dos veces y después `git diff` | `tablas del modelo 367 problemas 0` (en las dos bases) · `jooq kyc tablas 6 base 6 diferencias 0` · `jooq identidad tablas 37 base 37 diferencias 0` · el expediente aparece en el jOOQ de identidad: `[]` · `diff lineas: 0` | No falta ninguna tabla ni columna, ninguna columna obligatoria queda sin mapear y la nulabilidad coincide. identidad ya no genera clases para las 3 tablas. Observación O-R2-6 (anterior al lote). |
| H4.S3.M3 · semillas | **PASS** | Base nueva: `sembrar.sql` ×2 y `sembrar_dev.sql` ×2, con un conteo de las 471 tablas después de cada corrida | `diff minimas 1a vs 2a:` (vacío) · `diff dev 1a vs 2a:` (vacío) · `kyc.documento_identidad=8 kyc.verificacion_kyc=8` | La segunda corrida no inserta ninguna fila. |
| H4.S3.M3 · humo | **PASS** | `verificaciones.sql` · `prueba_humo.sql` | `verif exit=0` · `OK=166 FALLA=0` | El único `ERROR` es el rechazo esperado de R-BIL-01, seguido de su `OK`. |
| H4.S3.M3 · `CONTRAER_H4S3M3` | **PASS** | En una copia aparte (`CONTRAER_H4S3M3 = True` y `generar_ddl.py`), contra copias de la base migrada | **inválido** (borrador sin copia): `ERROR: … 1 filas de identidad.borrador_onboarding no estan en kyc…; no se borra nada` `exit=3`, las 6 tablas intactas · **inválido 2** (verificación sin copia): `exit=3`, intactas · **correcto**: `eliminada (0 faltantes)` ×3, `exit=0`, quedan solo `kyc.*` (8/8/1) · **límite** (2.ª corrida): `ya no existe` ×3 `exit=0` | En la rama la bandera queda en `False`, y `aplicar.sql` no incluye el contract. Observación O-R2-5. |
| H4.S3.M3 · MinIO | **PASS** (configuración) | `grep 'mc anonymous' despliegue/compose/*.yml` · diff de `despliegue/compose` | `base.yml:147: mc anonymous set none …` · el diff no toca minio | Igual que en la ronda 1: no se listaron las políticas en vivo. |
| H4.S3.M4 · suites | **PASS** | `./gradlew --continue :servicios:identidad:check :servicios:kyc:check :servicios:{identidad,kyc}:{test,webTest,integrationTest,contractTest} --rerun` (conteo leído de los XML de JUnit) | identidad: test 206/0, webTest 179/0, integrationTest 320/0, contractTest 17/0 · kyc: test 23/0, webTest 92/0, integrationTest 43/0, contractTest 9/0 · `> Task :servicios:kyc:check` | Coinciden con lo que declara la entrega. |
| H4.S3.M4 · `identidad:check` | **FAIL** | ídem | `> Task :servicios:identidad:spotlessJavaCheck FAILED` · `The following files had format violations: src/test/java/bo/aportaya/identidad/CU02NivelKycTest.java · src/test/java/bo/aportaya/identidad/web/UsuariosControllerWebTest.java` · `BUILD FAILED` `EXIT=1` | **FAIL-2.** Ver abajo. |
| H4.S3.M4 · gateway | **PASS** | `python3 scripts/generar_gateway.py --verificar` | `EXIT=0` | — |
| H4.S3.M4 · backoffice / OpenAPI | **PASS** | Script propio: cada operación de `identidad.yaml` de `origin/dev`, con los `$ref` resueltos y sin `description` ni `example`, comparada con `kyc.yaml` y con `identidad.yaml` de la rama | `dev ops 75 kyc ops 14 head-id ops 67 movidas 10 desaparecidas []` · las 10 con `MISMA` ruta y método y los mismos códigos · única diferencia: `DIF ('/parameters[*]/schema/maxLength', 200, 2048)` en `subirDocumento` y `consultarEstadoDeVerificacion` (`Token-De-Alta`) · las 65 que se quedan en identidad: sin diferencias | La API del backoffice (`/identidad/verificaciones*`) queda igual. Las nuevas son 4 internas de kyc y 2 de identidad. |
| H4.S3.M4 · Kong | **PASS** | Rutas de `identidad` y `kyc` en `despliegue/kong/kong.yml`, `origin/dev` contra la rama | Las 4 `identidad--publico--*` que se mudan aparecen como `kyc--publico--*` con la misma regex, el mismo método, `regex_priority 300` y `rate-limiting` sin `jwt` · `kyc--identidad-verificaciones` (250) le gana a `identidad--identidad` (100) | La ruta vía Kong queda igual. Observación O-R2-3. |
| H4.S3.M4 · matriz negativa | **PASS** con observación | `grep isUnauthorized/isForbidden` por endpoint en los webTest de kyc y de `RutasParaKycWebTest` | Las 4 internas de kyc: 401 sin token y 403 para cinco sesiones ajenas, incluidas `SERVICIO_KYC`, `SERVICIO_ENTREGAS` y BACKOFFICE con `VERIFICACION_RESOLVER` · las 2 internas de identidad: 401 y 403 · cola del backoffice: 401 y 403 | O-R2-1. |
| H4.S3.M4 · idempotencia | **PASS** | Mutantes M-2 y M-4 (abajo) | `duplicado: el mismo evento dos veces activa una sola vez… FAILED` · `limite: el reintento con el mismo documento devuelve la misma verificacion… FAILED` | La deduplicación por `event_id` (marca en `identidad.evento_consumido` en la misma transacción) y el reintento del alta (AMB-F11) tienen test que los defiende. |
| H4.S3.M4 · timeout + circuit breaker | **PASS** con observación | lectura de `ClienteConCircuito` (kyc, identidad, entregas) y `ConfiguracionDeClientes` (comun-web) · `./gradlew :servicios:entregas:{test,webTest,contractTest} --rerun` | Circuito resilience4j por destino. Timeout: global en `RestClientCustomizer`, más `aportaya.kyc.identidad.timeout: PT3S` (kyc→identidad, `IdentidadPorHttpTest` con un servidor lento). entregas: `kyc: ${URL_KYC:http://kyc:8080}` · test 68/0, webTest 111/0, contractTest 4/0 | O-R2-2. |
| H4.S3.M4 · 98.1 | **PASS** | `grep 'identidad\.<tabla>'` en `servicios/kyc/src/main`, y `'kyc\.<tabla>'` en los `main` de los otros servicios · jOOQ | 0 lecturas SQL de esquema ajeno · el jOOQ de kyc tiene solo `kyc` (6 tablas), el de identidad solo `identidad` (37) | — |
| H4.S3.M4 · PII | **PASS** | grep en las líneas `+` del diff (correos, `+591…`, JWT, claves privadas y `password/secret/clave=`) sobre `docs/trabajo`, `despliegue` y `seeders` · los `BITACORA.*` de kyc | Hay 1 coincidencia, `SVCKYC +59100009005`: es la cuenta de servicio sintética, de la misma serie que `+5910000900{1..4}` · los logs registran solo el motivo o la clase de la excepción | No se copiaron datos personales nuevos a kyc. `borrador_onboarding` ya tenía esas columnas en dev y se mudó entera (AMB-F5). O-R2-4. |

### FAIL-2 — `:servicios:identidad:check` en rojo (spotless)

- Lo introdujo `85e413e3f` (EJEC-F5, «restituye CU02NivelKycTest…»). Hay dos comentarios de más de 120 columnas:
  - `CU02NivelKycTest.java:66`: `// La fuente del nivel es la proyeccion de kyc.verificacion_resuelta: …`;
  - `UsuariosControllerWebTest.java:151`: `// REV-F: la emision del token de alta sigue en identidad (…)`.
- En CI, `ci.yml:125` (`./gradlew spotlessCheck`) y `:131` (`./gradlew check …`) lo dejan en rojo. Hoy no se ve porque #601 apunta a `claude/kong-f-esqueleto` y `ci.yml` no corre.
- No hay ninguna otra dependencia de `check` en rojo: con `--continue`, `sinJpa`, `testBarrido` y las cuatro suites de identidad terminan.
- **Qué lo destraba:** `./gradlew :servicios:identidad:spotlessApply`, y volver a correr `:servicios:identidad:check`. Es solo formato: no cambia ninguna aserción.

### Tests (rechazo automático)

| Criterio | Comando | Resultado |
|---|---|---|
| Borrados sin equivalente | Barrido propio: cada `@Test`/`@ParameterizedTest` de `servicios/identidad` en `origin/dev`, buscado por (clase, método) y, si no aparece, por nombre de método en identidad y kyc de la rama, con un conteo de aserciones | `dev 689 head 780` · `FALTAN 0` · `DISABLED []` |
| Aserciones de menos | ídem | Son 3, y las 3 están justificadas: `borradorExpiradoNoSeDevuelve` 4→2 (la mitad de identidad está en `sinBorradorNiUsuarioIncompletoDevuelveResultadoLimpio`); `elTokenDelAltaPermiteSubirLoPropio` 8→3 (la emisión pasó a `UsuariosControllerWebTest.altaAceptada`, revisado); `documentoDeOtraCuenta` 8→7 (se cambió `estadoDe(usuario)==INCOMPLETO_KYC` por `avisosDe(usuario)==0`: sin aviso no hay transición, y el estado de la cuenta vive en identidad). |
| skip, only, plazos o reintentos | `git diff -M origin/dev...HEAD -- '*Test*' '*test*' \| grep -iE '@Disabled\|@Timeout\|timeout\|Duration\|assume\|retry\|sleep'` | Solo aparecen timeouts de Kong (`timeout: 1000` es redis), duraciones de tokens y de clientes, y `Thread.sleep(demora)` dentro del servidor lento de `IdentidadPorHttpTest`. No se subió ningún plazo de test. |
| Binarios de captura | `git diff --name-only --diff-filter=A origin/dev...HEAD \| grep -iE '\.(png\|jpe?g\|webp\|gif\|webm\|mp4)$'` | 0 |

### Mutantes (cada uno restaurado con `git checkout --`; después, `git status` limpio)

| # | Control | Mutación | Test que la mata |
|---|---|---|---|
| M-1 | Precondición del UPDATE (`kyc/infraestructura/ResolucionRepositorio`) | `WHERE id = ? AND estado IN ('PENDIENTE','EN_REVISION')` → `WHERE id = ?` | `VerificacionResueltaPactoContratoTest > invalido: un expediente ya resuelto no se vuelve a decidir y no deja un segundo aviso FAILED` (contractTest, `3 tests completed, 1 failed`). `CU02RevisionTest` **sobrevive** (5/0, `--rerun`): lo frena el chequeo previo `esperaDecision()` del caso de uso, igual que en dev. |
| M-2 | Deduplicación por `event_id` (`identidad/aplicacion/ActivacionPorVerificacionKyc`) | `if (!consumidos.registrar(…))` → `if (!consumidos.registrar(…) && false)` | `CUActivacionPorKycTest > duplicado: el mismo evento dos veces activa una sola vez y deja una sola marca de consumo FAILED` |
| M-3 | Permiso (`kyc/web/KycController.registrarDocumentoDelAlta`) | `@Permiso("SERVICIO_IDENTIDAD")` → `@Permiso("PARTICIPANTE")` | `KycControllerWebTest > otraSesionEs403 (operacion 1) FAILED` y `alta: 201 … FAILED` (`14 tests completed, 2 failed`) |
| M-4 | Idempotencia de la llamada sincrónica del alta, AMB-F11 (`kyc/aplicacion/DocumentosDelAlta`) | `if (previa.isPresent())` → `if (false && previa.isPresent())` | `CUDocumentosDelAltaTest > limite: el reintento con el mismo documento devuelve la misma verificacion y no escribe nada nuevo FAILED` |

### Observaciones (no bloquean)

- **O-R2-1, matriz negativa incompleta.** `verFotoDelExpediente`, `verContenidoDeFoto` y `resolverVerificacion` tienen la prueba de 403, pero no la de 401 sin sesión. Lo mismo pasa con `consultarEstadoDeVerificacion` y `guardarBorradorOnboarding`, que son `@Publico` con token de alta. El archivo es casi idéntico al de dev (R097), así que el hueco ya estaba. Le corresponde a H4.S3.M5.
- **O-R2-2, timeout sin ejercitar en dos sentidos.** identidad→kyc (`KycPorHttp`) y entregas→kyc (`TitularPorHttp`) tienen timeout global y circuito, y hay pruebas con el dependido caído, con 500 y con cuerpo ilegible. Ninguna prueba los ejercita con una respuesta **lenta**, y ningún test confirma que entregas apunte a `aportaya.servicios.kyc`; esa era la causa del PRODUCT_BUG que se corrigió. Además, los nombres de `TitularPorHttpTest` todavía dicen «identidad». Le corresponde a M6 y M7.
- **O-R2-3, internas expuestas en Kong.** `kyc--kyc` (`/kyc/*`, solo `jwt`) publica las 4 operaciones internas de kyc hacia afuera. Las protege `@Permiso("SERVICIO_IDENTIDAD")`, y el mutante M-3 muestra que el control tiene test. Hay un precedente (`identidad--usuarios-internos`), pero la regla 98.6.4 pide exponer solo lo necesario. Se propone confirmarlo con Pablo, junto con AMB-F12.
- **O-R2-4, lectura de datos personales sin bitácora.** `consultarTitulares` (identidad, `SERVICIO_KYC`) le devuelve a kyc nombres, teléfono y correo, como se decidió en AMB-F10. No se verificó la auditoría de esa lectura (regla 90.2.7). Le corresponde a M5 (AMB-F8).
- **O-R2-5, contract por clave.** El contract compara solo por clave primaria. Con la misma clave y contenido distinto en identidad (`UPDATE … SET nombres='CambiadoDespues'`), borra igual: `eliminada (0 faltantes)`, `exit=0`. Hoy no hay riesgo porque identidad ya no escribe en esas tablas (M4). Antes de encender la bandera en TEST, conviene sumar a la condición (3) de M3 una comparación por contenido (`EXCEPT`).
- **O-R2-6, deriva anterior al lote.** Hay 4 columnas que el modelo marca como calculadas y la base crea comunes y nulables: `erp.activo_fijo.valor_en_libros`, `erp.factura_proveedor.saldo_pendiente`, `erp.cierre_periodo_contable.diferencia` y `erp.cuenta_por_cobrar.saldo_pendiente` (`is_generated=NEVER`). El lote no toca el módulo `erp`. Se anota y no se atribuye al lote.
- **O-R2-7, ambigüedades fuera del plan.** AMB-F1 a F14 están en `inventario/limite-kyc.md` y en `sesiones/entregas/F.md`, no en `PLAN.md`. Las filas H4.S3.M2 a M4 del `PLAN.md` de esta rama siguen en `TODO`. El revisor no toca el plan.

### No cubierto por REV-F2

- Kafka real: el consumidor se ejercitó llamando al caso de uso. Tampoco se cubrió Kong vivo (es M6) ni kyc apagado (es M7).
- Las políticas del bucket en vivo.
- Una base de TEST con datos reales.
- El modo barrido con `-Paportaya.pruebas.rol=svc_identidad`.
- `:plataforma:comun-pruebas` y los servicios que no son identidad, kyc ni entregas.
- La CI de #601 (`ci.yml` no corre sobre esta base).

### Procesos

El contenedor `revf2pg` y el worktree de #596 se borraron. `docker ps -a` da 0 contenedores. Queda vivo el daemon de Gradle, como siempre.

## Ronda 3 — REV-F3 (PR #601 head `0c2858ed7`, rondas 3 y 3b · PR #605 commit `536956803`) — 2026-12-04

**Veredicto: H4.S3.M4 PASS · H4.S3.M5 PASS.** FAIL-2 de la ronda 2 está corregido: `:servicios:identidad:check` da verde. P-F6-2 resiste los ataques del pedido: RLS real, cabecera y logs. Los 3 mutantes de M4 y los 3 de M5 dejan al menos un test en rojo. Quedan observaciones que no bloquean (O-R3-1 a O-R3-4).

- Revisor: REV-F3, sesión de nube independiente. No escribió nada del código del lote. Corrió en Linux con `dockerd`, `postgres:16`, `apache/kafka:3.8.1` y `testcontainers/ryuk` desde `mirror.gcr.io`, retagueados. Usó `TESTCONTAINERS_RYUK_DISABLED=true`. La base de jOOQ es `postgres:16` en `:5433`, con `sql/aplicar.sql` de la rama (`EXIT=0`). Todo corrió en serie.
- Los tests propios del revisor (ataques 1 y 2) se escribieron en el árbol, se corrieron y **se borraron**. Los mutantes se restauraron con `git checkout --`. Al terminar, `git status` queda limpio y no se commiteó código.

### H4.S3.M4 — PASS

| Qué | Comando del revisor | Salida (recortada) | Veredicto |
|---|---|---|---|
| Suites de identidad, kyc y entregas | `./gradlew --continue :servicios:{identidad,kyc,entregas}:check :servicios:{identidad,kyc,entregas}:{test,webTest,integrationTest,contractTest} --rerun` (conteo leído de los XML de JUnit) | `> Task :servicios:identidad:spotlessJavaCheck` · `> Task :servicios:identidad:check` · `> Task :servicios:kyc:check` · `> Task :servicios:entregas:check` · `BUILD SUCCESSFUL in 6m 47s` `EXIT=0` · identidad: test 210/0, webTest 180/0, integrationTest 324/0, contractTest 21/0 · kyc: 25/0, 93/0, 43/0, 13/0 · entregas: 69/0, 111/0, 228/0, 4/0 · skip=0 en todas | **PASS**. FAIL-2 está cerrado. |
| Gateway | `python3 scripts/generar_gateway.py --verificar` | `EXIT=0` | **PASS** |
| **Ataque 1: RLS real** | Test propio de integración (no commiteado), `CURevF3AtaqueTitularesTest`. Usa un token RSA real, `NimbusJwtDecoder` con `JwtValidators.createDefault()` (60 s de tolerancia, como el común), `OperadorQueOrigina` y `ConsultarTitulares`, dentro de `SET LOCAL ROLE svc_identidad`. Mide `count(*)` de `comun.registro_acceso_datos` antes y después. | `persona consulta a otra: AccessDenied, filas nuevas=0` · `backoffice vencido hace 20s (dentro de la tolerancia del decoder): AccessDenied, filas nuevas=0` · `backoffice vencido hace 2h: …=0` · `lectura propia con token vencido hace 20s: …=0` · `token de alta (proposito, sin rol): …=0` · `evidencia step-up (proposito) aunque traiga rol: …=0` · `otra firma (mismo kid): …=0` · `persona se pide a si y a otra: …=0` · `credencial de servicio como operador: …=0` · control `BACKOFFICE vigente: 1 titular, filas nuevas=1` · `EXIT=0` | **PASS**. Cada rechazo ocurre antes de leer, así que no devuelve datos. En HTTP es el 403 de `RutasParaKycWebTest.titularesSinOperador`. Sin cabecera, el 401 lo cubre `titularesSoloParaKyc`. |
| **Ataque 2: escalada por `Token-Del-Operador`** | Test web propio (no commiteado) sobre `kyc` `UsuariosController`, con el caso de uso doblado | PARTICIPANTE (propio u otro) y `sinPermisos()` con un token de backoffice ajeno en la cabecera → `403`. Sin `Authorization` → `401`. `verifyNoInteractions(titularidad)` en todos. Un humano con `DATOS_SENSIBLES_LEER` (`ANALISTA_CUMPLIMIENTO`) → `200`, y la cabecera llega **sin filtrar** al caso de uso. | **PASS** con O-R3-1. Un participante que llama directo a kyc no logra nada, porque `@Permiso` corta antes. identidad sigue exigiendo rol privilegiado o lectura propia. La respuesta de kyc es solo sí/no. |
| **Ataque 3: el token en los logs** | Revisión de las líneas de log: `OperadorQueOrigina:84`, `IdentidadPorHttp:174` (solo `motivo` o el nombre de la clase), `TitularPorHttp:75,80`. Además, `grep -E 'eyJ…\.…'` sobre los XML y `output-events.bin` de todas las suites de los 3 servicios. | `identidad eyJ en salida de tests: 0` · `kyc …: 0` · `entregas …: 0` · binarios: `0` en los 15 · lo que sí aparece: `Token-Del-Operador rechazado: BadJwtException` ×3, `ausente` ×2, `no es un token de acceso` ×6, `sujeto invalido` ×1, `vencido` ×2 | **PASS** |
| **Mutante (a)**: sin la condición `sub` == titular | `ConsultarTitulares`: `boolean propia = pedidos.equals(Set.of(operador.usuarioId()))` → `boolean propia = true` | `CUConsultarTitularesConRolRealTest > rls · invalido: … un PARTICIPANTE que pregunta por otra persona … FAILED` (`4 tests completed, 1 failed`). Causa: `DataAccessException … new row violates row-level security policy for table "registro_acceso_datos"`. | **Muerto.** Además, la RLS sola frena la lectura y la transacción revierte, así que hay defensa en profundidad. |
| **Mutante (b)**: volver a `comoSistema` en el INSERT | El `for` de `registrarLectura` envuelto en `Datos.comoSistema(dsl, () -> {…})` | `rls · correcto: … BACKOFFICE lee dos titulares … FAILED` · `rls · limite: … AUDITOR … FAILED` (`4 tests completed, 2 failed`), `ERROR: new row violates row-level security policy` | **Muerto** |
| **Mutante (c)**: no verificar `exp` | Se quita el `if (jwt.getExpiresAt() == null \|\| !…isAfter(ahora))` de `OperadorQueOrigina` | `OperadorQueOriginaTest > limite: vencer en este instante ya no vale … FAILED` · `invalido: … sin vencimiento: 403 FAILED` (`9 tests completed, 2 failed`) | **Muerto** |

### H4.S3.M5 — PASS (commit `536956803`, en un worktree aparte)

| Qué | Comando del revisor | Salida (recortada) | Veredicto |
|---|---|---|---|
| Las dos suites del DoD, más `check` | `./gradlew --continue :servicios:kyc:integrationTest --tests '*AutorizacionNegativaTest' :servicios:kyc:check --rerun` | `BUILD SUCCESSFUL in 1m 24s` `EXIT=0` · `AutorizacionNegativaTest tests="4" failures="0" errors="0"` · `CU02ExpedienteAutorizacionNegativaTest tests="5" failures="0" errors="0"` · test 23/0 · webTest 92/0 | **PASS** |
| Regresión de kyc | `./gradlew --continue :servicios:kyc:integrationTest :servicios:kyc:contractTest --rerun` | `EXIT=0` · integrationTest 52/0 · contractTest 9/0 | **PASS**. Coincide con lo declarado (23/92/52/9). |
| Un caso negativo por endpoint | Las 14 `operationId` de `kyc.yaml@536956803`, cruzadas con las dos clases | Portal (`listarVerificaciones`, `verFotoDelExpediente`, `verContenidoDeFoto`, `resolverVerificacion`): 401, y 403 para PARTICIPANTE titular, otro y BACKOFFICE sin `VERIFICACION_RESOLVER` · internas (4): 401, y 403 para participante, operador y SERVICIO_ENTREGAS · `subirDocumento`, `consultarEstadoDeVerificacion`: 403 sin token, con token de alta ajeno, con sesión ajena y con operador · `actualizarFechaExpiracionDocumento`: 401, y 403 para otro · `iniciarVerificacion`: 401, y 403 para otro y para `sinPermisos` · `verificarTitularidad`: 401, y 403 para titular, otro, operador y BACKOFFICE con `SERVICIO_IDENTIDAD` · `guardarBorradorOnboarding`: 422 `AP-CU01-09` con la verificación de otro correo | **PASS**. No hay endpoint sin caso negativo. Ver O-R3-3. |
| Cada lectura deja fila y la denegada no deja ninguna | Aserciones contra PostgreSQL real, con el proceso como `svc_kyc`, en los tests que se re-ejecutaron | `portalDeRiesgoRegistraCadaLectura`: `BUSQUEDA` y `LECTURA` ×3 a nombre del operador, con IP · `estadoPropioQuedaRegistrado`: consultor = afectado · `titularidadRegistraLaLectura`: 1 fila · las denegadas (`portalDeRiesgoNiegaYNoDejaLectura`, `expedienteAjeno`, `titularidadNiega`, `fotoInexistenteNoDejaRastro`): `lecturasDe(titular)` vacío, 0 filas | **PASS** |
| Mutante (i): sin `@Permiso` | `VerificacionesController.verContenidoDeFoto`: se borra `@Permiso("VERIFICACION_RESOLVER")` | Las 9 de las dos clases `FAILED`: el contexto no levanta, porque `TodoEndpointDecideSuAcceso` frena un endpoint sin decisión | **Muerto**, pero lo mata la guardia de arranque y no la matriz. Por eso se corrió también (ii). |
| Mutante (ii): permiso más débil | Ídem: `@Permiso("VERIFICACION_RESOLVER")` → `@Permiso("DATOS_SENSIBLES_LEER")` | `AutorizacionNegativaTest > portal de riesgo: sin token 401; participante … 403; nada se lee FAILED` · `… CADA lectura deja su fila FAILED` (`9 tests completed, 2 failed`) · además, 2 `FAILED` en `VerificacionesControllerWebTest` | **Muerto por la matriz** |
| Mutante (iii): permiso de titularidad | `UsuariosController.verificarTitularidad`: `@Permiso("DATOS_SENSIBLES_LEER")` → `@Permiso("PARTICIPANTE")` | `CU02ExpedienteAutorizacionNegativaTest > titularidad: … el propio titular, otra persona … 403 FAILED`, más 5 `FAILED` en `UsuariosTitularidad*WebTest` | **Muerto** |
| Desvío «401 sin token, no 403/404» | — | — | **Aceptable.** 401 significa «no te identificaste» (RFC 9110 §15.5.2). Es el contrato único de `GuardiaDePermiso` en los 14 servicios. Igual que un 403, no revela si el expediente existe: la guardia responde antes de mirar el recurso. Cambiarlo solo en kyc rompería la coherencia del contrato de errores (96.4.4). Lo que corresponde es corregir el texto del CA en `PLAN.md` («401 sin token; 403 con rol o dueño ajenos») para que el CA y la prueba digan lo mismo. Le toca al dueño del plan, no al revisor. |

### Observaciones (no bloquean)

- **O-R3-1, kyc acepta `Token-Del-Operador` de humanos.** En `verificarTitularidad`, kyc pasa la cabecera a identidad sin mirar quién llama. Además de `SERVICIO_ENTREGAS`, puede ponerla cualquier humano con `DATOS_SENSIBLES_LEER` (ANALISTA/OFICIAL_CUMPLIMIENTO, PUNTO_RECLAMO, RISK_ANALYST): la prueba propia lo confirma con 200 y la cabecera llega intacta. No escala nada, porque kyc solo devuelve sí/no e identidad sigue validando firma, vigencia, tipo y rol. Pero quien tenga un token ajeno puede dejar en identidad el rastro **a nombre de otra persona** (por ejemplo, como lectura propia del titular) y no del suyo. Se propone que kyc use la cabecera solo cuando el llamador es `SERVICIO_ENTREGAS` y la ignore en cualquier otro caso, o que verifique que `sub` coincide con `usuarioId`. Hay que confirmarlo con Pablo, igual que P-F6-2.
- **O-R3-2, sesión restringida.** `OperadorQueOrigina` no mira `alcance=RESTRINGIDO` (CU-134), así que un token de sesión restringida vale como operador. Hoy no se puede explotar: para llegar a kyc ese token ya pasó por `GuardiaDePermiso`, que frena la sesión restringida, o lo reenvía entregas detrás de su propia guardia. Pero la regla vive en otra capa. Se anota.
- **O-R3-3, huecos menores de la matriz M5.** `actualizarFechaExpiracionDocumento` no prueba un rol de backoffice: sí prueba otra persona y sin token. `guardarBorradorOnboarding` es `@Publico` con la verificación como capacidad, así que «sin token» no aplica. `verificarTitularidad` no deja fila en kyc cuando el hash no coincide: eso es coherente con «no se mostró nada», pero hay que confirmarlo contra 90.2.7. #605 avanzó a `63e71c3ef`: este veredicto cubre `536956803` y no los commits de M6/M7.
- **O-R3-4, AMB-F16** (la IP del rastro de identidad es la de kyc): sigue abierta, como se declaró. No es un FAIL.

### No cubierto por REV-F3

- Kong vivo, Kafka real y el stack completo (M6 y M7).
- La cadena entregas → kyc → identidad con los tres procesos reales: se ejercitó por tramos (test de integración de identidad y web de kyc), con los pactos `kyc-identidad-titulares` en contractTest.
- El modo barrido `-Paportaya.pruebas.rol=svc_identidad`.
- La CI de #601 y #605.

### Procesos

Se borraron el contenedor `rev3pg` y el worktree de `536956803`. Quedan vivos `dockerd` y el daemon de Gradle, que se van con el contenedor efímero.
