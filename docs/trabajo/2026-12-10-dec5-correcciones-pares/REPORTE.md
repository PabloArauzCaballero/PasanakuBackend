> **AVANCE: 6 / 6 — 100,0 %** (plan propio de esta sesión). **Plan maestro de correcciones: 23 / 71 — 32,4 %, sin cambio de conteo**: ninguna fila par pasó a HECHO. H2.S1.M6 avanzó pero sigue A MEDIAS; H2.S1.M3, M5, M8 y M9 siguen abiertas por dependencias que no son de esta sesión.

# Reporte — correcciones, hitos pares (dec5)

- Fecha: 2026-12-10 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec5-correcciones-pares-20261210` (desde `origin/pablo/tren-20261209`, con `origin/dev` integrado sin conflictos)
- Peldaño de evidencia alcanzado: `TESTED` en `organizador`, `identidad` y `grupos` (unitarias, web e integración contra PostgreSQL 16 real en Docker, 0 fallos) y gates rc=0. **No** `VERIFIED`: no se ejercitó el camino de usuario contra el stack completo, ni consola y red, ni una caída de servicio apagando un contenedor (98.8). El recorrido `scripts/ciclo_central_recorrido.py` quedó en `WRITTEN`.
- Alcance: hitos pares del plan de correcciones. H4 no tiene filas propias (remite a anexos) y no existe H6. Filas abiertas en alcance: H2.S1.M3, M5, M6, M8, M9. Se ejecutó M6; las otras cuatro quedan como están, con la razón escrita en el plan maestro.
- Decisión citada: **D25** (Pablo, 2026-12-09, `docs/trabajo/2026-12-09-decisiones-pablo-2/DECISIONES.md`). Para lo que D25 no dice (CU-93 y `publicidad`) se tomó la opción recomendada del plan `2026-12-09-dec4-correcciones` (ver Decisiones).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | `organizador` 2.0.0: 17 operaciones (15 rutas) de CU-90/91/92 fuera del contrato y del código; ausencia probada (404 con sesión y 0 interacciones, 401 sin sesión) | `./gradlew :servicios:organizador:test :servicios:organizador:webTest :servicios:organizador:integrationTest` | PASS 15 / 62 / 53, 0 fallos: `evidencia/h1s1m1-organizador.txt` |
| H1.S1.M2 | `identidad` 2.0.0 sin `activarRolOrganizador` (firmaba el contrato retirado) | `./gradlew :servicios:identidad:test :servicios:identidad:webTest :servicios:identidad:integrationTest` | PASS 217 / 204 / 352, 0 fallos: `evidencia/h1s1m2-identidad.txt` |
| H1.S1.M3 | Clientes dart, mocks del simulador (18 ejemplos retirados), postman, catálogos de operaciones y de datos, matriz de pruebas regenerados; `PoliticaDeAcceso`, `verificar_pruebas_web.py` y el recorrido del ciclo central ajustados | `spotlessApply testBarrido generateOpenApiClients`, 8 verificadores y 8 generadores de Python | PASS, rc=0; matriz negativa 104→98: `evidencia/h1s1m3-gates.txt` |
| H1.S1.M4 | ADR-072 y plan maestro (filas M3, M5, M6, M8, M9) actualizados | `python3 .claude/hooks/plan_status.py` | 23/71 (maestro), 6/6 (este plan) |
| H1.S1.M5 | `grupos` sin el cliente muerto hacia `organizador`: llamaba por ruta a `/organizadores/{id}/habilitacion`, retirada; ningún código de producción lo usaba | `./gradlew :servicios:grupos:test :servicios:grupos:webTest :servicios:grupos:integrationTest` | PASS 146 / 193 / 391, 0 fallos: `evidencia/h1s1m5-grupos-cliente-muerto.txt` |
| H2.S1.M1 | Reconfirmado por `grep` que M3/M9 no se pueden retirar sin tocar tres servicios a la vez | `grep -rn 'RESERVA_RESPALDO…'` | `evidencia/h2s1m1-uso-vivo.txt` |

## A medias
### H2.S1.M6 (plan maestro) — organizador profesional (D25)
- **Qué anda:** nadie puede postularse, habilitarse, firmar contrato de organizador ni evaluar desempeño: las rutas responden 404 (probado), ningún servicio las llama (`grep` sin resultados en `servicios/`, `apps/`, `packages/`, `despliegue/`). Siguen funcionando CU-93, CU-95/96 y `consultarEstadoDeOrganizador` (prueba de contrato del productor `EstadoDeOrganizadoresWebTest` y del consumidor `publicidad` en verde). Crear un grupo con KYC aprobado ya no exigía organizador (`grupos` 3.0.0).
- **Qué no anda:** (1) `publicidad` sigue preguntando por el estado de un `organizador` (un anunciante cuelga de `organizador_id`), así que no se puede dar de alta un anunciante para quien nunca fue organizador. (2) Siguen las tablas, el rol `ORGANIZADOR` y las semillas `17-organizador-y-emparejamiento.sql`. (3) `scripts/generar_compose.py` conserva dos diccionarios con `ORGANIZADOR_SERVICIO_*` por omisión; el compose desplegado ya no las emite.
- **Qué falta exactamente:** decidir la clave del anunciante en `publicidad` (reemplazar «organizador habilitado» por «creador del grupo con KYC aprobado» cambia una clave y es decisión de producto); `CONTRAER_*` con respaldo restaurado y conteo previo (regla 97.3.6, lo aplica Pablo); retirar `ORGANIZADOR_SERVICIO_*` de los diccionarios de `scripts/generar_compose.py`; actualizar la narrativa de `docs/entidades` y `docs/CasosDeUso/CU-90..92`; correr `yarn typecheck`/`test:front` del backoffice y `flutter analyze`.
- **Dónde quedó:** rama `claude/dec5-correcciones-pares-20261210`, compila, todo lo anterior en verde.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H2.S1.M3 | A MEDIAS | Cuenta propia del fondo para el recargo por mora (DECISION_REQUIRED, contabilidad/Pablo) y su implementación en H3.S3.M4 (hito impar, otra sesión). Hallazgo nuevo: `RESERVA_RESPALDO` ya la usan también `garantia` y `entregas` (D23/D24), no solo el recargo: renombrarla toca tres servicios. Consulta de asientos 9.x en TEST: la corre Pablo |
| H2.S1.M5 | A MEDIAS | `DROP COLUMN` con respaldo verificado (Pablo, 97.3.6) y regenerar la bóveda `docs/Modelos` |
| H2.S1.M8 | TODO | Los caminos sustitutos de H3.S2/H3.S3 (entrega, fondeo y desembolso automáticos), de la sesión de hitos impares. Retirar las aprobaciones antes deja el circuito sin camino |
| H2.S1.M9 | TODO | H3.S3.M4 (modelo A): el recargo por mora usa hoy `DestinoDelCobro.FONDO_GARANTIA` y `monto_cubierto_garantia` |

Por qué M3/M8/M9 no se cerraron simulando el contrato (regla 65): lo que esas filas piden es **retirar código vivo que H3 reemplaza**, no consumir un contrato que falta. No hay un servicio ajeno que doblar: el trabajo faltante es de la fila H3 correspondiente (y, en M3, una decisión de contabilidad). Por eso se dejan abiertas y no como BLOQUEADO/DESCARTADO.

## Evidencia
```text
evidencia/h1s1m1-organizador.txt            organizador 2.0.0: test 15 · webTest 62 · integrationTest 53
evidencia/h1s1m2-identidad.txt              identidad 2.0.0: test 217 · webTest 204 · integrationTest 352
evidencia/h1s1m3-gates.txt                  generadores, verificadores, testBarrido y suites (publicidad post-merge; las demas pre-merge, ver nota)
evidencia/h1s1m5-grupos-cliente-muerto.txt  grupos: test 146 · webTest 193 · integrationTest 391
evidencia/h2s1m1-uso-vivo.txt               grep del uso vivo de RESERVA_RESPALDO / monto_cubierto_garantia
```
Extracto de `h1s1m3-gates.txt` (post-merge): `verificar_criterios.py` rc=0 «Sin divergencias entre la boveda y el codigo»; `verificar_matriz_negativa.py` rc=0 `TOTAL con=185 huecos=98` (era 104); `verificar_seguridad.py` rc=0 «TODO OK · 16 aviso(s)»; `verificar_contratos_limites.py`, `verificar_pruebas_web.py`, `inventario_endpoints.py --check` (492 endpoints, 0 hallazgos), `validar_flujos.py` rc=0; `./gradlew spotlessApply testBarrido generateOpenApiClients` BUILD SUCCESSFUL.

Entorno: PostgreSQL 16 en Docker (`mirror.gcr.io/library/postgres:16`, esquema con `sql/aplicar.sql`) en el puerto 5433 para `generateJooq`, y la imagen etiquetada `postgres:16` con `TESTCONTAINERS_RYUK_DISABLED=true` para Testcontainers.

## No cubierto
- **Sin ejercitar contra el stack real:** ninguna llamada HTTP real entre servicios. `scripts/ciclo_central_recorrido.py` (paso P2) se reescribió para D25 pero no se corrió (necesita Kong y los 17 servicios).
- **Peldaño 98.8 sin cumplir:** no hubo prueba de caída apagando un contenedor, ni traza con `correlationId` cruzando servicios, ni prueba de mensaje duplicado. El cambio **retira** rutas; no agrega un salto nuevo, pero la regla pide haber roto algo a propósito y no se hizo.
- **Frontends:** `yarn typecheck`/`test:front` del backoffice y `flutter analyze` no se corrieron (el worktree no tiene `node_modules` ni `flutter`). Solo cambiaron `operaciones.json` (generado) y el cliente dart generado.
- Tras integrar `origin/dev` **solo `publicidad` (test 107, webTest 130, integrationTest 219) se volvió a ejecutar**. Las suites de `organizador`, `identidad` y `grupos` son las corridas previas al merge (Gradle las dio por vigentes porque el merge no tocó esos servicios: `git diff --name-only` de la integración no lista ningún archivo de `organizador`, `identidad`, `grupos`, `sql/` ni de contratos). Es evidencia válida para el código tocado, pero no es una corrida sobre el árbol final.
- Código muerto que quedó dentro de repositorios que sobreviven: `AutomatizacionRepositorio.ejecucionesDe/aTarea` y varios `ClienteConCircuito` (preexistente, fuera de alcance, no se tocó).
- `docs/catalogo-de-datos.md` aún nombra, en la narrativa derivada de `docs/entidades/*.md`, operaciones retiradas de la propia ficha (8 menciones): se corrige al retirar las tablas.

## Desvíos del plan
- Se agregó H1.S1.M5 (cliente muerto de `grupos`) durante la ejecución: apareció porque `grupos` lo llamaba por **ruta**, no por `operationId`, y la búsqueda inicial era por `operationId`. Con CA y DoD propios, antes de ejecutarlo.
- El primer `catalogo_de_datos.py --escribir` no mostró diff; el definitivo, tras integrar `origin/dev`, sí (−585 líneas del JSON, solo operaciones retiradas). Quedó regenerado e idempotente (segunda corrida sin diff).
- `PoliticaDeAcceso` conservaba la entrada de `activarRolOrganizador`; `MatrizDeAutorizacionContratoTest` (`contractTest`, que yo no había corrido: corrí `test`) lo detectó en CI. Quitada; `./gradlew contractTest` completo rc=0.
- Mi corrida local de `generar_compose.py` fue sin `--coolify`, así que no regeneró `docker-compose.coolify.yml`; el gate «La boveda y el esquema no divergen» del PR lo detectó (quitó `URL_ORGANIZADOR`, `URL_KYC`, `URL_IDENTIDAD` y `ORGANIZADOR_SERVICIO_*` del servicio organizador/grupos). Corregido con `--coolify`.
- El árbol de trabajo original (`/home/user/PasanakuBackend`) tenía `gradlew.bat` modificado por el entorno y descartarlo se denegó: se trabajó en un worktree aparte (`/home/user/wt-pares`) sin tocar ese archivo.

## Riesgos residuales
- **Seguridad (90.6, área «autenticación, roles y permisos»):** amenaza: que una ruta de habilitación retirada reviva por un controlador olvidado y un participante se otorgue el rol `ORGANIZADOR`. Control: las rutas ya no existen en el contrato ni en el código; `OrganizadorFueraDelContratoWebTest` (34 casos) y `UsuariosAutorizacionNegativaWebTest.rolOrganizadorYaNoExiste` lo prueban. Riesgo residual: el rol `ORGANIZADOR` y sus permisos siguen en la base y en semillas hasta `CONTRAER_*`; quien ya lo tiene lo conserva.
- Un cliente desplegado con la versión vieja de la app móvil que llame a las rutas retiradas recibe 404 (no 410): D25 y el plan dec4 no piden un mensaje de actualización para estas rutas, a diferencia de `cobrarAporte` (D28). Nadie las llamaba según `grep` de `apps/`.
- Compatibilidad: `organizador` 2.0.0 e `identidad` 2.0.0 son cambios incompatibles de contrato. Orden de despliegue: ningún consumidor interno las usa, así que no impone orden entre servicios; el gateway no cambia (el prefijo `/organizadores` sigue por CU-93).

## Decisiones y ambigüedades
- **CU-93 y destino de `publicidad` (D25 no lo dice).** Supuesto tomado, por instrucción de la sesión («opción recomendada»): conservar CU-93 por la regla 91.4.3 (la ruta de apelación debe existir), retirar CU-90/91/92, conservar `consultarEstadoDeOrganizador` para `publicidad`. A confirmar con Pablo; es la misma recomendación que dejó `2026-12-09-dec4-correcciones`.
- **Tope de grupos por creador:** sigue sin existir (la fuente era la habilitación; no hay fuente nueva, regla 97.5.4). A confirmar con Pablo (ya registrado en ADR-072).
- **Retiro con 404 y no con 410** para las 17 operaciones: se siguió el precedente `garantia` 3.0.0 / `RespaldoFueraDelContratoWebTest` (nadie las llamaba). A confirmar con Pablo si la app desplegada exige 410.
- **Cuenta lógica del recargo por mora** (`RESERVA_RESPALDO`): sigue DECISION_REQUIRED a contabilidad/Pablo y ahora se sabe que afecta a `garantia`, `entregas` y `nucleo-financiero`.
