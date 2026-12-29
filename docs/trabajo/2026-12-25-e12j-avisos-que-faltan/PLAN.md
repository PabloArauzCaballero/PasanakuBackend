# Plan — Fin del pasanaku, pago automático apagado y reclamo de entrega

- Fecha: 2026-12-25 · Repos afectados: pasanakubackend · Rama: `claude/e12-autenticador-20261225-h10`, une `-h8` y `-h9` · Predecesor: esas dos
- Resultado observable: la persona se entera de que su pasanaku terminó, de que se apagó su pago automático y de que un negocio
  reclama haberle entregado una compra, con la fecha para contestar.
- Kill-test: publicar cualquiera de los eventos y que la persona no tenga ningún aviso.

## Alcance
- IN: lectura, plantillas y pantalla bloqueada en `notificaciones`.
- OUT: los eventos: `grupos.ciclo_cerrado` con `usuarioIds` (E11), `aportes.pago_automatico_apagado` (E1, #1040) y los dos del
  reclamo (E3). Las pantallas (E4).
- Ambigüedades registradas: ninguna.

## Hallazgos
- Los seis contratos están acordados por mensaje; ninguno está en `dev`.
- El pago automático se apaga a las 00:30 y no es urgente: ese aviso respeta el horario.
- `LecturaDeMovimientos` llega a 300 líneas: lo de compras pasa a una clase propia.

## H1 — Los tres avisos
**CA:** Dado el evento, entonces cada persona tiene su aviso, una vez. **DoD:** pruebas con base real y regresión. **Estado:** A MEDIAS (falta H1.S1.M5)
### H1.S1 — Avisos contra dobles
**CA:** los seis eventos avisan. **DoD:** la tabla. **Estado:** A MEDIAS (falta H1.S1.M5)
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Lo de compras a su clase | mismas pruebas en verde | `LecturaDeMovimientosTest` → verde | HECHO |
| H1.S1.M2 | Tu pasanaku terminó | un aviso por persona | `AvisosQueFaltabanRepositorioTest` → verde | HECHO |
| H1.S1.M3 | Pago automático apagado, de día | a las 00:30 queda en la app y sale a las 8:00 | el mismo → verde | HECHO |
| H1.S1.M4 | Reclamo de entrega abierto y resuelto | fecha límite, y un texto por resultado | el mismo → verde | HECHO |
| H1.S1.M6 | Pago por QR recibido y sin aplicar, y cómo se resolvió (condición de la orquestadora) | dice que no pague de nuevo; nunca después de resuelto | `AvisosQueFaltabanRepositorioTest` → verde | HECHO |
| H1.S1.M5 | Lo mismo contra los eventos reales | los pactos definitivos pasan | pruebas de pacto → verde | A MEDIAS (2026-12-27): reparto y pago sin aplicar (y su resolución) pasan contra el pacto definitivo; grupo iniciado, desembolso acreditado, pago automático apagado y reclamo sin pacto definitivo ([salida](../2026-12-27-cierre-recorridos/evidencia/pactos-avisos.txt)) |
### H1.S2 — Gates
**CA:** todo en verde. **DoD:** salidas pegadas. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Regresión de `notificaciones`, `garantia`, `aportes` y `entregas` ya unidas | 0 fallos | suites completas | HECHO |

## Simulación de lo que falta (regla 65)
SIMULACION-65: aceptado|limite|invalido, sobre los seis eventos, contra dobles en `servicios/notificaciones/src/test/resources/pactos-en-camino/`.
**Aceptado:** el ejemplo de cada uno. **Límite:** sin persona, lista vacía, evento repetido. **Inválido:** resultado desconocido, fecha ilegible.

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| El evento real cambia | el aviso no sale | la prueba lee el pacto definitivo cuando llegue y el doble se borra |
