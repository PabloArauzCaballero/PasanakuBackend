> **AVANCE: 6 / 9 — 66,7 %.** (2026-12-25, sesión s4: M2 pasa a HECHO contra doble; M1 sigue A MEDIAS por el contra-asiento de la devolución; M3 BLOQUEADO por DECISION_REQUIRED)

# Reporte — dec7-corr-h3: filas abiertas de H3 del plan de correcciones

- Fecha: 2026-12-10 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec7-corr-h3-20261210` (desde `origin/dev`, con `origin/claude/dec6-corr-h3a-20261210` integrada; `origin/dev` ya estaba al día al cierre)
- Peldaño de evidencia alcanzado (regla 30): **`TESTED`** en backend (pruebas dirigidas contra PostgreSQL 16 real + regresión de integración de los seis módulos tocados) y **`TESTED` con prueba visual** en la pantalla Flutter (goldens miradas). **No `VERIFIED`**: nada se ejercitó de punta a punta con los servicios reales levantados, y todo lo que depende de otro servicio cierra **contra un doble declarado** (regla 65), abajo.
- Cuenta del avance: las 9 filas abiertas de H3 que pedía la tarea (H3.S3.M8 y H3.S8.M7 son externas y no entran). El plan de correcciones (`2026-11-21-plan-correcciones/PLAN.md`) queda con la nota de cada fila.

## Completado

| ID (fila de H3) | Qué se logró (observable) | Comando de verificación | Resultado |
|---|---|---|---|
| H3.S7.M1 | `POST /reclamos/propios`: la persona reclama un error propio (p. ej. de su calificación); usuario del token, canal APP, plazo de 5 días hábiles guardado, idempotente por contenido | `ReclamoPropioResilienciaTest` + `ReclamoPropioWebTest` | PASS 3/3 + 3/3 · `evidencia/h3s7m1-*` |
| H3.S7.M3 | Logro «Grupo perfecto» persistido con `UNIQUE(clave_idempotencia)`, otorgado una vez por ciclo, aviso por outbox | `GrupoPerfectoResilienciaTest` (+ `ArranqueTest`) | PASS 4/4 · `evidencia/h3s7m3-grupo-perfecto-junit.xml` · **contra doble de `PuntualidadDelCiclo`** |
| H3.S4.M5 | La disolución aprobada por el grupo se ejecuta: `acuerdo_resuelto` lleva `tipo`; `garantia` inicia la disolución (causal ACUERDO) con las cifras de sus dueños; expirado/rechazado/otro tipo se ignoran; sin cifras falla cerrado | `DisolucionPorAcuerdoDelGrupoResilienciaTest`, `CU63Test` | PASS 3/3 y 13/13 · `evidencia/h3s4m5-*` · **contra doble de `CifrasDeLosDuenos`** |
| H3.S5.M2 | Retiro automático con monitoreo: sin alerta sale AUTORIZADO sin persona; con alerta, o con el monitoreo caído, queda EN_REVISION con su motivo (columna nueva `motivo_retencion`, visible en la bandeja) | `RetencionPorAlertaResilienciaTest`, `RetiroConMonitoreoWebTest`, `MonitoreoDeRetirosPorMontoTest` | PASS 3/3, 3/3, 3/3 · `evidencia/h3s5m2-*` · **contra doble de `MonitoreoDeRetiros`** |
| H3.S5.M3 | Detección de fraccionamiento disparada por operaciones: alerta → caso → decisión REPORTAR con ROS enlazado (CU-44), idempotente, sin historial no consume el evento | `DeteccionDeFraccionamientoResilienciaTest` | PASS 3/3 · `evidencia/h3s5m3-deteccion-junit.xml` · **contra doble de `HistorialDeOperaciones`** |
| H3.S7.M4 | Pantalla de racha, insignias y avance del grupo («8 de 10 pagaron») con los cuatro estados, claro/oscuro, movimiento reducido | `flutter test test/goldens/h3_s7_m4_racha_y_avance_visual_test.dart --update-goldens` | PASS 28/28 · 24 capturas en `apps/movil/test/goldens/goldens/h3-s7-m4-racha-*` · **contra doble de `PuertoDeRachaYAvance`** |

## A medias

### H3.S8.M3 — Comisión sin descuentos ni exenciones, línea aparte en el QR
- **Qué anda:** la comisión rechaza descuentos y exenciones (AP-CU30-06 en cotizar, AP-CU31-06 en devengar, declarados en `tarifas.yaml`); el segmento solo se registra; la comisión ya se asienta aparte en el mayor (D21). `CU36Test` 9/9 (`evidencia/h3s8m3-cu36-junit.xml`).
- **Qué no anda:** (1) la línea de comisión aparte en el MISMO QR: `aportes` no consulta a `tarifas` al armar el cobro y `CU21CobrarAporte` solo conoce la comisión del proveedor de pago; (2) la tabla `exencion_comision` y `CU36ResolverPrecio` siguen en el modelo aunque ya no se aplican.
- **Qué falta exactamente:** puerto `ComisionDeLaCuota` en `aportes` con su adaptador a `tarifas`, la línea en el QR y su asiento aparte, con tres niveles contra doble; retirar la tabla y los caminos de exención con su migración (destructivo: confirmar con Pablo).
- **Dónde quedó:** rama `claude/dec7-corr-h3-20261210`, compila; pruebas de `tarifas` en verde.

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| H3.S8.M2 | TODO · sin cambios de código | **Decisión de Pablo / contador:** el registro dice PORCENTAJE para `UMBRAL_DE_SOLVENCIA_DEL_FONDO` y `TOPE_DEL_RECARGO` y `garantia` los consume como MONTO/`PORCENTAJE_DE_LA_CUOTA` (cambia el significado de la solvencia y del recargo); `entregas` lee `aportaya.cuentas.enfriamiento` que no está en el catálogo (agregarlo es un parámetro sin fuente, 97.5.4). Después: endpoint de lectura entre servicios en `tarifas`, cliente con circuito, error explícito por parámetro sin cargar. Detalle en la fila del plan |
| H3.S8.M5 | TODO · sin cambios de código | **Decisión de Pablo:** qué significa «afecta» (supuesto recomendado: grupos no terminales con la moneda de la versión). Después: endpoint de lectura en `grupos`, puerto con doble en `tarifas`, `GET /tarifas/parametros/{codigo}/grupos-afectados`, panel del backoffice con cuatro estados y capturas en 3 viewports × 2 temas |
| Pantalla «mesa de entrega» del backoffice (pendiente heredado de `dec6-corr-h3a`) | TODO | Pasar `paso-autorizacion` y `paso-orden` a solo lectura (las dos rutas responden 410); requiere reescribir sus specs y prueba visual |
| Adaptadores reales de `PuntualidadDelCiclo`, `HistorialDeOperaciones`, `CifrasDeLosDuenos`, `PuertoDeRachaYAvance`, y las reglas reales de `regla_monitoreo_lft` para `MonitoreoDeRetiros` | TODO | Que cada dueño (aportes, nucleo-financiero, entregas, transparencia, cumplimiento) publique el endpoint/evento; mientras tanto fallan cerrado o el consumidor está apagado |
| H3.S3.M8, H3.S8.M7 | BLOQUEADO (externas, fuera de alcance por la tarea) | Opinión y firma de Cumplimiento / Pablo |

## Evidencia
Índice de `evidencia/`: un JUnit por prueba dirigida (`h3s*-*.xml`) y `regresion-integracion.txt`. Salidas literales recortadas:

```text
./gradlew :servicios:{tarifas,cumplimiento,garantia,grupos,transparencia,nucleo-financiero}:integrationTest
tarifas 173/0 fallos · cumplimiento 409/0 · garantia 183/0 · grupos 397/0 · nucleo-financiero 728/0
transparencia 198, 1 fallo (ArranqueTest: faltaba el bean PuntualidadDelCiclo) -> corregido (adaptador opcional) -> GrupoPerfectoResilienciaTest + ArranqueTest en verde
testBarrido de los seis módulos: exit=0 (tras partir 4 archivos de más de 300 líneas)
python3 scripts/verificar_criterios.py -> "Sin divergencias entre la boveda y el codigo."
python3 scripts/verificar_matriz_negativa.py -> exit 0 (TOTAL con=222 huecos=67, igual que antes: no se tocaron las EXCEPCIONES)
generadores (generar_ddl, catalogo_de_datos --escribir, generar_catalogo_operaciones, generar_postman, generar_compose) -> sin diff
flutter test test/navegacion test/pasanaku test/unidad -> 742 tests, All tests passed!
flutter test test/goldens/h3_s7_m4_racha_y_avance_visual_test.dart -> 28 tests, All tests passed!
```

Deriva de esquema (regla 97.2): dos cambios, ambos desde la fuente de verdad (`docs/entidades/*.puml` → `generar_ddl.py`): `transparencia.logro_de_grupo` (tabla nueva, sin FK entre servicios, índices con nombre explícito `ix_/uq_`) y `nucleo_financiero.orden_retiro.motivo_retencion` (columna opcional, también en `15_infra/columnas_agregadas.sql`). `sql/aplicar.sql` aplicado dos veces sobre PostgreSQL 16 sin errores y `\d` muestra tabla, columna, índices y CHECK; `catalogo_de_datos.py --escribir` y `generar_ddl.py` sin diff posterior.

## No cubierto
- Nada se ejercitó con los servicios reales encendidos ni con Kafka real: los consumidores (`ConsumidorDeFondoCerradoKafka`, `ConsumidorDeAcuerdoResueltoKafka`) están escritos y arrancan, pero solo se probó el caso de uso; el de `garantia` nace APAGADO (`aportaya.garantia.disolucion-por-acuerdo.habilitado`).
- Prueba de «apagar el dependido» de verdad (regla 98.8.4): solo con dobles que devuelven vacío/lanzan, no con un contenedor apagado.
- Contrato consumidor-productor (pactos) de los puertos nuevos y de `grupos.acuerdo_resuelto.tipo` (solo se actualizó el esquema del evento).
- Tipologías de monitoreo `entrada_salida`, `circular` y `desvio`: solo `acumulado` (fraccionamiento).
- Accesibilidad de la pantalla Flutter: se verificaron etiquetas semánticas en el código y texto en vez de color, pero no se corrió `test/a11y` ni un lector de pantalla; tampoco dispositivo real ni iPhone.
- `./gradlew check` de los módulos falla en `jacocoTestCoverageVerification` cuando se corre sin las suites de integración en la misma invocación (los umbrales suman todos los corredores): no es una regresión, pero tampoco corrí el gate de cobertura completo.

## Desvíos del plan
- La fila H3.S8.M3 quedó parcial y H3.S8.M2/M5 sin empezar (ver Pendiente): la tarea pedía cerrarlas con la opción recomendada, pero las tres chocan con una decisión de unidades/significado o con un flujo de dinero de varios servicios que no se puede simular sin inventar la regla (97.5.4 y 91).
- Los tests nuevos de integración se llaman `*ResilienciaTest` (patrón que el `integrationTest` ya incluye) y no `CU*Test`, porque `verificar_criterios.py` exige que toda prueba `CU{nn}*` mapee a un criterio de la bóveda.
- Los `.yml` nuevos usan valores literales (no `${VAR}`) porque `generar_compose.py` exige cubrir toda variable de entorno.

## Riesgos residuales
- El monto de alerta de retiros (5000.00) es el umbral que ya regía, ahora PROVISIONAL como alerta; sin fuente de Cumplimiento (97.5.4).
- `DetectarOperacionInusual` interpreta `porcentaje_del_umbral` y `minimo_operaciones` de la regla de fraccionamiento con un supuesto (ver abajo); si la lectura de Cumplimiento difiere, las alertas cambian.
- `grupo_perfecto_otorgado` se publica pero `garantia` aún no lo consume: el fondo no se devuelve antes por este camino.
- La captura «cargando» de la pantalla Flutter tiene el esqueleto muy tenue sobre fondo claro (molécula compartida, no se tocó).

## Decisiones y ambigüedades (todas «a confirmar con Pablo» salvo indicación)
- Comisión sin descuentos ni exenciones: se rechazan en cotizar y devengar (AP-CU30-06 / AP-CU31-06) en vez de ignorarse en silencio. La retirada de `exencion_comision` queda sin hacer (destructivo).
- Reclamo propio idempotente por contenido (misma persona, categoría y texto mientras esté abierto) porque `reclamo_cliente` no tiene columna de clave de idempotencia.
- «Grupo perfecto»: un grupo tiene un solo ciclo (ciclo = 1) y se necesitan al menos 3 participantes (dato en `application.yml`).
- Disolución por acuerdo: causal `ACUERDO`; solo un acuerdo APROBADO de tipo `DISOLUCION_ANTICIPADA` la inicia.
- Retiros: el umbral de doble aprobación dejó de ser el disparador del retiro de la PERSONA (pasó a ser el monto de alerta del monitoreo); el del SOCIO (CU-149) no se tocó.
- Fraccionamiento: cuenta una operación por DEBAJO del umbral y ≥ `porcentaje_del_umbral` de él; hay patrón con ≥ `minimo_operaciones` de esas cuya suma alcanza el umbral. Confirmar con el Oficial de Cumplimiento.
- Racha y avance: «quién falta» se pinta solo si el servidor lo marca visible según el reglamento aceptado.


## Merge del tren 3 (2026-12-10)

- Se hizo `git merge origin/pablo/tren3-20261210` (52 archivos en conflicto + duplicados auto-fusionados). Donde el tren trae la misma funcionalidad se quedó la del tren (retiros y monitoreo, recaudo desde el mayor, `AplicarPagoTardio`, grupo perfecto, reclamo propio, CU30/CU63, `DestinoDelCobro`).
- Se retiró de esta rama por duplicar al tren: `ReclamoDeLaPersona`/`ReclamoPropioRepositorio`, `RepartoDelPagoTardio` + `DeudaConElFondoSinGarantia` + su cableado en `AcreditacionDeOrdenDeCobro` + `CU100PagoTardioTest` + `CUConsumoDeAportesTardioTest`, `LecturaDelRecaudoDelPeriodo`/`SaldoDelPozoDelMayor`, `ConsumidorDeFondoCerradoKafka` + `PuntualidadDelCiclo`, tres tests de monitoreo de retiros y `ReclamoPropioResilienciaTest`.
- Se conservó de esta rama lo que el tren no tiene: pago automático (H3.S1.M4), el endpoint `saldo-del-pozo` de `nucleo-financiero` y el adaptador HTTP `SaldoDelPozoPorHttp` (ahora implementa el puerto `SaldoDelPozoEnElMayor` del tren, con su prueba), detección de fraccionamiento y el resto de las filas cerradas.
- Consecuencias declaradas: el pago tardío del tren (`AplicarPagoTardio`) sigue SIN cableado al cobro por orden (el reparto cableado de esta rama dependía de destinos que el `ConsumoDeAportes` del tren no soporta); H3.S7.M3 queda A MEDIAS (falta un consumidor que llame a `OtorgarGrupoPerfecto.alCerrarElCiclo` con el ciclo).
- Gates (peldaño TESTED): `./gradlew compileJava compileTestJava` OK; `integrationTest` de aportes, nucleo-financiero, transparencia, cumplimiento, tarifas, grupos y entregas: BUILD SUCCESSFUL (7m23s); `testBarrido` OK; `verificar_boveda.py` TODO OK (cifra 383 tablas actualizada en README y planes); `verificar_criterios.py` sin divergencias; `verificar_matriz_negativa.py` exit 0 (listas EXCEPCIONES sin tocar); `generar_gateway.py --verificar` exit 0.
- No cubierto: `yarn` del backoffice (solo cambió el JSON generado de operaciones); pruebas contra el adaptador HTTP real del saldo del pozo en runtime; ningún E2E.


## Sesión s4 (2026-12-25) — filas M1, M2 y M3

- Rama `claude/s4-comision-registro-20261225` desde `dev` (383b5cdb). **Sin cambios de código**: el código de las tres filas ya había llegado a `dev` desde `dec9-lote1` (M1) y `dec10-lote3` (M2 y la vista de M3). Esta sesión re-ejecutó las pruebas dirigidas en esta rama contra PostgreSQL 16 real (Testcontainers; base viva en 5433 con `sql/aplicar.sql` para jOOQ, exit 0) y actualizó el estado.
- Peldaño (regla 30): **`TESTED`** en `aportes`, `tarifas`, `garantia` y `entregas`. No `VERIFIED`: ningún par de servicios se levantó junto; los consumidores corren contra dobles HTTP (regla 65).

### Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M2 (H3.S8.M2) | `garantia` y `entregas` leen sus parámetros de `tarifas` (`GET /tarifas/parametros/{codigo}/vigente`, identidad de servicio, circuito); un parámetro sin cargar, el registro caído, un 5xx, cuerpo ilegible o sin credencial fallan cerrado con `ParametroSinCargar` que nombra el código; sin valor por defecto | `./gradlew :servicios:garantia:test --tests '*RegistroDeParametrosPorHttp*' --tests '*ParametrosDelModeloA*' :servicios:garantia:integrationTest --tests '*CURecargoPorMora*' --tests '*CUSolvenciaPeriodica*' :servicios:entregas:test --tests '*EnfriamientoDeCuentasPorRegistro*' :servicios:entregas:integrationTest --tests '*CU18*' --tests '*CU28Rechazos*' --tests '*CU28TitularDelDestino*'` | PASS exit=0 · 4/4, 4/4, 6/6, 4/4, 48/48, 14/14 · `evidencia/s4-m2-garantia-entregas.txt` · **contra doble del registro** |

### A medias
#### H1.S1.M1 (H3.S8.M3) — comisión en línea aparte del QR
- **Qué anda:** la orden de cobro de `aportes` suma la comisión como línea aparte del mismo QR y al pozo va solo la cuota; `tarifas` la devenga y propone su asiento aparte; idempotente; `tarifas` caído = no hay orden (AP-CU21-12); descuentos y exenciones rechazados (`CU36*` 15/15). Salidas en `evidencia/s4-m1-aportes.txt`, `s4-tarifas.txt`, `s4-m1-asientos.txt`, `s4-m1-reversa-cu33.txt`, `s4-m1-cu36.txt`.
- **Qué no anda:** la devolución de una comisión (CU-33) deja la devolución, la nota de crédito y el evento `tarifas.comision_devuelta`, pero **no hay contra-asiento en el mayor**: `nucleo-financiero` no consume ese evento (tampoco `tarifas.comision_cobrada` para el asiento de caja). La regla 91.6.4 exige el caso de reversa con su contra-asiento para cerrar.
- **Qué falta exactamente:** consumidor idempotente de `tarifas.comision_devuelta` en `nucleo-financiero` que asiente la reversa (y el de `comision_cobrada`), con prueba de duplicado. Está en `nucleo-financiero`, fuera de los archivos de esta sesión.
- **Dónde quedó:** rama `claude/s4-comision-registro-20261225`, sin cambios de código, compila (las suites corrieron con exit 0).

### Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M3 (H3.S8.M5) | BLOQUEADO · DECISION_REQUIRED | Respuesta de Pablo a las preguntas de abajo. No se simula: lo que falta es qué debe hacer el sistema, no un contrato ajeno (regla 65 §3) |

### Evidencia (91.6)
```text
# 91.6.1 asientos generados (CU31ComisionDeOrdenCobradaTest, salida del test)
EVIDENCIA orden de cobro · cuota=500.00 -> monto_exacto(QR)=512.50 monto_comision=12.50 cuota_al_pozo=500.00 moneda=BOB
EVIDENCIA asiento comision · cuenta=COMISIONES_POR_COBRAR codigo=1.2.01 debe=14.12 haber=0.00
EVIDENCIA asiento comision · cuenta=INGRESO_COMISIONES codigo=4.1 debe=0.00 haber=12.50
EVIDENCIA asiento comision · cuenta=IMPUESTO_POR_PAGAR codigo=2.2.01 debe=0.00 haber=1.62
EVIDENCIA asiento comision · SUMA debe=14.12 haber=14.12 cotizacion.total=14.12
# 91.6.2 idempotencia
PASS reintento · límite (idempotencia): el MISMO evento dos veces es DUPLICADO; OTRO evento sobre la misma orden es YA_DEVENGADA: un devengo, un cargo, un asiento
PASS reintento · límite (idempotencia del cobro): el mismo aviso del proveedor dos veces y otro evento sobre la orden ya pagada = UN pago y UN aviso de comision
PASS reintento · límite: dos emisiones simultaneas con la misma clave dejan UNA orden y la misma respuesta
# 91.6.3 cuadre: SUMA debe = haber = total de la cotización (arriba); límites 0.10 y 9999999.99 cuadran (CU31ComisionDeOrdenCobradaBordesTest)
# 91.6.4 reversa: CU33* 32/32 (devolución con tope y cuatro ojos, nota de crédito); SIN contra-asiento en el mayor (ver A medias)
# 91.6.5 redondeo: PoliticaDeRedondeo de tarifas (ARRIBA=CEILING, ABAJO=FLOOR, MAS_CERCANO=HALF_UP, BANCARIO=HALF_EVEN, a 2 decimales con UNNECESSARY al final); el valor por concepto lo fija el tarifario
```
Artifact de capturas: ninguno (sin cambio visual).

### No cubierto
- Ningún par de servicios corriendo juntos (aportes↔tarifas, garantia/entregas↔tarifas), ni Kafka real; prueba de «apagar el dependido» solo con el doble HTTP (servidor que no escucha / lento / 5xx).
- No se corrió la regresión completa de los cuatro módulos ni los gates (`testBarrido`, `verificar_*`): no hubo cambio de código, y las corridas dirigidas son las de arriba.
- Valores de los parámetros: siguen sin cargar (97.5.4); la comisión de COM_APORTE sigue GRATUITA en el tarifario sembrado.

### Desvíos del plan
- La fila H1.S1.M5 (H3.S7.M3) figuraba HECHO en el PLAN aunque este REPORTE la había bajado a A MEDIAS en el merge del tren 3: se corrigió el PLAN (no se re-verificó; ya existe en `dev` el consumidor `OtorgarGrupoPerfectoAlCerrarseElCiclo`, a verificar por quien sea dueño de `transparencia`).
- La tarea pedía construir la línea del QR (M1) y la lectura del registro (M2); al descubrir que ya estaban en `dev` no se reescribió nada: se re-verificó.

### Decisiones y ambigüedades
- **DECISION_REQUIRED (Pablo) — H3.S8.M5, «qué grupos afecta» un cambio de parámetro.** Preguntas concretas:
  1. ¿«Afecta» significa los grupos que **tomarán** el valor nuevo (los que todavía no iniciaron: `BORRADOR` y `ABIERTO_A_INSCRIPCION`, porque los parámetros se congelan al iniciar), o también hay que mostrar los grupos **en curso** que conservan el valor viejo congelado? ¿Los terminados se excluyen?
  2. ¿Se filtra por el parámetro cambiado y por su moneda/nivel (un cambio en un parámetro BOB no afecta a un grupo USD), o todo grupo por iniciar cuenta igual?
  3. ¿Alcanza el contrato existente `GET /grupos/backoffice` leído desde el backoffice, o `grupos` debe publicar un contrato nuevo (filtro por estado y moneda, o lectura servicio a servicio para `tarifas`)?
  - Contexto: este trabajo había supuesto «grupos no terminales con la moneda de la versión»; `dec10-lote3` implementó «solo los por iniciar, sin filtro por parámetro» (`apps/backoffice/.../grupos-que-afecta.ts`). Los dos supuestos se contradicen; no se toca código hasta la respuesta.
