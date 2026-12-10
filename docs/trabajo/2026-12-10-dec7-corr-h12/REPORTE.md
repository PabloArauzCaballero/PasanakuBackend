> **AVANCE: 3 / 7 — 42,9 %.** (H1.S1.M1, M4 y M7 HECHO; M2, M3, M5 y M6 A MEDIAS. Las filas ajenas que esta sesión tocó están en sus propios planes.)

# Reporte — dec7: filas abiertas de H1/H2 del plan de correcciones y de dec6-corr-h12 / h3b / h3d

- Fecha: 2026-12-10 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec7-corr-h12-20261210` (desde `origin/pablo/tren2-20261210`, con `origin/dev` fusionado al final)
- Peldaño de evidencia alcanzado, por área: renombre de la cuenta lógica, `POST /reclamos/propios`, comisión sin descuentos y pruebas de recurso ajeno (conversaciones, publicidad, identidad, grupos): **TESTED** contra PostgreSQL 16 real (Testcontainers) y MockMvc; generadores y gates de Python: **RUNS**. No hay ejercicio de punta a punta con todos los servicios, así que ningún área llega a `VERIFIED`. El peldaño del trabajo es el más bajo: **TESTED**.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Cuenta lógica `RESERVA_RESPALDO` → `FONDO_DE_GARANTIA` en `nucleo-financiero`, `garantia`, `entregas`, semillas y compose; `grep` = 0 fuera de la historia | `./gradlew :servicios:nucleo-financiero:integrationTest --tests '*CU24*' --tests '*CUConsumoDeRecargoTest' :servicios:entregas:integrationTest --tests '*CU22Deduccion*'` + `:servicios:garantia:test --tests '*CU29AsientoDelFondoTest'` | 62 pruebas, 0 fallos (`evidencia/h1s1m1-renombre-cuenta.txt`) |
| H1.S1.M4 | `POST /reclamos/propios` (`cumplimiento` 1.3.0, aditivo): persona del token, idempotente por `usuario:clave` con `UNIQUE(clave_idempotencia)`, AP-CU52-08/09 | `./gradlew :servicios:cumplimiento:test :webTest :integrationTest` | 588 pruebas, 0 fallos; `CU52ReclamoPropioTest` 5/5 (8 hilos) y `ReclamoPropioWebTest` 4/4 (`evidencia/h1s1m4-reclamo-propio.txt`) |
| H1.S1.M7 | Comisión sin descuentos ni exenciones (`tarifas` 2.1.0, AP-CU30-06, AP-CU31-05) | `./gradlew :servicios:tarifas:test :webTest :integrationTest` | verde; `CU30SinDescuentosTest` 3/3 (`evidencia/h1s1m7-sin-descuentos.txt`) |

## A medias
### H1.S1.M2 — Matriz negativa (h12 H2.S1.M4 / plan-correcciones H1.S2.M3)
- Qué anda: huecos **67 → 16**, tope bajado. Pruebas reales nuevas contra la base: `CU155CarpetasAjenasTest` (2), `CU147ProductosAjenosTest`, `CU144ImportacionAjenaTest`, `CU134ExpedienteAjenoTest` (2: otra persona no presenta descargo, no apela ni lee el expediente de medida de alguien más; la persona afectada sí), `CU69InvitarAjenoTest`. 8 vínculos declarados a pruebas existentes y 23 excepciones declaradas.
- Qué no anda: 16 huecos: `publicidad` 12 (reseñas, sugerencias, campañas, impresiones, documentos, portal), `organizador` 2 (servicio que se retira), `grupos` 1 (`canjearInvitacion`), `auditoria` 1 (`descargarExportacion`).
- Qué falta exactamente: una prueba por endpoint en `publicidad`, `grupos.canjearInvitacion` y `auditoria.descargarExportacion` (esta última valida solicitante en `CU58`, sin prueba que el escáner reconozca).
- Dónde quedó: la rama, compila, `verificar_matriz_negativa.py` TOTAL con=269 huecos=16.

### H1.S1.M3 — Clave del anunciante de `publicidad` (S2)
- Qué anda: decisión S2 de dec6 y un diseño mínimo registrado en el PLAN. Qué no anda: `publicidad` sigue consultando `organizador`. Qué falta: puerto `AdministradoresDeGrupo` contra un endpoint de `grupos` («¿creó un grupo y tiene KYC aprobado?», con credencial de servicio: hoy no existe), reinterpretar `organizadorId` como usuario administrador sin renombrar la columna (el renombre rompe el contrato), reescribir ~10 pruebas y la fixtura que siembra `organizador.organizador`. Dónde quedó: sin cambios de código.

### H1.S1.M5 — Logro «Grupo perfecto» persistido (h3d H2.S1.M3)
- Qué anda: nada nuevo (`GrupoPerfecto` con clave determinista, de dec6). Qué no anda: no se persiste. Qué falta: entidad `logro_de_grupo` con `UNIQUE(clave_idempotencia)` en `06_transparencia_reputacion.puml` → DDL, repositorio, consumidor idempotente del cierre de ciclo, evento hacia `garantia`, y actualizar las cifras citadas en `docs/planes`/`README` (380 tablas) y la bóveda. Dónde quedó: sin cambios; decisión registrada.

### H1.S1.M6 — Lecturas de dueño (plan-correcciones H1.S2.M2)
- Qué anda: `tarifas` ya no acepta descuento ni exención del cliente. Qué no anda: `diasMora`/`montoInvolucrado`/posiciones (`garantia`) y `deducciones`/`bruto`/`recaudado` (`entregas`) siguen en los contratos. Qué falta: puerto de lectura a `aportes`/mayor (molde `RecaudoPorHttp`, doble en tres niveles) y versión mayor nueva de `garantia`/`entregas` con la pantalla de backoffice, clientes y simulador. Dónde quedó: sin cambios.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| h12 H5.S1.M3 `CONTRAER_*` del organizador | BLOQUEADO (DECISION_REQUIRED, destructiva) | respaldo restaurado y conteo previo, lo aplica Pablo (97.3.6) |
| h12 H1.S1.M2 retirar CU-90/91/92 de la bóveda | A MEDIAS | va junto con `CONTRAER_*` |
| plan-correcciones H2.S1.M5 `DROP COLUMN` / H2.S1.M7 `es_manual` | A MEDIAS | respaldo verificado, lo aplica Pablo |
| h3d H3.S1.M2 parámetros desde el registro | TODO | `GET /tarifas/parametros/{codigo}/vigente` + cliente con circuito + doble en tres niveles (decisión registrada en el plan h3d) |
| h3d H3.S1.M5 vista «qué grupos afecta» | TODO | navegador con capturas y contrato de `grupos` |
| h3d H2.S1.M4 pantallas Flutter | TODO | SDK de Flutter (no hay en este entorno) |
| plan-correcciones H2.S1.M8 / H2.S1.M9 | TODO | camino sustituto de H3.S2.M1 y consumidor del modelo A (H3.S3.M4) |
| h12 H1.S1.M4 `docker compose ps` de las 17 imágenes | A MEDIAS | máquina con acceso a `quay.io` |
| H3.S3.M8, H3.S8.M7, firma de Pablo, iPhone | BLOQUEADO | personas |

## Evidencia
Carpeta `evidencia/`: `h1s1m1-renombre-cuenta.txt`, `h1s1m2-matriz-negativa.txt`, `h1s1m4-reclamo-propio.txt`, `h1s1m7-sin-descuentos.txt`.
```text
CU52ReclamoPropioTest tests=5 failures=0 · ReclamoPropioWebTest tests=4 failures=0
cumplimiento test+webTest+integrationTest: 588 pruebas, 0 fallos
CU30SinDescuentosTest tests=3 failures=0 · tarifas regresion verde
DDL aplicado dos veces sobre base nueva: apply=0 apply2=0 seed=0
verificar_criterios.py -> Sin divergencias entre la boveda y el codigo.
verificar_matriz_negativa.py -> TOTAL con=269 huecos=16
verificar_boveda.py -> TODO OK · verificar_seguridad.py rc=0 · testBarrido BUILD SUCCESSFUL
```
Gates: `spotlessApply`, `scripts/catalogo_de_datos.py --escribir`, `generar_ddl.py`, `generar_semillas.py`, `generar_compose.py`, `generar_catalogo_operaciones.py`, `generar_postman.py`, `generateOpenApiClients` y `packages/simulado` (`yarn build`) sin diff tras el merge de `origin/dev`.

## No cubierto
- Sin ejercicio de punta a punta (gateway + servicios vivos) ni prueba de caída del dependido (98.8.4/5): ninguna operación nueva agrega saltos entre servicios.
- Dinero (91.6): el renombre de la cuenta lógica no cambia importes ni redondeo; sus asientos los ejercitan los 62 tests citados. No se agregaron operaciones de dinero nuevas; la prueba de idempotencia ejecutada es la del reclamo (no mueve fondos).
- `apps/backoffice`: solo cambió `operaciones.json` generado; `typecheck`/`test:front` no se corrieron.
- Reversibilidad: `reclamo_cliente.clave_idempotencia` es una columna nullable (expandir); contraerla no aplica. Verificación de deriva del esquema: `generar_ddl.py` «Sin pendientes», DDL aplicado dos veces sin error; sin chequeo contra entidades del ORM porque jOOQ se regenera por introspección.
- Pantallas, capturas visuales y Flutter: no se tocaron.

## Desvíos del plan
- Las filas de dec6 que esta sesión recibió como «abiertas» (S2, logro persistido, lecturas de dueño, parámetros, vista, Flutter) quedaron A MEDIAS con decisión registrada, porque cada una exige contrato incompatible, tabla nueva con efectos en cifras de la bóveda, o herramientas que este entorno no tiene.
- `ReclamoRepositorio` se partió en `ReclamoIngresoRepositorio` por el límite de 300 líneas (`testBarrido`).

## Riesgos residuales
- Las 23 excepciones de la matriz negativa afirman que esas operaciones solo las limita el permiso; si Pablo quiere acotarlas por área u organización, dejan de ser excepciones.
- `tarifas` 2.1.0 rechaza descuentos que antes aceptaba (compatible en forma, no en comportamiento); si algún cliente externo los mandaba, recibe 422. Retiro de los campos: 2027-03-01.
- Las claves de idempotencia del reclamo propio se guardan como `usuario:clave` (≤ 73 caracteres); una clave del cliente distinta de UUID falla la validación del contrato (400).

## Decisiones y ambigüedades (a confirmar con Pablo)
| # | Supuesto | Confirmar con |
|---|---|---|
| D1 | `FONDO_DE_GARANTIA` es el nombre de la cuenta lógica propia del fondo (reemplaza `RESERVA_RESPALDO`); las cuentas 9.x sintéticas siguen mapeando las demás lógicas | Pablo y contabilidad |
| D2 | El plan F3.S8.M5 («sin descuentos ni exenciones») manda sobre el criterio viejo de CU-36 («precio del segmento»); el segmento se registra pero no rebaja | Pablo |
| D3 | Canal APP/WEB del reclamo propio → puntos PR-APP/PR-WEB del catálogo sembrado | Pablo / cumplimiento |
| D4 | Excepciones de la matriz negativa para operaciones de backoffice/servicio sin titular | Pablo / seguridad |
| D5 | Logro de grupo en tabla propia `logro_de_grupo`; parámetros por `GET /tarifas/parametros/{codigo}/vigente`; `organizadorId` reinterpretado como usuario administrador sin renombrar | Pablo |

## Merge con el tren 3 (#881, `pablo/tren3-20261210`)
Se fusionó `origin/pablo/tren3-20261210` en esta rama. Ambos lados habían implementado lo mismo por separado; se conservó la intención de los dos:

| Choque | Resolución |
|---|---|
| `POST /reclamos/propios` (cumplimiento): dos controladores, dos esquemas `EntradaReclamoPropio`/`SalidaReclamoPropio`, dos `ReclamoPropioWebTest` | Se conserva la implementación de esta rama (idempotencia por `Idempotency-Key` con `UNIQUE(clave_idempotencia)`, regla 91.1.4; canal APP/WEB; AP-CU52-08/09). Del tren 3 se incorpora `diasHabilesPlazo` en `SalidaReclamoPropio` (aditivo, en yaml, controlador y ejemplo del simulado). Se retiran `IngresoPropioDeReclamo`, `ReclamoPropioRepositorio` y su prueba: la deduplicación por «mismo texto abierto» queda cubierta por la clave de idempotencia. **Decisión a confirmar con Pablo (D6).** |
| Comisión sin descuentos (tarifas): ambos lados agregaron AP-CU30-06 y AP-CU31-05 | Un solo chequeo por código. Se conserva el criterio del tren 3: un descuento que viene de un segmento resuelto por CU-36 (precio diferenciado) sí pasa; sin segmento, 422. `CU36Test.cuadre` conserva la aserción del tren 3 (total 0,00, nunca negativo). Ambas pruebas (`CU30SinDescuentosTest`, `ComisionSinDescuentosResilienciaTest`) siguen en verde. **Contradice D2 de arriba: confirmar con Pablo si el segmento debe rebajar.** |
| Archivos generados (`catalogo-operaciones.json`, `operaciones.json`, `flujos.json`, colecciones postman, matriz negativa y su tope, `catalogo-datos.json`, `catalogo-de-datos.md`, `24-metadata-comentarios.sql`, `metadata_enriquecida.json`) | No se editaron a mano: se regeneraron con `generar_catalogo_operaciones.py`, `generar_postman.py`, `catalogo_de_datos.py --escribir`, `inyectar_metadata.py` y `verificar_matriz_negativa.py --escribir`. |

### Evidencia del merge (peldaño TESTED)
```text
python3 scripts/verificar_boveda.py      -> TODO OK (exit 0)
python3 scripts/verificar_criterios.py   -> Sin divergencias entre la boveda y el codigo (exit 0)
python3 scripts/verificar_seguridad.py   -> TODO OK · 16 aviso(s) (exit 0)
python3 scripts/verificar_matriz_negativa.py -> exit 0 (271 con prueba, 16 huecos declarados en el tope)
./gradlew spotlessApply                  -> sin salida, exit 0
cumplimiento: test 48/0 · integrationTest 408/0 · webTest 132/0 · testBarrido 2/0   (tests/fallos)
tarifas:      test 80/0 · integrationTest 179/0 (tras corregir CU36Test.cuadre) · webTest 71/0 · testBarrido 2/0
auditoria:    test 69/0 · webTest 82/0 · testBarrido 2/0
yarn workspace @aportaya/simulado build + test:front -> 6 archivos, 540 pruebas, 0 fallos
```
### CI Frontend rojo heredado del tren 3 (TEST_BUG)
`Frontend — Flutter y Angular` fallaba también en `pablo/tren3-20261210`: el commit `e0b12b317` (D6, los roles de Atlas heredan los permisos de su equivalente) cambió la semilla `10-roles-y-permisos.sql` pero `matriz-de-roles.spec.ts` y `matriz-de-roles-personal.spec.ts` seguían afirmando «ninguna sección». Se actualizaron las expectativas a la regla D6 vigente (SUPER_ADMIN, RISK_MANAGER, COMPLIANCE_*, FINANCE_MANAGER, AUDITOR_READONLY, SUPPORT_AGENT abren lo de su equivalente; MERCHANT_OPERATIONS sigue sin nada) sin debilitar aserciones. `vitest run matriz-de-roles.spec.ts`: 61/61. `matriz-de-roles-personal.spec.ts` solo corre con `ng test` (no pude ejecutarlo localmente: faltan clientes generados en este entorno), así que queda verificado solo por CI. D6 sigue siendo supuesto a confirmar con Pablo/Seguridad.

No cubierto: las suites de los demás servicios del tren 3 (se corrió su `testBarrido`), clientes Dart/TS regenerados, y CI remoto (pendiente de que corra tras el push).
