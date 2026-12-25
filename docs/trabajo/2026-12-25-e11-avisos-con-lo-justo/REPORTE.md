> **AVANCE: 4 / 5 — 80,0 %.**

# Reporte — Los avisos «tu grupo se completó» y «te acreditamos tu turno» llevan lo que hace falta (E11)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e11-libro-asientos-20261225-h13` (sobre #978, que contiene #1048)
- Peldaño de evidencia alcanzado: `TESTED`, con PostgreSQL y el rol real. El aviso en sí lo hace E12.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | `grupos.grupo_iniciado` trae `grupoNombre` y, en cada cupo, `usuarioId` | `*CU69EventoDeInicio*` | PASS |
| H1.S1.M2 | `entregas.desembolso_acreditado` trae `usuarioId` de quien cobró | `*CU133DesembolsoAutomatico*` | PASS |
| H1.S1.M3 | Pactos y esquema al día; lo que ya se exigía no cambia | `contractTest`, `verificar_*` | PASS |
| H1.S1.M5 | `grupos.ciclo_cerrado` trae `usuarioIds`: quienes seguían en el grupo, una vez cada uno; quien está en mora sí, quien se fue no | `*CUCierreDelCiclo*` | PASS |

## A medias
### H1.S1.M4 — Regresión y PR
- Qué anda: `grupos` y `entregas` completos, y las pruebas de quienes leen estos eventos (`aportes`, `tarifas`, `transparencia` y
  `nucleo-financiero`), 0 fallos.
- Qué no anda: nada conocido.
- Qué falta exactamente: abrir el PR cuando F1 dé turno.
- Dónde quedó: rama subida, compila.

## Pendiente
Ninguna.

## Evidencia
- `evidencia/regresion.txt`. Artifact de capturas: ninguno, sin cambio visual.

## No cubierto
- La llegada del aviso a la persona: hace falta la mitad de E12. TEST.

## Desvíos del plan
- La primera regresión de `grupos` falló por mi entorno (clases generadas desde la base de otra rama) y la de `entregas`, porque el pacto
  no nombraba el campo nuevo. Se corrigieron las dos y se repitió entera.

## Riesgos residuales
- `usuarioId` no va si `entregas` no conoce al titular del turno: en ese caso no se avisa a nadie.

## Decisiones y ambigüedades
| Tema | Supuesto tomado | Quién lo confirma |
|---|---|---|
| El aviso del sorteo | No se amplía: ese evento ya no se publica y el turno se avisa por `grupos.turnos_asignados` | E12 |
| El aviso del pago va sin nombre del grupo ni número de turno | `entregas` no los conoce y no se los pregunta a `grupos` | E12 |
