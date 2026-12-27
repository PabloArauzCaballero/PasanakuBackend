> **AVANCE: 3 / 4 — 75 %.**

# Reporte — El saldo rápido: #1191 y la 228, juntos

- Fecha: 2026-12-26 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e1-dinero-servidor-20261225-h58`
- Peldaño de evidencia: `TESTED`, y medido con los tres servicios reales. Falta la regresión completa.

| Pantalla de saldo, 115 ms por llamada | Solo #1191 | Solo la 228 | Las dos | Respaldo (`aportes` anterior) |
|---|---|---|---|---|
| 1 grupo | 0,52 s | 0,36 s | 0,37 s | 0,65 s |
| 16 grupos | 0,94 s | 0,35 s | 0,37 s | 1,10 s |
| 50 grupos | 2,41 s | 0,35 s | 0,35 s | no se sabe |
| 16 grupos, 20 personas a la vez (la peor) | 11,90 s | 0,85 s | 1,01 s | 3,74 s |
| `grupos` tarda 1 s, 16 grupos | 3,46 s | 1,22 s | 1,23 s | no se sabe |
| `aportes` colgado, 10 personas (la peor) | 57,24 s | 3,32 s | 3,57 s | 3,37 s |
| Llamadas con 16 grupos (a `grupos` / a `aportes`) | 17 / 16 | 1 / 1 | 1 / 1 | 17 / 17 |

El importe fue el mismo en todas las que contestaron. Detalle: [medidas](evidencia/medidas.txt).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Solo un 404 de esa ruta lleva al respaldo; la misma suma por los dos caminos | `*HechosPorHttp*`, `*HechosEnParalelo*`, `*EstadoGrupoPorGrupo*` | PASS |
| H1.S1.M2 | Con `aportes` colgado, diez personas a la vez terminan en 3,2 s, y la siguiente se atiende bien | `*EstadoGrupoPorGrupo*` | PASS |
| H1.S1.M3 | Las medidas de arriba | ensayo con los tres servicios | PASS |

## A medias
### H1.S1.M4 — Regresión
- Qué anda: las dirigidas y `testBarrido`.
- Qué no anda: nada conocido.
- Qué falta exactamente: `nucleo-financiero` completo sobre esta unión.
- Dónde quedó: compila.

## Pendiente
ninguna

## Para Pablo
- **`HechosEnParaleloTest` cambió, con el acuerdo de la orquestadora.** Su doble de `aportes` contestaba cualquier ruta como si fuera el estado de un grupo, y la retenía hasta tener cuatro. La pregunta única quedaba sola, vencía y la prueba fallaba. Ahora el doble contesta 404 a esa ruta, como un `aportes` anterior, y las llamadas son seis en lugar de cinco. Siguen todas sus comprobaciones: las cuatro a la vez, el token en todas, la misma suma y la sesión intacta.
- El camino en paralelo pasó de `HechosPorHttp` a `EstadoGrupoPorGrupo`, con sus ocho a la vez y el traspaso de la sesión.
- La fecha de la fixtura es la de la unión (hoy en La Paz), no el primero del mes. Las dos sirven de día y de noche.

## Evidencia
```text
./gradlew :servicios:nucleo-financiero:test --tests '*Hechos*' --tests '*EstadoGrupo*' :servicios:nucleo-financiero:testBarrido
BUILD SUCCESSFUL in 55s
```
Regla 91.6: solo lee; no hay asientos, reversas ni redondeo.
- Artifact de capturas: ninguno, sin cambio visual.

## No cubierto
- TEST, PgBouncer y Kong.

## Desvíos del plan
ninguno

## Riesgos residuales
- Con un `aportes` anterior y mucha gente a la vez, a algunas personas se les omite lo comprometido. Es para una vuelta atrás, no para el uso normal: `aportes` se despliega antes que `nucleo-financiero`.

## Decisiones y ambigüedades
- Que solo el 404 lleve al respaldo lo pidieron F1 y la orquestadora.
