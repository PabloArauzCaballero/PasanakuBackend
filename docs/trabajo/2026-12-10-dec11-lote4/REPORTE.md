# Reporte — dec11 lote4: anexo L4, segunda mitad (M16, M17, M19, M21, M23, M24)

> **AVANCE: 6 / 6 fichas del lote (M16, M17, M19, M21, M23, M24 de `l4l6 H1.S3.M9`) — 100,0 %.** Cada ficha tiene código, prueba contra PostgreSQL 16 real y salida literal en `evidencia/`. La fila `H1.S3.M9` NO se tocó (la unen el orquestador y la otra mitad: M04, M08, M09, M11, M15).

- Fecha: 2026-12-10 · Plan: [PLAN.md](./PLAN.md) (una línea, apunta a la lista) · Rama: `claude/dec11-lote4-20261210` (sobre `origin/pablo/tren6-20261210` + merge de `origin/dev`)
- Peldaño de evidencia alcanzado: **TESTED** por ficha (regla 30): pruebas de integración dirigidas contra PostgreSQL real, con el rol real del servicio donde importa. No hay un E2E por HTTP con identidad + nucleo-financiero + grupos levantados a la vez: eso queda en «No cubierto». Ninguna ficha declara `VERIFIED` ni «listo».
- Suites completas finales (integrationTest + test + webTest, `evidencia/suites-finales.txt`): identidad 391 / 225 / 211 tests, nucleo-financiero 714 / 151 / 161, cumplimiento 422 / 48 / 137, grupos 411 / 155 / 224: **0 fallos, 0 omitidos**. `contractTest`: identidad 22, grupos 10, nucleo-financiero 12: 0 fallos.

## Completado

| ID | Qué se logró (observable) | Comando de verificación | Resultado |
|---|---|---|---|
| M23 | Pagar un retiro asienta **tres patas**: USUARIO debe 400.00, PUENTE_CUSTODIA haber 395.00 (neto), PLATAFORMA_INGRESOS haber 5.00 (costo fijo), con moneda; reintento rechazado sin duplicar; reversa CU-14 espeja las tres | `./gradlew :servicios:nucleo-financiero:integrationTest --tests '*CU11CostoDelRetiroTest'` | PASS 4/4 (`evidencia/M23-run1.txt`, `M23-conteo.txt`); kill-test: sin el cambio fallan 2 (`M23-killtest.txt`); suite nf completa verde con solo M23 aplicado (702 tests, 139 clases, 0 fallos; `M23-nucleo-financiero-integrationTest-completo.txt`) |
| M21 | La retención de un retiro no vence, no la cierra el titular (AP-CU13-05, el saldo sigue retenido), un UPDATE directo lo frena el trigger R-BIL-38, la orden RECHAZADA la libera y PAGADA la ejecuta; retiro vivo + transferencia del mismo saldo falla | `... --tests '*CU13RetencionDeRetiroTest'` | PASS 5/5 (`M21-run1.txt`, `M21-M17-run2.txt`) + las 6 pruebas que rompió el primer intento (R-BIL-08 ×4, pacto de inversiones, CU13Inversion) ya verdes |
| M24 | `aceptacion_contrato`, `intento_validacion_token` y `envio_regulatorio` son append-only (REVOKE + trigger); `consentimiento` solo admite su revocación una vez; `reporte_regulatorio` ENVIADO y `caso_investigacion_lft` CERRADO quedan sellados; ninguno se borra | `cumplimiento ... --tests '*CUSelladoAppendOnlyRolRealTest' '*CU05AceptacionAppendOnlyTest'`, `identidad ... '*CUSelladoAppendOnlyRolRealTest'` | PASS 4 + 1 + 2 (`M24-cumplimiento-run3.txt`, `M16-M19-M24-identidad-run2.txt`); `aplicar.sql` aplicado dos veces sin error (`aplicar-sql*.txt`) |
| M16 | Los desafíos de step-up (`desafio_step_up`) y el código del correo (hash con pepper en `token_verificacion`) viven en la base: abierto en una réplica, verificado en otra; un solo uso acierte o no; vencido y ajeno rechazados; dos hilos, gana uno; el titular recibe el código (el step-up ya entrega por correo) | `identidad ... --tests '*CU04DesafiosEntreReplicasTest'` | PASS 6/6 (`M16-M17-run1.txt`); `grep -n ConcurrentHashMap CU04StepUp.java DesafioLocal.java` → 0 coincidencias (exit 1) |
| M17 | La evidencia de un retiro puede salir ligada (claim `ligadura` = SHA-256 de cuenta, destino, monto, moneda, clave) y `nucleo-financiero` la compara: mismo retiro OK; 1000.00 en vez de 10.00, otro destino, otra cuenta, otra clave o reutilizada → rechazo, y el `jti` no se consume si no coincide | `nf ... --tests '*SegundoFactorStepUpLigaduraTest'`, `identidad ... '*CU04StepUpLigadoTest'` | PASS 7/7 y 2/2; el vector fijo sale del pacto `contratos/pactos/nucleo-financiero-identidad-step-up-ligado-al-retiro.json` y lo leen las dos pruebas |
| M19 | Emitir una invitación exige ser integrante vigente de ESE grupo (403 si no lo es, si lo es de otro o si grupos no responde); la búsqueda por teléfono es de servicio a servicio (`SERVICIO_GRUPOS`), sin `deSistema(actor)`, con tope persistente por actor y hora | `identidad ... '*CU69EmisorMiembroTest' '*BuscarPorTelefonoRepositorioTest'`, `grupos ... '*HechosCaidaTest'`, `contractTest` | PASS 3/3, 4/4, 7/7, pacto 5/5 (`M16-M19-M24-identidad-run2.txt`, `pruebas-por-ficha-final.txt`) |

