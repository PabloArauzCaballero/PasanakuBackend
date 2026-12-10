# Reporte — dec9 lote1 (H2.S1.M9 y H2.S1.M3; el resto del lote lo cerraron las pasadas anteriores de la rama)

> **AVANCE: 55 / 71 — 77,5 %.** (plan `docs/trabajo/2026-11-21-plan-correcciones/PLAN.md`, `python3 .claude/hooks/plan_status.py`; esta pasada cerró H2.S1.M9 y dejó H2.S1.M3 en A MEDIAS por 97.5.4 y TEST.)

- Fecha: 2026-12-10 · Plan: [PLAN.md](./PLAN.md) (apunta a las filas de `2026-11-21-plan-correcciones`, sin microtareas propias) · Rama: `claude/dec9-lote1-20261210`
- Peldaño de evidencia (regla 30): **H2.S1.M9 = TESTED** (pruebas de integración dirigidas contra PostgreSQL 16 real, esquema verificado en base nueva, existente y migrada); **H2.S1.M3 = TESTED** para el contract (probado sobre una base con el esquema anterior), el resto de la fila queda abierto. Ninguna de las dos llega a `VERIFIED` (regla 98.8): no se ejercitó el recorrido con Kafka y los servicios vivos, ni se apagó un dependido a propósito, ni hay traza con `correlationId` cruzando servicios; eso es TEST.
- Supuestos a confirmar con Pablo: S3 (el recargo por mora es del perjudicado = el pozo del grupo), S5 (`cubiertoMutual` deprecado en cero y retirado el 2027-03-31 propuesto), S4 (mapeo de cuentas 9.x al plan real, NO aplicado).

## Completado
| ID | Qué se logró (observable) | Comando de verificación | Resultado |
|---|---|---|---|
| H2.S1.M9 | Ya no existe la «cobertura del fondo» vieja: sin canal `FONDO_GARANTIA` en `pago`/`intento_pago`, sin `monto_cubierto_garantia`, `politica_cobertura` ni `fondeo_entrega.monto_cubierto_mutual`, sin el trabajo ni las obligaciones de recargo de `aportes`, sin `DestinoDelCobro.FONDO_GARANTIA` ni `IngresoAlFondo`; el recargo y la cobertura los dispara `aportes.cuota_en_mora` (con `finDeGracia`) hacia `garantia` | `./gradlew :servicios:garantia:integrationTest --tests '*CUCoberturaYRecargoAlVencerLaGraciaTest'`; `:servicios:nucleo-financiero:integrationTest --tests '*CUConsumoDeRecargoTest'`; suites por servicio; aplicar.sql x2, humo, contract y deriva (ver Evidencia) | PASS: 7/7 y 6/6; 0 fallos en las suites listadas (`evidencia/H2.S1.M9-resumen-junit.txt`) salvo la falla previa y ajena de `garantia contractTest` (ver No cubierto) |

Regla 91.6 para M9 (cambio con dinero), con la salida en `evidencia/H2.S1.M9-garantia-CUCoberturaYRecargoAlVencerLaGraciaTest.xml` y `evidencia/H2.S1.M9-nucleo-CUConsumoDeRecargoTest.xml`:
1. **Asientos**: cobertura D `FONDO_DEL_GRUPO` 500.00 / H `POZO_DEL_GRUPO` 500.00; nacimiento de la deuda D `CUENTA_POR_COBRAR_AL_MOROSO` 500.00 / H `FONDO_DEL_GRUPO` 500.00; recargo D `CUENTA_POR_COBRAR_AL_MOROSO` 6.25 / H `POZO_DEL_GRUPO` 6.25. Cobro de un recargo histórico: D `SALDO_USUARIOS` 25.00 / H `SALDO_GRUPOS` 25.00 (suma debe = suma haber en cada uno). `garantia` los PROPONE en el evento; el mayor los registra.
2. **Idempotencia**: el mismo aviso dos veces deja un movimiento, una cobertura, una deuda y un recargo; 8 hilos sobre la misma obligación (H3.S3.M2) dejan un efecto; el mismo evento de cobro dos veces mueve el dinero una vez.
3. **Cuadre**: deuda − recargo = 506.25 − 6.25 = 1000.00 − 500.00 (lo que salió del fondo) dentro de la prueba.
4. **Reversa**: el cobro de un recargo histórico se reversa con una transacción `REVERSO` y la original queda intacta (`reversaDelRecargo`); la anulación del recargo por descargo con contra-asiento es H3.S3.M4 (`CURecargoPorMoraTest`, ya HECHO).
5. **Redondeo**: el recargo se calcula hacia abajo al centavo (`RecargoPorMora`, H3.S3.M4); el centavo no cobrado no se pierde ni se asigna: nunca se le cobró a nadie.

