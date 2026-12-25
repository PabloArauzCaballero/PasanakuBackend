> **AVANCE: 3 / 3 — 100 %.**

# Reporte — Alarmas del almacén de archivos y del control del ERP contra el libro

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e6-observabilidad-proveedores-20261225-h20` (encima de #1094)
- Peldaño alcanzado: `TESTED`, con las consultas reales sobre series inventadas. Las medidas las publican E10 y E14, y todavía no están en `dev`.

## Completado
| ID | Qué se logró | Verificación | Resultado |
|---|---|---|---|
| H1.S1.M1 | ALR-30: más de 5 fallas del almacén en 5 minutos, sumando todos los servicios | [ensayo.txt](./evidencia/ensayo.txt) | PASS |
| H1.S1.M2 | ALR-31: documentos de la empresa sin asiento. ALR-32: el control falló o lleva 26 horas sin una corrida buena | [ensayo.txt](./evidencia/ensayo.txt) | PASS |
| H1.S1.M3 | Tres procedimientos y los contratos de alarmas | `comun-pruebas`: 128 casos, 0 fallas | PASS |

Corrección tras la revisión de R3: ALR-31 cuenta lo que encontró la última corrida. Antes restaba 25 horas y, durante una hora por día, juntaba dos
corridas y avisaba casos nuevos que no había. El ensayo ahora comprueba la cantidad.

## A medias
Ninguna.

## Pendiente
| Qué | Qué lo destraba |
|---|---|
| Alarma de plata sin aplicar con más de 24 horas (cuotas y recargas) | Que entren #1079 y #1107, que crean esas tablas |
| Lista de compras trabadas en «Errores y pendientes» | El -h2 de E3 |

## Evidencia
[ensayo.txt](./evidencia/ensayo.txt): 11 casos nuevos. Incluyen que un contador ausente no suene, que un reinicio no la dispare y que no haya un hueco entre dos corridas diarias.

## No cubierto
- Las medidas reales, de punta a punta: falta verlas llegar a Prometheus. En particular `identidad`, que las manda por el Collector.

## Desvíos del plan
Ninguno.

## Riesgos residuales
- **Todavía nadie emite `aportaya_almacen_fallas_total`** en ninguna rama publicada (revisado el 2026-12-25): hasta que lo haga E10, ALR-30 no puede sonar.
- ALR-31 va a sonar todos los días por pagos y cobros hasta que Contabilidad defina la cuenta del banco de la empresa. Es cierto y está dicho en el procedimiento.
- Si el nombre de una medida cambia, la alarma calla. Se comprueba al unir.

## Decisiones y ambigüedades
| Tema | Supuesto | Quién confirma |
|---|---|---|
| Números ALR-30 a 32 | Los siguientes libres | F1 |
| 5 fallas en 5 minutos | Provisorio | Operaciones |
| ALR-32 es alta, no crítica | Un control detenido no mueve plata | Orquestadora |