Gates (regla 80/AGENTS): `testBarrido` verde (falló una vez por cinco archivos de ≥300 líneas; se partieron y se re-corrió), `verificar_criterios.py` «Sin divergencias», `verificar_matriz_negativa.py` huecos=0, `verificar_boveda.py` «TODO OK», `spotlessApply` sin diff, `catalogo_de_datos.py --escribir`, `generar_catalogo_operaciones.py`, `generar_postman.py`, `generar_gateway.py --verificar` sin diff tras el merge con `dev`. `generateOpenApiClients` y `yarn workspace @aportaya/simulado build` corridos y el resultado commiteado (cliente Dart de identidad).

### Evidencia 91.6 de M23 (dinero)

1. **Asientos generados** (salida literal de la prueba, moneda en cada pata, importes sintéticos):
```text
M23 ASIENTO | USUARIO DEBE 400.00 BOB | PUENTE_CUSTODIA HABER 395.00 BOB | PLATAFORMA_INGRESOS HABER 5.00 BOB | SUMA debe=400.00 haber=400.00
M23 CONTRA-ASIENTO | USUARIO HABER 400.00 BOB | PUENTE_CUSTODIA DEBE 395.00 BOB | PLATAFORMA_INGRESOS DEBE 5.00 BOB | SUMA debe=400.00 haber=400.00
```
2. **Idempotencia**: la segunda `confirmarPago` de la misma orden se rechaza (la transición EN_PROCESO→PAGADA es un UPDATE condicional) y queda **una** transacción y un solo ingreso; además un INSERT directo con la misma `clave_idempotencia` `retiro:<orden>` lo rechaza el índice UNIQUE de la base (prueba `repetirElPagoNoDuplica`).
3. **Cuadre**: debe = haber = 400.00 por transacción (aserción en la prueba); el saldo del libro de ingresos subió exactamente 5.00, el de la puente 395.00 y el de la cuenta de la persona quedó en 600.00 (de 1000.00). La consulta usada es `SUM(CASE sentido…) FROM movimiento_billetera WHERE cuenta_billetera_id = ?` (en la prueba). El mayor contable (`asiento_contable`) NO se toca: el retiro no enlaza asiento en esta rama (ver Decisiones).
4. **Reversa**: CU-14 con cuatro ojos genera el contra-asiento de arriba; ingresos vuelve a su valor anterior y la persona recupera 1000.00.
5. **Redondeo**: ninguno. `neto = bruto − costo` exacto a dos decimales (`Dinero.menos`); no hay división, así que no hay residuo que asignar. Costo cero → sin tercera pata (una pata en cero no es un asiento).

