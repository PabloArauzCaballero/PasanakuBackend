> **AVANCE: 4 / 9 — 44,4 %.** (microtareas de esta sesión; `A MEDIAS` cuenta como no hecha. Los 4 HECHO: 3 contra un doble declarado y 1 contra base real. H3.S4.M5 la cerró también la mitad B con la misma funcionalidad; ver Desvíos. Las 4 restantes quedaron A MEDIAS con su decisión registrada.)

# Reporte — dec7 correcciones impares, mitad A

- Fecha: 2026-12-10 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec7-corrimp-a-20261210` (desde `origin/pablo/tren2-20261210`)
- Peldaño de evidencia alcanzado: `TESTED` por área (pruebas dirigidas contra PostgreSQL 16 real; los colaboradores ajenos son dobles declarados, regla 65). Ninguna fila llegó a `VERIFIED`: no se ejerció nada de punta a punta ni se apagó un servicio real (98.8).
- Alcance: las 9 primeras filas abiertas, en orden de aparición, del plan dec5. La segunda mitad la hace otra sesión. Las filas que dec6 ya había cerrado (H3.S3.*, H3.S4.M1/M3/M4/M6, H3.S5.M1, H3.S6.*) no se tocaron.

## Completado
| ID (fila de origen) | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H3.S1.M3 | El cobro por QR deja asiento: DEBE custodia / HABER `SALDO_GRUPOS`, libro puente→grupo, mismo consumo idempotente por `aporte-cobrado:<pagoId>` | `./gradlew :servicios:nucleo-financiero:integrationTest --tests '*CUConsumoDeAportes*' --tests '*CUAporteNoAplicadoTest'` | PASS 25/25 · `evidencia/h3s1m3-qr-asiento-junit.xml` |
| H3.S1.M5 (contra doble) | Puerto `SaldoDelPozoEnElMayor` + `CuadreDelRecaudo` (CUADRA/DIFIERE/SIN_MAYOR) | `./gradlew :servicios:aportes:integrationTest --tests '*CU132RecaudoTest'` | PASS 9/9 · `evidencia/h3s1m5-cuadre-junit.xml` |
| H3.S1.M6 (contra doble) | Pago tardío: deuda con el fondo → cuota → billetera; garantia caída falla cerrado | `./gradlew :servicios:aportes:test --tests '*AplicacionDelPagoTardioTest'` | PASS 5/5 · `evidencia/h3s1m6-pago-tardio-junit.xml` |
| H3.S2.M2 (contra doble) | Ruta pública `POST /desembolsos/avisos/{proveedor}` (200/401/422/404) | `./gradlew :servicios:entregas:webTest --tests '*AvisoDelProveedorWebTest'` | PASS 6/6 · `evidencia/h3s2m2-aviso-web-junit.xml` |
| H3.S4.M5 | Solo queda de esta mitad el campo `tipo` en `grupos.acuerdo_resuelto` (aditivo, `ResolucionDeAcuerdoTest` 3/3, `evidencia/h3s4m5-grupos.aplicacion.ResolucionDeAcuerdoTest.xml`). El consumidor y el caso de uso de disolución son los de la mitad B (`DisolucionPorAcuerdo`, `ConsumidorDeAcuerdosKafka`), no los míos | ver REPORTE de dec7-corrimp-b | ver Desvíos |

Asientos del QR (parte de la evidencia 91.6): ver la salida `ASIENTO | aporte QR …` en `evidencia/h3s1m3-qr-asiento-junit.xml` (D custodia / H saldo de grupos por el mismo importe). Idempotencia ejecutada: mismo evento → `DUPLICADO`, mismo pago con otro evento → `YA_APLICADO`, 1 transacción y 1 asiento. Redondeo: no aplica (sin división). Reversa: ya cubierta por `CUConsumoDeAportesTest` (reverso del aporte) sin cambio.

## A medias
### H3.S2.M1 — Entrega sin pasos humanos
- Qué anda: la saga automática llega hasta el fondeo (sin cambio en esta sesión).
- Qué no anda: la autorización y la emisión siguen siendo actos de operador.
- Qué falta exactamente: camino de actor SISTEMA en `CU22LiquidarEntrega` y `CU28EmitirDesembolso` conservando recaudo, cuenta verificada, enfriamiento y orden viva; encadenarlo en `EntregaAutomatica`; endpoints manuales a 410; reescribir 40+ pruebas. Decisión registrada en el plan de origen (a confirmar con Pablo).
- Dónde quedó: sin código; compila.

### H3.S1.M4 — Pago automático opcional
- Qué anda: el pago con saldo (existente, verificado antes).
- Qué no anda: la preferencia y el trabajo que cobra.
- Qué falta exactamente: columna de preferencia (modelo → `generar_ddl.py`), trabajo ShedLock en `aportes` con clave `auto:<obligacionId>`, prueba de doble disparo. Decisión registrada (cobra al vencer, solo cuota completa).
- Dónde quedó: sin código.

### H1.S2.M2 — Datos de negocio del dueño, no del cliente
- Qué anda: los puertos `saldoDelPozo` y `deudaConElFondo` (con doble) que reemplazan `bruto`/`recaudado`/deuda.
- Qué no anda: `EntradaDeclaracion.diasMora/montoInvolucrado`, posiciones de disolución y `deducciones` siguen viniendo del cliente.
- Qué falta exactamente: adaptadores reales y versión nueva de los contratos (96.4).
- Dónde quedó: sin retiro de campos.

### H1.S2.M3 — Matriz negativa
- Qué anda: la ruta nueva entra con prueba; 219 con prueba / 67 huecos (de 68 al inicio).
- Qué no anda: 67 endpoints con identificador sin prueba con actor ajeno.
- Qué falta exactamente: escribirlas (identidad, publicidad, garantia, grupos) y bajar el tope.
- Dónde quedó: `scripts/verificar_matriz_negativa.py` al día.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| Segunda mitad de las filas abiertas (H3.S5.M2 en adelante) | TODO (otra sesión) | — |
| Adaptadores reales de `SaldoDelPozoEnElMayor`, `DeudaConElFondo`, `CifrasDeLosDuenos` | PENDIENTE | endpoints de `nucleo-financiero`, `garantia`, `aportes`, `entregas` con pacto |
| Encender `aportaya.garantia.disolucion-por-acuerdo.habilitada` | PENDIENTE | adaptadores anteriores verificados |

## Evidencia
```text
aportes  integrationTest CU132RecaudoTest : 9/9 ; test AplicacionDelPagoTardioTest + ArquitecturaTest : BUILD SUCCESSFUL (5/5)
entregas webTest AvisoDelProveedorWebTest : 6/6
nucleo-financiero integrationTest CUConsumoDeAportes* + CUAporteNoAplicadoTest : 20 + 5, 0 fallos
garantia integrationTest CU67DisolucionAprobadaPorElGrupoTest : 3/3 ; test ConsumidorDeAcuerdoResueltoKafkaTest : 3/3
grupos test ResolucionDeAcuerdoTest : 3/3
verificar_criterios.py : Sin divergencias entre la boveda y el codigo.
verificar_matriz_negativa.py : TOTAL con=219 huecos=67
```
Detalle en `evidencia/`.

## No cubierto
- Nada se ejerció de punta a punta ni apagando un servicio real (98.8.4/98.8.5); mayor, garantia y las cifras de los dueños son dobles.
- Sin pacto de contrato nuevo para el aviso del proveedor (es externo, D30) ni para los puertos nuevos.
- No hubo cambio de esquema SQL: no corrió verificación de deriva (no aplica). No se tocó frontend ni Flutter (sin prueba visual, sin goldens).
- El consumidor Kafka de `acuerdo_resuelto` no se ejercitó contra un broker real (solo el parseo del sobre y el caso de uso).

## Desvíos del plan
- El plan dec5 listaba 36 filas con estados viejos; el estado vigente (que ya incluye lo cerrado por dec6) dejó 17 abiertas, y la mitad A son las 9 primeras.
- `CUConsumoDeAportesRechazosTest` usaba el QR como «canal externo sin efecto»; con H3.S1.M3 el QR sí se asienta, así que ese caso pasó a `TRANSFERENCIA_BANCARIA` (el requisito cambió por la fila, no se debilitó la aserción).
- Se agregaron 3 criterios Gherkin a CU-67 para el gate de criterios.

- H3.S4.M5: mi implementación (consumidor y caso de uso de garantia) duplicaba la de la mitad B; al integrar tren3 quedó una sola (la de la mitad B) y se retiró la mía con sus pruebas y su evidencia por ser redundantes (no se debilitó ninguna aserción: las pruebas equivalentes de la mitad B cubren los tres niveles). Corregido el avance de 5/9 a 4/9.

## Riesgos residuales
- Los tres adaptadores por omisión (`SaldoDelPozoNoDisponible`, `DeudaConElFondoNoDisponible`, cifras de dueños) responden «no disponible»: nada decide con ellos hasta que existan los reales.
- La contrapartida contable del QR es una decisión recomendada, no confirmada.

## Decisiones y ambigüedades (todas a confirmar con Pablo)
- H3.S1.M3: QR → D custodia (cuenta del plan de la billetera puente) / H `SALDO_GRUPOS`. Confirmar también con el contador.
- H3.S1.M5: se compara contra el saldo del grupo al preguntar, no contra el movimiento del periodo.
- H3.S1.M6: el sobrante de un pago tardío va a la billetera del participante (D22).
- H3.S4.M5: causal `ACUERDO`; el consumidor nace apagado.
- H3.S1.M4 y H3.S2.M1: decisiones de diseño registradas en el plan de origen, sin implementar.
- Procedencia/datos: todos los datos de prueba son sintéticos; sin datos personales en la evidencia.

## Reconciliación con el tren 3 (#881) — 2026-12-10

Merge de `origin/pablo/tren3-20261210` en esta rama. Conflictos y decisión:

- `CU63Acordar` / `ResolucionDeAcuerdoTest` (grupos): ambos lados agregaban `tipo` al evento `grupos.acuerdo_resuelto`. Se conservó la versión del tren 3 (`TipoDeAcuerdo.valueOf(...).aContrato()`, nombre del contrato) y su aserción más estricta.
- `garantia`: las dos ramas habían escrito su propio consumidor del mismo evento (aquí `ConsumidorDeAcuerdoResueltoKafka` + `DisolucionAprobadaPorElGrupo`; en el tren 3 `ConsumidorDeAcuerdosKafka` + `DisolucionPorAcuerdo`). Git no lo marcó como conflicto, pero dos consumidores del mismo tópico disuelven dos veces. Se conservó el del tren 3; se retiraron los de esta rama, su prueba `CU67DisolucionAprobadaPorElGrupoTest` y se portó la prueba de lectura del sobre a `ConsumidorDeAcuerdosKafkaTest`. La prueba del tren 3 pasó a `CU67DisolucionPorAcuerdoTest` con los `@DisplayName` de los 3 criterios Gherkin de CU-67 (el gate `verificar_criterios` exige `CU67*Test.java`). Cambia el interruptor: ya no existe `aportaya.garantia.disolucion-por-acuerdo.habilitada`; rige `aportaya.garantia.consumo-de-acuerdos.habilitado` (encendido por omisión, del tren 3).
- `publicarResena.json` (simulado): se dejó el título de esta rama («Operación retirada», respeta el esquema Problema).
- PLAN.md (2): filas H3.S4.M5/M6 y H1.S1.M21–24 unidas; M5 declara la reconciliación.
- Regenerados, no editados: catálogo de operaciones, operaciones/flujos del backoffice, catálogo de datos, matriz negativa (234 con prueba / 54 huecos), colecciones Postman.

Evidencia (corrida local, base Postgres 16 con `sql/aplicar.sql`):
```text
./gradlew spotlessApply                     -> exit 0
./gradlew :servicios:grupos:test :servicios:garantia:test             -> BUILD SUCCESSFUL
./gradlew :servicios:garantia:integrationTest --tests '*DisolucionPorAcuerdoResilienciaTest' --tests '*DisolucionConCifras*' -> BUILD SUCCESSFUL (antes del renombre)
./gradlew spotlessCheck :servicios:garantia:test :servicios:garantia:integrationTest --tests '*CU67DisolucionPorAcuerdoTest' :servicios:grupos:test testBarrido -> BUILD SUCCESSFUL
verificar_boveda: TODO OK · verificar_criterios: Sin divergencias · verificar_seguridad: TODO OK · verificar_matriz_negativa: exit 0
```
No cubierto: consumidor contra Kafka real; cifras de los dueños siguen siendo un doble; CI remoto aún no observado.
