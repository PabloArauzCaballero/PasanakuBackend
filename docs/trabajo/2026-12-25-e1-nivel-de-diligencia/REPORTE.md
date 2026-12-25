> **AVANCE: 9 / 9 — 100 %.**

# Reporte — Aprobar más límite cambia el límite

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e1-dinero-servidor-20261225-h19` (sale de `dev` 971a29d0a)
- Peldaño: `VERIFIED` en el recorrido de A1 con los servicios reales, sobre `4da3df460`. El ajuste de la puesta al día (H1.S1.M9) es posterior: `TESTED`.
- No mueve dinero ni escribe asientos: cambia qué importe se acepta (regla 91.6: puntos 1 y 4 no aplican).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Reproducido: con SIMPLIFICADA la recarga de 400 da 422 (tope 100), y nadie escuchaba la aprobación | recorrido de A1 en `ae0f18540`; `*NivelDeLaBilletera*` | PASS |
| H1.S1.M2 | El evento lleva `elevadaEn`; pacto con sus dos mitades | `*DiligenciaElevadaPactoContrato*` | PASS |
| H1.S1.M3 | La billetera toma el nivel aprobado: una vez por aviso y en el orden en que se decidió; queda en la bitácora | `*NivelDeLaBilletera*` | PASS |
| H1.S1.M4 | Lo usado en el mes sigue contando al cambiar de nivel | `*NivelDeLaBilletera*` | PASS |
| H1.S1.M5 | Con Kafka real y el proceso entero: aviso repetido y otro anterior, un solo cambio, y se recarga por encima del tope viejo | `*CU02DiligenciasElevadasKafka*` | PASS |
| H1.S1.M6 | Puesta al día de lo ya aprobado, contada | `*DiligenciaElevadaPactoContrato*` (cumplimiento) | PASS |
| H1.S1.M7 | Regresión: nucleo 1.285, cumplimiento 611, auditoria 313, 0 fallas | cinco corredores | PASS |
| H1.S1.M8 | Recorrido de A1 por HTTP con los servicios reales (`4da3df460`): 1.500 rechazado en SIMPLIFICADA, aprobado ESTANDAR, el mismo 1.500 aceptado; consumo 2.000 en 2; una sola fila de bitácora; la puesta al día al arrancar publicó 11 y no cambió nada | informe de A1 | PASS |
| H1.S1.M9 | La puesta al día deja afuera a quien tiene un caso abierto, otra diligencia sin aprobar o se declaró PEP después. Las cuenta y hay una consulta para Cumplimiento | `*DiligenciaElevadaPactoContrato*` (cumplimiento) | PASS, [evidencia](./evidencia/ajuste-puesta-al-dia.txt) |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
[evidencia/pruebas.txt](./evidencia/pruebas.txt). Sin cambio visual: no hay capturas.

- **Idempotencia:** el mismo aviso dos veces → `CAMBIADO`, `DUPLICADO`, un solo rastro. Otro aviso con la misma fecha → `SIN_CAMBIO`.
- **Cuadre de lo consumido** (topes sintéticos por mes: 300, 1.000 y 600): 300 usados en SIMPLIFICADA siguen siendo 300 en ESTANDAR; con 500 más quedan 200 y una recarga de 201 se rechaza; de vuelta en SIMPLIFICADA figura 800, no 1.100.
- **Esquema:** `cuenta_billetera.nivel_desde`, opcional y declarada para bases existentes. Aplicado dos veces, rc=0.

## No cubierto
- El ajuste de H1.S1.M9 con los dos servicios reales.
- El servidor de TEST.

## Desvíos del plan
- `commons-codec` se agregó solo a las pruebas de `nucleo-financiero`: sin él no arranca el Kafka de prueba. Es lo mismo que ya hace `notificaciones`.

## Riesgos residuales y deuda
- Si el aviso llega antes que la billetera, se reintenta; agotados los reintentos queda en la cola muerta. Se recupera reprocesándola o con la puesta al día.
- **R6, P2:** si el nivel al que se pasa no tiene cargado el tope equivalente, lo consumido no tiene adónde ir y, al pasar después a un tercero, arranca en cero. Con la semilla actual no pasa.
- **R6, P2:** una recarga pedida con un tope y pagada después de que el nivel bajó se rechaza al acreditar. Lo toma E6 (condición 123).
- Una billetera abierta después de la aprobación (otra moneda) nace SIMPLIFICADA. Hoy se abre una sola por persona.
- Si los topes de un nivel cambian a mitad de mes, lo consumido vuelve a cero dentro de ese nivel. Ya pasaba antes (E18, condición 92).
- El vencimiento de la diligencia no llega a la billetera (condición 107, E17).
- El evento lleva `nivelRiesgo`, que nadie lee; E18 propone quitarlo.

## Decisiones y ambigüedades
- El nivel sale solo de la diligencia aprobada, nunca de la verificación de identidad (CU-01, CU-02).
- Se ordena por la fecha de la decisión, no por cuál nivel es «mayor»: REFORZADA rige con sus propios topes, aunque sean menores.
- Lo consumido se arrastra. CU-02 no lo dice; sin eso, un cambio de nivel sumaría los topes de los dos.
- Ambigüedades: ninguna.