## A medias
### H2.S1.M3 — Esquema sin respaldo empresarial
- Qué anda: el CONTRACT para una base que SÍ tiene el respaldo (7 tablas, `cobertura_respaldo_id`, `monto_cubierto_empresa`, 3 funciones `aportes.fn_gar_*`), solo con `-v contraer_h2s1m3=1` y abortando si hay una fila o un importe ≠ 0; probado sobre una base con el esquema anterior (`evidencia/H2.S1.M3-contract-viejo.txt`); retiradas las cuentas `9.1.01`/`9.2.01` de caja de la empresa y sus variables del compose; bóveda sin `politica_cobertura`; ensayos de integración sin los pasos del respaldo; deriva modelo↔base en verde en tres bases.
- Qué no anda: siguen las cuentas `9.1.02`/`9.1.03`/`9.1.04` y `9.2.x` porque `AsientoDeEntrega` y `AsientoDeDevolucionDelFondo` las usan; los recorridos `h14m1`/`h14m3`/`h8m4` de `despliegue/ensayos/integracion` siguen llamando endpoints que retiró H2.S1.M8.
- Qué falta exactamente: (1) respuesta de contabilidad/Pablo sobre S4 (mapeo propuesto en la fila: `FONDO_DE_GARANTIA`→2.1.03, `POZO_GRUPO`→2.1.02, `DESEMBOLSO_CONFIRMADO`→1.1.01, USD vacío); luego cambiar `generar_compose.py`/`application.yml`, borrar `9.x` de las semillas y repetir el humo; (2) correr en TEST las consultas y el contract de la fila (marcadas «TEST:»); (3) reescribir los recorridos vivos contra el camino automático.
- Dónde quedó: rama `claude/dec9-lote1-20261210`; compila; `testBarrido` rc 0.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S2.M2, H1.S2.M3, H2.S1.M5, H2.S1.M6 | A MEDIAS (según el PLAN; fuera de esta pasada) | lo que dice cada fila |
| H3.S5.M3 | TODO (según el PLAN; fuera de esta pasada) | su fila |
| CU-29 / `ConsumoDeDevolucionDelFondo` | DECISION_REQUIRED | Pablo: ¿se retira CU-29 a favor de `CierreDelCicloDelFondo` (H3.S3.M6)? Hoy sigue debitando la billetera de sistema `FONDO_GARANTIA`, que ya no recibe recargos |
| Parámetros del modelo A | Pablo/Cumplimiento (97.5.4, D32) | con `aportaya.modelo-a.habilitado=false` (omisión) no hay recargo ni cobertura automáticos |

## Evidencia
Todo en `docs/trabajo/2026-12-10-dec9-lote1/evidencia/` (sin datos de personas; las filas de prueba son sintéticas):
- `H2.S1.M9-resumen-junit.txt` y los XML de `CUCoberturaYRecargoAlVencerLaGraciaTest`, `CUConsumoDeRecargoTest`, `CU21RecargoPorMoraRetiradoTest`, `CU67AportadoDelGrupoTest`.
- `H2.S1.M9-aplicar-fresca.txt` (= `H2.S1.M3-aplicar-fresca.txt`): `aplicar.sql` x2 y con las dos banderas, humo 159 OK / 0 FALLA, semillas minimos/dev/volumen x2 con salida 0.
- `H2.S1.M9-contract-viejo.txt`, `H2.S1.M9-contract-fondeo-viejo.txt`, `H2.S1.M3-contract-viejo.txt`: aborta con importe o fila, quita sin ellos, idempotente.
- `H2.S1.M9-deriva-esquema.txt` (= `H2.S1.M3-deriva-esquema.txt`) y `deriva-esquema.py` (el comando).
- `H2.S1.M9-grep-fondo-viejo.txt`: lo que queda al buscar el código viejo.

