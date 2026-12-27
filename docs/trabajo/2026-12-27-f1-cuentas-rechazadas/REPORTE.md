> **AVANCE: 4 / 4 — 100 %.** Falta la revisión de otra persona.

# Reporte — La cuenta de cobro rechazada se corrige, y el operador decide la cuenta que miró

- Fecha: 2026-12-27 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-cuentas-rechazadas-20261227`, sobre `74df444e3`
- Peldaño de evidencia: `TESTED`. Servidor con base y rol reales; la pantalla contra un servidor doble. No se recorrió la pantalla
  contra el servicio levantado ni se tocó TEST.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1–M2 | El operador ve la cuenta y decide solo sobre lo que vio; si cambió, AP-CU18-20 y la misma evidencia sigue sirviendo | `integrationTest --tests '*CU18DecidirLoQueSeVio*'` | PASS, 6 |
| H1.S1.M3 | El código del titular vale para un solo rechazo; la verificada y la principal no cambian | `integrationTest --tests '*CU18CorregirNoSalta*'` | PASS, 4 |
| H1.S1 (rojo) | Sin cada control, las pruebas fallan | [salida](./evidencia/rojo-sin-el-cambio.txt) | 4 de 10 y 2 de 4 en rojo |
| H1.S1 (servicio) | `entregas`: unitarias, web, contrato y base real | [conteos](./evidencia/conteos-entregas.txt) | PASS: 111, 132, 9 y 348 en cuatro tandas |
| H1.S1.M4 | La pantalla muestra la cuenta, exige mirarla y manda la huella | `ng test` de cuentas-destino; `playwright test verificacion-cuenta-destino` | PASS, 35 y 5 |
| Backoffice | Suite de componentes completa | `yarn workspace @aportaya/backoffice test:front` | PASS, 2444 |
| Simulado | Ejemplo de la operación nueva | `test:front` | PASS, 819 |
| App | Cuenta destino, cobro y sus capturas | `flutter test` de los tres archivos | PASS, 32 |

Capturas miradas: datos de la cuenta en 390 claro y 1440 oscuro, y el aviso de cambio en 768 claro. Sin cortes ni desbordes. El
resto de anchos se generó y no se miró. No se suben: el repo las ignora.

## No cubierto
- Los E2E completos del backoffice, la suite completa de la app y la cobertura mínima de `entregas` (se corrió por tandas).
- La pantalla no muestra el nombre del titular: a confirmar con el dueño.

## Desviaciones
- La pantalla no traía los datos de la cuenta, así que hizo falta una operación de lectura nueva.

## Para desplegar
- `entregas` 7.0.0 pide `huellaRevisada`: el servicio y el backoffice van juntos.

## Cierre
- PROBLEMA PRINCIPAL A LARGO PLAZO: RESUELTO en código y pruebas; falta verlo contra el servicio levantado.
