> **AVANCE: 9 / 9 — 100 % de las microtareas. El hito sigue A MEDIAS: la suite completa dio tres rojos ajenos a este trabajo, y falta verla en verde en la unión final.**

# Reporte — Todo movimiento de billetera con su asiento

- Fecha: 2026-12-26 · Plan: [PLAN.md](./PLAN.md) · Rama(s): `claude/e15-contabilidad-extracto-20261225-h25`, sobre `88e35be31`
- Peldaño de evidencia alcanzado: `TESTED`

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | La transferencia entre personas nace con un asiento enlazado; ocho envíos a la vez con la misma clave dejan uno | `integrationTest --tests '*CU12AsientoDeTransferenciaTest'` | PASS |
| H1.S1.M2 | La compra sin negocio detrás nace con su asiento y el consumidor no agrega otro | `--tests '*CU13PagoAlAliadoTest' --tests '*CU148*'` | PASS |
| H1.S1.M3 | Sin la cuenta de lo invertido no se invierte (`AP-CU24-02`); el rescate se paga y el control lo informa | `--tests '*CU12Rescate*'` | PASS |
| H1.S1.M4 | Un tipo o un escritor del libro sin clasificar rompe una prueba | `test --tests '*TodoMovimientoConAsientoTest'` | PASS |
| H1.S2.M1 | El control da ASENTADA a la transferencia, y sigue marcando una recarga o un retiro que entran y salen de la misma cuenta | `--tests '*CU192*'` | PASS |
| H1.S2.M2 | El script agrega lo de antes una sola vez, todo o nada | `--tests '*CU24ControlPrevioDelLibroTest'` | PASS |
| H1.S2.M3 | El banco propio no se cruza con ninguna cuenta que explica la custodia | `--tests '*CU24MasasSeparadasTest'` · `test --tests '*CustodiaClasificadaTest'` | PASS |
| H1.S2.M4 | Un filtro que no existe responde 400 | `--tests '*CU192UnaSolaCuentaTest'` | PASS |
| H1.S3.M1 | Gastar una retención usa una sola hora. Sin el arreglo fallan tres pruebas; con él, ninguna | `--tests '*CU51HoraDeLaRetencionTest' --tests '*CU11RetiroDePunta*'` | PASS |

## A medias
### H1 — Ningún movimiento queda sin asiento sin que se note
- Qué anda: las nueve microtareas, cada una con sus pruebas.
- Qué no anda: nada conocido de este trabajo.
- Qué falta exactamente: el conforme de la revisión de dinero (R1) y la suite completa en verde en la unión final.
- Dónde quedó: `ed885bb6c` en `-h25`, integrada en la última unión. El texto del cierre que no cuadra va aparte, en `-h26` (`672427062`), sin revisar.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| Asiento de inversión y rescate | BLOQUEADO (`DECISION_REQUIRED`) | Contabilidad define la cuenta de lo invertido (ADR-094) |

## Evidencia
- **Suites completas sobre `ed885bb6c`** (unitarias, contrato, web, integración y barrido):

```text
nucleo-financiero 1889 fallas 2 salteadas 0
inversiones        268 fallas 0 salteadas 0
cumplimiento       713 fallas 0 salteadas 0
auditoria          484 fallas 2 salteadas 0   (una prueba que corre en dos tareas)
aportes            807 fallas 0 salteadas 0
```

  Los rojos, según la coordinación ya resueltos en la última unión (no lo corrí ahí): `CU13CU15CU16RolRealTest.cierrePropio`,
  `CU24LibroDeAsientosTest.soloOperadores` y `ArranqueYRecorridoDelContratoTest` de auditoría (un período mal escrito daba 500).
- **Revisión de otras sesiones:** R7 conforme (núcleo 1.903 e inversiones 274, 0 fallas, unida a la 286); E11 conforme sobre el
  control; T2 la pasó con servicios reales. D1 ensayó el script desde el esquema de `test`: 5 agregados, segunda corrida 0.
- [Ensayo del script](./evidencia/ensayo-del-script.txt).
- **Asiento (91.6.1):** transferencia de Bs 120,50 → debe 2.1.01 120,50 · haber 2.1.01 120,50. Suma 120,50 y 120,50.
- **Idempotencia (91.6.2):** repetir la clave devuelve la misma transacción y no agrega asiento.
- **Cuadre (91.6.3):** el control compara cada movimiento con su asiento, y la verificación 12 (saldo contra mayor) da cero filas.
- **Reversa (91.6.4):** el reverso escribe un contra-asiento `REVERSADO`, también para una vieja a la que se le agregó el suyo.
- **Redondeo (91.6.5):** no hay divisiones; en la compra, lo del aliado es precio menos comisión, exacto.
- Artifact de capturas: ninguno, sin cambio visual.

## No cubierto
- La versión anterior del servicio corriendo contra la base nueva: por la regla, rechazaría las transferencias. No se ejecutó.
- La app y el backoffice, cuyas fuentes no se tocaron.

## Desvíos del plan
El plan se escribió con el código ya empezado. Primero se rechazaban los rescates; se volvió atrás porque contradecía una decisión registrada del usuario.

## Riesgos residuales
- Mientras falte esa cuenta, cada rescate deja el mayor y la billetera diciendo cosas distintas. El control lo muestra.
- El script toma las cuentas del plan mientras corre: en producción va en un horario sin movimiento.

## Decisiones y ambigüedades
- Las cuentas 2.1.01 y 2.1.02 son provisorias hasta que Contabilidad las confirme.
- Si los rescates siguen sin asiento hasta que exista la cuenta, o se frenan: lo confirma el usuario.
