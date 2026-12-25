# Plan — Avisar que un reembolso se cerró solo y en qué quedó una compra en confirmación

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: `2026-12-25-e12f-avisos-de-dinero`
- Resultado observable: quien pagó lee que su pedido de reembolso se cerró porque la plata ya volvió; quien compró lee si su compra está en confirmación, quedó hecha o no se hizo.
- Kill-test: llega `aportes.reembolso_atendido_por_reversa` y la bandeja queda vacía.

## Alcance
- IN: `notificaciones` (lectura, plantillas, texto del teléfono) y el pacto real de `reparto_pagado` en lugar del doble.
- OUT: `aportes` (E11) y `publicidad` (E3), que publican los eventos.
- Ambigüedades registradas: ninguna.

## H1 — Los cuatro avisos
**CA:** Dado el evento, cuando llega una o dos veces, entonces la persona que corresponde lee un aviso, sin importe. **DoD:** `:servicios:notificaciones:check integrationTest` en verde. **Estado:** HECHO

### H1.S1 — Lectura y textos
**CA:** cada hecho avisa solo a quien le toca. **DoD:** las pruebas de abajo. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Reembolso cerrado por reversa | se avisa a quien pagó, nunca a quien lo pidió; sin `usuarioId`, a nadie | `PactoDelReembolsoCerradoTest` → verde | HECHO |
| H1.S1.M2 | En confirmación, confirmada y no realizada | solo a quien compró; «en confirmación» no sale si ya hubo respuesta | `AvisosDeMovimientosRepositorioTest` → verde | HECHO |
| H1.S1.M3 | Pacto real de `reparto_pagado` | la prueba lee `contratos/pactos` y el doble se borra | `LecturaDeMovimientosTest` → verde | HECHO |
| H1.S1.M4 | Regresión | todo en verde | `evidencia/salidas.txt` | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| El pacto de compras de E3 no está en `dev` | se prueba contra un doble | mismos campos que su pacto; se reemplaza al unir |

SIMULACION-65: aceptado|limite|invalido. Compras: el doble `publicidad-notificaciones-compra-actualizada.json` con cada hecho, un hecho desconocido y un evento con más destinatarios que el pacto.
