> **AVANCE: 11 / 14 — 78,6 %.**

# Reporte — dec10 lote4 (tercera vuelta: organizador, aprobaciones eliminables, respaldo, aval, fondo viejo)

- Fecha: 2026-12-10 · Plan: [PLAN.md](./PLAN.md) (apunta a las filas de origen; esta sesión no tiene filas propias) · Rama: `claude/dec10-lote4-20261210`
- Peldaño de evidencia alcanzado, por área: **esquema/migración: VERIFIED en base local** (contract aplicado dos veces sobre una base con el esquema anterior, consultas de verificación en 0); **backend (organizador, tarifas, garantía, grupos): TESTED** (suites contra PostgreSQL 16 real por Testcontainers; sin servidor vivo ni Kafka); **bóveda/documentación: VERIFIED** (verificadores en verde). El peldaño del trabajo es el más bajo: **TESTED**. No hay cambio visual.
- Base de trabajo: `origin/pablo/tren5-20261210` (d6d9844df). `origin/dev` y la rama base no avanzaron: la fusión final fue «Already up to date».

## Completado

| ID (plan de origen) | Qué se logró (observable) | Comando de verificación | Resultado |
|---|---|---|---|
| plan-correcciones H2.S1.M5 | Aval entre participantes fuera del esquema aplicable: `DROP` de `aval_participante`/`ejecucion_aval` y de 3 columnas vecinas declarado en `CONTRAER_F2M3`, reversible, con conteo previo | `psql -f sql/aplicar.sql` ×2 sobre base con el esquema anterior + consulta de tablas/columnas | PASS · `evidencia/contract-f2m3.txt` (exit 0/0, 0 tablas y 0 columnas) |
| plan-correcciones H2.S1.M6 | CU-90/91/92 retirados de `docs/CasosDeUso`; bóveda sin las 6 tablas del organizador profesional; R-ORG-04 con prueba de rechazo real; un participante con KYC crea un grupo | `python3 scripts/verificar_boveda.py`; `./gradlew :servicios:organizador:integrationTest`; `:servicios:grupos:integrationTest --tests '*CU20*'` | PASS · `evidencia/verificar_boveda.txt` (TODO OK), organizador 59/59, `CU93RechazosTest` 7/7, CU-20 34/34 |
| plan-correcciones H2.S1.M9 | Fondo viejo fuera: tabla `politica_cobertura` y `fondo_garantia.politica_cobertura_id` retiradas (seed, fixtura, bóveda, contract) | `./gradlew :servicios:garantia:test :servicios:garantia:integrationTest` + `grep` | PASS · `evidencia/garantia-suites-sin-politica-cobertura.txt` (124 + 202, 0 fallos), `evidencia/h2s1m5-m9-grep.txt` |
| l3l5 H2.S1.M1 | Espejo de plan-correcciones H2.S1.M6 | ídem M6 | PASS · cita al origen |
| l3l5 H2.S1.M2 | D7 aplicada: la admisión humana se conserva con escalado a 48 h; inicio automático probado; sorteo ya no existe | `./gradlew :servicios:grupos:integrationTest --tests '*Escalamiento*' --tests '*InicioAutomatico*'` | PASS · 4/4 + 4/4 (`evidencia/TEST-bo.aportaya.grupos.*.xml`) |
| dec2-organizador H2.S1.M2 | CU-90/91/92 en `retirados/` | `verificar_boveda.py`, `verificar_criterios.py` | PASS · `evidencia/verificar_boveda.txt`, `evidencia/verificar_criterios.txt` |
| dec6-corr-h12 H1.S1.M2 | Espejo de la anterior | ídem | PASS |
| dec6-tanda2-a H1.S1.M9 y H1.S1.M10 | Espejos de l3l5 H2.S1.M1 y H2.S1.M2 | — | PASS · cita al origen |
| dec5-tanda2 H1.S1.M5 | Espejo de l3l5 H2.S1.M1/M2 | — | PASS · cita al origen |
| dec3-correcciones-c H1.S1.M5 | Espejo de plan-correcciones H2.S1.M6 | — | PASS · cita al origen |