## A medias

Ninguna ficha queda a medias. Los límites de lo hecho están en «No cubierto» y «Decisiones y ambigüedades».

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| (fila `H1.S3.M9`, otras fichas: M04, M08, M09, M11, M15) | de otra sesión | no son de este lote |
| Prueba de punta a punta con identidad, nucleo-financiero y grupos levantados juntos (M17, M19) | no ejercitada | un entorno compose con los tres servicios (regla 98.8) |

## Evidencia

Carpeta [`evidencia/`](./evidencia/): `M23-*` (corrida, kill-test, suite completa), `M21-*`, `M24-*`, `M16-M17-run1.txt`, `M16-M19-M24-identidad-run2.txt`, `aplicar-sql*.txt` (el esquema aplicado en PostgreSQL 16; la última es la definitiva), `suites-finales.txt` (conteo por servicio), `pruebas-por-ficha-final.txt` (clase por clase). Salida de la verificación de deriva: el esquema se regenera con `generar_ddl.py` desde `docs/entidades/*.puml` + `docs/Restricciones.md` (la fuente de verdad), se aplica con `aplicar.sql` (`rc=0`, dos corridas seguidas, idempotente) y `verificar_boveda.py` cierra «TODO OK» (tablas, restricciones, CU y cifras coherentes con la base).

Consultas de verificación del esquema (97.7.4), contra la base local tras aplicar:

```text
select tgname from pg_trigger where tgname in (...)
tg_aceptacion_contrato_append_only · tg_caso_investigacion_lft_sellado · tg_consentimiento_sellado
tg_envio_regulatorio_append_only · tg_intento_validacion_token_append_only
tg_reporte_regulatorio_sellado · tg_retencion_de_retiro
```

## No cubierto

- **Peldaño:** ninguna ficha pasa de `TESTED`; falta el E2E por HTTP entre servicios y la prueba de caída del dependido con el contenedor apagado (regla 98.8.4). Lo de grupos se probó contra un servidor HTTP del JDK que responde lo del pacto, no contra el proceso real de grupos.
- **M17:** la evidencia se firmó en las dos mitades por separado: nucleo-financiero verificó con el doble de identidad (`EmisorDeEvidenciaDePrueba`), identidad firmó con su emisor real y se leyó el claim; el vector compartido ata a las dos. Ninguna corrida usó la evidencia real de identidad contra el `SegundoFactorStepUp` real a la vez. La app Flutter/portal NO manda todavía `ligadura` al abrir el desafío (no hay llamada a `abrirDesafioDeStepUp` en la app de participantes en esta rama): con `aportaya.retiro.exigir-step-up-ligado=true` (por omisión) un retiro con evidencia sin ligadura se rechaza; ver Riesgos.
- **M19:** la membresía se pregunta a grupos con el token de quien llama (la operación `consultarSiCompartenGrupo` ya pactada); no se agregó un token de servicio ni una operación nueva en grupos.
- **M16:** el borrado de filas vencidas de `desafio_step_up` no existe (`svc_identidad` no tiene `DELETE`): crecen hasta que un mantenimiento las depure. No se probó con carga.
- **M24:** `reporte_regulatorio` y `caso_investigacion_lft` sellados se probaron con filas sintéticas sembradas con las FK apagadas; no se ejercitó el flujo completo de CU-43/CU-44 de punta a punta más allá de la suite existente (verde).
- Goldens Flutter/UI: no aplica (ningún cambio visual).

## Desvíos del plan

