> **AVANCE: 3 / 36 — 8,3 %.** (microtareas de esta sesión; `A MEDIAS` cuenta como no hecha: 3 quedaron A MEDIAS)

# Reporte — Correcciones abiertas de hitos impares (dec5)

- Fecha: 2026-12-10 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec5-correcciones-impares-20261210` (desde `origin/pablo/tren-20261209`, con `origin/dev` mergeado)
- Peldaño de evidencia alcanzado: `TESTED` por área (pruebas dirigidas contra PostgreSQL 16 real para `entregas` y `grupos`; contra dobles declarados para `garantia`/`transparencia`). Ninguna fila llegó a `VERIFIED` (sin ejercicio de punta a punta ni caída de servicio, regla 98.8).

## Completado
| ID (fila de origen) | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H3.S2.M3 | Desembolso solo a cuenta VERIFICADA, bloqueado dentro del enfriamiento con motivo visible (verificado, sin cambio de código) | `./gradlew :servicios:entregas:integrationTest --tests '*CU28RechazosTest' --tests '*CU28TitularDelDestinoTest'` | PASS 14/14 · `evidencia/h3s2m3-*.xml` |
| H3.S2.M4 | Deducciones línea por línea; suma ≤ bruto sostenida por `ck_entrega_neto` y `ck_entrega_neto_no_negativo` (verificado, sin cambio) | `integrationTest --tests '*CU22Test' --tests '*CU22DeduccionDeLaEntregaTest'` | PASS 10/10 · `evidencia/h3s2m4-*.xml` |
| H3.S4.M2 | El grupo arranca solo al completarse los cupos (`InicioAutomaticoDeGrupos` + disparador con ShedLock) | `./gradlew :servicios:grupos:integrationTest --tests '*CU69InicioAutomaticoTest'` | PASS 4/4 · `evidencia/h3s4m2-inicio-automatico-junit.xml` |

## A medias
### H3.S2.M2 — Puerto `ProveedorDeDesembolso` + aviso firmado
- Qué anda: puerto, `FirmaDelAvisoDeDesembolso` (HMAC, ±5 min), `CU28RecibirAvisoDelProveedor` y doble `ProveedorDeDesembolsoSimulado`; `CU28AvisoFirmadoDelProveedorTest` 6/6 en los tres niveles (`evidencia/h3s2m2-aviso-firmado-junit.xml`).
- Qué no anda: no hay endpoint HTTP que entregue el aviso; la deduplicación por id de evento se apoya en el estado de la orden, sin tabla.
- Qué falta exactamente: ruta pública `POST /desembolsos/avisos/{proveedor}` con contrato versionado, pacto y gateway; adaptador real (D30).
- Dónde quedó: rama de esta sesión, compila, pruebas en verde.

### H3.S3.M7 — Solvencia del fondo con alerta
- Qué anda: `SolvenciaDelFondo`, puerto `SaldoDelFondoEnElMayor`, `EvaluarSolvenciaDelFondo`; 4/4 contra un doble del mayor (`evidencia/h3s3m7-solvencia-junit.xml`).
- Qué no anda: no hay adaptador real al mayor, ni disparo periódico, ni alerta fuera del log.
- Qué falta exactamente: endpoint de saldo del fondo en `nucleo-financiero` con pacto, adaptador con timeout y circuito, trabajo programado, canal de la alerta; valor del umbral (Pablo, D32). Umbral en PORCENTAJE: DECISION_REQUIRED.
- Dónde quedó: rama de esta sesión, compila, en verde.

### H3.S7.M1 — Calificación solo con hechos
- Qué anda: `PuntajeDeReputacionDeterminismoTest` 3/3 (mismos hechos → misma calificación).
- Qué no anda: reseñas entre personas (`CU76`) siguen vigentes; no hay reclamo de error.
- Qué falta exactamente: decisión de retirar `CU76` (Pablo) y el flujo de reclamo con plazo.
- Dónde quedó: rama de esta sesión, compila, en verde.

## Pendiente
Cada fila lleva en el plan de origen su hallazgo de descubrimiento (2026-12-10, dec5), sin cambio de estado.
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S2.M2, H1.S2.M3 | A MEDIAS (sin tocar) | Lecturas a aportes/mayor (puerto + doble) tras H3.S2/S3; 104 huecos de matriz negativa |
| H3.S1.M3, M4 | A MEDIAS (sin tocar) | Decisión contable del QR (contador); decisión de Pablo sobre el pago automático |
| H3.S1.M5, M6 | TODO | Puerto `saldoDelPozo`/`deudaConElFondo` + doble; ambigüedad abajo |
| H3.S2.M1 | TODO | Encadenar autorización y emisión automáticas y retirar endpoints; se solapa con H2.S1.M8 (sesión de pares) |
| H3.S3.M1–M4, M6 | TODO | Modelo A completo (cobertura, subrogación, recargo): L |
| H3.S4.M1, M3–M6 | TODO | Ver hallazgos (M3 casi completo; M6 exige quitar `CONDONACION_MORA` con CHECK y contrato) |
| H3.S5.M1–M3, H3.S6.M1–M2 | TODO | Tamaño L; ver hallazgos |
| H3.S7.M2–M4, H3.S8.M1–M5 | TODO | Ver hallazgos; H3.S8.M1 espera la aprobación de Pablo de los textos |
| H3.S3.M8, H3.S8.M7 | BLOQUEADO (externas, no tocadas por instrucción) | Cumplimiento / Pablo |
| H5.S1.M1–M5 | DESCARTADO (D15, sin cambios) | — |

## Evidencia
```text
entregas  integrationTest CU22Test+CU22DeduccionDeLaEntregaTest+CU28RechazosTest+CU28TitularDelDestinoTest : 24/24, 0 fallos
entregas  integrationTest CU28AvisoFirmadoDelProveedorTest : 6/6
grupos    integrationTest CU69InicioAutomaticoTest : 4/4 ; grupos test : BUILD SUCCESSFUL
garantia  test (incluye EvaluarSolvenciaDelFondoTest 4/4, ArquitecturaTest) : BUILD SUCCESSFUL
transparencia test PuntajeDeReputacionDeterminismoTest : 3/3
verificar_criterios.py : Sin divergencias entre la boveda y el codigo.
verificar_matriz_negativa.py : TOTAL con=191 huecos=104 (sin cambio)
catalogo_de_datos.py --escribir : sin diff ; spotlessApply + testBarrido (entregas, grupos, garantia) : BUILD SUCCESSFUL
```
Detalle en `evidencia/` (XML de JUnit y `gates.txt`).

## No cubierto
- Ninguna fila se ejerció de punta a punta ni rompiendo un servicio a propósito (98.8.4, 98.8.5); los avisos del proveedor, el saldo del mayor y transparencia se probaron contra dobles declarados (regla 65), no contra el colaborador real.
- Disparo real del planificador (cron/ShedLock) de H3.S4.M2; reintento exitoso tras caída de transparencia.
- No hubo cambio de esquema ni de contrato OpenAPI: no se corrió verificación de deriva (97.2) porque no aplica; generadores sin diff.
- Frontend: no se tocó; no hay prueba visual (95.7).
- Gates de Flutter (goldens) no aplican: no se tocó Dart. `scripts/verificar_seguridad.py` no se corrió.

## Desvíos del plan
- El plan prometía filas H3.S2.M3 y M4 como trabajo nuevo; ya existían y solo se verificaron (nota del plan de origen desactualizada).
- Se agregaron 6 + 4 criterios Gherkin a CU-28 y CU-69 para el gate de criterios.
- Alcance: se cerraron 3 de 36 filas; el resto era M/L y no cabía con verificación honesta.

## Riesgos residuales
- `entregas` sigue con aprobaciones humanas (autorizar/emitir): la entrega no es automática hasta H3.S2.M1.
- El valor `PT24H` del enfriamiento sigue en `application.yml` (H3.S8.M2).

## Decisiones y ambigüedades
- H3.S3.M7: umbral solo en MONTO; PORCENTAJE rechazado por no saberse la base → confirmar con **Pablo**.
- H3.S1.M5: `saldoDelPozo(grupoId, moneda)` es del grupo; el CA habla de recaudo del periodo → confirmar con **Pablo** qué se compara.
- H3.S4.M2: el inicio automático se hace en nombre del creador del grupo (D25) porque CU-69 exige administrador → confirmar con **Pablo** si se prefiere un actor de sistema en el historial.
- H3.S2.M2: deduplicación por estado de la orden, sin tabla de eventos → confirmar con **Pablo**.
- Procedencia/datos: todos los datos de prueba son sintéticos; sin datos personales en la evidencia.

## Nota posterior (CI del PR #851)
- «Los cinco corredores» falló en `CU69InicioAutomaticoTest`: con la base compartida de la suite quedaban grupos de otras pruebas con cupos OCUPADO sin participante, y el inicio de uno de ellos lanzaba `NullPointerException` (dato de fixtura, no de producción) que el trabajo no capturaba. Causa raíz: el bucle solo capturaba `ErrorDeNegocio`/`DataAccessException`, contra su propio contrato «un grupo que falla no frena a los demás». Corrección: se captura `RuntimeException` por grupo. Verificación: `./gradlew :servicios:grupos:integrationTest` completo, BUILD SUCCESSFUL (2m 9s).
