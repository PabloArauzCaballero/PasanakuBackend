> **AVANCE: 3 / 3 — 100 %.**

# Reporte — Que un aviso de aporte no quede trabado

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e6-observabilidad-proveedores-20261225-h12`
- Peldaño: `REGRESSION_VERIFIED` para `notificaciones`.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Si el «no aplicado» llega antes que el cobro, no se prepara ningún aviso | `CU80AvisoDeAporteNoAplicadoTest` | PASS; antes del arreglo, FAIL |
| H1.S1.M2 | A la vez, el segundo espera al primero, en los dos órdenes | la misma prueba, con cruce determinista | PASS; antes, FAIL |
| H1.S1.M3 | Suite con cobertura y guardias | [salida](./evidencia/pruebas.txt) | PASS |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
[pruebas.txt](./evidencia/pruebas.txt), con la corrida anterior al arreglo.
- Artifact de capturas: ninguno, sin cambio visual.

**Seguridad (90.6):** no cambia quién ve qué; la marca guarda solo el identificador del pago. **Dinero (91.6):** no mueve ni calcula importes.

## No cubierto
- Con Kafka real: se probó desde el caso de uso, con PostgreSQL real y el rol del servicio.

## Desvíos del plan
- Las pruebas van en una clase propia y no en `CU80AvisosDelCicloTest`, que hubiera quedado larga.

## Riesgos residuales
- Los avisos que ya hubieran quedado en `CREADA` siguen ahí. No salen ni los ve nadie.
- #999 (E8) cambia `AvisosDelCiclo` en otra parte: hay que integrarlo cuando entre a `dev`.

## Decisiones y ambigüedades
- La persona no recibe un aviso de que su aporte no se pudo aplicar: hoy no existe ese texto. No se inventó.
