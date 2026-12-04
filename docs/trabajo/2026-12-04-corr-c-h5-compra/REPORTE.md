# Reporte — CORR-C H5: compra con retención en la tienda de aliados

> **AVANCE: 12 / 13 — 92,3 %.** La revisión independiente (`evidencia/REVISION.md`) dio FAIL por F1; F1 está corregido (H5.S1.M5) y falta ver en CI que `test/alianzas` corre (H5.S3.M3). Peldaño: **TESTED**.

- Fecha: 2026-12-04 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/corr-c-h5-compra` (desde `origin/dev`) · PR draft: #604 a `dev` (sin merge)
- Peldaño de evidencia alcanzado:
  - Backend núcleo (`pagarAlAliado`, marca, evento al vencer): `TESTED` contra base real + regresión del módulo en verde (incluye barrido y pisos de cobertura). No `VERIFIED`: sin ensayo con los servicios levantados.
  - Backend publicidad (CU-139): `TESTED` contra base real con núcleo como **doble declarado** (regla 65) y adaptador real contra servidor HTTP; regresión del módulo en verde (barrido y cobertura incluidos).
  - App: `VERIFIED_FUNCTIONAL_ONLY` a nivel widget (sin capturas por viewport/tema; goldens Linux en CI).
  - Peldaño del trabajo (el más bajo): **TESTED**. No se declara «listo».

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H5.S0.M1 | Modelo: motivo `COMPRA_A_ALIADO`, `ejecucion_pendiente`, cuenta `OBLIGACION_ALIADOS`, tablas `compra_a_aliado`, `compra_a_aliado_operacion`, `representante_socio_comercial`, stock en `publicacion_comercial`; CU-139 en la bóveda | `python3 scripts/generar_ddl.py`; `verificar_boveda.py`; `psql -f sql/aplicar.sql` (base nueva y actualización sobre `origin/dev`) | PASS — [`evidencia/s0-modelo.txt`](./evidencia/s0-modelo.txt) |
| H5.S0.M2 | Contratos núcleo 1.9.0 y publicidad 1.2.0 (aditivos) | compilación del código generado + webTests | PASS — `evidencia/s1-regresion-*.txt` |
| H5.S1.M1 | `comprarAAliado`: doble envío → mismo `compraId`, una retención; precio/stock/plazo/saldo/caída | `./gradlew :servicios:publicidad:integrationTest --tests '*CU139*'` | PASS — [`evidencia/s1-m1-m3-publicidad-compra.txt`](./evidencia/s1-m1-m3-publicidad-compra.txt) |
| H5.S1.M2 | `pagarAlAliado` solo servicio, comisión desde `tarifas`, un asiento cuadrado, cuadre desde el mayor, reversa por contra-asiento | `./gradlew :servicios:nucleo-financiero:integrationTest --tests '*PagoAlAliado*'` | PASS 11/11 — [`evidencia/s1-m2-nucleo-pago-al-aliado.txt`](./evidencia/s1-m2-nucleo-pago-al-aliado.txt) |
| H5.S1.M3 | Confirmación de entrega (BOLA) con marca + evento `retencion_liberada`: carrera con reloj (ambas ramas observadas), evento repetido, stock devuelto una vez | mismos dos comandos | PASS — ídem |
| H5.S1.M4 | «Comprar con mi saldo» con hoja de confirmación; doble envío bloqueado (2 toques → 1 POST); 422/503 accionables; sin billetera | `flutter test test/alianzas/ test/widget/tienda_en_la_barra_test.dart` | PASS 18/18 — [`evidencia/s1-m4-app.txt`](./evidencia/s1-m4-app.txt) |
| H5.S2.M1 | Cliente Dart de publicidad 1.2.0 | `./gradlew generateOpenApiClients` + `dart analyze` | PASS (0 errores) — `evidencia/s1-m4-app.txt` |
| H5.S2.M2 | Matriz de autorización negativa (80.2.3) en las dos puntas | webTests `CompraAAliadoWebTest` 9/9, `PagoAlAliadoWebTest` 4/4, `soloElAliadoDuenoConfirma` | PASS |
| H5.S2.M3 | Evidencia 91.6 y 98.8 | — | [`evidencia/91-6.md`](./evidencia/91-6.md), [`evidencia/98-8.md`](./evidencia/98-8.md) |
| H5.S1.M5 | F1: una retención con la entrega confirmada ya no se puede liberar por `/cierre` (precondición en el `UPDATE`); el pago al aliado sigue asentando | `./gradlew :servicios:nucleo-financiero:integrationTest --tests '*CU13PagoAlAliadoCarreraTest*'` (rojo sin arreglo, verde con él) + regresión completa | PASS — [`evidencia/s1-m5-f1-liberacion-marcada.txt`](./evidencia/s1-m5-f1-liberacion-marcada.txt) |
| H5.S3.M1 | Regresión de los módulos tocados + `yarn lint` | local: secuencia de CI de núcleo y publicidad, `flutter analyze`/`test`; CI del PR: job Frontend 145357889497 | PASS — `evidencia/s1-regresion-*.txt`, [`evidencia/lint.txt`](./evidencia/lint.txt) |
| H5.S3.M2 | PR draft a `dev` | `gh api …/pulls/604` | abierto, sin merge |

## A medias
### H5.S3.M3 — La CI corre `test/alianzas` (O2 de la revisión)
- Qué anda: `apps/movil/package.json` → `test:front` incluye `test/alianzas`; local `flutter test test/alianzas --timeout 60s` → 13/13.
- Qué no anda: todavía no lo vi correr en el job «Frontend — Flutter y Angular» de la CI.
- Qué falta exactamente: que el job Frontend del último push pase y su log muestre `test/alianzas`.
- Dónde quedó: rama `claude/corr-c-h5-compra`; compila.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| (fuera del plan) Ensayo de punta a punta con núcleo + publicidad + Kafka levantados, apagando núcleo (98.8.4) y con traza `correlationId` (98.8.5) | TODO | Despliegue en TEST tras el merge; no se mergea desde acá |
| (fuera del plan) Trabajo de publicidad que reintente pagos `ENTREGA_CONFIRMADA` y barra compras `PENDIENTE_RETENCION` viejas | TODO | Microtarea nueva en el próximo trabajo (riesgo registrado abajo) |
| (fuera del plan) Alta de `representante_socio_comercial` por pantalla/endpoint de backoffice | TODO | Decisión de Pablo (A-H5-4) |

## Evidencia
Índice de `evidencia/`: `entorno.txt` · `s0-modelo.txt` · `s1-m2-nucleo-pago-al-aliado.txt` · `s1-m1-m3-publicidad-compra.txt` · `s1-regresion-nucleo.txt` · `s1-regresion-publicidad.txt` · `s1-m4-app.txt` · `lint.txt` · `91-6.md` · `98-8.md`.

```text
$ ./gradlew :servicios:nucleo-financiero:{spotlessCheck,testBarrido,test,webTest,integrationTest,contractTest,sagaTest,jacocoTestCoverageVerification} --continue → exit 0
integrationTest: 106 clases · 569 tests · 0 failures   webTest: 23 clases · 134 tests · 0 failures
$ ./gradlew :servicios:publicidad:{…mismo conjunto…} --continue → exit 0
integrationTest: 18 clases · 81 tests · 0 failures     webTest: 7 clases · 36 tests · 0 failures
$ flutter test test/alianzas/ test/widget/tienda_en_la_barra_test.dart → +18: All tests passed!
CARRERA | vuelta 0 pago=PAGADA retencion=EJECUTADA asientos=1
CARRERA | vuelta 1 pago=AP-CU13-03 retencion=LIBERADA asientos=0
```

### CI del PR #604 sobre `7ae66f069` (última corrida)
```text
success · Formato, reglas propias y compilacion        success · La boveda y el esquema no divergen
success · Contratos y clientes generados             success · Bóveda, seguridad, carriles y despliegue coherentes
success · Los cinco corredores (test, webTest, integrationTest, contractTest, sagaTest, cobertura de todo el repo)
success · Frontend — Flutter y Angular (yarn lint, test:front, pruebas de la app)
success · App — goldens (Linux)                       success · bootJar y docker build · Trivy
success · Esquema, semillas y prueba de humo sobre PostgreSQL real · Base efimera, semillas y permisos
pendientes al cerrar la sesión: App — navegación en simulador iOS (macOS) y Release iOS (macOS), en cola
```

## No cubierto
- **Integración real publicidad ↔ núcleo**: publicidad se probó contra un DOBLE declarado del contrato `BilleteraDeCompras` (tres niveles) y el adaptador real contra un servidor HTTP con los cuerpos del contrato; no se levantaron los dos servicios juntos (regla 65: queda pendiente contra lo real).
- **Kafka**: el consumidor de `retencion_liberada` se probó por su método `procesar` contra base real; no se publicó un evento real por Kafka.
- **Prueba visual** de la hoja de compra (3 viewports × 2 temas): no se tomaron capturas nuevas; los goldens existentes de la tienda pasaron en CI («App — goldens (Linux)»), pero no hay golden de la hoja.
- Jobs de macOS (navegación en simulador iOS y Release iOS): en cola al cerrar; resultado sin ver.
- **Pacto consumer-driven** automatizado entre publicidad y núcleo.
- Descuento de la devolución «en la próxima liquidación del aliado»: la liquidación por lote no existe aún.
- `yarn lint` no corrió localmente (sin yarn 4 en el contenedor); corrió en verde en la CI.
- **Corrección de una sobre-afirmación anterior (O2 de la revisión):** este reporte decía que la CI corría «las pruebas de la app» de la tienda. No era así: `test:front` no incluía `test/alianzas`, así que `compra_test.dart` (el DoD de H5.S1.M4) solo había corrido localmente. Se agregó a `test:front` (H5.S3.M3).

## Desvíos del plan
- `pagarAlAliado` no consulta a `publicidad` socio/precio (el diseño lo sugería): el importe es exactamente lo retenido y el reparto por aliado vive en la compra; evitar la cadena de tres saltos (98.2.5). Núcleo acredita una cuenta `OBLIGACION_ALIADOS` por moneda.
- Redondeo: `Dinero` no admite más de 2 decimales; la comisión llega redondeada de `tarifas` y no hay residuo en núcleo (el diseño hablaba de HALF_EVEN en núcleo).
- `generar_ddl.py` ahora admite columnas obligatorias agregadas con DEFAULT constante (`ejecucion_pendiente`, `stock_reservado`), necesario para bases existentes.
- Tabla nueva `representante_socio_comercial` (no estaba en el diseño): sin ella no había cómo hacer el control BOLA de «el aliado dueño confirma».
- `EntradaCompra` lleva `cuentaBilleteraId` (A-H5-2).
- Se actualizaron cifras citadas en `docs/planes/*` y `README.md` porque `verificar_boveda.py` las exige.
- Entorno: Docker Hub 429 → `postgres:16` desde `mirror.gcr.io`; Flutter 3.44.8 instalado por git en el scratchpad; tokens de diseño generados con `node packages/tokens/scripts/*.mjs` (sin yarn 4).
- La CI del PR marcó: SQL concatenado (regla propia «prohibición 2» de `verificar_seguridad.py`), cifra en `docs/Seguridad.md`, y Postman/catálogo de operaciones sin regenerar. Corregido: SQL en text blocks y los estados como parámetro `= ANY (?::varchar[])`; `generar_postman.py` y `generar_catalogo_operaciones.py` regenerados; regresión de publicidad repetida en verde.
- Rondas de CI del PR: trazabilidad bóveda↔pruebas (`verificar_criterios.py`: nombres de prueba = criterios del CU o prefijos admitidos, códigos AP-CU139 completos en el contrato), fichas de negocio de las tablas nuevas (`verificar_narrativas.py`), `errores.dart` de la app volvió a 200 líneas (mensajes de CU-139 en `errores_de_la_tienda.dart`), y `@Permiso` con literal para la matriz de autorización (`MatrizDeAutorizacionContratoTest`).
- Los tests y clases que pasaron de 300 líneas se dividieron (barrido): `EntregaDeCompra`, `CuerpoDelCierre`, `BaseDeCompras`, `BaseDePagoAlAliado`.

- Al cerrar, el candado `blocker_gate.py` (regla 65) señaló **H9.S1.M5 [BLOQUEADO]** de `docs/trabajo/2026-12-04-corr-b-alta/PLAN.md`: es de otro trabajo (CORR-B), ya está en `dev`, y su fila declara la simulación en tres niveles (`refresco_sin_respuesta_test.dart`) con una redacción que el candado no reconoce. No se tocó (fuera de alcance, regla 00 §3). A confirmar por la sesión dueña de CORR-B.

- **Revisión independiente** (`evidencia/REVISION.md`, otra sesión): FAIL por **F1** — el titular podía liberar por `POST /billetera/retenciones/{id}/cierre` una retención `COMPRA_A_ALIADO` con la entrega ya confirmada (`ejecucion_pendiente` solo la respetaba el vencimiento), y el aliado quedaba sin cobrar. Corregido en H5.S1.M5. **O1** (una billetera ajena se informa como «saldo insuficiente» porque núcleo usa `AP-CU13-01` para las dos cosas) queda registrado, sin cambiar: separarlo es un cambio del contrato de errores de CU-13 que afecta a otros consumidores; nada se retiene en ese caso. **O3** ya estaba declarado.

## Riesgos residuales
- **Compra `PENDIENTE_RETENCION` abandonada**: si núcleo cae y la persona no reintenta, la unidad de stock queda reservada (sin plata apartada). Falta un trabajo de barrido.
- **Pago con núcleo caído**: la compra queda `ENTREGA_CONFIRMADA`; si la marca no llegó a ponerse, la retención puede vencer y el aliado ve `COMPRA_VENCIDA` aunque entregó. Falta el trabajo de reintento automático (diseño §3 paso 5).
- **`PAGO_FALLIDO`** (rechazo definitivo de núcleo): queda para Operaciones, sin pantalla todavía.
- Sin representantes cargados, ningún aliado puede confirmar entregas en TEST.

## Decisiones y ambigüedades
- **A-H5-1** (REV-C R-C-13): oferta con `entrega_estimada_dias ≥ 7` → 422 `AP-CU139-05` (opción (a), conservadora). Confirmar con Pablo.
- **A-H5-2**: la billetera de la compra viaja en el cuerpo; núcleo verifica titular (una cuenta de grupo no tiene `usuario_id` del participante y se rechaza). Confirmar con Pablo.
- **A-H5-3**: stock `NULL` = sin tope; `0 ≤ reservado ≤ total`.
- **A-H5-4**: quién representa al aliado (tabla nueva, alta por fuera de este trabajo). Confirmar con Pablo.
- Decisiones de Pablo del 2026-12-04 **no reabiertas**: retención 7 días (`aportaya.publicidad.compras.dias-de-retencion: 7`), devolución la paga el aliado (contra-asiento), comisión desde `tarifas` (hoy 0).
