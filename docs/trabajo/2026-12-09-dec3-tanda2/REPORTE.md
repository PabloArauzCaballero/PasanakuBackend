> **AVANCE: 3 / 4 — 75,0 %** (de este plan). Efecto en los planes: l3l5 17→18/30, l2 22→23/27, l1 15/20 y l4l6 21/30 sin cambio de conteo.

# Reporte — dec3 tanda2

- Fecha: 2026-12-09 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec3-tanda2-20261209`
- Peldaño de evidencia: tarifas, entregas y publicidad **TESTED** (integración con Postgres real por Testcontainers y webTest con mocks). Nada llegó a `VERIFIED` ni `REGRESSION_VERIFIED`: no se ejercitó el camino extremo a extremo ni la regresión completa.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 (l3l5 H3.S1.M3) | `grupos.grupo_iniciado` congela las versiones APROBADAS vigentes de los parámetros (`ConsumidorDeGrupoIniciadoKafka` + `CongelarParametrosDelGrupo`); duplicado, versión posterior y vigencia futura cubiertos; consulta por grupo como caso de uso | `./gradlew :servicios:tarifas:integrationTest --tests '*CU132*'` y `test --tests '*ConsumidorDeGrupoIniciado*'` | PASS 5/0 + 10/0 + 3/0 · `evidencia/H3.S1.M3-congelamiento-grupo-iniciado.txt` |
| H1.S1.M2 (l2 H1.S2.M6) | `saldoRetenido` sale de `EntradaOrdenDesembolso`; entregas 4.0.0 (contracción incompatible declarada); con el campo → 400 y no se invoca el caso de uso | `./gradlew :servicios:entregas:webTest` | PASS (`DesembolsosControllerWebTest` 11/0) · `evidencia/F1.L2.M10-saldo-retenido-fuera-del-contrato.txt` |
| H1.S1.M3 (l3l5 H1.S2.M10, solo la parte de concurrencia) | dos clics de 3,00 contra tope 5,00 a la vez: uno cobrado, otro rechazado, consumido ≤ total | `./gradlew :servicios:publicidad:integrationTest --tests '*CU113Test*'` | PASS 10/0 · `evidencia/H1.S2.M10-tope-bajo-carrera.txt` |

Gates: `python3 scripts/verificar_criterios.py` → «Sin divergencias entre la boveda y el codigo»; `testBarrido` (tarifas, entregas, publicidad) BUILD SUCCESSFUL; spotlessApply aplicado; generar_ddl, catalogo_de_datos --escribir, inyectar_metadata, matriz_de_pruebas y generateOpenApiClients sin diff.

## A medias
### H1.S1.M4 — l4l6 H2.S1.M4 (app sin subasta)
- Qué anda: `grep` sobre `apps/movil/lib` y `test` solo halla dos comentarios históricos; el contrato de entregas ya no declara las diez operaciones.
- Qué no anda: no se corrió `dart analyze`/`flutter test` (sin SDK, ENVIRONMENT) ni `yarn test:front` de simulado (sin `yarn install`).
- Qué falta exactamente: correr ese DoD en una máquina con Flutter y node_modules.
- Dónde quedó: sin cambios de código; solo la nota en el plan de l4l6.

### l3l5 H1.S2.M10 — publicidad (sigue A MEDIAS en su plan)
- Qué anda: tope bajo carrera (nuevo) y tope en la escritura (ya estaba).
- Qué no anda: propiedad de la cuenta y UNIQUE por clic/impresión.
- Qué falta: decisión de negocio (quién actúa por un anunciante; un clic facturable por impresión) y, para el UNIQUE, revisar duplicados en TEST antes de crear el índice (97.3).
- Dónde quedó: rama de arriba, compila, tests en verde.

## Pendiente
Filas abiertas de los cuatro planes que NO se tocaron (cada una con el motivo ya escrito en su plan): l3l5 H1.S1.M5/M7/M8, H1.S2.M1/M6/M7/M9/M11, H2.S1.M1/M2, H3.S1.M4; l4l6 H1.S3.M2/M8/M9, H1.S4.M4, H2.S1.M1/M2/M3/M13; l2 H1.S1.M2 (procedimiento en TEST), H1.S2.M4 (falta decisión sobre `politica_cobertura`), H1.S2.M7, H1.S2.M8; l1 H1.S1.M5, H1.S1.M13, H2.S1.M3. Las que exigen a Pablo (D32, TEST con respaldo, contabilidad de las cuentas 9.x) quedan como están. Las demás son cambios de contrato entre servicios, de esquema o de varias apps, de varias horas cada uno; esta sesión no las alcanzó. No se simularon los colaboradores faltantes de esas filas (regla 65): quedan sin cerrar, no cerradas contra un doble.

## No cubierto
- Broker Kafka real para el consumidor de `grupo_iniciado` (se probó el borde sin broker y el caso de uso con base real).
- Exposición HTTP de la consulta de parámetros congelados por grupo.
- Regresión completa de los servicios tocados y E2E; `integrationTest` completo de tarifas/entregas/publicidad no se corrió (solo las clases dirigidas).
- Regla 98.8 (caída del dependido, traza) no se ejercitó.

## Desvíos del plan
- Se agregaron dos criterios gherkin a CU-132 (congelamiento al iniciar el grupo) para que el gate `verificar_criterios.py` reconozca las pruebas.

## Riesgos residuales y deuda
- Entregas 4.0.0: un cliente externo al monorepo que aún mande `saldoRetenido` recibe 400.
- Supuesto A: «congelar» toma la versión APROBADA con `vigente_desde` ≤ inicio, por parámetro y nivel; si el grupo ya tiene algo congelado no se agrega nada (un parámetro nuevo no entra). A confirmar con Pablo/finanzas.

## Decisiones y ambigüedades
- Evento fuente: `aportaya.grupos.grupo_iniciado` (el mismo que consume aportes); se asume que su cuerpo trae `grupoId` (lo exige el consumidor y el contrato de aportes).
