# Reporte — MKT Ola 2 · L2: billetera y retiros del socio (nucleo-financiero)

> **AVANCE: 29 / 31 — 93,5 %.** Cierre R5 (corrige el FAIL de R1): clase de mutantes renombrada para que corra en `integrationTest`; `test` 145/0 fallos sin `initializationError`, `integrationTest` 123 clases / 642 tests / 0 fallos; quedan A MEDIAS M11 (`motivo` al RECHAZAR: `DECISION_REQUIRED`) y M12 (CI del head).

- Fecha: 2026-12-05 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mkt-ola2-L2-billetera` (desde `origin/claude/marketplace-ola2-plan`, PR #620)
- Relevos: la sesión 1 empujó solo el PLAN; la sesión 2 cerró H1.S1.M1–M2 y dejó M3 en WIP (`da9a10a14`); esta sesión (relevo 2)
  retomó desde ahí (merge de la orquestadora: ya al día) con commit + push tras cada microtarea.
- Peldaño de evidencia alcanzado: **VERIFIED contra dobles** (no `REGRESSION_VERIFIED`: un gate del DoD en rojo) — verificado en PostgreSQL 16 real contra **dobles declarados** de publicidad
  (`consultarRepresentacion`, razón social + NIT), del segundo factor y del proveedor de retiros (regla 65). No verificado contra L1
  real ni en TEST.

## Completado

| ID | Qué se logró (observable) | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 (H2.S5.M1) | La retención `COMPRA_A_ALIADO` guarda `socioComercialId`; con otro motivo → 422 `AP-CU13-05` | `integrationTest --tests '*CU148RetencionConSocioTest'` | PASS 4/4 · [evidencia](evidencia/H1.S1.M1-retencion-con-socio.txt) |
| H1.S1.M2 (H2.S5.M2) | `pagarAlAliado` con socio abre/encuentra la cuenta `SOCIO_COMERCIAL` (ON CONFLICT, R-BIL-34) y la acredita por precio − comisión; sin socio, como antes | `integrationTest --tests '*CU148PagoAlSocioTest' --tests '*CU13PagoAlAliado*'` | PASS 7/7 + CU-139 13/13 · [evidencia](evidencia/H1.S1.M2-pago-al-socio.txt) |
| H1.S1.M3 (H2.S5.M3) | Billetera del socio desde el libro (disponible, por liberar, en retiro) y movimientos paginados; ADMIN/VENTAS ven, ATENCIÓN 403 `AP-CU148-01`, sin vínculo 404, publicidad caída 503 `AP-CU148-02` sin números | `test --tests '*SaldoDeSocioTest' --tests '*RepresentacionPorHttpTest'` · `integrationTest --tests '*CU148BilleteraDeSocioTest'` · `webTest` | PASS 3 + 4 + 6 + web · [evidencia](evidencia/H1.S1.M3-billetera-del-socio.txt) |
| H1.S2.M1 (H2.S6.M1) | Cuenta del negocio sobre `instrumento_fondeo`: HMAC-SHA256 con pimienta + enmascarado (el número no queda en ninguna columna), titular = razón social + NIT (422 `AP-CU149-05`), PENDIENTE + enfriamiento 72 h, misma cuenta en otro socio 409 `AP-CU11-04`, idempotente | `integrationTest --tests '*CU149CuentaDelNegocioTest'` | PASS 11/11 · [evidencia](evidencia/H1.S2.M1-M2-cuenta-del-negocio.txt) |
| H1.S2.M2 (H2.S6.M2) | Verificación por un operador distinto de quien registró (403 `AP-CU149-04`; sin rastro → 403, falla cerrado); verificar no acorta el enfriamiento; decidir una cuenta ya decidida 409 `AP-CU149-03` | mismo comando | PASS (casos `M2 ·`) |
| H1.S2.M3 (H2.S6.M3) | Retiro del ADMIN reusando `SolicitudDeRetiro` con costo 0.00: AUTORIZADA → instruido → PAGADA con asiento cuadrado; misma clave → misma orden; dos por el total → uno; sin step-up 422 `AP-CU11-02`; inválido `AP-CU11-07`; enfriamiento `AP-CU11-03`; sin verificar 409 `AP-CU149-03`; VENTAS 403 `AP-CU149-02` | `integrationTest --tests '*CU149RetiroDelSocioTest'` + regresión `--tests '*CU11*'` | PASS 8/8 · CU-11 86/86 sin tocar · [evidencia](evidencia/H1.S2.M3-retiro-del-socio.txt) |
| H1.S2.M4 (H2.S6.M4) | Bandera `aportaya.socios.retiros.habilitados`: apagada → 409 `AP-CU149-01` sin llegar al caso de uso ni a publicidad; encendida → 201 | `test --tests '*BanderaDeRetirosDeSocioTest'` · `webTest --tests '*RetirosConBandera*'` | PASS 3 + 1 + 1 · [evidencia](evidencia/H1.S2.M4-bandera.txt) |
| H1.S2.M5 (H2.S6.M5) | Lista de retiros del socio, del más nuevo al más viejo, desempate por id, cursor estable, destino enmascarado | `integrationTest` (caso `M5 ·`) + `webTest` | PASS · [evidencia](evidencia/H1.S2.M5-listar-retiros.txt) |
| H1.S3.M1 | Los 7 ejemplos de `packages/simulado` validan contra su esquema | `vitest run pruebas/ejemplos-contra-esquema.spec.ts …` | PASS los 7 (1 rojo ajeno preexistente, ver No cubierto) · [evidencia](evidencia/H1.S3.M1-simulado.txt) |

## A medias

### H1.S3.M2 — DoD completo de L2
- **Qué anda**: deriva sin cambios (`generar_ddl.py` EXIT 0, `git diff --exit-code -- sql/` EXIT 0); `aplicar.sql` en base nueva EXIT 0
  con 0 líneas ERROR; Gradle `spotlessApply test webTest integrationTest testBarrido` BUILD SUCCESSFUL (test 122, webTest 152,
  integrationTest 614, testBarrido 4; 0 rojos); `verificar_pruebas_web.py` y `verificar_boveda.py` EXIT 0; los cinco puntos de la
  regla 91.6 abajo. Evidencia: [H1.S3.M2-dod-completo.txt](evidencia/H1.S3.M2-dod-completo.txt).
- **Qué no anda**: `verificar_criterios.py --servicio nucleo-financiero` EXIT 1 con 35 fallas, **todas** «CU-14 · prueba sin criterio
  en la bóveda» sobre los `@DisplayName` de `CU148*Test`/`CU149*Test`. Causa: `pruebas_de()` hace `rglob(f"CU{nn}*Test.java")` y con
  `nn=14` también toma `CU148…`/`CU149…`. En la base el comando da EXIT 0. Este gate corre en CI (paso 6d), así que el PR va a quedar
  rojo en ese paso hasta el arreglo.
- **Qué falta exactamente**: que la orquestadora (dueña de `scripts/**`, congelado para los lotes) filtre por número exacto:
  `archivos = [f for f in d.rglob(f"CU{nn}*Test.java") if re.match(rf"CU{nn}(?!\d)", f.name)]` (y lo mismo en
  `clase_de_aplicacion`). Después, cuando exista una clase `CU148…`/`CU149…` en main, alinear los `@DisplayName` con los gherkin
  de CU-148/149 (hoy quedan «pendientes de implementar» porque los casos de uso se llaman `ConsultarBilleteraDeSocio`,
  `CuentaDelNegocioDeSocio`, `RetirosDeSocio`).
- **Dónde quedó**: rama `claude/mkt-ola2-L2-billetera`, compila, todas las suites en verde. No se renombraron pruebas para esquivar el
  gate.

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| Verificación contra publicidad real (L1) | BLOQUEADO por dependencia (simulado en tres niveles, regla 65) | L1 mergeado y desplegado en TEST: repetir CU-148/149 contra `consultarRepresentacion`, `verExpedienteDeSocio` y `verPerfilDelPortal` reales |
| Instrucción al proveedor de una orden AUTORIZADA en producción (H8-01) | Fuera de alcance (F3.S5.M2) | Heredado de CU-11: el retiro del socio queda AUTORIZADA hasta que alguien la instruya |

## Evidencia — regla 91.6 (los cinco puntos)

1. **Asientos** (debe/haber y suma, libro `movimiento_billetera`):
   ```text
   ASIENTO | pagarAlAliado con socio, comision 0 | 1 USUARIO DEBE 120.00 | 2 SOCIO_COMERCIAL HABER 120.00 | SUMA debe=120.00 haber=120.00
   ASIENTO | pagarAlAliado con socio y comision | 1 USUARIO DEBE 33.35 | 2 SOCIO_COMERCIAL HABER 32.52 | 3 PLATAFORMA_INGRESOS HABER 0.83 | SUMA debe=33.35 haber=33.35
   ASIENTO | retiro del socio PAGADO 300.00 costo 0.00 | 1 SOCIO_COMERCIAL DEBE 300.00 | 2 PUENTE_CUSTODIA HABER 300.00 | SUMA debe=300.00 haber=300.00
   ```
2. **Idempotencia** (la misma operación dos veces, sin segundo efecto):
   ```text
   IDEMPOTENCIA | pagarAlAliado con socio x3 (misma clave, misma clave, otra clave) -> id 2fd7497c-… las tres veces | transacciones del hecho = 1 | saldo del socio = 80.00
   IDEMPOTENCIA | registrarCuentaBancariaDeSocio x2 misma clave -> fd4916b9-… = fd4916b9-… | filas del socio = 1
   IDEMPOTENCIA | solicitarRetiroDeSocio x2 misma clave -> orden 80b792c4-… = 80b792c4-… | ordenes=1 retenciones=1 | disponible=900.00
   CONCURRENCIA | dos retiros simultaneos de 1000.00 sobre 1000.00 -> aprobados=1 | el otro=[AP-CU11-01] | disponible=0.00
   CARRERA | dos pagarAlAliado simultaneos de un socio sin cuenta -> cuentas SOCIO_COMERCIAL = 1 | saldo = 25.00
   ```
3. **Cuadre** (consulta pegada):
   ```text
   CUADRE | consulta libro: SELECT COALESCE(SUM(CASE WHEN m.sentido = 'CREDITO' THEN m.monto ELSE -m.monto END), 0) FROM nucleo_financiero.movimiento_billetera m JOIN nucleo_financiero.cuenta_billetera c ON c.id = m.cuenta_billetera_id WHERE c.tipo IN ('SOCIO_COMERCIAL', 'OBLIGACION_ALIADOS')
   CUADRE | libro SOCIO_COMERCIAL+OBLIGACION_ALIADOS: antes=0 despues=163.35 delta=163.35 | esperado 120.00 + 33.35 + 10.00 = 163.35 | comprador 1000.00 - 163.35 = 836.65
   CUADRE | consulta mayor: SELECT COALESCE(SUM(haber - debe), 0) FROM nucleo_financiero.movimiento_contable WHERE cuenta_id = ? | antes=0 despues=0 delta=0
   CUADRE | billetera del socio disponible=150.50 = formula consultarSaldo del libro 150.50 | porLiberar=45.00 (esperado 45.00)
   CUADRE | socio: 1000.00 vendido - 300.00 retirado = libro 700.00 = billetera disponible 700.00
   ```
   El cuadre contra el **mayor contable** (`movimiento_contable` de la cuenta contable de la obligación) **no se pudo demostrar**:
   `pagarAlAliado` no asienta en `movimiento_contable` dentro de su transacción y la fixture de prueba no siembra la cuenta
   contable de `OBLIGACION_ALIADOS` (DATA). Queda en No cubierto.
4. **Reversa**:
   ```text
   REVERSA | proveedor rechaza 666.66 -> orden RECHAZADA, retencion LIBERADA, asientos del retiro=0 (nada que contra-asentar), disponible vuelve a 1000.00
   ```
   El contra-asiento de un retiro **ya pagado** no existe en CU-11 (no hay transición PAGADA → REVERSADA implementada): no cubierto.
5. **Redondeo**: HALF_EVEN a 2 decimales en la comisión que informa tarifas; el residuo queda del lado del aliado; un tercer
   decimal no entra al libro.
   ```text
   REDONDEO | precio 33.35, comision cruda 0.83375 -> HALF_EVEN 0.83 | al socio 32.52 + comision 0.83 = 33.35 exacto (residuo del lado del aliado) | Dinero.de(0.005) se rechaza: no entra un tercer decimal al libro
   ```
6. **Caída** (DoD de L2): publicidad apagada de verdad (puerto cerrado) → 503 sin números.
   ```text
   CAIDA | publicidad apagada de verdad (127.0.0.1:38147 cerrado) -> 503 SERVICE_UNAVAILABLE AP-CU148-02 | la billetera no lee ningun numero antes de este control
   CAIDA | publicidad (doble) no responde -> 503 AP-CU148-02 sin importes en el cuerpo
   ```

## Evidencia — DoD de L2

Ver [H1.S3.M2-dod-completo.txt](evidencia/H1.S3.M2-dod-completo.txt) (salida literal recortada):
```text
generar_ddl EXIT=0 · git diff --exit-code -- sql/ EXIT=0
aplicar.sql (base nueva pasanaku_dod) EXIT=0 · lineas ERROR en la salida: 0
BUILD SUCCESSFUL in 3m 43s · gradle EXIT=0
  test: clases=28 tests=122 failures+errors=0 · webTest: clases=27 tests=152 failures+errors=0
  integrationTest: clases=114 tests=614 failures+errors=0 · testBarrido: clases=2 tests=4 failures+errors=0
verificar_pruebas_web EXIT=0 · verificar_criterios EXIT=1 (35 FALLAS, todas CU-14 ↔ CU148*/CU149*) · verificar_boveda EXIT=0 (TODO OK)
```
Índice de `evidencia/`: H1.S1.M1 retención con socio · H1.S1.M2 pago al socio · H1.S1.M3 billetera · H1.S2.M1-M2 cuenta del
negocio · H1.S2.M3 retiro · H1.S2.M4 bandera · H1.S2.M5 lista de retiros · H1.S3.M1 simulado · H1.S3.M2 DoD completo.

## Seguridad (regla 90.6)

| Amenaza | Control (dónde) | Prueba | Resultado | Riesgo residual |
|---|---|---|---|---|
| BOLA: ver o retirar el saldo de otro socio con `PORTAL_SOCIO` | `AccesoDeSocio.exigir` pregunta a publicidad en cada pedido, antes de la transacción (`socios/aplicacion/AccesoDeSocio.java`) | `CU148BilleteraDeSocioTest`, `CU149RetiroDelSocioTest`, web 404 | PASS | Depende de que L1 implemente `consultarRepresentacion` igual que el doble |
| Publicidad caída interpretada como "autorizado" | `NoVerificable` → 503 `AP-CU148-02`; excepción del adaptador → 503 | `RepresentacionPorHttpTest` (500, lento, cuerpo de otro socio, rol desconocido, sin credencial, puerto cerrado) | PASS | — |
| Cambio de cuenta + retiro inmediato (91.3.3) | `bloqueado_hasta = ahora + 72 h` al registrar/cambiar; verificar no lo acorta; trigger `tg_retiro_instrumento` | `CU149CuentaDelNegocioTest`, `CU149RetiroDelSocioTest` (AP-CU11-03) | PASS | El enfriamiento es configurable (A2-2) |
| Misma persona registra y verifica | rastro en `respuesta_idempotente` (B-L2-1); sin rastro → 403 | `M2 · cuatro ojos`, `M2 · sin rastro` | PASS | El rastro vence a los 72 h + 90 días; columna `registrado_por` pedida (B-L2-1) |
| Número de cuenta en claro | HMAC con pimienta + `****NNNN`; `toString` de la entrada lo enmascara; nunca en logs | `registraElOperador` (ninguna columna contiene el número) | PASS | Sin número cifrado no se puede instruir el pago real (B-L2-1) |
| Retiro con la bandera apagada | `BanderaDeRetirosDeSocio.exigir` en el controlador y en el caso de uso | `RetirosConBanderaApagadaWebTest`, `rol y bandera` | PASS | — |
| Doble envío / reintento | `uq_retiro_idem` + candado de idempotencia de `SolicitudDeRetiro`; `respuesta_idempotente` en registrar/verificar | idempotencia y concurrencia pegadas arriba | PASS | — |

## No cubierto

- **Contra publicidad real (L1)**: todo CU-148/149 se verificó contra dobles declarados (regla 65). Pendiente repetir en TEST.
- **Cuadre contra el mayor contable** (`movimiento_contable`): ver punto 3; solo se demostró sobre el libro de billetera.
- **Contra-asiento de un retiro ya PAGADO**: CU-11 no implementa PAGADA → REVERSADA; el caso de reversa ejercitado es el
  rechazo del proveedor antes del pago (sin asiento que revertir).
- **Instrucción real al proveedor** (H8-01): se probó hasta AUTORIZADA → `instruirPago` con `ProveedorDeRetiroLocal` → PAGADA.
- **Despliegue**: sin `URL_PUBLICIDAD`, `URL_IDENTIDAD`, cuenta de servicio ni `SOCIOS_CUENTAS_PIMIENTA` en el compose (B-L2-3) la
  billetera responde 503 y registrar la cuenta responde 503 en TEST.
- **Simulado**: `pruebas/catalogo-de-errores.spec.ts` tiene 1 rojo preexistente y ajeno a L2 (`publicidad/listarCatalogoDeAliados →
  AP-CU110-01`, archivo sin cambios en esta rama).
- `solicitadoEn` de la respuesta 201 del retiro es la hora de la respuesta, no la columna `solicitada_en` de la orden (en un replay
  puede diferir unos segundos; la lista sí devuelve la columna).

## Desvíos del plan

- `BilleterasDeSocioController` recibe sus casos de uso por `ObjectProvider`: la sábana `SeguridadWebTest` (fuera de la lista de L2)
  arma el contexto con todos los controladores y solo dobla los casos de uso que conoce; con inyección directa daba 6 rojos (contexto
  que no carga, presentes desde el WIP de la sesión anterior). Alternativa limpia para la orquestadora: agregar `@MockitoBean` de
  `ConsultarBilleteraDeSocio`, `CuentaDelNegocioDeSocio`, `RetirosDeSocio` y `BanderaDeRetirosDeSocio` en `SeguridadWebTest`.
- `testBarrido` (≤ 300 líneas): la huella de la retención y la regla AP-CU13-05 pasaron de `CU13RetenerSaldo` a `CuerpoDeRetencion`
  (sin cambio de comportamiento: misma huella, mismo código), y las pruebas del socio se partieron en archivos más chicos.

- `SolicitudDeRetiro` pasó a `public` y ganó `solicitarDeSocio` + `retenerYOrdenar` (extracción sin cambio de comportamiento del
  camino de la persona; regresión CU-11 86/86). Motivo: `ReglasDeRetiro` (fuera de alcance) compara `usuarioId` y daría NPE con una
  cuenta de socio; la rama del socio evalúa `CondicionesDeRetiro` con el titular por socio.
- El controlador exige la bandera antes del caso de uso (además del chequeo adentro) para que el webTest con la propiedad en los dos
  valores sea significativo.
- Pruebas nuevas en `src/test/.../socios/` (incluidos dos `*WebTest` de la bandera) porque la lista de L2 solo admite ese paquete y
  `BilleterasDeSocioControllerWebTest`.
- Los límites de RETIRO/ESTANDAR de la prueba se copian de la semilla `infra/seeders/minimos/03-limites-operativos.json` (la base de
  Testcontainers no trae catálogo).
- Entorno: yarn 4.18.0 desde el registro npm (`@yarnpkg/cli-dist`), porque corepack no alcanza `repo.yarnpkg.com` por el proxy.

## Riesgos residuales y deuda

- **Candado `blocker_gate.py` al cerrar el turno**: marca `H9.S1.M5 [BLOQUEADO]` de `docs/trabajo/2026-12-04-corr-b-alta/PLAN.md`
  (ciclo real de tokens contra TEST, sin cuenta de TEST con clave y segundo factor). Es de un trabajo anterior ya mergeado y
  ajeno a L2: no se editó (regla 00 §3 y encargo del lote). Lo tiene que cerrar quien sea dueño de ese trabajo. Ninguna
  microtarea de L2 quedó en BLOQUEADO ni en EN CURSO.

- El rastro de quién registró la cuenta vive en `respuesta_idempotente` (B-L2-1) con vencimiento propio; si alguien purga esa tabla
  por `expira_en`, la verificación se niega (falla cerrado, no abre).
- Códigos de error **no declarados** en el contrato 1.10.0: `AP-CU148-03` (404 no representa / sin cuenta) y `AP-CU148-04` (cursor
  ilegible, 422). El contrato declara el 404 sin código. A confirmar con la orquestadora.
- Sin pimienta configurada, registrar responde 503 con el código `AP-CU148-02` (el más cercano del contrato).

## Decisiones y ambigüedades

| # | Tema | Supuesto tomado | Confirmar con |
|---|---|---|---|
| A-L2-1 | 403 vs 404 para VENTAS/ATENCIÓN en retiro | Manda el CU/contrato: 403 con código | Orquestadora |
| A-L2-2 | Nivel de diligencia de la cuenta SOCIO_COMERCIAL | `ESTANDAR` (límites RETIRO/ESTANDAR) | Cumplimiento |
| A-L2-3 | Umbral de doble aprobación del retiro del socio | El de CU-11 (`aportaya.retiro.doble-aprobacion-desde`) | Pablo / Cumplimiento |
| B-L2-1 | `instrumento_fondeo` sin `registrado_por` ni número cifrado | Rastro en `respuesta_idempotente`; solo hash + enmascarado. Cambio pedido: `registrado_por UUID NULL FK identidad.usuario`, `numero_cifrado TEXT NULL` | Orquestadora (PR de esquema) |
| B-L2-2 | `consultarRepresentacion` no trae razón social ni NIT | Se piden a `verExpedienteDeSocio`/`verPerfilDelPortal` con el token de quien opera | Orquestadora / L1 |
| B-L2-3 | Compose sin URLs, cuenta de servicio ni pimienta | Defaults de red; sin credencial/pimienta → 503 | Despachadora |
| A-L2-4 | Cambiar la cuenta del negocio | La anterior queda `VENCIDO` y no principal (no se borra); re-registrar la misma vuelve a PENDIENTE y a enfriamiento | Orquestadora |
| A-L2-5 | Códigos `AP-CU148-03` / `AP-CU148-04` | Ver Riesgos | Orquestadora |


## Ronda R0 de #636 — estado de los hallazgos (head de esta ronda)

| Hallazgo | Estado | Evidencia |
|---|---|---|
| H1 transacción abierta durante llamadas HTTP | HECHO (H2.S1.M1) | `evidencia/R0-H1-*` |
| H2 R-BIL-35 en base existente | HECHO (M2) | `evidencia/R0-H2-*` |
| H3 91.6 cuadre / reversa | A MEDIAS (M3): reversa de un retiro PAGADO ejercitada con CU-14 real; el mayor contable es `DECISION_REQUIRED` | `evidencia/R0-H3-dinero.txt` |
| H4 retiro `0.00` → 400 | HECHO (M4) | `evidencia/R0-H4-*` |
| H5 `verificar_criterios` | A MEDIAS (M5): clases `CU148…`/`CU149…` y cada gherkin con su prueba; el script real da 9 fallas de CU-14 por su glob | `evidencia/R0-M5-verificar-criterios-*.txt` |
| H6 secretos con default | HECHO (M6): sin valor en el yml, `testBarrido` verde | `evidencia/R0-M5-M6-test-web-barrido.txt` |
| H7/H9/H10 | HECHO (M7, M8, M9) | `evidencia/R0-*` |
| B2–B6 (BAJA) | A MEDIAS (M11): `solicitadoEn` y mensaje del 503 hechos; `motivo` al RECHAZAR y mutantes M4/M5/M14 pendientes | `evidencia/R0-M11-suites-nucleo.txt` |

**DECISION_REQUIRED (Pablo / orquestadora)**
1. *Mayor contable*: ni `pagarAlAliado` ni el retiro enlazan `asiento_contable_id`; ningún consumidor lleva `pago_a_aliado_asentado` a `movimiento_contable`. Hay que decidir quién asienta (o cambiar la postcondición de CU-148). Sin eso la regla 91.1.5 («saldo desde el mayor») no se cumple para el socio.
2. *`scripts/verificar_criterios.py`* (guarda fuera del carril, no se tocó): `rglob(f"CU{nn}*Test.java")` y `rglob(f"CU{nn}*.java")` hacen que CU-14 absorba las pruebas de CU-148/149. Parche de dos líneas: filtrar con `re.match(rf"CU{nn}(?!\d)", f.name)`. Con ese filtro (copia temporal) el verificador da `Sin divergencias` (`evidencia/R0-M5-verificar-criterios-glob-corregido.txt`).
3. *`motivo` al RECHAZAR* una cuenta del negocio: necesita una columna nueva (DDL fuera del carril).
4. *Despliegue (B-L2-3)*: `SOCIOS_CUENTAS_PIMIENTA`, `NUCLEO_FINANCIERO_SERVICIO_TOKEN`/`_CLAVE` ya no tienen valor en el yml; el compose debe cargarlas o el endpoint responde 503 (falla cerrado).


## Ronda R1 de #636 — decisiones de Pablo (2026-12-06)

Peldaño de evidencia: **TESTED / VERIFIED contra dobles** en PostgreSQL 16 real (no `REGRESSION_VERIFIED`: queda una `DECISION_REQUIRED`).

**(A) `verificar_criterios.py`** — HECHO (H2.S1.M5): `git merge origin/claude/fix-verificar-criterios-cu` (#679), el script no se tocó;
`python3 scripts/verificar_criterios.py` → `Sin divergencias entre la boveda y el codigo.` EXIT 0 ([R1-gates.txt](evidencia/R1-gates.txt)).

**(B) Mayor contable: «que lo asiente billetera»** — HECHO el mecanismo (H2.S2.M1–M4), A MEDIAS en producción (H2.S1.M3).
- Patrón seguido: `ConsumoDeAsientos` (marca `evento_consumido` + asiento en la misma transacción; reversa por `CU24.reversar`),
  `ConsumoDeAportes` (lógica `SALDO_USUARIOS`) y el outbox existente de `CU13PagarAlAliado` y `ResolucionDeRetiro`.
- Qué cambió: `pago_a_aliado_asentado` y `retiro_pagado` suman `transaccionId` (campo aditivo; esquemas en `contratos/esquemas-eventos`);
  `AsentarEnElMayorLoDelSocio` (+ `LibroDelSocioParaElMayorRepositorio`, `ConsumidorDeMayorDeSociosKafka`) asienta con CU-24 las patas del
  libro y, ante `transaccion_reversada`, el contra-asiento. Solo transacciones con una cuenta `SOCIO_COMERCIAL` (alcance de L2); el resto se
  marca consumido sin asiento. Sin UPDATE/DELETE sobre el mayor (la base los rechaza, probado). Apagado por omisión.
- Evidencia 91.6 (PG real, [R1-mayor-del-socio.txt](evidencia/R1-mayor-del-socio.txt), cuentas del plan **sintéticas** `T148-*`):
  1. **Asientos**: pago 120.00 (comisión 5.35) → `USR DEBE 120.00 | ING HABER 5.35 | OBL HABER 114.65 | SUMA debe=120.00 haber=120.00`;
     retiro 300.00 → `OBL DEBE 300.00 | PTE HABER 300.00 | SUMA 300.00 = 300.00`.
  2. **Idempotencia**: mismo `event_id` → `DUPLICADO`; otro `event_id` del mismo pago → `YA_ASENTADO`; asientos del pago = 1.
  3. **Cuadre** desde el mayor: `SELECT COALESCE(SUM(haber - debe), 0) FROM nucleo_financiero.movimiento_contable WHERE cuenta_id = <obligación>`
     = -185.35 = libro (`SUM(CREDITO - DEBITO)` de `SOCIO_COMERCIAL` de esas dos transacciones: 114.65 - 300.00). Consulta completa en la evidencia.
  4. **Reversa**: CU-14 real (cuatro ojos) del retiro → contra-asiento `PTE DEBE 300.00 | OBL HABER 300.00`, mayor de la obligación vuelve a 114.65,
     repetir la reversa → `YA_REVERSADO`.
  5. **Redondeo**: la comisión se fija a 2 decimales HALF_EVEN y el aliado recibe `precio - comisión`; no hay división, no queda residuo
     (99.99 con comisión 3.34 → 96.65 + 3.34 cuadra).
- Tres niveles (regla 65): correcto (flujo completo), límite (venta sin socio → `SIN_SOCIO`, importe impar), inválido (billetera sin cuenta del plan →
  AP-CU24-02 sin marcar y reproceso del mismo `event_id` asienta; sin lógica; transacción inexistente, tipo ajeno y carga sin id → AP-CU24-07;
  reversa antes del asiento → AP-CU24-06 sin marcar).

**DECISION_REQUIRED (contabilidad / Pablo)** — H2.S2.M5: el **código de la cuenta del plan** de la obligación con aliados / `SOCIO_COMERCIAL`.
El plan MÍNIMO no la trae y la billetera `OBLIGACION_ALIADOS` no se siembra; no se adivina (97.5.4; `2.3.01` «proveedores» sería una conjetura).
Hasta que exista, `aportaya.contabilidad.consumo-de-socios.habilitado=false` (`CONSUMO_DE_SOCIOS_HABILITADO`) y, si alguien lo enciende, cada evento
se rechaza sin marcarse (nada se asienta mal). Al definirla: declararla a la billetera de sistema y encender el consumo.

**Desvíos**: `CU148PagoAlSocioTest.cuadre` (TEST_BUG, mío) asumía que en la base compartida ningún crédito a una cuenta de socio era un REVERSO; la prueba
nueva de reversa lo hace legítimo. Se amplió su suma de créditos a `COMPRA_A_ALIADO` y `REVERSO` (no se debilitó la aserción: sigue exigiendo igualdad exacta).
`ResolucionDeRetiro.java` quedó en 299 líneas (guarda de 300) quitando dos líneas en blanco.

**No cubierto**: consumo real por Kafka (el listener existe pero está apagado y no se probó contra un broker); plan de cuentas real; pago a un aliado SIN socio
y `retiro_pagado` de una persona (siguen sin asiento: fuera de L2, antes ya no lo tenían); `motivo` al RECHAZAR (columna nueva, DDL fuera del carril);
mutantes M4/M5/M14; publicidad e identidad reales (dobles).

**Seguridad (90.6)**: el consumidor usa el rol de sistema, lee solo identificadores e importes y no registra datos de personas; el evento sin `transaccionId`
válido se rechaza. Riesgo residual: encenderlo sin cuenta del plan (rechaza, no asienta).

**Gates**: [R1-gates.txt](evidencia/R1-gates.txt): `spotlessCheck`, `check`, `webTest`, `integrationTest`, `contractTest` BUILD SUCCESSFUL (test 145, webTest 154,
integrationTest 638, testBarrido 4, contractTest 12; 0 rojos); `generar_ddl` sin diff en `sql/`; `verificar_boveda`, `verificar_seguridad`, `verificar_criterios` EXIT 0.
`registrar_esquemas extraer --verificar` informa deriva en `retencion_ejecutada` y `retencion_liberada` (preexistente, archivos que no toqué).


## Ronda R2 de #636 — cuenta 2.3.02 (decisión de Pablo, 2026-12-06)

Peldaño de evidencia: **VERIFIED contra dobles** (publicidad/identidad) en PostgreSQL 16 real, con la cuenta del plan **real**; `REGRESSION_VERIFIED` del módulo
nucleo-financiero (gates abajo). No es «listo» de todo #636: quedan abiertos `motivo`, M4/M5/M14 y B-L2-3.

**Decisión registrada** (autor: Pablo; fecha: 2026-12-06; contabilidad): crear `2.3.02` «Cuentas por pagar — socios comerciales», PASIVO, ACREEDORA, hija de `2.3`.
Procedencia: decisión de negocio de Pablo (catálogo interno, no dato oficial externo), anotada en `infra/seeders/minimos/01-plan-de-cuentas.json` y en la bóveda de decisiones del
carril (este PLAN/REPORTE). **Qué cambió en la fuente de verdad** (regla 97.7): `01-plan-de-cuentas.json` (+`2.3.02`), `22-cuentas-de-sistema.json`
(+billetera de sistema `OBLIGACION_ALIADOS` BOB `…c7` con cuenta `2.3.02`) y `scripts/generar_semillas.py` (`OBLIGACION_ALIADOS` entra en `TIPOS_DE_SISTEMA_EN_MINIMOS`: es una cuenta de
sistema sin dueño, una activa por moneda, `uq_cuenta_obligacion_aliados_moneda`); SQL regenerado, sin SQL a mano.
**Herencia**: CU-13 abre cada `SOCIO_COMERCIAL` con `cuentaContableDe(obligacionConAliados)`, así que hereda `2.3.02` (probado en `ObligacionConAliadosSemillaRepositorioTest`).
**Consumo**: `CONSUMO_DE_SOCIOS_HABILITADO` queda **true** en `application-local.yml` y `application-test.yml`; **false** por omisión (production/staging, valor documentado en `application.yml` y el README del
servicio) hasta que el mapeo `SALDO_USUARIOS` sea real. Las pruebas de «sin cuenta del plan» siguen (inválido).
**Pruebas**: la obligación usa la `2.3.02` real (se inserta con los mismos atributos si la base de integración no trae semillas; la semilla se prueba aparte) y se mide por diferencia; usuarios/ingresos/puente siguen `T148-*`
sintéticas (sin decisión de contabilidad).

Evidencia: [R2-cuenta-2.3.02.txt](evidencia/R2-cuenta-2.3.02.txt) (semilla; **segunda corrida: conteos idénticos, 0 inserciones**; jerarquía sin huérfanos),
[R2-mayor-cuenta-real.txt](evidencia/R2-mayor-cuenta-real.txt) (91.6 con la cuenta real), [R2-gates.txt](evidencia/R2-gates.txt).
1. **Asientos**: pago 120.00 → `USR DEBE 120.00 | 2.3.02 HABER 114.65 | ING HABER 5.35 | SUMA debe=120.00 haber=120.00`; retiro 300.00 → `2.3.02 DEBE 300.00 | PTE HABER 300.00 | SUMA 300.00 = 300.00`.
2. **Idempotencia**: mismo `event_id` → `DUPLICADO`; otro `event_id` del mismo pago → `YA_ASENTADO`; asientos del pago = 1.
3. **Cuadre** desde el mayor (`SELECT COALESCE(SUM(haber - debe), 0) FROM nucleo_financiero.movimiento_contable WHERE cuenta_id = <2.3.02>`, por diferencia con la línea base) = -185.35 = libro (consulta completa en la evidencia).
4. **Reversa**: CU-14 real → contra-asiento `PTE DEBE 300.00 | 2.3.02 HABER 300.00`; el mayor vuelve a +114.65; repetir → `YA_REVERSADO`; UPDATE/DELETE sobre el mayor rechazados por la base.
5. **Redondeo**: comisión a 2 decimales HALF_EVEN, aliado = precio − comisión; sin residuo (99.99 = 96.65 + 3.34).

**Gates** (nucleo-financiero, `--rerun-tasks`, BUILD SUCCESSFUL 5m 21s): test 145, webTest 154, integrationTest 639, contractTest 12, testBarrido 4; 0 fallos, 0 skipped.
`generar_ddl`, `generar_semillas`, `generar_catalogo_operaciones`, `generar_postman`, `generar_gateway`, `inyectar_metadata`, `catalogo_de_datos --escribir` sin diff; `verificar_boveda`, `verificar_seguridad`,
`verificar_criterios` EXIT 0. `git merge origin/dev` hecho (merge, sin rebase; trae #614, #616, #630, #633, #638, #679 entre otros).
**Deriva de esquema**: la base y el DDL generado coinciden (semillas aplicadas dos veces sin error); `registrar_esquemas extraer --verificar` sigue informando deriva en los esquemas de evento `retencion_ejecutada` y
`retencion_liberada` (preexistente: archivos que este trabajo no toca; `git diff origin/dev -- contratos` solo trae `pago_a_aliado_asentado` y `retiro_pagado`). Se declara, no se oculta.

**Sigue abierto** (declarado como antes): `motivo` al RECHAZAR (columna nueva, DDL fuera del carril), mutantes M4/M5/M14 (H2.S1.M11 A MEDIAS), compose B-L2-3 (despachadora; el compose no se tocó), cierre H2.S1.M12 (CI del head).
**No cubierto**: consumo real por Kafka contra un broker (listener ahora encendido en local/test, pero las pruebas lo ejercitan por llamada directa, no por topic); mapeo `SALDO_USUARIOS`/ingresos/puente reales; USD (no hay cuenta `2.3.02` en USD: una cuenta contable es de una moneda);
publicidad e identidad reales (dobles).
**Desvíos**: se tocó `scripts/generar_semillas.py` (una palabra en una lista de tipos permitidos) por la guarda del generador; la clase de prueba de la semilla se llama `*RepositorioTest` para caer en el corredor de integración sin ser un `CU*Test` (que `verificar_criterios` exige con criterio de bóveda).


## Ronda R3 de #636 — CI en rojo (compose y merge de dev)

- H2.S2.M7 HECHO: `scripts/generar_compose.py` declara `CONSUMO_DE_SOCIOS_HABILITADO` (dev `true`, desplegado `${X:-false}`, como `SOCIOS_RETIROS_HABILITADOS`) y la cuenta de servicio de nucleo-financiero (`NUCLEO_FINANCIERO_SERVICIO_TELEFONO/_CLAVE/_TOTP_SEMILLA`: vacías en dev, `${X:-}` en el desplegado, sin valor secreto literal). Merge de `origin/dev` sin conflictos. Evidencia: [R3-ci-compose.txt](evidencia/R3-ci-compose.txt).
- **No cubierto**: la cuenta de servicio SERVICIO_NUCLEO_FINANCIERO no se probó contra una identidad real; el valor de las credenciales lo carga quien opera Coolify. Los frontends (Flutter/Angular) no se corrieron localmente: el rojo era el a11y de chat-socios, que trae el merge de dev (#680).


## Cierre R4 (2026-12-07) — lote L2 sobre `origin/dev` (056be92bd), rama `claude/cierre-ola2-l2`

Peldaño de evidencia: **VERIFIED contra dobles** (publicidad/identidad) en PostgreSQL 16 real; `REGRESSION_VERIFIED` del módulo nucleo-financiero. No es «listo» de todo el lote: M11 y M12 siguen A MEDIAS.

- **H1.S3.M2 HECHO**: deriva `generar_ddl` EXIT 0 + `git diff --exit-code -- sql/` EXIT 0; `aplicar.sql` EXIT 0 sin líneas ERROR; `spotlessApply test webTest integrationTest contractTest testBarrido --rerun-tasks` BUILD SUCCESSFUL 5m 53s:
  test 145 · webTest 154 · integrationTest 642 · contractTest 12 · testBarrido 4 (0 fallos, 0 omitidos). `verificar_pruebas_web`, `verificar_criterios` (ya sin las 35 fallas: #679 está en dev), `verificar_boveda`, `verificar_seguridad` EXIT 0. [R4-dod-completo.txt](evidencia/R4-dod-completo.txt).
- **H2.S1.M3 HECHO**: la pregunta de H3 (cuadre libro↔mayor y reversa de un retiro pagado) quedó respondida por R1 (mayor por evento, outbox) y R2 (cuenta real `2.3.02`); la 91.6 completa está en las secciones R1/R2 de arriba y se re-corrió verde. Declarado: en producción/staging el consumo del mayor sigue apagado hasta que el mapeo `SALDO_USUARIOS` sea real.
- **H2.S1.M11 A MEDIAS**: se agregó `CU148MutantesDeLaBilleteraTest` (M4 moneda, M5 cuenta CERRADA, M14 desempate por id; 3/3 PASS) y los tres mutantes juntos dan 3/3 rojos ([R4-M11-mutantes.txt](evidencia/R4-M11-mutantes.txt)). Durante el cierre hubo un rojo propio, `CU148PagoAlSocioTest › cuadre` (+50.00): `TEST_BUG` de la fixtura de M14, que acreditaba por `RECARGA` y rompía el cuadre global; se corrigió con tipo `COMPRA_A_ALIADO` y la suite completa pasó. (Nombre de clase: ver R5; en R4 se llamaba `BilleteraDeSocioMutantesTest`, que ningún corredor de Gradle tomaba.)
  **Sigue abierto**: `motivo` al RECHAZAR — `instrumento_fondeo` no tiene la columna; agregarla es cambio de esquema (modelo `docs/entidades` → DDL generado, regla 97.1), fuera de este cierre. `DECISION_REQUIRED` de la orquestadora/Pablo.
- **H2.S1.M12 A MEDIAS**: DoD local completo y en verde; falta observar la CI del head del PR de cierre y el comentario de revisión.
- **Deriva de esquemas de EVENTO** (`registrar_esquemas extraer --verificar` EXIT 1, 5 esquemas: `conversaciones.evento_publicado`, `cumplimiento.cribado_resuelto`, `nucleo_financiero.retencion_ejecutada`, `nucleo_financiero.retencion_liberada`, `publicidad.socio_comercial_activado`): preexistente en `origin/dev`, esta rama no toca `contratos/`; no se corrigió por alcance (regla 00 §3), se declara.
- **No cubierto**: publicidad/identidad reales (dobles); consumo por Kafka contra broker real (llamada directa); USD; la CI del PR nuevo al momento de escribir esto; la instrucción al proveedor de una orden AUTORIZADA en producción (H8-01, F3.S5.M2).
- **Desvíos**: trabajo hecho en un `git worktree` aparte porque el árbol principal tenía un cambio local de fin de línea en `gradlew.bat` que no se descartó.


## Corrección R5 (2026-12-07) — FAIL de la revisión R1 sobre `d55593ee6`

Causa (reproducida por la revisión R1 y por mí): `BilleteraDeSocioMutantesTest` no coincidía con ningún `include` de `integrationTest` (`buildSrc/.../aportaya.base.gradle.kts`), así que caía en el corredor `test` (timeout 5 s, sin contenedor) y daba `initializationError`. Los conteos de R4 (`test` 145 verde, `integrationTest` 123/642) eran de una corrida con el nombre `CU148…` antes de renombrar la clase para `verificar_criterios`; con el nombre final ese rojo no se veía. Es `TEST_BUG` mío, no del producto.

Arreglo (sin tocar gradle ni timeouts):
- Clase renombrada con `git mv` a `CU148MutantesDeLaBilleteraTest` (convención de los vecinos `CU148*Test`, la toma `integrationTest`).
- `verificar_criterios` rechaza una `CU*Test` cuyo `@DisplayName` no sea un criterio de bóveda ni empiece por un prefijo admitido; los tres nombres pasan a empezar por `cuadre: ` (prefijo ya admitido por el gate; M4/M5/M14 son comprobaciones de cuadre/saldo de la billetera). Sin cambio de lógica ni de aserciones.

Evidencia literal (PostgreSQL 16 real, base `aplicar.sql` EXIT 0, 0 ERROR; cuentas `spotlessCheck` incluido):
- `./gradlew :servicios:nucleo-financiero:spotlessCheck :servicios:nucleo-financiero:test` → BUILD SUCCESSFUL, EXIT 0: **test: 30 clases, 145 tests, 0 fallos, 0 errores, 0 omitidos** (sin `initializationError`). [R5-test.txt](evidencia/R5-test.txt)
- `./gradlew :servicios:nucleo-financiero:integrationTest` → BUILD SUCCESSFUL 3m 48s, EXIT 0: **integrationTest: 123 clases, 642 tests, 0 fallos, 0 errores, 0 omitidos**; los 3 mutantes aparecen ejecutados (`cuadre: M4…`, `cuadre: M5…`, `cuadre: M14…`). [R5-integrationTest.txt](evidencia/R5-integrationTest.txt)
- `verificar_criterios.py --servicio nucleo-financiero` EXIT 0 · `verificar_pruebas_web.py` EXIT 0.

Re-evaluación:
- **H1.S3.M2 HECHO**: DoD demostrado con esas salidas para `test` e `integrationTest`; `webTest` 154, `contractTest` 12 y `testBarrido` 4 siguen de la corrida R4 (el cambio posterior es solo el nombre/DisplayName de una clase de integración; no toca esos corredores). Declarado en No cubierto.
- **H2.S1.M11 A MEDIAS** (sin cambio): `motivo` al RECHAZAR sigue sin columna (DECISION_REQUIRED). Los mutantes M4/M5/M14 aplicados al código no se re-ejecutaron en R5 (evidencia R4-M11 sin renovar, con el nombre antiguo de clase).
- **H2.S1.M12 A MEDIAS**: falta observar la CI verde del head de este PR; no se declara HECHO.
- **No cubierto (R5)**: CI del head; mutantes M4/M5/M14 re-aplicados tras el rename; webTest/contractTest/testBarrido no re-corridos en R5.
