> **AVANCE: 4 / 4 — 100 %.**

# Reporte — Que el modelo A no se pueda encender incompleto

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e6-observabilidad-proveedores-20261225-h11`
- Peldaño: `REGRESSION_VERIFIED` para `garantia`.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Con `MODELO_A_HABILITADO=true`, `garantia` no arranca en ningún perfil y el mensaje nombra todo lo que falta | `GuardiaDelModeloATest` | PASS |
| H1.S1.M2 | La lista se compara con el código: falla si algo ya existe o si aparece otro pedido sin oyente | `ModeloACompletoContratoTest`, y con un oyente inventado falla | PASS |
| H1.S1.M3 | Un documento con todo lo que falta: decisiones, código y pruebas | `docs/operacion/modelo-a-como-encender.md` | PASS |
| H1.S1.M4 | Suite y guardias | [salida](./evidencia/pruebas.txt) | PASS |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
[pruebas.txt](./evidencia/pruebas.txt)
- Artifact de capturas: ninguno, sin cambio visual.

### Seguridad (90.6) y dinero (91.6)
- Amenaza: encender el fondo y que lo calculado para cada persona no llegue a nadie. Control: `GuardiaDelModeloA`. Riesgo residual: ninguno mientras exista; al borrarla rige la
  sección 4 del documento.
- No cambia ningún importe, asiento, clave de idempotencia ni redondeo: con el modelo apagado, `garantia` hace lo mismo que antes.

## No cubierto
- La imagen real de `garantia` con el modelo encendido: se probó el contexto de Spring.

## Desvíos del plan
ninguno

## Riesgos residuales
- El reparto de lo incobrable no cumple lo decidido (ADR-056 A5). No se corrigió: el modelo espera a Cumplimiento. Está en la sección 3 del documento.
- El cierre no cuadra después de una cobertura y `deuda_abonada` no mueve la billetera del fondo (los dos, hallazgos de R1). También en la sección 3, sin corregir.

## Decisiones y ambigüedades
- Se niega también en desarrollo y en TEST. Quien construya una pieza la prueba con sus propias pruebas y, al terminar la última, borra la guarda.
- Las decisiones de Pablo, Cumplimiento y Contabilidad están en la sección 1 del documento.
