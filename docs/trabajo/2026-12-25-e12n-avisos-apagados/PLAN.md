# Plan — Que salgan los avisos que estaban apagados

- Fecha: 2026-12-25 · Repos afectados: pasanakubackend · Predecesor: `2026-12-25-e12j-avisos-que-faltan` · Origen: condición 96 de la orquestadora
- Resultado observable: quien cobra su turno y quien ve completarse su grupo reciben su aviso, sin que `notificaciones` le pregunte nada a otro servicio
- Kill-test: un tipo de aviso activo que nadie manda y que ninguna prueba señala

## Alcance
- IN: `ENTREGA_ACREDITADA` y `GRUPO_COMPLETO` desde el evento; retirar la consulta que nunca existió; un control de avisos sin emisor
- OUT: los campos nuevos en `grupos` y `entregas` (E11, rama `-h13`); los 26 avisos sin emisor que el control anota
- Ambigüedades registradas: ver el reporte

## Hallazgos
- Los tres avisos consultaban rutas que `grupos`, `entregas` y `nucleo-financiero` nunca construyeron: `avisos-consultados.habilitado` estaba en `false` en todos los entornos.
- Nadie publica `grupos.sorteo_revelado`. El turno ya se avisa con `grupos.turnos_asignados`.
- El texto viejo de la entrega decía «saldo disponible», y la plata va a la cuenta bancaria: era falso.

## H1 — Los dos avisos salen
**CA:** uno por persona y por hecho. **DoD:** la tabla. **Estado:** HECHO
### H1.S1 — Avisos
**CA:** con lo que trae el evento. **DoD:** la tabla. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Tu grupo se completó | uno por persona aunque tenga dos cupos | `CU80GrupoYEntregaTest` → verde | HECHO |
| H1.S1.M2 | Te acreditamos tu turno, también por correo | una vez, con «si no lo esperabas, escribinos por la app» | el mismo → verde | HECHO |
| H1.S1.M3 | Retirar la consulta a los dueños y el aviso de sorteo | no queda código sin uso | compila y `verificar_criterios.py` → 0 | HECHO |
| H1.S1.M4 | Control: todo aviso activo tiene emisor o dice qué le falta | un tipo nuevo sin emisor falla | `CatalogoConEmisorTest` → verde | HECHO |
| H1.S1.M5 | Con los eventos reales de E11 (#1089), y con el dueño apagado | el aviso espera, no se pierde ni se repite | recorrido con los dos servicios, Kafka y PostgreSQL → `evidencia/recorrido-servicios-reales.txt` | HECHO |
| H1.S1.M6 | Reparto al terminar el pasanaku (`nucleo_financiero.reparto_pagado`, E11) | dice de qué es la plata y que está en el saldo, sin decir que es todo | `LecturaDeMovimientosTest.tiposDeReparto` → verde | HECHO |

## Simulación de lo que falta (regla 65)
SIMULACION-65: aceptado|limite|invalido, contra dobles en `servicios/notificaciones/src/test/resources/pactos-en-camino/`.
**Aceptado:** el ejemplo de cada evento. **Límite:** dos cupos de la misma persona, evento repetido, evento anterior sin los campos. **Inválido:** fecha ilegible.

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| El evento real difiere del doble | el aviso no sale | la prueba pasa a leer el pacto real cuando E11 lo suba |
