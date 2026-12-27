> **AVANCE: 6 / 6 — 100 %.**

# Reporte — Ver el saldo tarda lo mismo con un grupo que con treinta

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e1-dinero-servidor-20261225-h52`
- Peldaño de evidencia: `REGRESSION_VERIFIED` en estos servicios. En TEST, sin verificar.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Los mismos importes que sumar grupo por grupo; dos monedas no se suman | `*CU21MisCompromisos*` | PASS |
| H1.S1.M2 | Lo de otra persona no se suma; sin permiso 403, sin token 401 | `*CU21MisCompromisos*`, `*MisCompromisosWeb*` | PASS |
| H1.S1.M3 | Si no contestan: 503 y nunca cero; el saldo omite el comprometido; la billetera no se cierra | `*ParticipacionesDeLaSesion*`, `*HechosPorHttpPorUsuario*`, `*CU16CierreConDeuda*` | PASS |
| H1.S1.M4 | Con servicios reales, los mismos importes, y de 33 llamadas a 2 | ensayo con los tres servicios | PASS: [antes](evidencia/antes.txt), [después](evidencia/despues.txt), [mismos números](evidencia/mismos-numeros.txt) |
| H1.S1.M5 | Regresión, `lint`, `test:front` | `aportes`, `nucleo-financiero`, `auditoria`, `testBarrido` | PASS: 2.504 pruebas, 0 fallas; `lint` sale en 0; `test:front`, 3.373 pruebas, 0 fallas |
| H1.S1.M6 | Unido a E17 y a #1180, compila y pasa | unión de prueba | PASS: 1.181 pruebas, 0 fallas |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
```text
BUILD SUCCESSFUL in 15m 15s
aportes            test 134 · webTest 157 · integrationTest 423 · contractTest 6 · testBarrido 4
nucleo-financiero  test 174 · webTest 197 · integrationTest 1068 · contractTest 19 · testBarrido 4
auditoria          test 93 · webTest 101 · integrationTest 122 · testBarrido 2
total 2504, 0 fallas, 0 omitidas

union de prueba con E17 (645cae8d0) y #1180 (415858666):
aportes            test 142 · webTest 159 · integrationTest 436 · testBarrido 4
nucleo-financiero  test 182 · webTest 197 · integrationTest 57 (las del saldo, el cierre y los pactos) · testBarrido 4
```
| Pantalla de saldo, 115 ms por llamada | Antes | Después |
|---|---|---|
| 16 grupos | 5,05 s | 0,34 s |
| 32 grupos | 9,80 s | 0,35 s |

Regla 91.6: este cambio solo lee; no genera asientos ni redondea. En el mismo ensayo se pagó una cuota con saldo, dos veces la misma: un solo pago, y el libro con 200,00 al debe y 200,00 al haber.

- Artifact de capturas: ninguno, sin cambio visual.

## No cubierto
- TEST. La demora se imitó; no hubo PgBouncer ni Kong.
- Los dos paquetes de Flutter de `test:front`: no hay Flutter en este entorno.

## Desvíos del plan
- `lint` y `test:front` corrieron antes de los dos últimos commits, que solo tocan pruebas de `nucleo-financiero`.

## Riesgos residuales
- Si `nucleo-financiero` sube antes que `aportes`, el comprometido se omite y las billeteras no se cierran hasta que suba `aportes`.

## Decisiones y ambigüedades
ninguna
