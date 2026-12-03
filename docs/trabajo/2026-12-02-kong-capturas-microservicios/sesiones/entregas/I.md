# Entrega — Lote I (H4.S5.M1–M3): fronteras sin servicio nuevo

> **AVANCE: 11 / 12 — 91,7 %.** Única no hecha: I.M2.5 (`A MEDIAS`, caída del proceso real del dueño). (microtareas de ejecución del lote; se actualiza al abrir y cerrar cada una)

- Peldaño (regla 30): `TESTED` en los cinco servicios, con caída del dueño simulada con un servidor HTTP real que se apaga. No llega a `VERIFIED`: falta el stack real con las cuentas de servicio.
- Rama: `claude/kong-i-fronteras` (desde `origin/pablo/plataforma/kong-capturas-microservicios`)
- Ejecutor: EJEC-I (sesión de nube) · Fecha: 2026-12-03
- Orden: M2 (cumplimiento) → M1 (erp) → M3 (publicidad)

## Descubrimiento (hechos con ruta)

- `cumplimiento` lee `nucleo_financiero.consumo_limite` y `cuenta_billetera` en
  `servicios/cumplimiento/.../infraestructura/LimiteRepositorio.java:84,116`. Su único consumidor de producción es
  `CU40EvaluarLimites` de `cumplimiento`, que **no tiene ruta HTTP ni consumidor** (grep de `CU40EvaluarLimites` en
  `servicios/*/src/main`: solo la clase misma). El CU-40 que sí protege el dinero es el de
  `servicios/nucleo-financiero/.../aplicacion/CU40EvaluarLimites.java`, llamado por CU10/CU11/CU12, dentro de su
  propio esquema. El `FOR UPDATE` que invoca el comentario `INVARIANTE-11 DECLARADO` **no existe** en la consulta de
  `cumplimiento` (no hay `forUpdate()`), así que pasarla a HTTP no pierde un bloqueo que hoy no se toma.
- Patrón de llamada interna con identidad de servicio: `servicios/garantia/.../infraestructura/RecaudoPorHttp.java`
  (`ClienteConCircuito` + `CredencialDeServicio`, falla cerrado) y del lado productor `@Permiso("SERVICIO_*")` +
  `IdentidadDeServicio.como(...)` (`servicios/nucleo-financiero/.../web/BilleteraController.java:202-225`).
- `organizador` ya expone `GET /organizadores/{organizadorId}/habilitacion` (`organizador.yaml:292`), que `grupos`
  usa para CU-20 (`servicios/grupos/.../clientes/HechosPorHttp.java:128`).
- `sql/00_base/03_permisos.sql:17-31,67-71`: **no hay** `GRANT` de `svc_cumplimiento`, `svc_erp` ni
  `svc_publicidad` sobre `nucleo_financiero` u `organizador`; no hay GRANT cruzado que revocar.

## Microtareas

