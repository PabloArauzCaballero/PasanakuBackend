# Plan — Un servicio nuevo no pierde los eventos publicados mientras estaba apagado

- Fecha: 2026-12-25 · Repos afectados: pasanakubackend · Rama: `claude/e12-autenticador-20261225-h3` · Predecesor: hallazgo de E8 (`erp`)
- Resultado observable: al encender por primera vez `auditoria`, `entregas`, `garantia`, `publicidad` o `transparencia`, se
  procesa lo publicado antes, y nada produce su efecto dos veces.
- Kill-test: publicar un evento con el oyente apagado, encenderlo y que no lo procese.

## Alcance
- IN: los 13 oyentes de esos cinco servicios, su `application.yml`, una prueba por servicio con Kafka real, el control de CI.
- **Cambio (04:20 UTC):** el arreglo del fondo de `garantia` lo hace E6 en su `-h4`. `garantia` pasa a `earliest` recién cuando
  ese arreglo esté en `dev`; mientras tanto el control de CI queda en rojo por `garantia`, y es lo buscado.
- OUT: `erp` (lo hace E8); `conversaciones`, que lee solo lo nuevo a propósito; la retención de los temas; TEST y producción.
- Ambigüedades registradas: qué hacer con períodos y moras viejas al encender un automatismo (ver REPORTE).

## Hallazgos (lectura oyente por oyente)
| Servicio | Tema | Efecto | Qué impide repetirlo | Releer desde el principio |
|---|---|---|---|---|
| auditoria | `identidad.*` de accesos | fila en la bitácora | marca del evento en la misma transacción | seguro |
| auditoria | `*.indicador_calculado` | valor del indicador | marca del evento | seguro |
| entregas | `aportes.periodo_recaudado` | **ordena un pago** | marca, un fondeo por turno, una orden viva por entrega; pregunta el recaudo a su dueño en el momento | seguro |
| entregas | `grupos.turnos_asignados` | copia del turno | marca y versión: una vieja no pisa a una nueva | seguro |
| garantia | `grupos.acuerdo_resuelto` | inicia una disolución | una por grupo | seguro |
| garantia | `nucleo_financiero.aporte_aplicado` | **suma al fondo** | marca y clave única por transacción | seguro solo |
| garantia | `nucleo_financiero.transaccion_reversada` | **resta del fondo** | marca y clave única por reverso | **NO: si se lee antes que su recargo, se pierde** |
| garantia | `aportes.cuota_en_mora` | abre un expediente | marca y un expediente por obligación | ya leía desde el principio |
| garantia | `transparencia.grupo_perfecto_otorgado` | **devuelve el fondo** | marca, fondo en cero no escribe, `UNIQUE` | seguro |
| publicidad | `nucleo_financiero.retencion_liberada` | cierra una compra | marca y estado de origen en la escritura | seguro |
| publicidad | `cumplimiento.cribado_resuelto` | mueve el expediente del socio | marca; no toca uno aprobado o rechazado | seguro |
| transparencia | `grupos.ciclo_cerrado` | otorga «Grupo perfecto» | marca y un logro por ciclo | seguro |
| transparencia | período, entrega y disolución | sella un bloque | marca por hecho; una ventana ya cubierta no se sella otra vez | seguro |

## H1 — Encender por primera vez no pierde ni repite nada
**CA:** Dado un evento publicado con el oyente apagado, cuando el servicio se enciende con un grupo nuevo, entonces lo procesa una vez.
**DoD:** una prueba por servicio, roja antes y verde después; regresión de los cinco; control de CI en verde.
**Estado:** A MEDIAS (falta H1.S2.M6)

### H1.S1 — El fondo de garantía no depende del orden
**CA:** recargo y su reverso dejan el fondo igual en cualquier orden. **DoD:** `CUIngresoAlFondoTest`. **Estado:** A MEDIAS (falta H1.S2.M6)
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Prueba del reverso antes que el recargo | roja hoy | `integrationTest --tests CUIngresoAlFondoTest` → rojo | HECHO |
| H1.S1.M2 | Marca por transacción compartida por los dos oyentes | el saldo no cambia, también a la vez | el mismo → verde | DESCARTADO: lo hace E6 (decisión de la orquestadora) |

### H1.S2 — Leer desde el principio
**CA:** los cinco servicios procesan lo anterior. **DoD:** la tabla. **Estado:** A MEDIAS (falta H1.S2.M6)
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Una prueba por servicio con Kafka real | las cinco rojas hoy | `integrationTest --tests Arranque*EventosPrevios*` → rojo | HECHO |
| H1.S2.M2 | `auto-offset-reset: earliest` en los cuatro sin dependencia | las cuatro verdes | el mismo → verde | HECHO |
| H1.S2.M6 | Lo mismo en `garantia` | su prueba en verde sobre el arreglo de E6 | el mismo → verde | BLOQUEADO: espera a que el `-h4` de E6 entre en `dev` |
| H1.S2.M7 | Aviso viejo de un período ya entregado a mano (pedido de R3) | no nace otra orden | `integrationTest --tests *AvisoViejoTest` → verde | HECHO |
| H1.S2.M3 | Control de CI | un servicio con oyente y sin el valor es rojo | `test_listar_topicos.py` con y sin el valor | HECHO |
| H1.S2.M4 | Qué pasa en TEST y producción | escrito para quien opera | sección en `docs/operacion/kafka-down.md` y REPORTE | HECHO |
| H1.S2.M5 | Regresión de los servicios de la rama | 0 fallos | `test` e `integrationTest` → verde | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| `erp` todavía sin el valor en `dev` | el control nuevo queda rojo | esta rama se integra después de la de E8 |

## Simulación del bloqueo (regla 65)
SIMULACION-65: aceptado|limite|invalido, sobre H1.S2.M6.

- **Contrato que falta:** «recargo y reverso dejan el fondo igual en cualquier orden», de `IngresoAlFondo`.
- **Doble:** un arreglo propio de `IngresoAlFondo`, solo en local. No se subió y no reemplaza al de E6.
- **Aceptado:** recargo y después reverso. **Límite:** reverso primero; los dos a la vez, 25 pares. **Inválido:** otra moneda y
  grupo sin fondo, que se rechazan; el mismo hecho repetido o republicado con otro id, que no suma. `CUIngresoAlFondoTest`, en verde.
- **Con el doble**, la prueba de encendido de `garantia` pasó. **Con el arreglo real** de E6 (#1002, f195e4bfe) también: 3 de 3.
- **Sigue `BLOQUEADO`** solo el paso de integrarlo: `garantia` no pasa a `earliest` antes de que #1002 esté en `dev`.
