# Plan — Fondo de garantia separado (modelo A), programado y APAGADO

- Fecha: 2026-12-30 · Rama: `claude/f1-decima-fondo-separado-20261230` · Predecesor: `2026-12-27-cierre-tableros` (H2.S2, H2.S3, H1.S1.M19)
- Resultado observable: con `MODELO_A_HABILITADO` encendido en pruebas, el fondo de un grupo se crea, cubre, recupera y se cierra cuadrado; apagado, nada cambia.
- Kill-test: con el interruptor apagado aparece un asiento, evento o bean nuevo; o el fondo de un grupo paga algo de otro.

## Alcance
- IN: filas H2.S2 y H2.S3 del plan de tableros y H1.S1.M19. Decision del dueño del 30/12: programar el modelo A apagado (levanta T11-2 solo para programar).
- OUT: encenderlo; DevolverElFondoDelGrupoPerfecto, CierreDelCicloDelFondo, FirmasDelReparto, EntregaDeLoRecuperado, RecargoDeLasVencidas (los edita otra sesion); erp, tarifas, publicidad.
- Ambigüedades: ver REPORTE (recargo duplicado; como paga el moroso; aporte al fondo en el cobro).

## H1 — Modelo A programado y apagado
**CA:** apagado = igual que hoy; encendido en pruebas = asientos cuadrados, idempotente, con carrera y contra-asiento.
**DoD:** pruebas dirigidas en verde con PostgreSQL real; verificadores en verde.

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M19 | Cubrir solo expedientes abiertos, con su candado | anular y cubrir a la vez: paga solo abiertos | `CUCoberturaYAnulacionTest` | HECHO |
| H1.S2.M1 | Reparto de lo incobrable segun ADR-056 A5 | el moroso compensa primero; el resto solo entre cumplidores; residuo asignado | `RepartoDelCierreA5Test` | HECHO |
| H1.S2.M2 | El cierre cuadra despues de una cobertura | libro neto = billetera = devuelto | `CUCierreDelModeloATest` | HECHO |
| H1.S2.M3 | `deuda_abonada` mueve la billetera del fondo en la misma transaccion del asiento | dos veces = un movimiento | `CU24RecuperacionEnBilleteraTest` | HECHO |
| H1.S2.M4 | Un grupo no pasa por CU-29 y por el cierre | en ambos ordenes y a la vez, una sola devolucion | `CUCierreDelModeloATest` | HECHO |
| H1.S3.M1 | Adaptador de `SaldoDelFondoEnElMayor` y su lectura en nucleo | correcto, limite, invalido | `SaldoDelFondoPorHttpTest`, `CU24RecuperacionEnBilleteraTest` | HECHO |
| H1.S3.M2 | Adaptador de `CriterioDeResiduo` | provisorio: orden por identificador, el mismo de `SobranteDeRecargos` | `CriterioDeResiduoPorIdentificadorTest` | HECHO |
| H1.S3.M3 | Crear el fondo de cada grupo al iniciar | repetido no crea dos; sin cuenta configurada no arranca | `CUFondoDelGrupoTest` | HECHO |
| H1.S3.M4 | Llamar a `AporteAlFondoDelModeloA` | se pide, se crea el concepto aparte, entra a la billetera del fondo y se anota; el nivel de puntualidad es un DOBLE | `CUReintegroAlFondoTest.pedir/aporteYReversa`, `CU21CoberturaDelFondoTest.aporteAlFondo` | HECHO |
| H1.S3.M5 | Llamar a `CoberturaAutomatica` | cubre la vencida una vez | `CUCoberturaDeLasVencidasTest` | HECHO |
| H1.S3.M6 | Llamar a `RecargoPorMoraAutomatico` | provisorio: se cobra solo el recargo de `aportes`; no se llama la regla de garantia | decision del dueño pendiente | DESCARTADO |
| H1.S3.M7 | La reposicion del moroso se cobra en `aportes` y abona la deuda de ESA cuota | la paga una vez, aun con el periodo cerrado | `CU21CoberturaDelFondoTest`, `CUReintegroAlFondoTest` | HECHO |
| H1.S3.M8 | Llamar a `SolvenciaPeriodicaDeLosFondos` | tarea con candado | `ModeloACompletoContratoTest` | HECHO |
| H1.S3.M9 | Cerrar el fondo al terminar el ciclo | `grupos.ciclo_cerrado` cierra una vez | `CUCierreDelModeloATest` | HECHO |
| H1.S3.M10 | Que la devolucion llegue a cada persona | billetera de cada uno, por `fondo_devuelto` | `CUCierreDelModeloATest` | HECHO |
| H1.S3.M11 | Oyente de `garantia.cobertura_sin_saldo` | aviso al grupo sin datos del moroso y Tesoreria por ALR-86 (grupos es un doble) | `CU80AvisoDelFondoDelGrupoTest` y contractTest | HECHO |
| H1.S3.M12 | Oyente de `garantia.fondo_en_alerta` | igual que M11 | idem | HECHO |
| H1.S4.M1 | Apagado = igual que hoy | ningun bean del modelo A con el interruptor apagado; mismos asientos | `ModeloAApagadoTest` | HECHO |
| H1.S4.M2 | Reversa con contra-asiento de cada movimiento del modelo A | provisorio: solo se revierte por la reversa del pago, con contra-movimiento | `CUReintegroAlFondoTest.reversa/aporteYReversa`, `CURecargoPorMoraTest` | HECHO |
| H1.S3.M13 | `aportes` consume `cobertura_aplicada` | la cuota cubierta no se paga otra vez; repetido y carrera | `CU21CoberturaDelFondoTest` 6/6 | HECHO |
| H1.S3.M14 | El cierre frenado por recargos se reintenta y tiene alarma | se anota una vez, se reintenta cada hora, lo muestra ALR-86 | `CUCierreDelModeloATest.frenadoYReintentado` | HECHO |
| H1.S5.M1 | Apagado, el cobro cambia de billetera solo con el interruptor (arreglo de la revision) | Apagado, el cobro cambia de billetera solo con el interruptor | `DestinoDelCobroTest` | HECHO |
| H1.S5.M2 | La prueba del guardia mira la anotacion real (arreglo de la revision) | La prueba del guardia mira la anotacion real | `ModeloACompletoContratoTest` | HECHO |
| H1.S5.M3 | El guardia nombra `FirmasDelReparto` (arreglo de la revision) | El guardia nombra `FirmasDelReparto` | `ModeloACompletoContratoTest` | HECHO |
| H1.S5.M4 | Excedente o pago sin deuda: partida a aclarar y aviso (arreglo de la revision) | Excedente o pago sin deuda: partida a aclarar y aviso | `CUReintegroAlFondoTest` | HECHO |
| H1.S5.M5 | Aporte tras el cierre: avisa (arreglo de la revision) | Aporte tras el cierre: avisa | `CUReintegroAlFondoTest` | HECHO |
| H1.S5.M6 | Fondo vacio cierra en cero (arreglo de la revision) | Fondo vacio cierra en cero | `CUCierreEnCeroTest` | HECHO |

## Riesgos
| Riesgo | Mitigacion |
|---|---|
| Encender a medias | `GuardiaDelModeloA` sigue y nombra lo que falta |