- **M21, 409 → 422.** El anexo dice «409». La plataforma responde toda regla de negocio como 422 (`ManejadorGlobalDeErrores.reglaDeNegocio`) y `AP-CU13-05` ya existe con ese estado; se reutilizó el código (declarado en el OpenAPI de nucleo-financiero) en vez de inventar un estado nuevo.
- **M21, alcance de la prohibición.** El anexo dice «prohibir cerrar una retención con `referencia_tipo`». Eso rompería el pacto vigente con `inversiones` (`CU13PactoInversionesTest`, que cierra por ese endpoint retenciones con referencia) — cambio incompatible, prohibido (98.1.3). Se limitó a `referencia_tipo = 'ORDEN_RETIRO'`; el trigger R-BIL-38 cubre solo retenciones que una orden de retiro referencia.
- **M24, consentimiento.** El anexo pide que `UPDATE consentimiento` lo rechace la base. `consentimiento.revocado_en` es la forma de revocar y ningún código escribe hoy esa tabla; se selló en lugar de volverla append-only: solo admite `revocado_en` NULL→valor, una vez; el resto de columnas y el DELETE se rechazan. `envio_regulatorio` terminó append-only completo (el código solo INSERTA), distinto de lo que decía el triage previo.
- **M16, «una sola resolución de factor y entrega».** Se resolvió en el step-up (ahora entrega el código por correo con el mismo `DesafioLocal`, antes llamaba la sobrecarga sin destino). No se unificó el resto del flujo de login en una sola clase; no hay un `LimiteDeConsultas` en esta rama (el tope persistente es el de M19).
- **M19, «solo servicio a servicio».** Se cumplió con permiso `SERVICIO_GRUPOS` + credencial de servicio de grupos; el tope es por cuenta que llama (la de servicio), por hora, no por organizador final (`aportaya.identidad.busqueda-por-telefono.tope-por-hora`, 600 por omisión).
- Se crearon dos tablas (`desafio_step_up`, `tope_de_consulta`) por el flujo de la fuente de verdad (puml → DDL), porque ninguna tabla existente podía llevar el estado ni el contador sin forzarla. No se creó ninguna fila de plan ni carpeta de trabajo nueva fuera de esta.

## Riesgos residuales y deuda

- **M17 rompe el retiro real si el cliente no manda `ligadura`.** Por omisión nucleo-financiero rechaza evidencia sin ligadura. Antes de desplegar a TEST hay que (a) actualizar el cliente que abre el step-up del retiro o (b) poner `aportaya.retiro.exigir-step-up-ligado=false` mientras tanto. Es la decisión de despliegue más importante de este lote.
- **M19 exige `GRUPOS_SERVICIO_CLAVE` configurada.** Sin la credencial de servicio de grupos, la búsqueda por teléfono falla cerrada (la invitación a alguien con cuenta no sale). Verificar en TEST antes de promover.
- **M21** cambió `ck_retencion_expira` (R-BIL-08) para admitir retención sin fecha cuando `referencia_tipo='ORDEN_RETIRO'`: una orden de retiro viva sin cierre mantiene el saldo retenido para siempre; hoy lo cierran PAGADA y RECHAZADA, y la reconciliación de órdenes EN_PROCESO atascadas es la que ya existía.
- `desafio_step_up` y `tope_de_consulta` crecen sin depuración automática.

## Decisiones y ambigüedades

Todas son **supuesto a confirmar con Pablo**:

1. **M21, 422 en lugar de 409** (ver Desvíos). Confirmar con Pablo.
2. **M21, prohibición limitada a ORDEN_RETIRO** por el pacto con `inversiones`. Si el anexo quería romper ese pacto, hace falta versión nueva y fecha de retiro.
3. **M24, consentimiento revoke-only** en vez de append-only literal.
4. **M23, retiro sin asiento en el mayor.** El pago asienta tres patas en el libro de billetera (`transaccion_billetera`/`movimiento_billetera`); la transacción del retiro no enlaza `asiento_contable` en esta rama (lo documenta `CU149ReversaDeRetiroPagadoTest`). El anexo pide «asiento de tres patas con moneda e idempotencia» y se hizo en el libro de billetera; el contra-asiento del mayor contable del retiro sigue siendo decisión de contabilidad (a Pablo / contabilidad).
5. **M23, comisión fija ya cotizada.** El costo `c` es el `costo_retiro` que ya cotizó `tarifas` al pedir el retiro; no se calculó ni infirió ningún valor financiero (97.5.4).
6. **M17, exigir ligadura por omisión.** Elegido por el CA («la evidencia de 10 BOB usada para 1000 BOB se rechaza»); deja de aceptar evidencia sin ligadura. Confirmar la fecha de activación en TEST.