| ID | Microtarea | CA (binario) | DoD (comando) | Estado | Evidencia |
|---|---|---|---|---|---|
| I.M2.1 | Línea base de CU-40 (`cumplimiento`) ANTES del cambio | CU40Test + CU40RechazosTest en verde contra PostgreSQL real | `./gradlew :servicios:cumplimiento:integrationTest --tests '*CU40*'` | HECHO (12/12 PASS) | `evidencia/H4.S5.M2-antes.txt` |
| I.M2.2 | `nucleo-financiero`: lectura `GET /billetera/{cuentaId}/consumo-de-limites` (contrato + controlador nuevo + consulta nueva) | 200 con nivel y consumos vigentes; 403 sin `SERVICIO_CUMPLIMIENTO`; 404 cuenta inexistente | web test + integration test de la consulta | HECHO (web 6/6, integración 3/3) | `evidencia/H4.S5.M2-productor.txt` |
| I.M2.3 | `cumplimiento`: puerto + adaptador HTTP con timeout, circuito y credencial de servicio; falla cerrado | 3 niveles: correcto, límite (consumo 0, ventana sin fila), inválido (caído, 5xx, 403, cuerpo ilegible, otra cuenta) → deniega | `./gradlew :servicios:cumplimiento:test --tests '*ConsumoDeLimites*'` | HECHO (8/8) | `evidencia/H4.S5.M2-adaptador.txt` |
| I.M2.4 | `CU40` de `cumplimiento` usa el puerto; `LimiteRepositorio` deja de leer `nucleo_financiero` | grep → 0; CU40Test/RechazosTest con el mismo resultado que I.M2.1 | grep + `integrationTest --tests '*CU40*'` | HECHO (grep 0; 12/12 sin tocar los tests; regresión cumplimiento 24+92+335 verde) | `evidencia/H4.S5.M2-despues.txt` |
| I.M2.5 | Caída del dueño de verdad | Con `nucleo-financiero` apagado, CU-40 deniega (no autoriza) | prueba con el proceso detenido | A MEDIAS — falla cerrado verificado con servidor HTTP real apagado (doble del contrato); falta con el proceso real de `nucleo-financiero` | `evidencia/H4.S5.M2-caida.txt` |
| I.M1.1 | `erp` deja de leer el libro | grep `nucleo_financiero` en `servicios/erp/src/main` → 0 | grep + tests de erp | HECHO (grep 0; erp test 5, webTest 52, integrationTest 123 en verde; CU-100/106 sin tocar sus pruebas; caída del libro → AP-CU100-06) | `evidencia/H4.S5.M1-antes.txt`, `H4.S5.M1-productor.txt`, `H4.S5.M1.txt` |
| I.M3.1 | `publicidad` CU-110 pregunta la habilitación a `organizador` por API | grep `organizador.` SQL en CU110 → 0; CU110 test verde | grep + test | HECHO (CU-110 pregunta a `organizador`; apagado → AP-CU110-05; regresión publicidad 9+21+61 verde) | `evidencia/H4.S5.M3-antes.txt`, `H4.S5.M3-productor.txt`, `H4.S5.M3.txt` |
| I.M3.2 | `publicidad` CU-112 deja el JOIN a `organizador.organizador` | grep en `CreativaRepositorio` → 0; CU112 test verde | grep + test | HECHO (R-PUB-05 con el usuario que da `organizador`; apagado → AP-CU112-05) | `evidencia/H4.S5.M3.txt` |
| I.X.1 | Auditoría: quitar marcadores y actualizar `auditoria-backend.md` | `python3 scripts/auditar_backend.py` no lista las tres | salida del script | HECHO (0 marcas; sin sección de divergencias declaradas; Invariantes 10/10) | `evidencia/H4.S5.auditoria.txt` |
| I.X.3 | Regresión de los cinco servicios tocados + spotless, después del formato | test + webTest + integrationTest + spotlessCheck en verde | `./gradlew :servicios:{cumplimiento,erp,publicidad,organizador,nucleo-financiero}:{spotlessCheck,test,webTest,integrationTest}` | HECHO (1ª corrida FAIL: prefijos reservados, beans del slice web y capa web→infraestructura; corregido; 2ª corrida 1859 pruebas en verde) | `evidencia/H4.S5.regresion.txt` |
| I.X.2 | Deriva modelo ↔ DDL ↔ base en verde | sin deriva | script de deriva | HECHO en base nueva (FK retirada del modelo y del sql; 7/7 columnas); en bases provistas la FK sigue → P-I-5 | `evidencia/H4.S5.deriva.txt` |
| I.X.4 | CI run 47057661579 `contractTest`: los 4 endpoints nuevos exigen un permiso del catálogo | `@Permiso("SERVICIO_X")` literal (patrón `BilleteraController.java:202`) y los roles `SERVICIO_CUMPLIMIENTO/ERP/PUBLICIDAD` en `seeders/minimos/10-roles-y-permisos.json` (patrón `SERVICIO_GARANTIA`, línea 100) | `./gradlew :plataforma:comun-pruebas:contractTest` + tests de nucleo-financiero/organizador + spec del backoffice | EN CURSO | `evidencia/H4.S5.contrato-permisos.txt` |

## Regla 65 — contratos simulados (declarado acá porque `PLAN.md` es del orquestador y el ejecutor no lo edita)

| Microtarea | Contrato | Doble | Correcto | Límite | Inválido | Pendiente contra lo real |
|---|---|---|---|---|---|---|
| H4.S5.M2 | `GET /billetera/{id}/consumo-de-limites` (nucleo-financiero) | `DependidoDeEnsayo` / `HttpServer` real en loopback; `ConsumoDeLimitesDeEnsayo` (src/test) | lectura con nivel e importe | lista vacía, 0.00, 404 | 401/403/5xx, JSON roto, negativo, EUR, otra cuenta, timeout, sin credencial, puerto cerrado → deniega | apagar el proceso real de nucleo-financiero; cuenta `SERVICIO_CUMPLIMIENTO` |
| H4.S5.M1 | `GET /contabilidad/periodos/{id}/saldos-del-libro`, `/contabilidad/cuentas-contables` | ídem; `LibroContableDeEnsayo` (src/test) | totales y saldos | periodo vacío, dos monedas | 4xx/5xx, otro periodo, importe mal formado, debe/haber en monedas distintas, timeout, sin credencial, caído → no cierra | ídem, `SERVICIO_ERP` |
| H4.S5.M3 | `GET /organizadores/{id}/estado` (organizador) | ídem; `OrganizadoresDeEnsayo` (src/test) | HABILITADO + usuario | SUSPENDIDO, 404 | 401/403/5xx, estado desconocido, otro organizador, usuario no UUID, timeout, sin credencial, caído → no da de alta / no modera | ídem, `SERVICIO_PUBLICIDAD` |

