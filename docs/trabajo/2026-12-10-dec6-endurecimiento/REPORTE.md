> **AVANCE: 5 / 6 — 83,3 %.** (microtareas de este plan, `python3 .claude/hooks/plan_status.py --path docs/trabajo/2026-12-10-dec6-endurecimiento/PLAN.md`). **Ninguna de las filas abiertas de los seis planes de origen cambió de estado**: dos avanzaron y siguen `A MEDIAS` (mayor H1.S2.M4, endurecimiento H16.S1.M2); las demás siguen como estaban. `A MEDIAS` cuenta como no hecha.

- Fecha: 2026-12-10 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec6-endurecimiento-20261210` (desde `origin/pablo/tren-20261209`; fusionadas las 7 `origin/claude/dec5-*` y `origin/dev`)
- Peldaño de evidencia: backend `TESTED` con integración real (PostgreSQL 16, Testcontainers/base local; Kafka NO: los consumidores se ejercitan llamando al caso de uso). No `VERIFIED` ni `REGRESSION_VERIFIED`: no se corrió de punta a punta con Kafka y servicios levantados (regla 98.8 sin cubrir).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | `garantia.fondo_devuelto` lleva `devoluciones` (participante, usuario, monto, moneda); si `grupos` no dice el titular de alguno, no se devuelve nada (503 `AP-CU29-07`) | `./gradlew :servicios:garantia:integrationTest --tests '*CU29*'` | PASS 24/24 · `evidencia/H1.S1.M1-garantia-integracion.txt` |
| H1.S2.M1 | `nucleo-financiero` acredita la billetera de cada beneficiario y debita la del fondo, una vez por evento y beneficiario | `./gradlew :servicios:nucleo-financiero:integrationTest --tests '*CUConsumoDeDevolucionDelFondoTest' --tests '*CU24FondoDevueltoEventosTest'` + `test --tests '*ConsumidorDeDevolucionDelFondoKafkaTest'` | PASS 3/3 + 3/3 + 3/3 · `evidencia/H1.S2.M1-nucleo.txt` |
| H3.S1.M1 | Veredicto por fila de lo que exige el stack completo | lectura + consulta a `information_schema` | `evidencia/H3-arnes.md` |
| H4.S1.M1 | La pausa del piloto (`PILOTO_MAX_GRUPOS=0`) frena también la activación (CU-69) | `./gradlew :servicios:grupos:integrationTest --tests '*CU69*' --tests '*CU20LimiteDelPilotoTest' --tests '*CU137*'` | PASS 28 suites · `evidencia/H4.S1.M1-pausa-activacion.txt` |
| H5.S1.M1 | Gates a mano y merge de `origin/dev` | ver archivo | PASS · `evidencia/H5-gates.txt` |

## A medias
### H2.S1.M1 — intermitente `invitacion.e2e.ts:71` (kong H6.S1.M10)
- Qué anda: revisión de los fallos de CI posteriores con `gh api`: ninguno es este síntoma (run 48440565610 cae en `playwright install`: `Unable to locate package fonts-unifont…`, entorno del runner).
- Qué no anda: no hay trace nuevo; las cuatro sesiones previas dieron 0/360 en local. Sin causa demostrada no se aplica arreglo especulativo (regla 10, fase 5).
- Qué falta exactamente: un trace de CI con `Page.captureScreenshot`; con él, `--repeat-each=50` con y sin la barrera de dos `requestAnimationFrame`.
- Dónde quedó: sin cambios de código.

### Filas de origen que avanzaron pero NO se cierran
- **mayor H1.S2.M4 (fondo en el mayor, D24).** Anda: devolución del fondo → asiento agregado (ya estaba) + billetera por participante (nuevo). No anda: `garantia` solo escribe `RECARGO_MORA`, `DEVOLUCION_A_PARTICIPANTES` y `AJUSTE_CONTABLE`; los tipos `COBERTURA_APLICADA`, `RECUPERACION_ACREDITADA`, `EJECUCION_AVAL`, `APORTE_PERIODICO`, `CONSTITUCION`, `RENDIMIENTO` y `CASTIGO_INCOBRABLE` no tienen emisor, así que no hay hecho que asentar. Falta: que existan esos emisores. Dónde quedó: esta rama, compila y pasa.
- **endurecimiento H16.S1.M2.** Anda: pausa de altas (antes) y de activación (ahora). No anda: el simulacro integrado con pagos y cuotas en marcha. Falta: stack completo.
- **H3.S1.M4, H12.S1.M2, H12.S1.M4, H14.S1.M1/M4/M5.** Sin cambios de estado; veredicto en `evidencia/H3-arnes.md`: el arnés H14 describe el **respaldo empresarial retirado** (ADR-055 E7; el esquema `garantia` ya no tiene tablas `*respaldo*`), así que hay que re-especificar el escenario (quién cubre ahora: fondo, D23/D24) antes de reescribirlo, y levantar 15 servicios + Kafka (4 vCPU / 15 GB en este contenedor). No se construyó un doble: pintaría verde sobre un escenario que ya no existe (regla 65.4.1).

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H15.S1.M1–M5, H16.S1.M3, H16.S1.M4 | BLOQUEADO (excluidas del encargo) | decisión de Pablo |
| H17.S7.M3 (redespliegue a TEST) | BLOQUEADO | clave SSH del dueño; acción sobre TEST prohibida a esta sesión |
| H1.S3.M5 (kong) | A MEDIAS | Pablo ejecuta la guía de re-clonado y el pedido a GitHub Support (D20) |
| H3.S1.M2 (deep-link) | A MEDIAS | iPhone real (TestFlight) |

## Evidencia
`docs/trabajo/2026-12-10-dec6-endurecimiento/evidencia/`: `H1.S1.M1-garantia-integracion.txt`, `H1.S2.M1-nucleo.txt`, `H3-arnes.md`, `H4.S1.M1-pausa-activacion.txt`, `H5-gates.txt`. Escenario del cuadre (importes sintéticos), salida literal:
```text
FONDO-DEVUELTO | beneficiarios 120.00 + 80.00 | libro A=130.00 B=80.00 | fondo -200.00 | entregado 3 veces -> transacciones DEVOLUCION=2
```
### Regla 91.6 (cambio con dinero)
1. Asientos: el asiento agregado (D `RESERVA_RESPALDO` / H `SALDO_USUARIOS`) es el de `CU24FondoDevueltoEventosTest` (ya existía; sigue PASS). Lo nuevo es el movimiento de billetera: débito al fondo y crédito a cada usuario por el mismo importe (partida doble de billeteras).
2. Idempotencia: mismo evento dos veces → `DUPLICADO`; otro evento del mismo fondo y participantes → `APLICADO` con 0 transacciones (clave `fondo-devuelto:<fondo>:<participante>`).
3. Cuadre: la suma acreditada (120.00 + 80.00) iguala lo debitado al fondo (200.00) y `CU29TitularesTest.correcto` verifica que la suma del evento = total devuelto.
4. Reversa: **no ejercitada** (ver «No cubierto»).
5. Redondeo: el de CU-29 (proporcional por lo aportado, truncado a 2 decimales; el último beneficiario absorbe el residuo para que la suma cierre exacta; prueba `CU29Test.criterio3` y `cuadre`).
### Seguridad (90.6)
1. Amenaza: acreditar a un usuario equivocado, dos veces, o a medias. 2. Control: titular resuelto por `grupos` con identidad de servicio y pacto (`CU29DevolverFondo.usuariosDe`), falla cerrado; clave de idempotencia + `uq_tx_idem`; todo o nada en una transacción (`ConsumoDeDevolucionDelFondo`). 3. Tests: `CU29TitularesTest` (sin titular / grupos caído → nada se escribe), `CUConsumoDeDevolucionDelFondoTest.invalidos` (sin saldo, sin billetera, cero, monedas mezcladas → nada se escribe ni se marca). 4. Resultado: arriba. 5. Residual: la matriz de autorización negativa HTTP no aplica (no hay endpoint nuevo); el log del consumidor solo lleva ids y conteos.

## No cubierto
- Camino real con Kafka y los servicios levantados; prueba de caída del dependido con el contenedor de `grupos` apagado (regla 98.8.4: se simuló con un doble); traza con `correlationId` entre garantía y el mayor.
- Reversa de la devolución en billeteras (CU-14 existe, no se ejercitó con este origen).
- El consumidor va tras `aportaya.contabilidad.consumo-de-asientos.habilitado` (apagada por omisión): por defecto no mueve billeteras.
- `generar_boveda.py` produce un diff de 180 notas (352 vs 356 entidades) que no proviene de este cambio; se descartó. `verificar_boveda.py` pasa.
- Frontends: sin cambios de UI; nada que capturar.

## Desvíos del plan
- Se agregó H4 (pausa de activación), descubierto al leer H16.S1.M2.
- `testBarrido` falló una vez por mi cambio (`CU69IngresoCerradoTest` llegó a 300 líneas) y `verificar_criterios` rechazó los nombres de mis pruebas; ambos corregidos.
- `origen_tipo` de la transacción de billetera es un catálogo cerrado: se usó `AJUSTE` (el mismo origen del asiento), sin tocar el esquema.

## Riesgos residuales y deuda
- La billetera `FONDO_GARANTIA` debe tener saldo (lo que entró por recargos) ≥ lo devuelto; si el fondo contable (`fondo_garantia.saldo_disponible`) y la billetera divergen, el evento se rechaza y reintenta indefinidamente (visible en el log del consumidor). No hay alarma propia.
- CU-29 llama a `grupos` por HTTP dentro de su transacción de lectura/escritura: con timeout y circuito del cliente, pero retiene una conexión de pool mientras espera.
- `gradlew.bat` aparece modificado en el árbol por el fin de línea (`.gitattributes`); no se versionó.

## Decisiones y ambigüedades
| Supuesto tomado (opción recomendada) | A confirmar con |
|---|---|
| A1: sin titular de algún beneficiario, la devolución entera falla cerrada (503 `AP-CU29-07`) y se reintenta | Pablo |
| A2: la billetera se acredita con transacción `DEVOLUCION` por beneficiario, espejo del reembolso (D22) | Pablo / contabilidad |
| A3: `PILOTO_MAX_GRUPOS=0` también frena CU-69 (activación), con el código `AP-CU20-09` y `detalle.accion=INICIAR` | Pablo |
Procesos al cerrar: queda corriendo `dockerd` (lo inicié yo) y el contenedor `aportaya-postgres` (puerto 5433, base descartable); se bajan al final.
