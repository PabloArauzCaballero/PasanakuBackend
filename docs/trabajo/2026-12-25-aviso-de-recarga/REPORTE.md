> **AVANCE: 3 / 3 — 100 %.**

# Reporte — El aviso firmado de la pasarela para recargas (condición 123, partes a y b)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e6-observabilidad-proveedores-20261225-h21` (encima de #1107)
- Peldaño: `VERIFIED` contra un **doble** de la pasarela. Falta la CI del repositorio y la pasarela real.

Cuando la pasarela avisa que una recarga se pagó, se le pregunta al banco en el momento y el saldo llega enseguida. El aviso no acredita nada por sí solo: ni su importe ni su estado se leen.

## Completado
| ID | Qué se logró | Verificación | Resultado |
|---|---|---|---|
| H1.S1.M1 | La verificación de firma de las cuotas pasó a la plataforma, sin cambios | suites de `aportes` y `comun-dominio` | PASS |
| H1.S1.M2 | La ruta del aviso: acredita una vez, 401 si no es auténtico, 503 si hay que insistir | `CU10AvisoDeRecargaTest`, `CU10RecargaConRolRealTest`, `RecargasSinAcreditarWebTest` | PASS |
| H1.S1.M3 | Suites y guardias | abajo | PASS |

## A medias
Ninguna.

## Pendiente
| Qué | Qué lo destraba |
|---|---|
| Adaptador real (c) y conciliación (f) | Que el usuario elija la pasarela |

## Evidencia
```text
nucleo-financiero: test 178 · webTest 187 · contractTest 16 · testBarrido 4 · integrationTest 938 -> 0 fallas
aportes:           test 127 · webTest 160 · contractTest 7 · testBarrido 4 · integrationTest 400 -> 0 fallas
comun-dominio: 123 · comun-pruebas: test 70 · contractTest 22 · testBarrido 10 · integrationTest 22 -> 0 fallas
```
Después de la corrida completa cambió de lugar la lectura del secreto y se agregó una prueba web: se repitieron `webTest`, `testBarrido`, CU-10, CU-174 y los arranques (161), sin fallas.

**Los tres niveles del doble (regla 65).** Aceptado: firma válida y el banco confirma. Límite: repetido, tres avisos y el trabajo programado a la vez, 290 y 320 segundos de diferencia, orden vencida hace cuatro días.
Inválido: firma mala, cuerpo cambiado, otra pasarela, cuerpo ilegible, orden inexistente, el banco no confirma, sin secreto, sin lector.

**Dinero (91.6).** No hay asientos nuevos: acredita el mismo camino de #1107. Dos avisos iguales dejan un solo abono, también con el rol real del servicio.

**Seguridad (90.6).** Amenaza: que alguien que conoce la ruta se acredite saldo. Control: HMAC-SHA256 y ventana de 5 minutos antes de leer el cuerpo, y, aunque el secreto se filtre, solo acredita lo que contesta el banco.
Riesgo residual: con el secreto, alguien podría hacer que se le pregunte muchas veces al banco; lo limita el tope de pedidos de Kong.

## No cubierto
- El formato y la firma de la pasarela real. Si firma de otra manera, hay que decidirlo.
- La ruta a través de Kong: se generó y no se recorrió.

## Desvíos del plan
Ninguno.

## Riesgos residuales
- Un aviso de una orden que no existe solo queda en el registro del servicio. Lo encuentra la conciliación (f).
- `VerificadorDeFirmaWebhook` ya no entra en las pruebas de mutación de `aportes`, porque cambió de módulo.

## Decisiones y ambigüedades
| Tema | Supuesto | Quién confirma |
|---|---|---|
| Contrato 3.14.0 | Provisorio | F1 |
| No se guarda el cuerpo del aviso | No decide nada | R1 |
