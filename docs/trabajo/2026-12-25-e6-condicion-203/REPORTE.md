> **AVANCE: 5 / 5 — 100 %.**

# Reporte — Condición 203: una recarga pagada tarde nunca queda en silencio

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e6-observabilidad-proveedores-20261225-h29`, sobre la corrida 8 (99fc9f67f)
- Peldaño de evidencia alcanzado: `TESTED`. El recorrido con servicios reales y banco simulado lo repite T2.

Si el banco cobró, hay dos finales posibles: el saldo entra una sola vez, o el caso aparece en «Pagos sin aplicar», suena ALR-55 para Tesorería y la persona recibe
«Recibimos tu recarga, no pagues de nuevo».

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | #1079 (cuotas) y #1107 (recargas) sobre la corrida 8 | `:servicios:nucleo-financiero`, `aportes` y `notificaciones`: `test webTest integrationTest` | PASS |
| H1.S1.M2 | ALR-55 cuenta la plata cobrada sin acreditar desde hace más de 5 minutos | `CU174AlarmaDePlataSinAcreditarTest`; `probar_con_el_rol.py`, 40 consultas | PASS |
| H1.S1.M3 | Aviso a la persona, uno por cada cobro del banco | `AvisosQueFaltabanRepositorioTest`, `CU174RecargaPagadaTardeTest` | PASS |
| H1.S1.M4 | ALR-11 vigila también los asientos de los pagos por aplicar | `:plataforma:comun-pruebas:contractTest` | PASS |
| H1.S1.M5 | Pagada 12 segundos antes de vencer con el banco caído: se acredita una vez cuando vuelve; repetir el aviso no suma | `CU174AlarmaDePlataSinAcreditarTest` | PASS |

## A medias
Ninguna.

## Pendiente
Ninguna de este plan.

## Evidencia
```text
                    unidad   web     integracion (roles svc_*, base real)
nucleo-financiero   179/0    200/0   1132/0 (+1 de banco caido, 23/0 en la corrida dirigida)
aportes             132/0    158/0   432/0
notificaciones      210/0    98/0    367/0
backoffice 2003 pruebas; accesibilidad 114; lint, tipos y build: 0
humo 176/176; contratos, barrido, formato y todos los pasos de «La boveda» sin docker: 0
esquema sobre 99fc9f67f, test y dev, con datos: OK
```
Artifact de capturas: ninguno nuevo; la pantalla es la de #1107 (`visual-pagos-sin-aplicar.e2e.ts` en el CI).

**Dinero (91.6).** Asientos, reversa, cuadre y redondeo: en `docs/trabajo/2026-12-25-recarga-pagada-tarde/REPORTE.md`; las mismas pruebas corrieron de nuevo acá. Idempotencia:
tres confirmaciones de un cobro que no se puede sumar dejan una fila, un asiento y un aviso. «Pagos por aplicar» (2.1.04) cuenta como plata ajena en el control de custodia.

**Seguridad (90.6).** Amenaza: que el aviso o la alarma digan de más. Control: la alarma da cantidad y antigüedad; el aviso va solo a quien pagó y no dice el motivo.
Prueba: las de arriba. Riesgo residual: ninguno nuevo.

**Entre servicios (98.8).** Salto nuevo: `nucleo-financiero` → `notificaciones` por `nucleo_financiero.recarga_sin_acreditar` (pacto en `contratos/pactos/`), por outbox. Duplicado:
el mismo evento dos veces deja un aviso. Con `notificaciones` caído el evento espera; la alarma no depende de él.

## No cubierto
- Una pasarela real; el recorrido con servicios levantados; el CI, los E2E y Dart.

## Desvíos del plan
- La rama va sobre la corrida 8 y no solo sobre #1162, porque la alarma necesita la cadena de alarmas.

## Riesgos residuales
- **Banco sin contestar durante 72 horas seguidas:** se deja de preguntar y no se sabe si cobró; no queda aviso. Falta guardar si el banco llegó a contestar. Es para antes de
  PRODUCCIÓN, junto con la pasarela real.
- Los demás son los del reporte de #1107.

## Decisiones y ambigüedades
- A dónde vuelve la plata que no se puede acreditar: lo decide el usuario. Hasta entonces queda registrada y a la vista.
- 5 minutos antes de avisar: provisorio.
