> **AVANCE: 9 / 12 — 75,0 %.**

# Reporte — Implementar D10, D12, D13 y D14 (decisiones de Pablo 2026-12-08)

- Fecha: 2026-12-08 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/impl3-decisiones-producto-20261208` (desde `origin/dev`; `git merge origin/dev` → «Already up to date»)
- Fuente de las decisiones: `docs/trabajo/2026-12-08-decisiones-pablo/DECISIONES.md` (rama `origin/pablo/plataforma/decisiones-20261208`). D11 y D15 no requieren código: no se tocaron.
- Peldaño de evidencia alcanzado, por área: D13 `TESTED` (webTest dirigido en verde) · D12 contrato `TESTED` (webTest y test de `entregas` en verde; derivados regenerados) y tablas `WRITTEN`/declarado paso 2 · D10 contrato y capa web `TESTED` (con la aplicación doblada), repositorio `RUNS` (consultas SQL ejecutadas contra PostgreSQL local; el test de repositorio no corrió) · D14 dominio `TESTED` (doble en tres niveles), integración con CU-30 `RUNS`. El peldaño del trabajo es el más bajo: **`RUNS`**. Nada alcanza `VERIFIED`: no hubo ejercicio de punta a punta (sin Docker ni servicios levantados).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H2.S1.M1 (cierra tanda2-l2 H1.S3.M6 · D13) | Ejecutar el aval responde 410 `AP-CU26-08` sin preguntar a cumplimiento | `./gradlew :servicios:garantia:webTest --tests '*IncumplimientosControllerWebTest*'` | BUILD SUCCESSFUL; `ReclamoEnCurso` 3/3 incluye el caso del aval ([evidencia](./evidencia/H2.M1-aval-410.txt)) |
| H3.S1.M1 (parte contrato de tanda2-l2 H1.S1.M2 · D12) | Las 10 operaciones de subasta y mercado salen del OpenAPI de `entregas` (3.0.0), con sus esquemas, y del controlador | `grep -c 'operationId: (abrirSubastaDeCupo\|…)' servicios/entregas/src/main/resources/openapi/entregas.yaml` | `0` ([evidencia](./evidencia/H3-retiro-contrato.txt)) |
| H3.S1.M2 | Derivados regenerados: postman, catálogo de operaciones, gateway, clientes Dart, ejemplos del simulado (10 borrados) | `generar_postman.py`, `generar_catalogo_operaciones.py`, `generar_gateway.py --verificar`, `generateOpenApiClients`, `yarn workspace @aportaya/simulado build` | todos exit 0 |
| H3.S1.M3 | Pruebas de `entregas` tras el retiro; `CesionRetiradaWebTest` pasó a `SubastaYMercadoFueraDelContratoWebTest` (la exigencia cambió por D12: ya no 410, la ruta no existe) | `./gradlew :servicios:entregas:test :servicios:entregas:webTest` | `test` 69/69, `webTest` 110/110 ([gates](./evidencia/gates-finales.txt)) |
| H1.S1.M1 (parte contrato de arenas-e-inicio-75 H2.S2.M1 · D10) | OpenAPI de transparencia: `consultarDistribucionPorEtapa` (`GET /reputacion/etapas/distribucion`) y `consultarResumenDeCierreDeGrupo` (`GET /reputacion/grupos/{grupoId}/resumen-de-cierre`), solo agregados | `./gradlew :servicios:transparencia:compileJava` | BUILD SUCCESSFUL |
| H1.S1.M3 | Test de contrato y autorización negativa de ambas rutas (sin token 401, rol insuficiente 403, no integrante 403, `grupoId` inválido 400, sin `usuarioId`/`puntaje`/`monto` en el cuerpo) | `./gradlew :servicios:transparencia:webTest` | `AgregadosWebTest` 9/9; webTest del módulo 64/64 ([evidencia](./evidencia/H1-webtest.txt)) |
| H4.S1.M1 | Descubrimiento de dónde vive el «tipo de cambio» en tarifas | `grep` sobre `servicios/tarifas/src/main` | ver «Decisiones y ambigüedades» 5 |
| H4.S1.M2 | Puerto `FuenteDeTipoDeCambio` y validación de la cotización oficial (fuente configurada, fecha, antigüedad, par, tasa > 0) | `./gradlew :servicios:tarifas:test --tests '*ConversionConTipoDeCambioOficialTest*'` | 11/11 ([evidencia](./evidencia/H4-conversion-test.txt)) |
| H5.S1.M1 | Merge con `origin/dev`, gates del módulo, reporte | `spotlessCheck` + `test`/`webTest` de los cuatro servicios | BUILD SUCCESSFUL; 0 fallos, 0 omitidos ([gates](./evidencia/gates-finales.txt)) |

## A medias
### H1.S1.M2 — D10, casos de uso y repositorios (cierra arenas-e-inicio-75 H2.S2.M1)
- Qué anda: `ConsultarDistribucionPorEtapa`, `ConsultarResumenDeCierreDeGrupo`, `EtapaRepositorio.personasPorEtapa`, `ResumenDeGrupoRepositorio` y las rutas compilan; `ArquitecturaTest` verde. Las consultas SQL se ejecutaron contra PostgreSQL 16 con el esquema de `sql/aplicar.sql` y la semilla del modelo v1, con datos sintéticos: 550 cae en la Etapa 2 (frontera), 1000 en Pilar (el tope de la última etapa se incluye), la persona sin puntaje no se cuenta, el grupo sin hechos da 0 y el de otro grupo no se mezcla ([evidencia](./evidencia/H1-consultas-psql.out)).
- Qué no anda: `AgregadosRepositorioTest` (7 casos sobre base real) **no se ejecutó**: los `*RepositorioTest` corren en `integrationTest` con Testcontainers y esta sesión no tiene Docker. No es un fallo del producto: `ENVIRONMENT`, sin reproducción de un rojo.
- Qué falta exactamente: correr `./gradlew :servicios:transparencia:integrationTest --tests '*AgregadosRepositorioTest*'` donde haya Docker (el CI) y pegar la salida.
- Dónde quedó: rama del trabajo, compila, `spotlessCheck` verde.

### H3.S1.M4 — D12, contracción de las tablas (cierra la parte de tablas de tanda2-l2 H1.S1.M2)
- Qué anda: las operaciones y el código que las usa ya no existen; ninguna clase de `servicios/*/src/main` usa `subasta_cupo`, `puja_subasta` ni `oferta_turno` ([evidencia](./evidencia/H3.M4-tablas-paso2.txt)).
- Qué no anda: las cuatro tablas (`subasta_cupo`, `puja_subasta`, `oferta_turno`, `cesion_derecho`) siguen en el esquema. **Paso 2 declarado**: `entregas/infraestructura/CesionRepositorio.java:22` todavía lee `cesion_derecho` (cesiones con título asignado que mandan sobre el beneficiario del pozo: pagarle al vendedor sería pagar dos veces), y no se puede afirmar desde acá que no queden filas vivas en TEST/producción.
- Qué falta exactamente: (1) conteo de filas vivas de las cuatro tablas en TEST con respaldo restaurado; (2) si hay cesiones vivas, resolverlas o migrar el beneficiario antes; (3) retirar `CesionRepositorio` y su uso en `RegistroDelFondeo`; (4) quitar las tablas del modelo y regenerar con `scripts/generar_ddl.py` (hay mecanismo `CONTRAER_*` en `scripts/modelo.py`, aborta si hay filas), aplicar y verificar la deriva (regla 97.2). Las columnas ligadas (`retencion` de `nucleo-financiero` por mercado, CU-13) son de otro servicio y quedan fuera.
- Dónde quedó: sin cambios de esquema; compila.

### H4.S1.M3 — D14, integración en CU-30 y doble en tres niveles
- Qué anda: `ConversionConTipoDeCambioOficial` con la fuente como doble declarado, en los tres niveles (correcto; límite: último día tolerado, redondeo `HALF_EVEN` al medio, importe cero; inválido: sin cotización, otra fuente, futura, vencida, par equivocado, fuente que lanza). `TipoDeCambioRepositorio` lee `catalogo.tipo_cambio` filtrando por la fuente configurada (consultas ejecutadas en PostgreSQL local con cotizaciones SINTÉTICAS, [evidencia](./evidencia/H4-consultas-psql.out)). CU-30 convierte solo si la moneda del importe difiere de la `moneda_base` del tarifario y deja en el desglose la línea `TIPO_DE_CAMBIO` con fuente, fecha y tasa; mismo moneda: camino de siempre. `test` y `webTest` de tarifas en verde.
- Qué no anda: ese camino de CU-30 con base real no se ejercitó (los `CU*Test` son de `integrationTest`, sin Docker). Tampoco hay prueba de idempotencia ni de reversa de una cotización convertida (regla 91.6): la cotización no genera asientos, pero el reintento con la misma clave devuelve la previa (camino existente, sin tocar).
- Qué falta exactamente: `CU30TipoDeCambioTest` en `integrationTest` (USD→BOB con cotización `BCB` sintética cargada, repetición con la misma clave, sin cotización → 422 `AP-CU30-05`, fuente `MANUAL` → 422); quién carga `catalogo.tipo_cambio` con la fuente BCB y su procedencia (hoy solo hay una fila `MANUAL` sintética en `sql/61_dev`).
- Dónde quedó: rama del trabajo, compila, `spotlessCheck` verde.

### Actualización posterior (CI de #790 en `40142f070`)
`Los cinco corredores` (incluye `transparencia:integrationTest` con `AgregadosRepositorioTest`) pasó en verde en el CI con Docker, y los 19 checks del PR terminaron en éxito o `skipped`. Antes falló 3 de 178 por un error de mi test (usaba un `grupo_id` inexistente; hay FK), corregido en `40142f070`. Con eso, H1.S1.M2 tiene su prueba contra base real; el avance de arriba (9/12) no se recalculó. Siguen sin ejercitarse en base real el camino convertido de CU-30 y la contracción de tablas.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| Carga de `catalogo.tipo_cambio` con fuente BCB, fecha y procedencia | TODO (fuera de alcance) | Quien tenga la fuente del BCB y negocio/cumplimiento; no se inventan cotizaciones |
| Retiro del mercado en `nucleo-financiero` (CU-13, retenciones por mercado/subasta) | TODO (fuera de alcance) | Contrato propio de ese servicio; coordinar con su dueño |

## Evidencia
Índice en `evidencia/`: `H2.M1-aval-410.txt`, `H3-retiro-contrato.txt`, `H3.M4-tablas-paso2.txt`, `H1-webtest.txt`, `H1-consultas-psql.sql` + `.out`, `H4-conversion-test.txt`, `H4-consultas-psql.sql` + `.out`, `gates-finales.txt`.
```text
$ ./gradlew :servicios:{entregas,transparencia,tarifas,garantia}:{test,webTest}  → BUILD SUCCESSFUL
entregas:test tests=69 · entregas:webTest tests=110 · transparencia:test tests=27 · transparencia:webTest tests=64
tarifas:test tests=34 · tarifas:webTest tests=66 · garantia:test tests=69 · garantia:webTest tests=66  (0 fallos, 0 omitidos)
```

## No cubierto
- Todo `*RepositorioTest` y `CU*Test` de los cuatro servicios (corren en `integrationTest` con Docker): incluidos `AgregadosRepositorioTest` y el camino convertido de CU-30.
- Ningún servicio se levantó: sin ejercicio de punta a punta, sin revisión de consola/red, sin prueba de caída del dependido (regla 98.8). `transparencia → grupos` (pertenencia) solo se probó con el doble.
- Contratos consumidos por otros repos (app móvil, backoffice): se buscó consumidor de las diez operaciones retiradas en este repo (ninguno); no se pudo mirar otros repos.
- Verificación de deriva (regla 97.2): no aplica, no se tocó el esquema.
- Seguridad (regla 90.6) del resumen de cierre: amenaza = inferir conducta de una persona por conteos de un grupo chico (con 1–2 integrantes el agregado casi la identifica); control = solo integrante, solo conteos, sin ids; test negativo = `AgregadosWebTest`; riesgo residual = sin umbral mínimo de celda (ver ambigüedad 2).

## Desvíos del plan
- IDs reescritos a `H<n>.S1.M<n>` para que el hook de avance los cuente (el plan original los llevaba como `H1.M1`).
- `CesionRetiradaWebTest` se renombró y reescribió (no se borró): D12 cambia el requisito de «410» a «la ruta no existe». Las rutas bajo `/entregas/subastas` caen en el patrón `/entregas/{entregaId}` y dan 403/405, no 404; el test lo declara.
- D14 no agrega columnas: la fecha, la fuente y la tasa viajan en el `desglose` JSONB de la cotización (el mismo lugar donde ya vive el segmento aplicado), para no tocar esquema sin poder aplicar y verificar deriva con Docker.

## Riesgos residuales
- Retirar las rutas es un cambio incompatible: `entregas` pasa a 3.0.0. Llegan como 404/403/405 en vez de 410. Si alguna app instalada las llamara, verá otro error.
- D14 cambia el comportamiento de CU-30 solo cuando la moneda del importe difiere de la del tarifario (antes se leía el número como si estuviera en la moneda del tarifario, sin convertir). Quien hoy cotice en otra moneda recibirá `AP-CU30-05` hasta que haya cotización BCB cargada.
- `ConversionConTipoDeCambioOficial` valida `fuente` pero la antigüedad máxima (5 días) es un valor mío.

## Decisiones y ambigüedades
1. **D10, «resumen de cierre de grupo»** — el contenido no estaba definido. Supuesto: solo agregados de `evento_reputacion` del grupo (hechos, suman, restan, personas distintas, conteo por tipo). El estado de cierre del grupo es de `grupos` y no se consulta. Confirmar con Pablo.
2. **D10, conteo por etapa** — cuenta personas con puntaje vigente del modelo vigente; quien no tiene historial no se infiere en la etapa base. Sin umbral mínimo de celda. Confirmar con Pablo/cumplimiento.
3. **D12, permiso de las tablas** — decisión de Pablo es «expandir/contraer, con respaldo»; no se ejecutó DROP (acción destructiva sobre datos compartidos). Paso 2 declarado arriba.
4. **D14, antigüedad máxima de la cotización = 5 días** (`TIPO_CAMBIO_ANTIGUEDAD_MAXIMA_DIAS`, valor PROPUESTO por cubrir fin de semana y feriado). Parámetro financiero que la regla 97.5.4 pide confirmar con negocio/cumplimiento. Confirmar con Pablo/cumplimiento.
5. **D14, qué es «tipo de cambio» en el tarifario** — en `tarifas` el campo `tipoCambio` de `EntradaPublicacion` es el *tipo de cambio del tarifario* (`INCREMENTO`/`REDUCCION`/`NUEVO_CONCEPTO`/`ELIMINACION`), no una cotización de moneda; la fila de origen (F1.L5.M28) lo mezcló con el BCB. Se implementó lo que Pablo decidió (cotización oficial del BCB con fecha y fuente en cada cálculo, aplicada donde hay conversión real: CU-30), y el enum de preaviso no se tocó. Si la intención era derivar el *tipo de cambio del tarifario* (INCREMENTO/REDUCCION) por comparación de precios, esa fila sigue abierta. Confirmar con Pablo.
6. **D14, fuente** — no se inventó el formato de una API del BCB (regla 00.1.3): la fuente se lee de `catalogo.tipo_cambio` (filas con `fuente = 'BCB'`), que alguien debe cargar con su procedencia. Mientras no haya filas, la conversión falla cerrada.

## Procesos y recursos
Se levantó un PostgreSQL 16 local en el puerto 5433 solo para generar jOOQ y validar consultas; sigue corriendo en el contenedor de la sesión (efímero). Ningún otro proceso en background.
