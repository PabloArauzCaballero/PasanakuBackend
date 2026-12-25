# Reporte — dec6-tanda2-a: cierre de las filas abiertas de tanda2 (l3l5, l1, l2, dec3-tanda2-2)

> **AVANCE: 3 / 16 — 18,8 %.** Cerradas: H1.S1.M1, H1.S1.M2 y H1.S1.M7 (las filas l3l5 H1.S1.M5, H1.S1.M8 y H1.S2.M14). Las otras 13 siguen abiertas, cada una con su motivo; 2 de ellas (H1.S1.M3 y H1.S1.M8) quedaron BLOQUEADAS porque el clasificador del modo automático denegó una acción mía (ver abajo).

- Fecha: 2026-12-10 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec6-tanda2-a-20261210` (desde `origin/pablo/tren-20261209` + merge de `dec5-atlas`, `dec5-correcciones-pares`, `dec5-correcciones-impares`, `dec5-resto`, `dec5-tanda2` y `origin/dev`)
- Peldaño de evidencia alcanzado: **TESTED** por área tocada (grupos, transparencia, entregas, garantía, nucleo-financiero: tests dirigidos y regresión de integración de aportes, tarifas, transparencia, entregas, garantía y grupos en verde, contra PostgreSQL real). **VERIFIED no se declara**: no se ejercitó un camino de punta a punta con Kafka real ni con los servicios levantados.
- Avance por plan de origen (`plan_status.py`): l3l5 24/34, l1 17/21, l2 25/27, dec3-tanda2-2 7/8.

## Completado
| ID | Qué se logró | Comando de verificación | Resultado |
|---|---|---|---|
| H1.S1.M1 (l3l5 H1.S1.M5) | `POST /grupos/participantes/resolver-alias` con el alias en el cuerpo; homónimos → 422 `AP-CU12-20`; `GET` v1 deprecado; la traza ya no lleva el alias; nucleo-financiero migrado a la v2 | `:servicios:grupos:webTest --tests *GruposPostulacionWebTest`, `:servicios:grupos:integrationTest --tests *AliasDeTransferenciaRepositorioTest` (14/0), `:servicios:nucleo-financiero:test --tests *HechosPorHttp*` (7/0 y 4/0) | PASS · [evidencia/H1-M1-alias.txt](./evidencia/H1-M1-alias.txt) |
| H1.S1.M2 (l3l5 H1.S1.M8) | `moneda` junto a cada importe de `periodo`, `turno`, `solicitud_retiro` y `traspaso_cupo`: disparador desde `grupo.moneda`, CHECK de dominio y CHECK obligatorio NOT VALID; ningún endpoint de grupos expone un recaudado | `:servicios:grupos:integrationTest --tests *MonedaDeLosImportesDeGruposRepositorioTest` (5/0) + regresión completa de grupos (`test webTest integrationTest`, BUILD SUCCESSFUL) | PASS · [evidencia/H1-M2-aplicar.txt](./evidencia/H1-M2-aplicar.txt) |
| H1.S1.M7 (l3l5 H1.S2.M14) | Transparencia sella sola al acreditarse una entrega (motivo ENTREGA) y al cerrarse una disolución (motivo DISOLUCION): pactos nuevos, productores ampliados de forma aditiva, consumidores idempotentes | `:servicios:transparencia:integrationTest --tests *Sello*ResilienciaTest` (3/0 por clase), `:servicios:entregas:contractTest`, `:servicios:garantia:contractTest` (2/0 cada una) | PASS · [evidencia/H1-M7-sello-entrega-disolucion.txt](./evidencia/H1-M7-sello-entrega-disolucion.txt) |

## A medias
### H1.S1.M3 (l3l5 H1.S2.M1) — matriz de propiedad del recurso
- Qué anda: la matriz se regenera y ningún servicio supera su tope (`verificar_matriz_negativa.py`: 207 con prueba, 76 huecos).
- Qué no anda: no bajó ningún hueco. Quedan 40 en el lote (grupos 8, organizador 2, publicidad 21, tarifas 5, transparencia 4).
- Qué falta exactamente: una prueba negativa real (otro usuario → 403/404) por endpoint, o que Pablo apruebe declarar como excepción las funciones de backoffice.
- Dónde quedó: sin cambios de código. **Intenté** declarar como excepción 4 operaciones de publicidad que son funciones de backoffice (`rechazarCampana`, `entregarAnuncio`, `registrarClic`, `consumoDelPeriodo`) y bajar el tope; el clasificador del modo automático lo denegó por debilitar un gate de seguridad. No lo repetí ni lo rodeé.

### H1.S1.M8 (l3l5 H1.S2.M12) — propiedad de la cuenta publicitaria
- Qué anda: decisión tomada (supuesto a confirmar con Pablo): por un anunciante opera solo el backoffice con permiso `PUBLICIDAD_*`; no se crea actor anunciante. Esas rutas ya mueren en 401/403 en la sábana `SeguridadWebTest`.
- Qué no anda: no está registrada en la matriz (la acción fue denegada, ver arriba).
- Qué falta exactamente: que Pablo apruebe las excepciones o pruebas por endpoint.
- Dónde quedó: sin cambios de código.

### H1.S1.M5 (l3l5 H1.S2.M9) — comisión
- Qué anda (ya antes de esta sesión, comprobado leyendo y con tests existentes): idempotencia, bloqueo del devengo y tope en la devolución (`CU33IdempotenciaTest`, `CU33TopeConcurrenteTest`).
- Qué no anda: el autorizante sigue llegando en el cuerpo (`ComisionesController` 163-176); no hay flujo de dos pasos; `descuento`/`exentoTotal`/segmento siguen en el contrato; `POST /comisiones/devengos/{id}/cobros` sigue publicada.
- Qué falta exactamente: tabla/estados de solicitud de devolución, autorizante del token, versión de `tarifas.yaml`, retiro de la ruta y del permiso.
- Dónde quedó: sin cambios de código.

### H1.S1.M9 (l3l5 H2.S1.M1) — organizador profesional
- Qué anda: D25 ya retiró CU-90/91/92 de `organizador` (commit f2c02df81) y dec5 retiró sus pruebas.
- Qué no anda: siguen vivos la exigencia de organizador en CU-20 y el disparador `fn_org_validar_contrato_grupo`, CU-96, postulación CU-68 y emparejamiento, el cliente `organizadorHabilitado`, rutas del backoffice y de la app.
- Qué falta exactamente: F2.L3.M11–M14 (cruza grupos, organizador, identidad, esquema y dos frontends).
- Dónde quedó: sin cambios de código. Nota: `registrar_esquemas.py extraer` ya muestra 12 esquemas de eventos de organizador desfasados respecto del código (deriva anterior a esta sesión, tras D25).

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M4 (l3l5 H1.S2.M7) | TODO | Sorteo con entropías reveladas: protocolo compromiso-revelación nuevo (endpoints, tablas, versión del algoritmo). |
| H1.S1.M6 (l3l5 H1.S2.M11) | TODO | `Idempotency-Key`: un lote por servicio de apoyo. |
| H1.S1.M10 (l3l5 H2.S1.M2) | TODO | **Contradicción**: F2.L3.M10 retira la admisión humana, pero D7 (2026-12-08) la mantiene con escalamiento a 48 h. Pablo confirma cuál manda. F2.L3.M15: el inicio automático ya existe (dec5); retirar las rutas manuales rompe la app instalada. |
| H1.S1.M11 (l1 H1.S1.M16) | TODO | Partición de `webhook_pasarela`: esquema con datos vivos, respaldo restaurado; acción destructiva sobre TEST; plazo real 24 meses. |
| H1.S1.M12 (l1 H2.S1.M3) | TODO | Códigos contables que reemplazan a las cuentas 9.x: parámetro sin fuente (regla 97.5.4). |
| H1.S1.M13 (l2 H1.S2.M7 y dec3 H1.S1.M4) | TODO | Las cuatro cifras y la prelación de la disolución: definición contable sin fuente. Simulación de 3 niveles ya corrida (dec3, 3/0). |
| H1.S1.M14 (l2 H1.S2.M8) | TODO | Plataforma (token de servicio, cliente único). |
| H1.S1.M15 (l3l5 H1.S1.M7) | TODO | Exige `apps/movil` en el iPhone. |
| H1.S1.M16 (l3l5 H3.S1.M4) | TODO | Pantalla Angular de tarifario con prueba visual. |
| l3l5 H1.S1.M17 (nueva) | TODO | Baja física de `periodo.monto_recaudado` (DROP COLUMN sobre TEST + 12 fixtures); acción destructiva, necesita respaldo autorizado. |

## Evidencia
```text
$ ./gradlew spotlessApply testBarrido                      -> BUILD SUCCESSFUL in 1m 24s
$ ./gradlew :servicios:tarifas:integrationTest :servicios:transparencia:integrationTest -> BUILD SUCCESSFUL in 1m 13s
$ ./gradlew :servicios:aportes:integrationTest             -> BUILD SUCCESSFUL in 1m 33s
$ ./gradlew :servicios:entregas:integrationTest :servicios:garantia:integrationTest -> BUILD SUCCESSFUL in 2m 14s
$ python3 scripts/verificar_criterios.py                   -> casos de uso implementados y verificados: 127 · Sin divergencias entre la boveda y el codigo.
$ python3 scripts/verificar_matriz_negativa.py             -> TOTAL con=207 huecos=76 (exit 0, dentro del tope)
$ python3 -I scripts/catalogo_de_datos.py --escribir       -> 436 tablas (diff commiteado: moneda en grupos)
$ python3 scripts/generar_ddl.py / generar_semillas.py / generar_gateway.py --verificar / generar_compose.py --coolify / generar_postman.py / generar_catalogo_operaciones.py / inventario_endpoints.py --check -> sin diff residual tras commitear (postman, catalogos y ddl por el cambio propio)
```
Detalle: [H1-M1-alias.txt](./evidencia/H1-M1-alias.txt), [H1-M2-aplicar.txt](./evidencia/H1-M2-aplicar.txt), [H1-M7-sello-entrega-disolucion.txt](./evidencia/H1-M7-sello-entrega-disolucion.txt).

## No cubierto
- Kafka real y contenedor de listeners: los consumidores de ENTREGA/DISOLUCION se probaron por el sobre y el caso de uso (PostgreSQL real, mayor y aportes como servidores HTTP de contrato); no hay prueba de punta a punta con broker.
- Compatibilidad BACKWARD en el Schema Registry de los dos eventos ampliados (campos nuevos `required` en el JSON Schema extraído): se verá al registrar.
- Aplicación sobre una base de TEST con datos vivos: la columna `moneda` se probó aplicando `aplicar.sql` dos veces sobre una base local (la segunda = evolución), no sobre TEST. `VALIDATE CONSTRAINT` de los CHECK NOT VALID queda para después del backfill.
- Prueba de trazas con `correlationId` entre servicios, caída del dependido con contenedor apagado y duplicado a nivel de broker (regla 98.8): se cubrió con servidores de contrato apagados y reenvío directo, no con contenedores.
- Nada de lo cerrado toca `apps/movil`, `apps/backoffice` ni frontends: sin prueba visual (no aplica a estas filas).
- Los consumidores `nucleo-financiero` → `grupos` (v2 del alias) se probaron contra un doble de contrato de grupos (regla 65), no contra el proceso real.

## Desvíos del plan
- Los 3 ids de mi PLAN pasaron de `H1.Mn` a `H1.S1.Mn` para que `plan_status.py` los reconozca (regla 20).
- `dec5-rediseno` y `dec5-backoffice-cierres` no se mergearon: no tocan estos planes.
- Los conflictos de merge se resolvieron así: `matriz-negativa*` (regeneradas), `dec4-atlas/PLAN.md` (se tomó la versión de dev, que cierra la fila con `gh api`).
- Docker: levanté `dockerd` y un contenedor `pg-jooq` (Postgres 16 en 5433, para `generateJooq`); ambos se apagan al cerrar.

## Riesgos residuales
- Esquemas de eventos desfasados del código (12 archivos de organizador y otros) antes de esta sesión: `registrar_esquemas.py extraer --verificar` falla en esta rama; solo commiteé los dos que cambié.
- El disparador de moneda es SECURITY DEFINER y depende de que su dueño omita la RLS (igual que `fn_seg_comparte_grupo`).
- El pacto de ENTREGA exige `grupoId`/`acreditadoEn`: si se despliega transparencia antes que entregas, los eventos viejos se rechazan (y no se marcan) hasta que entregas despliegue; orden de despliegue: entregas y garantía primero.

## Decisiones y ambigüedades
- A confirmar con Pablo: (1) alias de transferencia: no se agrega el índice UNIQUE de alias elegido por el titular (decisión de identidad); la v1 del GET queda deprecada sin fecha de retiro. (2) `moneda` nullable + disparador (patrón de `reembolso`) en vez de NOT NULL con default. (3) DISOLUCION se sella al **cerrar** la disolución, no al calcularla. (4) Por un anunciante opera solo el backoffice. (5) D7 vs F2.L3.M10: ver Pendiente.
- Datos personales: ninguna salida pegada los contiene (alias y ids son sintéticos de prueba).
- Procesos: al cerrar se detienen `dockerd` y `pg-jooq` (los lancé yo).
