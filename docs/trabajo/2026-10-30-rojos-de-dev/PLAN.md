# Plan — Dejar en verde los rojos que quedaron en `dev`

- Fecha: 2026-10-30 · Repos afectados: PasanakuBackend · Predecesor: `2026-10-29-cerrar-boveda-dev`
- Resultado observable: la CI de un push a `dev` (workflow «CI», todos los jobs que corren con el cambio) termina sin rojos; `dev` y `test` quedan iguales en lo que toca este trabajo.
- Kill-test: el último push a `dev` (ae38c444, run 40974687042) tiene el job «Frontend — Flutter y Angular» en rojo en el paso `f1`. Si tras el cambio `f1` sigue rojo, o aparece otro paso rojo sin explicar, esto no está hecho.

## Alcance
- IN: los rojos conocidos de `dev`, en el orden en que la CI los destapa: `f1` (formato Dart), `f5` (44 px), los de `f6` que ese `f5` escondía, `15 · contractTest`, los criterios de CU-58 y Trivy `17b2`.
- OUT: cambiar lo que hacen las funciones (solo formato, tamaño de objetivos táctiles, pruebas atrasadas, documentación y versiones de dependencias con parche publicado); tocar la política de la CI; suprimir un check; debilitar o saltar un test; renombrar clases de otra sesión.
- Ambigüedades registradas:
  - **CU-07 en `identidad`** (a confirmar con el autor de 509dad69): el código llama `CU07FotoDePerfil` a la foto de perfil, pero en la bóveda CU-07 es «Ejercer derechos sobre datos personales», que ya implementa `auditoria` (`CU07EjercerDerechos`). Supuesto tomado: el README de `identidad` nombra el CU diciendo qué es y avisando la discrepancia; no se renombra la clase.
  - **Escenarios nuevos de CU-58** (a confirmar con quien hizo #287/#290): se redactaron solo con lo que cada prueba ya verifica.
  - **Altura táctil de 44 px** en componentes que el backoffice había hecho compactos a propósito: se respetó la prueba (contrato del catálogo) en lugar de relajarla.

## H1 — El job Frontend queda verde
**CA:** Dado `dev` con `f1` en rojo, cuando se formatean los 3 archivos, se corrigen los controles de < 44 px y se actualizan las pruebas atrasadas, entonces `f1` a `f7` pasan en la CI.
**DoD:** comandos locales de cada microtarea · CI de la PR con el job Frontend en verde · mismo cambio en `test`.
**Estado:** HECHO (verificado en local y en la CI de #315/#316: job Frontend en success)

### H1.S1 — Formato Dart
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | `dart format` sobre `ruleta_del_sorteo_test.dart`, `pantalla_mfa_test.dart`, `pantalla_mi_puntaje_test.dart` | el formateador no cambia ningún archivo de `lib` ni `test` | `dart format --output=none --set-exit-if-changed lib test` → «620 files (0 changed)», exit 0 (Dart 3.12.2) · `evidencia/dart-format.txt` | HECHO |

### H1.S2 — Objetivos táctiles del catálogo (`f5`)
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Reproducir `catalogo.spec.ts:48` en local y listar los controles < 44 px | la prueba falla en local con la misma lista que la CI | Playwright, un worker: 11 elementos, idénticos a la CI · `evidencia/f5-catalogo-44px.txt` | HECHO |
| H1.S2.M2 | Llevar esos controles a 44 px reales con tokens (sin literales) y sin mover el diseño | la prueba pasa; el e2e del sitio sigue verde; dos pasadas visuales sin hallazgos abiertos | `yarn workspace @aportaya/web test:e2e` → 36 passed · lint/typecheck/pruebas de `ui`, `backoffice` y `web` en verde · `evidencia/visual/` | HECHO |

### H1.S3 — Pruebas e2e del backoffice atrasadas (`f6`, escondidas por `f5`)
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S3.M1 | `admisiones.e2e.ts` (2 pruebas): texto del vacío y fin de las pestañas (4f873212) | las 2 pasan sin quitar ninguna verificación | Playwright → pasan · `evidencia/f6-e2e-backoffice.txt` | HECHO |
| H1.S3.M2 | `f2-posiciones-y-roles.e2e.ts` (4 pruebas): sin «Inicio» en el menú (5d0f8d99) y `ADMIN_PLATAFORMA` ve «Sistemas» (3d4344e3) | las 4 pasan y ahora exigen que «Inicio» **no** esté en el menú y que el logo lleve a `/tablero` | Playwright → 10 passed | HECHO |
| H1.S3.M3 | `sistemas-sin-contrato.e2e.ts` (8 pruebas): siete rutas con fuente real exigen tabla o error accionable; dos sin fuente exigen el aviso neutro actual | las 8 pasan; nunca aparece «99.95» | Playwright → pasan | HECHO |

## H2 — Los jobs Java quedan verdes
**CA:** Dado un push que toca Java, cuando corre «Los cinco corredores» y «bootJar y docker build», entonces `13` a `16b` y `17b2` pasan.
**DoD:** comandos locales · CI de la PR con ambos jobs en verde.
**Estado:** A MEDIAS

### H2.S1 — `identidad` documenta CU-07 (`15 · contractTest`)
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Reproducir `DocumentacionVivaContratoTest` en local | falla con «identidad: implementa [07]…» | `./gradlew :plataforma:comun-pruebas:contractTest` → FAILED, 20 pruebas, 1 falla | HECHO |
| H2.S1.M2 | Nombrar CU-07 en `servicios/identidad/README.md` diciendo qué es y avisando la discrepancia con la bóveda | la prueba pasa | `./gradlew contractTest` (todos los módulos) → BUILD SUCCESSFUL · `evidencia/java-y-boveda.txt` | HECHO |

### H2.S2 — Lo que `15` ocultaba
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S2.M1 | Ver si `16 · sagaTest` y `16b` cobertura pasan | pasan en la CI de la PR, o se agrega una microtarea por cada rojo | CI (`sagaTest` necesita Docker: no corre en local) · «Los cinco corredores» de #316 (run 40991387140, head 70f836b4): success, con `16` y `16b`. En #315 el job cortó antes, en `14` (ver H2.S8) | HECHO |

### H2.S3 — Trivy (`17b2`)
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S3.M1 | Leer el informe: qué CVE, qué paquete, si hay versión corregida | lista exacta | log del paso `17b2` · `evidencia/trivy-y-locks.txt` | HECHO |
| H2.S3.M2 | Subir `guava` y `snappy-java` (restricciones + lockfiles) y nombrar `libbrotli1` en el Dockerfile | los 4 hallazgos desaparecen de Trivy | compila y pasan las pruebas de `identidad` · lockfiles: solo cambian guava, snappy y las transitivas de guava · CI de #315 (head c6757463): «bootJar y docker build» success y check «Trivy» success; igual en #316 | HECHO |

### H2.S4 — Criterios de CU-58 (`verificar_criterios.py`, escondido por el impacto del cambio)
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S4.M1 | 5 escenarios nuevos en la bóveda y `@DisplayName` de las 5 pruebas alineado (sin tocar aserciones) | el verificador no encuentra divergencias | `python3 scripts/verificar_criterios.py` → «Sin divergencias entre la boveda y el codigo.» · spotless/compile/testBarrido de `auditoria` OK | HECHO |

### H2.S5 — Criterios de CU-64 (rojo nuevo: llegó con #311 y #313 mientras se trabajaba)
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S5.M1 | Un escenario nuevo para el camino feliz de `CU64TitularYAcuerdoTest` y los 5 nombres de rechazo con el prefijo «rechaza» que la convención de `verificar_criterios.py` exime (sin tocar aserciones) | el verificador no encuentra divergencias | `python3 scripts/verificar_criterios.py` → «Sin divergencias…» · spotless/compileTestJava/testBarrido/contractTest → BUILD SUCCESSFUL | HECHO |

### H2.S6 — Postman desactualizado (rojo nuevo: «Contratos y clientes generados», llegó con #311 y #313)
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S6.M1 | Regenerar las colecciones Postman de `grupos` (falta `listarAcuerdos`; cambia la descripción de `traspasarCupo`) | el generador no deja diff | `python3 scripts/generar_postman.py && git diff --exit-code -- postman/` → exit 0 | HECHO |

### H2.S7 — OSV-Scanner (rojo latente: el job solo corre cuando se tocan dependencias, y esta PR toca lockfiles)
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S7.M1 | `opentelemetry` 1.62.0 → 1.67.0 (GHSA-ccrj-gw8r-854m, en los 15 lockfiles de Gradle) | compila y pasan las pruebas de unidad de `gateway`, `identidad` y `auditoria` | `./gradlew … test webTest testBarrido` → BUILD SUCCESSFUL · lockfiles: solo cambia la familia OpenTelemetry y sus `okhttp`/`okio` · CI de #315 (head c6757463): «Dependencias vulnerables (OSV-Scanner) / osv-scan» success; igual en #316 | HECHO |
| H2.S7.M2 | 28 paquetes npm de `yarn.lock` (undici, vite, zod, hono, qs, fast-uri, body-parser, @hono/node-server, @modelcontextprotocol/server, @vitest/mocker) a su versión corregida, con `resolutions` porque la cadena de Angular los fija exactos | `yarn npm audit` sin vulnerabilidades; lint, tipos, pruebas, builds y e2e del sitio igual que antes | `yarn lint` 10/10 · `ui` 196+9, `web` 74+8, `backoffice` 1321+94 · builds OK · e2e del sitio 36/36 · CI de #315 y #316: osv-scan success | HECHO |

### H2.S8 — `GruposDeBackofficeRepositorioTest.listado` intermitente (`14 · integrationTest`; falló en la CI de #315 y pasó en #316 con el mismo código)
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S8.M1 | Demostrar la causa: `listar(null, null)` ordena por `fecha_inicio DESC NULLS FIRST, codigo_publico, id` con `LIMIT 200`; la fixture pone `fecha_inicio = hoy` y un `codigo_publico` aleatorio en una base compartida sin limpieza | con más de 200 grupos de hoy, algunos quedan fuera del listado | SQL contra PostgreSQL local, en transacción con `ROLLBACK`: de 300 grupos, 100 fuera del listado de 200 | HECHO |
| H2.S8.M2 | La prueba fija la `fecha_inicio` de su grupo en el futuro (`CURRENT_DATE + 3650`) antes de listar, sin tocar ninguna aserción | el grupo de la prueba siempre cae dentro de los primeros 200 | SQL: el peor `codigo_publico` entra primero · spotless/compileTestJava de `grupos` → exit 0 · `evidencia/listado-grupos-backoffice.txt` · CI de #322/#323 (head 6f9d37ed): «Los cinco corredores» success, es decir `14` pasa con la corrección · **falta** re-verificar tras el cambio posterior de H2.S8.M3 (regla 30.4) · CI de #322 (head 8a0df572, run 41000895739) y #323 (head d89387ff, run 41000899017): «Los cinco corredores» success con `14` incluido; quedó mergeada en `dev` (0d9481f2) y `test` (c3fd6259) | HECHO |
| H2.S8.M3 | La corrección no usa SQL concatenado: el verificador de seguridad la marcó en la CI de #322/#323 (`GruposDeBackofficeRepositorioTest.java:38`, prohibición 2); es un defecto mío | `verificar_seguridad.py` sin fallas | `python3 scripts/verificar_seguridad.py` → «4182 archivos de código sin patrones prohibidos» · spotlessCheck y compileTestJava de `grupos` → exit 0 con jOOQ regenerado · **falta** la CI · CI de #322 y #323: «La boveda y el esquema no divergen» y «Bóveda, seguridad, carriles y despliegue coherentes» success | HECHO |

### H2.S9 — Jobs de iOS (macOS) en rojo: `Release iOS` y `App — navegación en simulador iOS` (latentes: estaban `skipped` mientras el Frontend fallaba en `f1`)
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S9.M1 | Clasificar y, si se puede, corregir el fallo de compilación nativa | el job pasa, o queda clasificado con evidencia | Log de #315 (run 40991358281, jobs 123863328508 y 123863328471): `patrol test` → `xcodebuild build-for-testing` → `ld: framework 'Pods_Runner' not found` → `** TEST BUILD FAILED **` (exit 65), en los dos jobs y en las dos PR. En el run base de `dev` (ae38c444) ambos estaban `skipped`, así que no hay corrida verde reciente con la cual comparar. Clasificación: `ENVIRONMENT` (toolchain nativo; no lo toca ningún archivo de este trabajo) · BLOQUEADO: no hay macOS ni Xcode en la sesión para reproducirlo, y simular el contrato no aplica (no es una dependencia de otro: es un build nativo). Lo destraba quien tenga un Mac con Xcode 26.3 (`pod install` + `xcodebuild build-for-testing` de `apps/movil/ios/Runner.xcworkspace`); dueño: el de la app móvil · **resuelto por otro trabajo, no por este**: f70d6683 (#373 → `dev`, #372 → `test`, 2026-10-31) sacó ML Kit de iOS (sus pods binarios no traen arm64 de simulador; Pods-Runner excluía arm64 y Xcode 26 terminaba en `framework 'Pods_Runner' not found`). CI de #373 (head 77c30eae, run 41171213164): `Release iOS (macOS)` y `App — navegación en simulador iOS (macOS)` success. Mi clasificación `ENVIRONMENT` era errónea: la causa estaba en el Podfile/pods | HECHO |
| H2.S9.M2 | Pedido del usuario del 2026-11-06 («arregla lo de iOS en el Podfile»): comprobar si `dev` y `test` siguen necesitando un cambio de Podfile | `dev` y `test` ya traen el arreglo, o se corrige el Podfile | `git show origin/dev:apps/movil/ios/Podfile.lock \| grep -ci mlkit` → 0 y `origin/test` → 0; `terceros/` sin carpeta `ios` en ambas; CI de #373 con los dos jobs de iOS en success. **No se cambió el Podfile**: cualquier edición mía habría sido una conjetura sobre un problema ya resuelto | HECHO |

## H3 — Entrega
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | PR a `dev`, checks sin fallos, `mergeable` | PR mergeable | #315 la mergeó PabloArauzCaballero a las 02:33 UTC, con `mergeable_state: unstable`: `14 · integrationTest` (H2.S8) y los dos jobs de iOS (H2.S9) en rojo. El CA «checks sin fallos» no se cumplió | DESCARTADO · superada; confirmar con Pablo. #315 ya está mergeada en `dev` (2026-10-30; el CA «checks sin fallos» no se cumplió ese día, ver nota anterior). El estado vigente de `dev` supera el CA: CI `47980728761` en `efe586a58` con «Los cinco corredores» (integrationTest) y «Punta a punta financiero» en success (`evidencia/h3s1-prs-ya-mergeadas.txt`); los rojos de iOS/integrationTest que citaba el plan se resolvieron en trabajos posteriores (p. ej. `2026-12-07-intermitentes-cu64-cu11`) |
| H3.S1.M2 | Mismo cambio a `test` (rama propia desde `test`, cherry-pick) | PR mergeable | #316, mergeada a las 02:33 UTC en las mismas condiciones | DESCARTADO · superada; confirmar con Pablo. #316 mergeada en `test` (2026-10-30) y `dev`→`test` se sincronizó después en `docs/trabajo/2026-12-06-sync-dev-a-test`. Misma evidencia que H3.S1.M1 |
| H3.S2.M1 | PR de seguimiento a `dev` con la corrección de H2.S8 (rama de `dev` + commit cdd79852; las PR anteriores ya estaban mergeadas) | PR mergeable con `14 · integrationTest` en verde | `pull_request_read` + checks reales · #322 mergeada en `dev` (0d9481f2) con todos los checks en success o skipped y `mergeable_state: clean` | HECHO |
| H3.S2.M2 | Gemelo hacia `test` (rama propia desde `test`, cherry-pick) | ídem | ídem · #323 mergeada en `test` (c3fd6259), mismas condiciones | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| No hay Docker: `integrationTest`, `sagaTest` y la imagen solo corren en la CI | cada iteración de Java cuesta ~25 min | agrupar cambios; usar lo que sí corre en local |
| Más rojos ocultos tras `f6` (`f7`) o tras `15` (`16`, `16b`) | trabajo no previsto | cada uno entra como microtarea nueva |
| Concurrencia con otras sesiones que escriben en `dev` | conflictos o rojos nuevos ajenos | consultar el estado antes de abrir y de mergear |

## Desvíos del plan
- Se agregaron H1.S3 (14 pruebas de `f6`), H2.S4 (5 criterios de CU-58) y H2.S5 (6 de CU-64, que llegaron con el merge de `dev` del mismo día), H2.S6 (Postman) y H2.S7 (OSV): los dos últimos aparecieron en la CI de la propia PR: no estaban en el plan, salieron al correr localmente lo que la CI no ejecutaba (`f6`, `verificar_criterios.py`). Se clasificaron como pruebas atrasadas por cambios intencionales de otras sesiones, con evidencia en cada caso.
- H2.S1 no usa «Parcial»: el CU-07 de la bóveda ya está implementado en `auditoria`; documentar el prefijo de `identidad` como un CU-07 «parcial» habría escrito el error de etiqueta como si fuera hecho.
- Mi corrida local del e2e del backoffice regeneró cientos de capturas versionadas (`docs/trabajo/**/capturas`, `evidencia/`, `apps/web/capturas`); se restauraron y no forman parte del cambio.
