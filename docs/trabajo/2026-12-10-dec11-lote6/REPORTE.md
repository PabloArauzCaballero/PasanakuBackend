> **AVANCE: 6 / 6 — 100,0 %.** (D34 a, b, c · D35 d · H4.S1.M1 · H2.S1.M8; contados contra el alcance de este lote, no contra un plan propio.)

# Reporte — dec11 lote6 (D33–D35 de Pablo, H4.S1.M1, H2.S1.M8)

- Fecha: 2026-12-10 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec11-lote6-20261210`
- Peldaño de evidencia: **TESTED** en backend (Postgres 16 real por Testcontainers, sin servidor vivo, sin Kafka ni banco reales); frontend VERIFIED_FUNCTIONAL + prueba visual (navegador real contra el mock Prism). No se alcanzó VERIFIED de punta a punta: nada se corrió contra TEST vivo.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| D34 (a) | El recargo cobrado va a la billetera `FONDO_GRUPO` de ESE grupo (se abre sola, una por grupo y moneda); si el fondo no alcanzó, a quien esperó (billetera del grupo); nunca a la empresa ni a una cuenta de sistema. `garantia`: asiento D cuenta por cobrar / H `FONDO_DEL_GRUPO`. Devolución del fondo sale de la billetera del grupo | `./gradlew :servicios:nucleo-financiero:integrationTest` | 702/702; `evidencia/a-nucleo-CUConsumoDeRecargoTest.xml` |
| D34 (b) | CHECK en la base `ck_politica_mora_tasa_legal` (porcentual ≤ 3), sin `DIARIO_COMPUESTO` (CHECK estrechado), trigger «recargos de una cuota ≤ la cuota» (R-GRP-22) y la misma cota en la base de parámetros (`TASA_DE_RECARGO` ≤ 3, `TOPE_DEL_RECARGO` ≤ 100); CU-132 la contesta como 422 | `evidencia/b-politica-checks.txt`, `b-parametros-checks.txt`, `CU132Test` | PASS (límite entra, un paso más rechaza) |
| D34 (c) | Una cuota vencida no recibe dos recargos: `aportes` solo carga a cuotas NO cubiertas por el fondo y `garantia` solo a la deuda con el fondo (cuota ya cubierta); `RecargoPorMoraAutomatico` además no tiene caller de producción | `CU21RecargosDiariosTest` (2 corridas = 1 recargo; cuota cubierta = 0) | PASS |
| D35 (d) | `ACH_INTERBANCARIA` (método, CHECK, seed con id estable) con banco simulado en dev/TEST (acreditado, demora/duplicado, rechazado), saga encendible por entorno, guardia: en producción no levanta; `fondearPozo` y `refondearPozo` → 410 (AP-CU22-24/25, entregas 5.1.0); backoffice sin pasos manuales | `CU28AchInterbancariaSimuladaTest`, `GuardiaDelDesembolsoSimuladoTest`, web tests, vitest, E2E | PASS 6/6, 4/4, ver abajo |
| H4.S1.M1 | Árbol 9.x retirado: FONDO→2.1.03, POZO→2.1.02, DESEMBOLSO→1.1.01 (plan real, BOB); `CAJA_EMPRESA` no existe | `CU24SemillasTest` | PASS |
| H2.S1.M8 | Fondeo manual retirado (410) y paso del backoffice eliminado; tabla §5 actualizada | ver D35 | PASS |

### Evidencia 91.6 (D34)
1. **Asiento**: `ASIENTO | recargo pago | DEBE <SALDO_USUARIOS> 25.00 | HABER <FONDO_DE_GARANTIA> 25.00` (salida del test, en el XML); cuadre `debe = haber = 3.33` en `cuadreDelAsiento`.
2. **Idempotencia**: mismo evento dos veces → `DUPLICADO`; mismo pago con otro evento → `YA_APLICADO`, misma transacción, 1 asiento.
3. **Cuadre**: el mayor de la reserva del fondo sube exactamente lo cobrado (`cuadreDelAsiento`); el fondo de otro grupo queda en 0.
4. **Reversa**: `reversaDelRecargo` (CU-14) deja transacción `REVERSO`, original intacta; en `garantia`, `anularPorDescargo` emite el contra-asiento D fondo / H cuenta por cobrar.
5. **Redondeo**: hacia abajo al centavo (`333.33 × 1,25 % = 4.16`); la fracción nunca se crea, no hay residuo que asignar.

## A medias
ninguna

## Pendiente
ninguno

## Evidencia
`evidencia/`: `suites-resumen.txt` (conteos por servicio y tarea, 0 fallos), `deriva-y-esquema.txt` (regenerar el DDL no deja diff; CHECK y trigger presentes en base fresca), `seeds-segunda-corrida.txt` (120 × `INSERT 0 0`), `d35-seed-ach-id.txt`, XML de las pruebas, `capturas/` (6 capturas: móvil/tablet/escritorio × claro/oscuro, miradas; sin desborde, contraste medido por axe, consola sin errores). Gates: `testBarrido` ×5, `verificar_criterios`, `verificar_matriz_negativa`, `verificar_boveda`, `spotlessApply`, catálogos, postman y gateway sin diff.

## No cubierto
- Nada contra un banco real ni contra TEST vivo; `scripts/ciclo_central_recorrido.py` P6 se reescribió y NO se corrió.
- Los E2E del backoffice no corren la saga de punta a punta; sin prueba con Kafka real ni caída del dependido (regla 98.8).
- `CU10SimulacionEscenariosTest.errorDelBanco` falló una vez en la primera corrida y pasó en la segunda sin cambios de ese código: intermitente sin diagnosticar (no es de este lote).
- `despliegue/ensayos/integracion/{recorridos,h14}.py` citan 9.1.x y el respaldo empresarial ya retirado: no se tocaron.

## Desvíos del plan
- Las pruebas del literal 3 % en Java se quitaron: el barrido (`sin-umbral-literal`) prohíbe cifras en el código; la cota vive en la base y se prueba ahí (`CU132Test`, `CU21RecargosDiariosTest`). `FondeoDelPozoWebTest`/`RefondeoWebTest` se reescribieron a 410 (la ruta se retiró a propósito); 10 archivos del backoffice se borraron por la misma razón.

## Riesgos residuales
- Bases ya sembradas conservan filas 9.x y ACH con id aleatorio: en TEST `ENTREGAS_PROVEEDOR_DESEMBOLSO_ID` debe ser el id real (`SELECT id FROM aportes.proveedor_pago WHERE codigo='ACH_INTERBANCARIA'`).
- Encender en TEST es un paso de entorno (el compose es compartido con producción y nace apagado).
- Un `DROP`/`DELETE` de `politica_mora` con `DIARIO_COMPUESTO`: consulta previa en TEST `SELECT count(*) FROM aportes.politica_mora WHERE tipo_recargo='DIARIO_COMPUESTO'` debe dar 0.

## Decisiones y ambigüedades (supuestos a confirmar con Pablo)
- «Fondo no alcanzó» = el fondo no cubrió entera la cuota de origen (`fondoNoAlcanzo`, pacto v3); recargo sin el campo → fondo del grupo. Confirmar con Pablo.
- Mapeo contable 2.1.03/2.1.02/1.1.01: confirmar con Contabilidad (A5); producción sigue negada hasta `CUENTAS_LOGICAS_APTO_PRODUCCION=true`.
- Escenarios del banco simulado por importe (666.66 / 111.11 / 222.22): convenio de pruebas, no del banco.
- Abiertos de Pablo (D34/D35): multa fija 2 % a pocos días (¿mensual o prorrateada?) y reparto de rol AportaYa–entidad (art. 371.b), con el asesor jurídico.