## A medias

### plan-correcciones H2.S1.M3 — esquema sin respaldo empresarial ni cuentas 9.x
- **Qué anda:** la contracción de 10 tablas y 6 columnas está declarada en la fuente de verdad (`CONTRAER_F2M3`), probada ×2 con humo 159 OK / 0 FALLA (`evidencia/humo.txt`) y garantía en verde; la consulta de asientos 9.x existe y corre (`evidencia/h2s1m3-asientos-9x-test.sql`, `evidencia/h2s1m3-asientos-9x-local.txt`).
- **Qué no anda:** las cuentas contables 9.x siguen: son el mapeo sintético (`apto_produccion=false`) de POZO_GRUPO, FONDO_DE_GARANTIA, CAJA_EMPRESA y DESEMBOLSO_CONFIRMADO.
- **Qué falta exactamente:** (1) TEST: `pg_dump -Fc` de las 10 tablas, restauración de prueba y `psql -f sql/aplicar.sql` dos veces, guardando el conteo previo (lo aplica el orquestador, 97.3.6); (2) TEST: `psql "$TEST_URL" -v ON_ERROR_STOP=1 -f docs/trabajo/2026-12-10-dec10-lote4/evidencia/h2s1m3-asientos-9x-test.sql`; (3) el plan de cuentas real de Contabilidad (97.5.4, sin fuente).
- **Dónde quedó:** rama `claude/dec10-lote4-20261210`, compila.

### plan-correcciones H2.S1.M8 — aprobaciones eliminables
- **Qué anda:** cada fila del §5 del consolidado tiene su estado (`2026-11-20-auditoria-consolidado/CONSOLIDADO.md`); cobro de comisión marcado a mano retirado (`tarifas` 3.2.0, 410 AP-CU31-06, webTest 80/80); R-ORG-06 acotada a escalar a cobranza con CHECK efectivo y prueba de rechazo (organizador 59/59); el resto ya estaba retirado o resuelto (410, `CONTRAER_F2L4M01`, saga, escalado D7).
- **Qué no anda:** el fondeo manual (`fondearPozo`/`refondearPozo`, que usa el backoffice) sigue vivo: no autoriza ni libera dinero, solo mide el pozo, pero es el único camino hasta que se encienda la saga automática.
- **Qué falta exactamente:** que Pablo elija el proveedor de pago del desembolso (`proveedor-desembolso-id`, `metodo-desembolso`), encender `aportaya.entrega-automatica.habilitada`, y recién entonces pasar esas dos rutas a 410 y retirar el paso de fondeo del backoffice.
- **Dónde quedó:** misma rama, compila.

### dec6-corr-h12 H4.S1.M1 — renombrar `RESERVA_RESPALDO` y retirar 9.x
- **Qué anda:** la cuenta lógica propia `FONDO_DE_GARANTIA`; `grep RESERVA_RESPALDO` = 0 fuera de la historia; decisión del destino del recargo registrada.
- **Qué no anda:** las cuentas 9.x (misma causa que H2.S1.M3).
- **Qué falta exactamente:** plan de cuentas real (97.5.4) y la consulta de TEST de H2.S1.M3.
- **Dónde quedó:** sin cambios de código adicionales.

## Pendiente
Ninguna fila propia en estado pendiente. Las tres filas anteriores son las únicas abiertas y cada una está detenida por una decisión de Pablo/Contabilidad o por la aplicación en TEST con respaldo.