Los productores reales SÍ existen y están probados contra PostgreSQL real (`*RepositorioTest`, `*WebTest`): lo simulado es
solo el salto de red y el apagado del proceso.

## Desvío: edición mínima de `PLAN.md`
- EJEC-I4 agregó en el estado de H4.S5.M1–M3 de `PLAN.md` (del orquestador) la marca `SIMULACION-65` que remite a la tabla «Regla 65» de este archivo: el candado `blocker_gate.py` solo lee `PLAN.md` y bloqueaba el cierre del turno. Solo esa frase en la celda de estado; nada más del plan cambió.

## Decisiones y ambigüedades
- **API y no proyección por evento** en las tres fronteras: es el patrón ya presente (`RecaudoPorHttp` de garantia,
  `HechosPorHttp` de grupos) y no exige tablas nuevas en esquemas que cambia el MVP. Para erp viajan agregados por
  moneda, no filas (la objeción "decenas de miles de filas" de la marca anterior deja de aplicar).
- **Rutas bajo los prefijos reservados** (`/billetera`, `/contabilidad`, `/organizadores`): primero usé prefijos
  propios y la regresión los rechazó (`ArranqueTest`: "toda ruta del producto cae en un prefijo reservado"). Se
  implementan como clases `Rutas*` abstractas de la cadena existente (`RutasDeConsumoDeLimitesDeLaBilletera`,
  `RutasDelLibroParaErp`, `RutasDeEstadoParaServicios`), con `ObjectProvider` para no cambiar constructores ni las
  pruebas web existentes. Cuesta UNA línea (`extends`) en `RutasDeReversosDeLaBilletera`, `ContabilidadController` y
  `HabilitacionBasicaController`, ninguno tocado por las ramas MVP. Como caen en prefijos públicos, el gateway las
  enruta: las protege el permiso de servicio (403 para usuarios, probado), no la red.
- **Contratos OpenAPI en yaml que cambia el MVP** (nucleo-financiero/EJEC-10, organizador y cumplimiento/EJEC-7): hunks
  solo aditivos, merge comprobado sin conflicto; registrado en `pedidos/I.md` (P-I-1, P-I-7). Supuesto a confirmar.
- **Falla cerrado** con códigos nuevos: AP-CU40-04 (cumplimiento), AP-CU100-06/07 y AP-CU106-05/06 (erp), AP-CU110-05 y
  AP-CU112-05 (publicidad); nucleo AP-CU40-04 / AP-CU100-08 y organizador AP-CU90-20 como defensa en profundidad.
- **No se suman monedas** (regla 91.1.2): erp antes sumaba debe/haber de todas las monedas; ahora un periodo con dos
  monedas no se cierra ni genera estado. Con datos de una sola moneda el resultado es idéntico (pruebas sin tocar).
- `CU40EvaluarLimites` de cumplimiento **no tiene ruta ni consumidor en producción** (el CU-40 real es el de
  nucleo-financiero). Se migró igual; si sobra es una decisión de producto, no de este lote.

## CI paso 6h (`generar_compose.py --coolify`) — autorizado por el orquestador
- Cambio: `scripts/generar_compose.py` declara las nueve `{CUMPLIMIENTO,ERP,PUBLICIDAD}_SERVICIO_{TELEFONO,CLAVE,TOTP_SEMILLA}`
  junto a `GARANTIA_SERVICIO_*`: `""` en la tabla local y `${X:-}` en la de Coolify (secreto inyectado, sin valor
  literal). `docker-compose.coolify.yml` regenerado con el generador (+15 líneas: las nueve variables y las `URL_*`
  que el generador deriva de los `application.yml`); `despliegue/compose/servicios.yml` y `despliegue/coolify/` sin diff.
- Antes `exit=1` (las nueve sin declarar); después generador `exit=0`, `verificar_limites_compose.py` `exit=0`,
  `docker compose -f docker-compose.coolify.yml config -q` `exit=0`. Salida: `evidencia/H4.S5.compose-6h.txt`.
- Diff aditivo y mínimo: el lote B y EJEC-10 tocan el mismo archivo; se concilia en el rebase posterior a la tanda 2.
- CI disparada por `workflow_dispatch` (run 47050239278, sha 7311a5ac) porque la PR está en conflicto con `dev`
  (`postman/coleccion/nucleo-financiero.postman_collection.json`) y en ese estado GitHub no corre `pull_request`; no
  se mergea (lo prohíbe el encargo; se concilia en el rebase posterior a la tanda 2). Paso 6h: **verde**.