Comandos de cierre corridos (salida 0): `./gradlew spotlessApply`, `./gradlew compileTestJava`, `./gradlew testBarrido --continue`, `python3 scripts/verificar_boveda.py` (TODO OK), `verificar_criterios.py` (sin divergencias), `verificar_matriz_negativa.py` (306 con prueba, 1 hueco de `publicidad` previo y ajeno), `python3 -I scripts/catalogo_de_datos.py --escribir`, `generar_catalogo_operaciones.py`, `generar_postman.py`, `generar_gateway.py --verificar`, `registrar_esquemas.py extraer --verificar` (0 deriva), `generar_compose.py` y `--coolify` (sin diff).

## No cubierto
- Integración real con Kafka entre `aportes` y `garantia` (el pacto y el consumidor están probados por separado; el disparo se probó llamando al servicio): TEST.
- Caída de `garantia` o `aportes` a propósito, traza con `correlationId` y qué queda inconsistente por cuánto tiempo (regla 98.8): TEST.
- Aplicación del CONTRACT en TEST/producción (destructivo: lo aplica Pablo con respaldo, filas «TEST:» de las dos filas del PLAN).
- Dos entregas con `cubiertoMutual` deprecado: ningún cliente del monorepo lo lee (búsqueda en `apps/` y `packages/`), pero un cliente externo no se pudo comprobar.

## Desvíos del plan
- El alcance de H2.S1.M9 creció a `entregas`/`garantia` (`cubiertoMutual`, `monto_cubierto_mutual`) porque eran la misma cobertura vieja vista desde los consumidores de `aportes`; sin retirarlos, `aportes` no podía soltar el campo.
- `H2.S1.M3` ganó un contract propio con bandera propia (`contraer_h2s1m3`) en vez de apoyarse en la primera vuelta, que solo había retirado el modelo.
- La bóveda `docs/Modelos` se tocó de forma SELECTIVA (las notas de las tablas cambiadas): regenerarla entera expone deriva ajena (entidades sin caso de uso, notas de otros módulos) y `verificar_boveda` falla por cosas que no son de este trabajo.

## Riesgos residuales y deuda
- Hasta que Pablo cargue los parámetros del modelo A y lo encienda, el recargo por mora y la cobertura automática NO corren: es la consecuencia directa de retirar el flujo viejo (declarado, no accidental).
- Sin saldo suficiente en el fondo no se cubre ni se aplica recargo (no se inventa deuda): la cuota sigue impaga y la cobertura queda RECHAZADA con su motivo.
- `garantia contractTest RestriccionVigenteProductorContratoTest` (5 de 8 en rojo) falla por `OrigenDeLaPeticion.ip` fuera de una petición web: previo y ajeno (el código de `web/` no se tocó); clasificación pendiente (`TEST_BUG` probable).
- El `app.entorno` de las semillas de desarrollo y la base `pasanaku` local quedaron migradas con las dos banderas; no es TEST.

## Decisiones y ambigüedades
- S3 (el recargo es del perjudicado, el pozo del grupo) y la ruta de los cobros históricos de recargo hacia el pozo: confirmar con Pablo y Cumplimiento.
- S5: fecha de retiro de `cubiertoMutual` (2027-03-31 propuesta): confirmar con Pablo.
- S4: mapeo contable de `POZO_GRUPO`, `FONDO_DE_GARANTIA` y `DESEMBOLSO_CONFIRMADO` al plan real: confirmar con contabilidad (97.5.4).
- CU-29 y `ConsumoDeDevolucionDelFondo` (ver Pendiente): confirmar con Pablo.
- Seguridad (BOLA de `organizador`, regla 90.1.3): lo hizo la pasada previa de la rama (commit `f7ca527a2`, evidencia `bola-cu96.txt`); esta pasada no lo modificó.

---

## Pasada dec9-lote1 (segunda vuelta): H2.S1.M5 y H2.S1.M6

> **AVANCE de esta pasada: 0 filas pasan a HECHO; H2.S1.M5 y H2.S1.M6 quedan A MEDIAS solo por la aplicación destructiva en TEST/producción (`TEST:` en cada fila del plan). Todo lo que se resuelve con código está escrito y probado (peldaño `TESTED`).**

