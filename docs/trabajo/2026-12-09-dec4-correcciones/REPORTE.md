> **AVANCE: 1 / 7 — 14,3 %.** (plan propio de esta sesión: 1 HECHO, 2 A MEDIAS, 2 TODO, 1 BLOQUEADO por decisión de producto, 1 DESCARTADO. Plan maestro de correcciones: sin cambio de conteo, 19 / 70)

- Fecha: 2026-12-09 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec4-correcciones-20261209` (desde `origin/dev`, con `origin/dev` integrado al final)
- Peldaño de evidencia alcanzado: `garantia` (guardián de administración del grupo) `TESTED` — pruebas dirigidas, de integración contra PostgreSQL real, web y de adaptador HTTP en verde; **no** `VERIFIED`: no se ejercitó contra el proceso real de `grupos` con un token real de administrador, ni hubo una prueba de caída de `grupos` apagando el contenedor (98.8.4). Resto de filas: `DISCOVERED`.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M7 | `origin/dev` integrado sin conflictos; gates sin diff ni rojos | `verificar_criterios.py`, `generar_ddl.py`, `catalogo_de_datos.py --escribir`, `inyectar_metadata.py`, `generar_catalogo_operaciones.py`, `generar_postman.py`, `verificar_matriz_negativa.py` (+`--self-test`), `verificar_seguridad.py`; `./gradlew spotlessApply testBarrido generateOpenApiClients :servicios:garantia:webTest` | PASS, rc=0 en todos; generadores sin diff (`evidencia/gates-post-merge.txt`, `evidencia/gates-java.txt`) |

## A medias
### H1.S1.M2 — BOLA en `garantia` (H1.S2.M3 del plan maestro)
- **Qué anda:** aprobar y ejecutar un reemplazo, e iniciar y cerrar una disolución, ya no se pueden hacer sobre un grupo ajeno. Antes solo exigían el permiso global `GRUPO_ADMINISTRAR` (cualquier rol `ORGANIZADOR` podía cerrar la disolución de otro grupo, verificado leyendo `CU67DisolverGrupo.cerrar` y `CU66ReemplazarParticipante.aprobar/ejecutar`: ninguno comprobaba el grupo). Ahora `AdministradorDelGrupo` (`garantia/aplicacion`) saca el grupo de la fila del recurso, le pregunta a `grupos` por el puerto `AdministracionDelGrupo` (adaptador `AdministracionPorHttp`, circuito y timeout; reusa `GET /grupos/participaciones` con el token de la persona y lee `esOrganizador`; sin endpoint nuevo), y responde 404 `AP-CU66-05`/`AP-CU67-05` igual que con un recurso inexistente (D4), o 503 `AP-CU66-06`/`AP-CU67-06` con `Retry-After` si `grupos` no responde (falla cerrado). Backoffice y sistema no se preguntan. Pruebas: `CUAdministradorDelGrupoTest` 5/5 contra PostgreSQL real con doble del puerto en tres niveles (correcto, límite: administra otro grupo / recurso inexistente / backoffice / sistema, inválido: `grupos` caído); `AdministracionPorHttpTest` 5/5 contra servidor HTTP local con el pacto (correcto, límite, 500/401/ilegible/lento/apagado); `AdministracionDelGrupoWebTest` 4/4 (404 y 503 sin invocar el caso de uso). Mutación: quitar la llamada del guardián en `cerrarDisolucion` hace fallar 2 pruebas web (`evidencia/h1s1m2-mutacion-sin-guardian.txt`). Regresión de `garantia`: test 74, webTest 69, integrationTest 145, 0 fallos (`evidencia/h1s1m2-garantia-regresion.txt`). Matriz negativa: `garantia` 6→2.
- **Qué no anda:** `levantarRestriccion` sigue con el permiso global (ver Decisiones); `devolverFondo` responde 410 y no tiene prueba de objeto ajeno que el escáner reconozca; `entregas.anotarRespuestaDesembolso` (410) y 3 de `aportes` (`cobroDeCuotaRetirado` 410, webhook firmado, `pagarCuotaConSaldo`) siguen como hueco del escáner.
- **Qué falta exactamente:** (1) prueba contra el proceso real de `grupos` con el token de un administrador legítimo: el contrato exige el permiso `PARTICIPANTE` en `listarMisParticipaciones` y no se verificó que el token de quien tiene `GRUPO_ADMINISTRAR` lo lleve; si no lo llevara, un administrador legítimo recibiría 503. (2) Prueba de caída de `grupos` apagando el contenedor y traza con `correlationId` (98.8.4–5). (3) Decidir `levantarRestriccion`.
- **Dónde quedó:** rama `claude/dec4-correcciones-20261209`, compila, todo lo anterior en verde.

### H1.S1.M4 — Matriz negativa: resto de huecos y tope
- **Qué anda:** el escáner suma una tercera fuente de cobertura, auditable: operación → método del caso de uso que llama su controlador (par receptor+método, p. ej. `cu156.bloquear`) → prueba contra la base real que llama ese mismo par DENTRO del `assertThatThrownBy` con un actor ajeno y espera `NoEncontrado`/denegado. Cada vínculo queda listado en `docs/auditoria-produccion/matriz-negativa.md`; self-test en tres niveles (`evidencia/h1s1m2-matriz.txt`). Sumó 9 operaciones (`conversaciones` 7, `publicidad` 2) y el tope bajó 117→104 con `--bajar-tope`.
- **Qué no anda:** 104 huecos siguen sin prueba reconocida (`publicidad` 21, `identidad` 13, `conversaciones` 9, `grupos` 9, `organizador` 8, `auditoria` 8, `transparencia` 8, `tarifas` 6, `cumplimiento` 5, `erp` 5, `aportes` 3, `garantia` 2, otros). Es un inventario estático: no ejecuta nada.
- **Qué falta exactamente:** leer el caso de uso de cada hueco, confirmar si el control existe y escribir la prueba con actor ajeno; los de back-office (`erp`, `auditoria`, `tarifas`, `transparencia`) son por permiso y no por objeto de persona: hace falta una lista declarada de excepciones con justificación (el verificador aún no la soporta). Dos vínculos por nombre de método se revisan a mano al agregarlos.
- **Dónde quedó:** misma rama, `verificar_matriz_negativa.py` rc=0.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M1 | DESCARTADO | Duplicada de lo cerrado en dec3-correcciones-c (stack local con 17 readiness UP). `minio` no se puede traer: `quay.io` por el proxy del sandbox y el mirror no lo tiene (`evidencia/h1s1m1-minio.txt`). No se cambió el compose de producción por una limitación del sandbox |
| H1.S1.M3 | TODO | No se empezó: `grupos` 9, `identidad` 13, `inversiones` 2, `nucleo-financiero` 2, `cumplimiento` 5, `kyc` 1 |
| H1.S1.M5 | BLOQUEADO (DECISION_REQUIRED, producto) | Pablo: D25 no dice qué pasa con CU-93 (la regla 91.4.3 exige que la ruta de apelación exista) ni con `publicidad`, que consume `consultarEstadoDeOrganizador`. Recomendación abajo |
| H1.S1.M6 | TODO | La lectura de `diasMora`/`montoInvolucrado`/posiciones y de las deducciones (D23) la construyen H3.S2/H3.S3 (sesión b); hacerlo aquí duplica el puerto |
| H2.S1.M8, H2.S1.M9 (plan maestro) | TODO | Dependen del recargo por mora automático de la sesión b (`DestinoDelCobro.FONDO_GARANTIA`, `monto_cubierto_garantia` los usa el flujo vivo) |
| H2.S1.M3, M5, M7 (plan maestro) | A MEDIAS | `DROP COLUMN`/consulta de asientos 9.x en TEST con respaldo verificado: lo aplica Pablo (97.3.6); sigue DECISION_REQUIRED la cuenta propia del fondo para el recargo por mora |
| H3.S8.M7 | BLOQUEADO | De Cumplimiento: no se tocó |

## Evidencia
```text
evidencia/h1s1m1-minio.txt                    intentos de traer minio (quay.io 401, mirror 404/429)
evidencia/h1s1m2-matriz.txt                   self-test de la matriz (6 PASS) y huecos por servicio (TOTAL con=189 huecos=104)
evidencia/h1s1m2-garantia-regresion.txt       garantia:test 74 · webTest 69 · integrationTest 145 · 0 fallos; 3 clases nuevas 5/4/5 verdes
evidencia/h1s1m2-mutacion-sin-guardian.txt    sin el guardián, 2 pruebas web fallan (503 esperado → 500; 404 esperado → 500)
evidencia/ddl-aplicar-1.txt                   DDL aplicado en PostgreSQL 16 desechable (rc=0) para jOOQ y Testcontainers
evidencia/gates-post-merge.txt, gates-java.txt  generadores sin diff, verificar_criterios sin divergencias, spotlessApply/testBarrido/generateOpenApiClients rc=0
```

## No cubierto
- Contrato real contra `grupos`: `AdministracionPorHttp` solo se probó contra un servidor local que sirve el pacto; no contra el proceso de `grupos` ni con token real (ver «Qué falta»).
- Caída de `grupos` ejercitada de verdad (contenedor apagado) y traza con `correlationId` entre `garantia` y `grupos` (98.8.4–5).
- Segunda corrida del DDL: se aplicó una vez a la base desechable para compilar; no hay cambio de esquema en este trabajo, por eso no hay verificación de deriva propia (97.2): los generadores salieron sin diff.
- Ninguna prueba visual: no hay cambio de interfaz.
- `webTest` post-merge de `garantia` vino de caché de Gradle (entradas sin cambio tras el merge), no de una corrida nueva; la corrida real está en `h1s1m2-garantia-regresion.txt`.

## Desvíos del plan
- H1.S1.M1 se descartó (ver arriba). H1.S1.M2 se acotó a `garantia`: `entregas` y `aportes` no tenían un control faltante que arreglar, sus huecos son 410, webhook firmado o un ayudante de ruta que el escáner no lee.
- Se añadió al escáner la tercera fuente de cobertura (no estaba en el plan) porque sin ella los huecos de `conversaciones` y `publicidad` estaban sobrecontados.
- El árbol principal tenía un cambio local ajeno (`gradlew.bat`, solo fin de línea); se trabajó en un worktree aparte y no se tocó.

## Riesgos residuales
- Si el token de un administrador no lleva el permiso `PARTICIPANTE`, el guardián da 503 a administradores legítimos (falla cerrado, sin pérdida de dinero, pero bloquea la operación). Probar antes de desplegar.
- El vínculo del escáner es por nombre de método y puede sobreestimar cobertura; por eso se lista en la matriz y se revisó a mano (9 vínculos).
- `levantarRestriccion` sigue aceptando a cualquier titular de `GRUPO_ADMINISTRAR` sobre la restricción de cualquier persona.

## Decisiones y ambigüedades
- **D4** (404 sin revelar existencia) se aplicó a los cuatro endpoints; los códigos `AP-CU66-05/06` y `AP-CU67-05/06` son nuevos y están en los CU y el OpenAPI (D4 pedía «sin código nuevo» para CU-03; aquí el 404 necesita su código documentado). Confirmar con Pablo si prefiere reutilizar uno existente.
- **`levantarRestriccion`** (DECISION_REQUIRED, Pablo/Riesgos): la restricción es de una persona en toda la plataforma. Recomendación: que la levante Riesgos/backoffice (permiso propio), no el administrador de un grupo.
- **H1.S1.M5** (DECISION_REQUIRED, Pablo): recomendación: conservar CU-93 (sanción y apelación) por la regla 91.4.3; retirar CU-90/91/92 con 410 y contrato `organizador` v2; que `publicidad` pregunte por el creador del grupo con KYC aprobado y no por la habilitación; `CONTRAER_*` con respaldo lo aplica Pablo. No se ejecutó porque son 46 clases y 37 pruebas y el destino de `publicidad` es producto.
- Datos: ninguna salida pegada contiene datos de personas; los identificadores de las pruebas son sintéticos.