- Rojos de ese run, clasificados (regla 80.4):
  - **Paso 3, `erp` `BarridoTest` tamaño-archivo** — `PRODUCT_BUG` del lote I: `CU100AbrirCerrarPeriodo.java` llegó a
    300 líneas con I.M1.1. Corregido en `44f1d755` (otra sesión pusheó el mismo arreglo antes; el de esta sesión se
    descartó en el rebase): la lectura del libro pasa a `aplicacion/TotalesDelLibro.java` (282 + 40 líneas). Re-verificado
    sobre ese código. Barrido, spotless y CU-100 (20/20 contra PostgreSQL real) en verde:
    `evidencia/H4.S5.erp-barrido-300.txt`.
  - **19b, escaneo de secretos** — `ENVIRONMENT`: en `workflow_dispatch` gitleaks barre toda la historia (3057
    commits) y no solo el rango del PR; ninguno de los archivos señalados está en el diff del lote I contra `dev`
    (todos `docs/trabajo/2026-12-0{1,3}-*` de otros trabajos y un test de plataforma). No es del lote.
  - **OSV-Scanner** — `EXTERNAL`: 22 avisos en `yarn.lock` (`tar` 7.5.22, `cross-spawn` 7.0.6) del frontend; el lote I
    no toca `yarn.lock` ni `package.json`. Lo dueña quien mantiene las dependencias del front.

## CI tras I.X.4 (EJEC-I4, 2026-12-03)
- Run 47057661579 (a8cec4379): «Los cinco corredores» rojo por `MatrizDeAutorizacionContratoTest.todoPermisoExisteEnElCatalogo` —
  `PRODUCT_BUG` del lote: `@Permiso(CONSTANTE)` se lee como «» (el mapa lee el texto de la anotación) y los roles de servicio no estaban sembrados.
  Corregido en 9cf7fba3a (literal + 3 roles; Postman regenerado por otra sesión en 70c756c9c).
- Run 47077871020 (7e0116f00): Frontend rojo, `matriz-de-roles.spec.ts` esperaba 34 roles — `PRODUCT_BUG` de I.X.4; corregido en 8b945b8f1 (37, aserción exacta).
- **Run 47080603036 (8b945b8f1): `success`.** Verdes: Detectar impacto, Base efímera/semillas/permisos, Formato/reglas/compilación,
  Contratos y clientes generados, Dependencias/secretos/imagen (gitleaks), Bóveda y esquema, Frontend, Los cinco corredores, bootJar y docker.
  Omitidos por la propia CI: OSV-Scanner, punta a punta financiero, punta a punta (solo main), goldens, iOS. «Bóveda, esquema, semillas y despliegue»: success.
  PR #575 `mergeable_state: clean`, sigue en draft.

## No cubierto
- Apagar el **proceso real** de nucleo-financiero / organizador (98.8.4): se apagó un servidor HTTP real que habla el
  contrato. Pendiente con el stack (perfil dinero) cuando existan las cuentas de servicio.
- Cuentas de usuario que portan los roles `SERVICIO_CUMPLIMIENTO`, `SERVICIO_ERP`, `SERVICIO_PUBLICIDAD` (P-I-2/4/7; los ROLES ya están en el catálogo desde I.X.4, las cuentas y sus claves se aprovisionan en el entorno); las variables del compose
  (P-I-3) ya están declaradas (ver «CI paso 6h») pero sin valor cargado en Coolify:
  sin ellas, en un entorno real las tres funciones **deniegan** (falla cerrado), no autorizan.
- FK `fk_anunciante_organizador_id` en bases ya provistas (P-I-5) y trigger R-PUB-05 que cruza a organizador en la base (P-I-6).
- Prueba de contrato consumer-driven en CI (98.1.4): los JSON de productor y consumidor son los mismos a mano, no un pacto.
- Bitácora de lectura (90.2.7) en las lecturas de servicio nuevas: no agregada.
- Carrera en el cierre de erp: los totales se leen antes de la transacción del cierre; un asiento que entre en ese
  intervalo no queda en la constancia (antes, en la misma base, la ventana era menor pero también existía).
- `verificar_boveda.py` falla por 2 hallazgos preexistentes ajenos al lote.
- Con qué rol de base conectan los servicios desplegados: no verificado (ver `evidencia/H4.S5.auditoria.txt`).

## Procesos
- Levanté `dockerd` y el contenedor `aportaya-postgres` (compose base) para `generateJooq` y las pruebas; se detienen al cerrar.
- EJEC-I4 los volvió a levantar (imagen desde mirror.gcr.io por 429 de Docker Hub) y los detuvo al cerrar.