### Completado en código (peldaño TESTED, evidencia en `evidencia/`)
- **M5** contract `sql/15_infra/contract_h2s1m5_aval_columnas.sql` (`-v contraer_h2s1m5=1`): probado x2 en Postgres 16 local (aborta con dato en TRUE; quita ambas columnas; segunda corrida no-op) — `H2S1M5-contract.txt`. `ejecutarAval` fuera de `garantia` 4.0.0 (404); `garantia` test 115 / webTest 83 / integrationTest 194 — `H2S1M5-garantia-4.0.0.txt`, `H2S1M6-suites.txt`. Bóveda: solo la ficha `configuracion_grupo.md`.
- **M6** (a) `PARTICIPANTE` recibe `GRUPO_CREAR` y `GRUPO_ADMINISTRAR` (antes solo el rol `ORGANIZADOR`, que nada asigna desde D25: un participante con KYC no podía crear un grupo) — `H2S1M6-permisos-semilla.txt`; (b) `organizador` 3.0.0 sin `consultarEstadoDeOrganizador` y con `GRUPO_ADMINISTRAR` en CU-93 apelar y CU-95/96 (guardia de propiedad intacto); (c) contract del rol `sql/15_infra/contract_h2s1m6_rol_organizador.sql` (`-v contraer_h2s1m6=1`) probado x2 — `H2S1M6-contract-rol.txt`; (d) decisiones en el addendum de ADR-072; (e) pruebas: crear grupo con sesión PARTICIPANTE + KYC (202), 403 sin `GRUPO_CREAR`, 422 sin KYC, 403 sin `GRUPO_ADMINISTRAR` en las rutas de automatización, 404 de la ruta retirada.
- Gates: `testBarrido` OK, `verificar_criterios`, `verificar_matriz_negativa`, `verificar_boveda`, `verificar_contratos_limites`, `verificar_pruebas_web` rc=0 (`H2S1M5-M6-gates-python.txt`); generadores (clientes, catálogo de operaciones, postman, catálogo de datos, matriz, gateway --verificar) corridos.

### A medias
- **H2.S1.M5** — Qué anda: contract y retiro de ruta (arriba). Qué no anda: el `DROP COLUMN` real en TEST/prod no se corrió. Falta: `TEST:` con respaldo restaurado y `psql -v contraer_h2s1m5=1 -f sql/aplicar.sql`. Dónde quedó: rama `claude/dec9-lote1-20261210`, compila.
- **H2.S1.M6** — Qué anda: lo de arriba. Qué no anda: `CONTRAER_H5S1M3` (seis tablas) y el contract del rol no corridos en TEST/prod; backoffice `typecheck` y `flutter analyze` no corridos. Falta: `TEST:` de la fila; narrativa `docs/entidades` y `CU-90..92`. Dónde quedó: igual.

### No cubierto
- Ningún recorrido contra servicios vivos (solo web/integración por servicio); el pacto `organizador`→`grupos` sigue contra doble (regla 65). No se ejercitó la apertura real de un grupo end-to-end con el token emitido por `identidad` (solo la semilla de permisos y el web test del controlador).

### Riesgos residuales y decisiones (supuestos a confirmar con Pablo)
- `GRUPO_ADMINISTRAR` global abre a todo participante con KYC la búsqueda por teléfono (rastro de lectura D9); alternativa: rol con ámbito GRUPO al crear el grupo.
- CU-93 se conserva; `organizador` no se retira (98.7); `anunciante.organizador_id` no se renombra.
- Fallos ajenos reproducidos con mis cambios en stash: `verificar_seguridad.py` (1, SQL concatenado en tests de otras filas) y `garantia:contractTest` (5, `RestriccionVigenteProductorContratoTest`, "No thread-bound request").

---

## Pasada dec9-lote1 (tercera vuelta): H1.S2.M2, H1.S2.M3 y el BOLA de `organizador`

> **AVANCE de esta pasada: 2 filas pasan a HECHO (H1.S2.M2 y H1.S2.M3); plan `2026-11-21-plan-correcciones`: 57 / 71 — 80,3 %** (`python3 .claude/hooks/plan_status.py`). Peldaño de evidencia (regla 30): **TESTED** en ambas; ninguna llega a `VERIFIED` (no se ejercitó con servicios vivos ni con un dueño apagado a propósito, regla 98.8).

