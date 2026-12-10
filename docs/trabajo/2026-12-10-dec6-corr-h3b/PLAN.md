# Plan — H3.S3 (modelo A «Tu garantía vuelve»), filas abiertas: M1, M2, M3, M4, M6, M7

- Fecha: 2026-12-10 · Repos afectados: PasanakuBackend (`servicios/garantia`) · Predecesor: `docs/trabajo/2026-11-21-plan-correcciones/PLAN.md` (H3.S3)
- Rama: `claude/dec6-corr-h3b-20261210` (desde `origin/pablo/tren-20261209`, con las ramas `dec5-*` fusionadas).
- Resultado observable: el servicio `garantia` cubre solo, al vencer la gracia, la cuota impaga con el fondo del grupo (una vez por obligación, con saldo verificado bajo bloqueo), deja al moroso debiéndole al fondo, calcula el recargo a favor del perjudicado, devuelve el fondo restando el incobrable y alerta la solvencia, con los asientos que el mayor registra.
- Kill-test: dos coberturas simultáneas de la misma obligación dejan dos movimientos de fondo, o un fondo con saldo negativo.
- Fuera de alcance (OUT): H3.S3.M8 (opinión de Cumplimiento: externa), M5 (HECHO), cualquier otro hito, el adaptador HTTP real contra `nucleo-financiero` (contrato ajeno: se cierra contra DOBLE, regla 65), valores de los parámetros financieros (D32: provisionales de Pablo, sin fuente → sintéticos de prueba).

## Decisiones tomadas sin confirmación (a confirmar con Pablo)
| # | Supuesto | Base | A quién |
|---|---|---|---|
| S1 | El plan de cuentas lógico del modelo A usa `CAJA_CUSTODIA_POR_LIQUIDAR`, `FONDO_DEL_GRUPO`, `POZO_DEL_GRUPO`, `CUENTA_POR_COBRAR_AL_MORODOSO` (1.2.02 en el plan), nombres lógicos que el mayor mapea (igual que las cuentas lógicas existentes). Son los de la tabla de diseño de H3.S3 | tabla de H3.S3 + `01-plan-de-cuentas.sql` (2.1.03, 1.2.02) | contador / Pablo |
| S2 | Sin saldo suficiente en el fondo NO se cubre parcialmente: la cobertura queda `RECHAZADA` con motivo `FONDO_SIN_SALDO` y la entrega espera | CA de H3.S3.M2 («sin saldo, no se cubre») | Pablo |
| S3 | El recargo = `tasa × monto vencido`, topado por `tope-del-recargo` (unidad MONTO), redondeo hacia abajo a centavo; se acredita al perjudicado (el pozo del grupo, que cobra la entrega) y nunca a cuentas de la empresa | `ParametrosDelModeloA`; D32 provisional | Pablo / Cumplimiento |
| S4 | La métrica de solvencia se consulta con un trabajo diario y la alerta se publica como evento de outbox `garantia.fondo_en_alerta` (no solo log) | CA de M7 | Pablo |
| S5 | El incobrable al cierre se reparte en partes iguales entre quienes aportaron (tabla de diseño: «reparto en partes iguales»), con el residuo de M5 | tabla de H3.S3 + `ResiduoDeRedondeo` | Pablo |

## H3.S3 — filas abiertas
**CA:** ver cada microtarea. **DoD:** pruebas dirigidas verdes con salida pegada en `evidencia/`, gates a mano.
**Estado:** HECHO (salvo M8, externa)

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H3.S3.M1 | Aporte al fondo con la cuota: porcentaje por nivel (registro), asiento D caja custodia / H fondo del grupo, saldo leído del mayor | Ningún asiento toca cuentas de la empresa; nivel sin porcentaje se rechaza | `./gradlew :servicios:garantia:test --tests '*AporteAlFondoDelModeloATest'` | HECHO (3/3, `evidencia/h3s3m1-aporte-junit.xml`) |
| H3.S3.M2 | Cobertura automática idempotente por obligación, con saldo verificado bajo bloqueo | Dos simultáneas = un efecto; sin saldo = RECHAZADA con motivo | `./gradlew :servicios:garantia:integrationTest --tests '*CUCoberturaAutomaticaTest'` | HECHO (6/6, `evidencia/h3s3m2-cobertura-junit.xml`) |
| H3.S3.M3 | Subrogación: deuda con el fondo; el pago se imputa primero a ella | La deuda existe y se ve; el pago la reduce antes que la cuota | `... --tests '*CUCoberturaAutomaticaTest'` | HECHO (misma corrida, test `subrogacion`) |
| H3.S3.M4 | Recargo por mora automático, anulable con contra-asiento, a favor del perjudicado | Nunca llega a cuentas de la empresa; reversa genera contra-asiento | `... --tests '*RecargoPorMoraTest'` y `*CURecargoPorMoraTest` | HECHO (3/3 + 3/3, `evidencia/h3s3m4-*`) |
| H3.S3.M6 | Cierre del ciclo: devolución = aporte − parte del incobrable, desde el mayor; el fondo queda en cero | Suma devuelta + incobrable = saldo; sobrante cero | `... --tests '*CierreDelCicloTest'` y `*CUCierreDelCicloTest` | HECHO (4/4 + 3/3, `evidencia/h3s3m6-*`) |
| H3.S3.M7 | Métrica de solvencia periódica con alerta publicada | Saldo bajo el umbral publica `fondo_en_alerta` una vez por evaluación | `... --tests '*CUSolvenciaPeriodicaTest'` | HECHO (3/3, `evidencia/h3s3m7-solvencia-periodica-junit.xml`) |
| H3.S3.M8 | Opinión de Cumplimiento sobre el fondo segregado (captación) y la cobertura con subrogación sin expediente | — | — | BLOQUEADO — DECISION_REQUIRED (decisión de negocio y regulatoria: la opinión escrita la emite Cumplimiento, no se puede simular ni inferir; regla 97.5.4). Dueño: Cumplimiento / Pablo. Las filas M1–M7 se cerraron sin depender de ella (parámetros sintéticos declarados). |

## Riesgos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Adaptador real del mayor no existe | Cierre contra doble | Doble en tres niveles, declarado (regla 65) |
