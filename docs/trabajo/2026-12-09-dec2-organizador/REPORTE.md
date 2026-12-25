> **AVANCE: 7 / 9 — 77,8 %.**

# Reporte — D25: retiro del organizador profesional

- Fecha: 2026-12-09 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec2-organizador-20261209` (fusionada con `origin/dev`, sin rebase)
- Peldaño de evidencia alcanzado, por área: `grupos` (CU-20) **TESTED** (tests de integración contra Postgres real + web con mocks de los servicios vecinos; no se ejercitó el camino extremo a extremo con todos los servicios) · backoffice **TESTED** · app móvil **TESTED** (sin prueba visual: ver «No cubierto»). El peldaño del trabajo es el más bajo: **TESTED**.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | `CU20CrearGrupo` y `MapeoDeAltaDeGrupo` ya no exigen organizador habilitado ni límite; el creador queda como administrador; `grupo.organizador_id` nulo | `./gradlew :servicios:grupos:test` | PASS, `evidencia/h1-junit-grupos.txt` |
| H1.S1.M2 | Sin KYC suficiente (NINGUNO / DESCONOCIDO / vacío) → 422 `AP-CU20-05` sin invocar el alta | `GruposControllerWebTest` (dentro de la suite) | PASS |
| H1.S1.M3 | Suite completa de `grupos` tras el merge con dev | `./gradlew :servicios:grupos:test` | 145 tests, 0 fallos, 0 omitidos |
| H2.S1.M1 | OpenAPI de grupos 3.0.0 (incompatible, declarado) y CU-20 actualizado | `python3 scripts/verificar_criterios.py` | «Sin divergencias entre la bóveda y el código» |
| H3.S1.M1 | Backoffice sin postulaciones ni habilitación de organizador | `yarn lint` rc=0; `yarn test:front --watch=false` | 227 archivos, 1687 tests PASS (`evidencia/h3-backoffice-*.txt`) |
| H3.S1.M2 | App móvil sin contrato ni habilitación básica; crear grupo muestra el formulario directo | `flutter analyze` / `flutter test` (8 carpetas de `test:front`) | 0 issues; 1420 tests PASS (`evidencia/h3-movil-*.txt`) |
| H4.S1.M1 | ADR-072: qué sobrevive del servicio `organizador` | archivo | escrito, estado «propuesta» |

Aceptación del pedido: «participante con KYC aprobado crea un grupo y queda administrador» → `CU20Test.elCreadorSinFilaDeOrganizadorCreaElGrupoYQuedaComoAdministrador` (no existe fila en `organizador.organizador`; el grupo nace con `organizador_id` nulo y el creador con `es_organizador`). «Sin KYC → rechazo» → `GruposControllerWebTest` (`AP-CU20-05`).

## A medias
### H2.S1.M2 — Retirar CU-90/91/92 de `docs/CasosDeUso` (y H2.S1.M6 del plan de correcciones)
- Qué anda: CU-20 sin organizador; pantallas de las dos apps retiradas; ADR-072 escrito.
- Qué no anda / no está hecho: `servicios/organizador` conserva endpoints y casos de uso CU-90/91/92, sus tablas, el rol `ORGANIZADOR` y semillas; los CU-90/91/92 siguen en `docs/CasosDeUso`; `grupos` conserva el cliente HTTP muerto hacia `organizador` (`HechosPorHttp`, métodos `organizadorHabilitado*`).
- Qué falta exactamente: (1) contrato `organizador` v2 sin CU-90/91/92 con su prueba de contrato; (2) retirar los casos de uso, controladores y tests de CU-90/91/92 del servicio; (3) `CONTRAER_*` en `scripts/modelo.py` + regenerar DDL/GRANTs/semillas/Kong/clientes, **con backup restaurado y conteo previo** (regla 97.3.6) y verificación de deriva; (4) quitar el cliente muerto de `grupos` y la propiedad `aportaya.servicios.organizador`; (5) decidir el destino de CU-93 y de `publicidad` (consume `consultarEstadoDeOrganizador`).
- Dónde quedó: rama de arriba; compila y las suites tocadas pasan. Fila H2.S1.M6 del plan de correcciones pasada a `A MEDIAS` con esto mismo.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H4.S1.M2 | TODO | Backup verificado, decisión de Pablo sobre `publicidad` y CU-93 (ver ADR-072) |

## Evidencia
Carpeta `evidencia/`: `h1-junit-grupos.txt`, `grupos-test-*.txt`, `h3-backoffice-lint.txt`, `h3-backoffice-test.txt`, `h3-movil-analyze.txt`, `h3-movil-test.txt`. Resumen:
```text
./gradlew :servicios:grupos:test   -> tests=145 failures=0 errors=0 skipped=0
yarn lint (backoffice)              -> rc=0 «TODO OK»
yarn test:front (backoffice)        -> 227 passed (227) · 1687 passed (1687)
flutter analyze (movil)             -> No issues found!
flutter test (8 carpetas)           -> All tests passed! (+1420)
scripts: generar_ddl, catalogo_de_datos --escribir, inyectar_metadata, generar_gateway --verificar,
generar_postman, generar_catalogo_operaciones -> sin diff tras el merge; generateOpenApiClients ejecutado
```
Clasificación de fallos intermedios (regla 80.4): backoffice 10 rojos por `packages/simulado/generado/erp.json` ausente = `ENVIRONMENT` (se generó con `yarn build` de ese paquete, no se tocó el test); móvil 2 rojos = el test «contrato de organizador», que probaba la pantalla retirada = obsoleto por D25.

## No cubierto
- **Prueba visual** (regla 95.7): no se tomaron capturas de la pantalla de crear grupo ni del menú del backoffice en los tres viewports ni en ambos temas. Cambio visual = solo `VERIFIED_FUNCTIONAL_ONLY` como mucho; hoy el área está en `TESTED`.
- No se corrió el gateway/servicios vivos ni un E2E de crear grupo; el KYC se prueba con el puerto de identidad mockeado (`GruposControllerWebTest`), no contra `identidad`/`kyc` reales.
- Tests de las demás suites Gradle (`organizador`, `publicidad`, `transparencia`) y `testBarrido` global: solo corrió `:servicios:grupos:testBarrido` (rc=0). `test:a11y` del backoffice y `test:goldens`/capturas de la app no se corrieron (la app tenía una captura del contrato de organizador, retirada).
- Regla 98.8 (prueba de duplicado, caída del dependido, traza): no se ejercitó; el cambio quita una dependencia síncrona de `grupos` → `organizador` en CU-20, no agrega saltos. El idempotente de CU-20 sigue cubierto por `CU20Test`.
- Regla 91.6: no aplica (no se tocan importes).

## Desvíos del plan
- IDs del PLAN renumerados a `H<n>.S1.M<n>` para que `plan_status.py` los reconozca.
- Se tocaron `AdmisionDelGrupo` (sustitución de administrador), `SustitucionAutomatica` y `ConsultarMisLimites`: dependían de «organizador habilitado», que ya no existe; ahora piden KYC `BASICO` o devuelven nulo. No estaba en el plan inicial; es consecuencia directa.
- Se eliminaron dos tests de CU-20 (límite de grupos simultáneos, AP-CU20-06) y sus escenarios del CU-20: la regla se retira con la habilitación (declarado en OpenAPI 3.0.0 y ADR-072); no es para hacer pasar la suite.
- Contrato 3.0.0 **sin convivencia** (mismo criterio que 2.0.0: DEV, sin clientes en producción); `organizadorId` se rechaza con 400.

## Riesgos residuales y deuda
- Un `POST /grupos` con `organizadorId` de una app vieja da 400.
- `grupo.es_autogestionado` se escribe `false` ahora; el sentido del campo cambia (ya no hay «con/sin organizador»).
- Hasta la tanda de H4.S1.M2 el backend aún ofrece postulación/habilitación (sin pantallas que las usen).
- Flutter se instaló en el contenedor (3.44.8, la versión del CI) para verificar; no queda nada en el repo.

## Decisiones y ambigüedades
- **Sin tope de grupos simultáneos por creador** (antes salía de la habilitación; no se inventa un tope, regla 97.5.4). A confirmar con Pablo.
- **CU-93 (sanción al organizador)**: D25 no la nombra; se deja. A confirmar con Pablo.
- **Servicio `organizador`**: se queda reducido por ahora (ADR-072, «propuesta»); a confirmar con Pablo, incluido el destino de `publicidad`.
- Columna `participante.es_organizador` se mantiene como «administrador del grupo» (renombrar es refactor fuera de alcance).