### Completado (código, pruebas dirigidas y gates en verde; salidas en `evidencia/h1s2m2-*.txt` y `evidencia/h1s2m3-*.txt`)
| ID | Qué se logró | Verificación | Resultado |
|---|---|---|---|
| H1.S2.M2 | El cliente ya no afirma datos de negocio: `garantia` 5.0.0 (declarar sin `montoInvolucrado`/`diasMora`, que lee de `aportes` 2.5.0 `consultarHechosDeLaObligacion`; disolver sin `totalAportado`/`totalEntregado`/`masaDisponible`/`posiciones`, que lee de sus tres dueños) y `entregas` 5.0.0 (la ruta retirada `liquidarEntrega` pierde `bruto`/`recaudado`/`deducciones`) | `:servicios:{aportes,garantia,entregas}:{test,webTest,integrationTest}`, `testBarrido`, `verificar_criterios.py` | PASS: aportes `CU25HechosDeLaObligacionTest` 6/6 (PostgreSQL real) y `HechosDeLaObligacionPactoWebTest` 5/5; garantia `HechosDeLaObligacionPorHttpTest` 4/4, `DeclaracionConHechosDeSuDuenoResilienciaTest` 5/5 (PostgreSQL real), `DeclaracionConHechosDeSuDuenoWebTest` 2/2, `GarantiaControllerWebTest` (disolución); suites completas en verde |
| H1.S2.M3 | Matriz negativa en 0 huecos de 306 y `verificar_seguridad.py` ampliado (bloque 8) | `python3 scripts/verificar_matriz_negativa.py`, `python3 scripts/verificar_seguridad.py`, `:servicios:publicidad:webTest --tests '*VerificarSocioComercialWebTest'` | PASS: `TOTAL con=306 huecos=0`; `TODO OK · 16 aviso(s)`; 2/2 |

BOLA de `organizador` (`CU96EjecutarTarea.aprobar`/`anotarEjecucion`, regla 90.1.3): ya estaba hecho en la rama (puerto `AdministradoresDeGrupo` con pacto, timeout, circuit breaker y doble en tres niveles; `CUAdministradorDelGrupoTest` y `AdministracionDelGrupoWebTest` con organizador de otro grupo = 404). Esta pasada lo verificó presente en la matriz (`aprobarTarea`, `anotarEjecucion` vinculados, 0 huecos) y no lo modificó.

Regla 91.6 (importe en la declaración): el monto sale del saldo pendiente de aportes (cadena decimal, escala 2, no negativo, con su moneda); la operación no mueve fondos ni crea asientos (solo abre el expediente), por lo que no hay contra-asiento ni redondeo; idempotencia: un expediente por obligación (`DeclaracionConHechosDeSuDuenoResilienciaTest.limite`: dos declaraciones, una fila).

### Decisiones y ambigüedades (supuestos a confirmar con Pablo)
- Los hechos de la obligación se leen con una ruta nueva de servicio de `aportes` (`SERVICIO_GARANTIA`), no con `RecaudoPorHttp` (no trae días de mora ni la obligación fuera de un periodo): decisión de diseño de esta pasada.
- Versiones mayores `garantia` 5.0.0 y `entregas` 5.0.0 (96.4): el backoffice y la app no mandaban esos campos; un cliente viejo que los mande recibe 400 en `garantia` y 410 en `entregas`. Fecha de retiro de la ruta `liquidarEntrega`: la fija la telemetría (a confirmar).
- En `entregas` se reemplazaron tres pruebas que verificaban 400 sobre el cuerpo de una ruta que ya responde siempre 410 (EFECTIVO_ORGANIZADOR, método inventado, fecha rota) por una que afirma 410 sin leer el cuerpo con esos mismos cuerpos; no se debilitó el requisito (el organizador no es caja sigue sin camino).
- Se corrigieron tres concatenaciones de SQL en pruebas de otra fila (M9) que hacían fallar `verificar_seguridad.py`; es un cambio mínimo declarado fuera de las dos filas.

### No cubierto
- Ningún recorrido con `aportes`, `garantia` y `entregas` vivos, ni con `aportes` apagado a propósito (TEST en la fila H1.S2.M2).
- La matriz negativa es estática: no ejecuta las pruebas que vincula ni recorre un servidor con dos sesiones (TEST en la fila H1.S2.M3).
- `garantia:contractTest` y el backoffice/`flutter analyze` no se corrieron (el contrato de `garantia` perdió campos de entrada que el backoffice no usaba; en `apps/` los usos de `diasMora`/`montoInvolucrado` son lecturas de la respuesta del expediente y ninguna pantalla llama a `declararIncumplimiento` ni a `iniciarDisolucion`).