## Evidencia (`docs/trabajo/2026-12-10-dec10-lote4/evidencia/`)
```text
contract-f2m3.txt                       contract ×2 sobre esquema anterior, exit 0/0, 0 tablas y 0 columnas
humo.txt                                prueba_humo.sql sobre base nueva: 159 OK, 0 FALLA
garantia-suites-sin-politica-cobertura  garantia test 124, integrationTest 202, 0 fallos
h2s1m8-suites.txt                       organizador 20 + 59, tarifas 83 + 80, 0 fallos
organizador-CU93Rechazos-R-ORG-04.xml   CU93RechazosTest 7/7 (incluye la prueba nueva de R-ORG-04)
grupos-CU20CreoUnGrupo.xml, TEST-*      CU-20 sin organizador; escalado D7 e inicio automático
verificar_boveda.txt / verificar_criterios.txt   TODO OK / «Sin divergencias»
gates-python.txt                        criterios, matriz negativa, bóveda, catálogo de datos, catálogo de operaciones, postman, gateway: exit 0, sin diff
testBarrido.txt                         ./gradlew testBarrido: exit=0
```

## No cubierto
- La aplicación del contract en TEST/producción (acción destructiva, la hace el orquestador con respaldo verificado). La prueba ×2 corrió sobre una base local con el esquema anterior re-creado a mano, vacía: no se ejercitó con filas.
- `integrationTest` de `aportes`, `entregas`, `nucleo-financiero`, `identidad`, `publicidad`: no se corrieron (el cambio de esquema solo retira objetos que su código no usa; el compilado se verificó en `garantia`, `grupos`, `organizador` y `tarifas`).
- Backoffice y app móvil: sin cambios, sin `yarn typecheck` ni `flutter analyze`.
- Kafka y servicio vivo: ningún extremo a extremo; las suites usan PostgreSQL real y dobles declarados.
- La bóveda no se regeneró completa: `generar_boveda.py` no conoce los módulos 15 y 16; se retiraron a mano solo las notas de las tablas afectadas.

## Desvíos del plan
- `CU96EjecutarTarea` (base `tren5`) no compilaba: conservaba la comprobación BOLA duplicada de lote4 ya retirada en el commit `a9a2948b5`. Se quitó ese resto (mínimo) y se retiraron `AdministradoresDeEnsayo` y `CU96TareaAjenaTest`, dobles/pruebas del mecanismo retirado; la cobertura de tres niveles de la comprobación vigente sigue en `CUAdministradorDelGrupoTest`. Sin ese cambio no había forma de correr ninguna suite de `organizador`.
- Se instaló `faker` (`scripts/requirements-volumen.txt`) para regenerar los seeds de volumen.

## Riesgos residuales y deuda
- El `ADD CONSTRAINT ck_regla_confirmacion_humana` pasa a ser efectivo (antes nombraba acciones que no existen): fallaría si TEST tuviera una regla `ESCALAR_COBRANZA` sin confirmación; la app ya lo impedía.
- Dos caminos de recargo conviven (`DestinoDelCobro` en `nucleo-financiero` y `RecargoPorMora` en `garantia`); no se unifican aquí.
- `CU25LecturaDeExpedienteTest` (garantia, no tocado) afirma `doesNotContain("500")` sobre JSON con UUID y marcas de tiempo aleatorias: falló una vez en CI del PR #907 (run 48611682662) y pasó 202/202 en local; es una aserción propensa a azar, anotada sin tocar.
- La saga de entrega automática sigue apagada por omisión hasta elegir proveedor.

## Decisiones y ambigüedades
Todas «supuesto a confirmar con Pablo»:
1. D25: se conserva CU-93; el rol `ORGANIZADOR` queda porque CU-95/96 lo usan.
2. D7 manda sobre F2.L3.M10: la admisión humana se conserva con escalado a 48 h.
3. R-ORG-06 solo exige confirmación humana para escalar a cobranza (entrega, cobro, mora y liquidación corren solas).
4. El inicio parcial al 75 % es decisión del creador, no una aprobación.
5. `monto_cubierto_garantia` y el canal `FONDO_GARANTIA` pertenecen al modelo A y se conservan; `politica_cobertura` se retira.
6. Cobro de comisión marcado a mano: retirado (410); lo anota el sistema.
