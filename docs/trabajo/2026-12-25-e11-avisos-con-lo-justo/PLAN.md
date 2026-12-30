# Plan — Los avisos «tu grupo se completó» y «te acreditamos tu turno» llevan lo que hace falta (E11)

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: #1048
- Rama: `claude/e11-libro-asientos-20261225-h13`. Pedido de E12 (condición 96 de TEST); su mitad es `notificaciones`.
- Resultado observable: `notificaciones` puede avisar esos dos hechos con lo que trae el evento, sin preguntarle nada a nadie.
- Kill-test: hoy `notificaciones` llama a direcciones de `grupos` y `entregas` que no existen, y esos avisos no salen en ningún entorno.

## Alcance
- IN: `grupos.grupo_iniciado` suma `grupoNombre` y `cupos[].usuarioId`; `entregas.desembolso_acreditado` suma `usuarioId`.
- IN (agregado): `grupos.ciclo_cerrado` suma `usuarioIds`, para «Tu pasanaku terminó».
- OUT: el texto y el envío (E12); `grupos.sorteo_revelado`, que ya nadie publica porque el orden sale por `grupos.turnos_asignados`.

## H1 — Los eventos traen lo justo
**CA:** Dado un grupo que se inicia o un turno que se acredita, cuando sale el evento, entonces dice a qué personas avisar.
**DoD:** pruebas con PostgreSQL y rol real. **Estado:** HECHO

### H1.S1 — Los dos eventos
**CA:** solo se agregan campos. **DoD:** suites de los dos servicios. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | `grupo_iniciado` con el nombre del grupo y la persona de cada cupo | Cada `usuarioId` es el del titular | `*CU69EventoDeInicio*` | HECHO |
| H1.S1.M2 | `desembolso_acreditado` con la persona que cobró | Es la beneficiaria; si no se sabe, el campo no va | `*CU133DesembolsoAutomatico*` | HECHO |
| H1.S1.M3 | Pactos y esquemas de eventos | Lo ya exigido no cambia | `verificar_*` | HECHO |
| H1.S1.M5 | (agregada) `ciclo_cerrado` con las personas que seguían en el grupo | Sin retirados, expulsados ni repetidos; quien está en mora, sí | `*CUCierreDelCiclo*` | HECHO |
| H1.S1.M4 | Regresión de `grupos` y `entregas`, y PR | 0 fallos | suites y URL | HECHO (2026-12-30): regresión de `grupos` y `entregas` sin fallas; PR #1089 fusionado (`1461492d5c`); `evidencia/regresion-20261230.txt` |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Un consumidor que rechace campos nuevos | Dejaría de leer | Los que existen leen por nombre; se corren sus pruebas de pacto |
