# Reporte — Repetir una cuota ya pagada no depende de grupos, y a tarifas se le pregunta sin candado (condición 182)

> **AVANCE: 4 / 4 — 100 %.**

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e11-libro-asientos-20261225-h19`, sobre #1169 (8c647da7f)
- Peldaño de evidencia alcanzado: `TESTED`, con PostgreSQL real, el rol `svc_aportes` y `tarifas` real. Es para PRODUCCIÓN.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Quien repite su pago recibe el mismo, con grupos y núcleo caídos | `CU21RepetirSinOtrosServiciosTest` | PASS |
| H1.S1.M2 | La clave de otra persona no contesta nada nuevo: decide grupos, y sin grupos se niega | la misma | PASS |
| H1.S1.M3 | La comisión se cotiza sin transacción ni candado; seis toques a la vez, una orden y una cotización | `CU21ComisionEnLaOrden*`, `CU21ContraTarifasRealTest` | PASS |
| H2.S1.M1 | Suite completa de `aportes`: 720 pruebas, 0 fallos | [pruebas.txt](./evidencia/pruebas.txt) | PASS |

## A medias
Ninguna.

## Pendiente
Ninguna.

## Evidencia de dinero (regla 91.6)
1. **Asientos**: no cambia ninguno; el pago con saldo sigue pidiendo el débito a núcleo igual que antes.
2. **Idempotencia**: la misma clave, en proceso y después de cobrada, devuelve el mismo pago con 200 y queda un solo pago.
3. **Cuadre** y 4. **reversa**: sin cambios.
5. **Redondeo**: sin cambios.

## Seguridad (regla 90.6)
- Amenaza: ver el pago de otra persona adivinando su clave ahora que se contesta antes de preguntarle a grupos.
- Control: solo se contesta si `pago.registrado_por` es quien pregunta (`PagoRepositorio.loRegistro`).
- Prueba: `claveDeOtraPersona`. Riesgo residual: ninguno conocido.

## Evidencia
- [pruebas.txt](./evidencia/pruebas.txt), con los cuatro controles rotos a propósito y en rojo.
- Capturas: ninguna, sin cambio visual.

## No cubierto
- Todos los servicios levantados juntos.
- `CU21EmitirOrdenDeCobro` no tiene todavía quien lo llame en producción: se probó desde las pruebas. Quien lo use no puede llamarlo dentro
  de una transacción, o volvería el problema; el doble de tarifas lo detecta en las pruebas.

## Desvíos del plan
- La repetición tampoco le pregunta el saldo a núcleo. Ya no lo hacía; queda probado.

## Riesgos residuales
- Si tarifas tarda más de unos tres segundos con otro toque en curso, el segundo recibe «intentalo de nuevo». Repetir devuelve la orden.
- Los pagos automáticos no guardan persona: repetir con esa clave sigue pasando por grupos. La app no usa esas claves.

## Decisiones y ambigüedades
Ninguna.
