> **AVANCE: 2 / 4 — 50 %. La regresión tiene 4 pruebas en rojo. PRODUCCIÓN, en pausa: no unir.**

# Reporte — Unir #1181 (pagar por un banco) sobre #1178

- Fecha: 2026-12-26 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e1-dinero-servidor-20261225-h60`, sin PR
- Peldaño de evidencia alcanzado: `RUNS`

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Once choques resueltos; compila todo, main y pruebas | `./gradlew compileTestJava`; `aplicar.sql` dos veces | PASS |
| H1.S1.M2 | El contrato 3.45.0 tiene todas las operaciones y esquemas de las dos ramas, ninguno cambiado | comparación por operación | PASS: faltan 0, sobran 0 |

## A medias
### H1.S1.M3 — Regresión
- **Qué anda:** 2.486 de 2.490 pruebas: `nucleo-financiero` 1.962 de 1.966, `auditoria` 516 y las sagas de `inversiones` 8. `testBarrido` en verde.
- **Qué no anda:** cuatro pruebas de `nucleo-financiero`, las cuatro donde una rama no conocía a la otra:
  1. `LectoresDeOtrosServiciosTest`: `FrenoPorHttp.Cuerpo` no ignora los campos que no conoce, y la base ahora lo exige.
  2. y 3. `SimulacionDeOperacionEnProduccionWebTest`: no levanta el contexto (le falta doblar `RetiroDeUnNegocio`, que es nuevo).
  4. `CU11SimulacionDeOperacionTest`, «quien trabaja en el negocio no contesta su retiro»: da 503 AP-CU149-07 donde esperaba 200. Sin diagnosticar; lo más probable es que el freno pregunte a `publicidad` y en esa prueba nadie le conteste.
- **Qué falta exactamente:** corregir esas cuatro y repetir la regresión.
- **Dónde quedó:** en la rama de arriba. Compila.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M4 | TODO | R1 en #1125 (revisión de dinero) y R7 en #1181 (ataque y suite), cuando se retome PRODUCCIÓN |

## Qué se resolvió a mano
- `DesembolsoDePrueba`: queda entero lo de E5 (un operador termina el retiro de otra persona, con sus controles) y se suma que el titular pueda ser un negocio.
- `nucleo-financiero.yaml`, `generar_ddl.py`, `eventos-sin-oyente.json`, `FlujosDePrueba`: los dos lados.
- `AlarmaDineroSinAsentarRepositorioTest`: usa `EnCaminoAlBanco`, porque #1181 quitó `instruirPago`.
- Lo demás, generado por script.

## Evidencia
```text
test 293 (1 falla) · webTest 246 (2) · integrationTest 1379 (1) · contractTest 44 · testBarrido 4
auditoria 140 + 167 + 209 · inversiones sagaTest 8
```
- Artifact de capturas: ninguno, sin cambio visual.

## No cubierto
- El humo y la consulta previa de D1 (retiros `EN_PROCESO` cuya referencia no es su id: tiene que dar 0).
- Regla 91.6: los asientos, la reversa y el cuadre están en los reportes de #1125 y #1181; esta unión no los repite.

## Desvíos del plan
- Se detuvo con la regresión en rojo porque PRODUCCIÓN está en pausa.

## Riesgos residuales
- Trae cambio de base: primero va el esquema.

## Decisiones y ambigüedades
ninguna
