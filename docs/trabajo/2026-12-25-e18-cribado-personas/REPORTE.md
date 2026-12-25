> **AVANCE: 8 / 18 — 44,4 %.**

# Reporte — Cribado de personas contra listas (condición 125, E18)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e18-cribado-personas-20261225`
- Peldaño de evidencia: H1 y el lado de cumplimiento de H2 en TESTED, contra dobles de `identidad` y `kyc`. El resto, sin empezar.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | El documento se compara por número, extensión y complemento, con una sola función | `:plataforma:comun-dominio:test --tests '*DocumentoNormalizado*'` | PASS, `evidencia/H1.S1.txt` |
| H1.S1.M2 | Cada coincidencia dice si es fuerte o a revisar | `:servicios:cumplimiento:test --tests '*CotejoDeCribados*'` | PASS, el mismo |
| H1.S1.M3 | El beneficiario final declarado se criba solo, y otra vez con cada versión de lista | `:servicios:cumplimiento:integrationTest --tests '*cribados*'` | PASS, el mismo |
| H2.S1.M2 | Una identidad aprobada deja a la persona en espera y se criba una vez, aunque el aviso se repita | `:servicios:cumplimiento:integrationTest --tests '*CribadoDePersonas*'` | PASS, `evidencia/H2.S1.txt` |
| H2.S1.M3 | Una lista nueva criba a todas de a tandas, retoma donde quedó y no repite | el mismo | PASS, el mismo |
| H2.S1.M4 | Alarma ALR-08: suena, no se repite y se resuelve | `ensayo_alarmas.sh` | PASS, el mismo |
| H2.S1.M7 | Sin documento comparable queda dicho en el cribado y no cuenta como limpia | `integrationTest --tests '*CribadoDePersonas*'` | PASS, el mismo |
| H3.S1.M4 | Una persona descarta y otra distinta devuelve las salidas; confirmada, se abre un caso y nadie la libera | `:servicios:cumplimiento:integrationTest --tests '*FrenoDeSalidas*'` | PASS, `evidencia/H3.S1.txt` |

Además, sobre el trabajo anterior: una prueba de que una operación confirmada tarde hace registrar la posterior ya medida.

## A medias
### H3.S1.M1 — Evento del freno
- Qué anda: `cumplimiento` lo publica en la misma transacción, solo cuando cambia, con los campos del pacto y sin el motivo.
- Qué no anda: `nucleo-financiero` todavía no lo escucha.
- Qué falta exactamente: el oyente, su mitad del pacto y aplicar el freno (H3.S1.M2).
- Dónde quedó: `FrenoDeSalidas` y `contratos/pactos/cumplimiento-nucleo-financiero-salidas-actualizadas.json`; compila.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H2.S1.M1, M5, M6 | TODO | La base que dé F1 después de #1080 y #1097 |
| H3, H4 | TODO | Nada: es lo siguiente, contra dobles declarados |
| Fuente de las listas | DECISION_REQUIRED | Cumplimiento, por la orquestadora |

## Evidencia
- `evidencia/H1.S1.txt`
- `evidencia/H2.S1.txt`
- `evidencia/H3.S1.txt`
- Artifact de capturas: ninguno, sin cambio visual.

## No cubierto
- El cribado de personas contra los servicios reales de `identidad` y `kyc`: hoy sus dobles están declarados en las pruebas y,
  sin adaptador, el servicio falla cerrado. Tampoco Kafka real en este aviso.
- El freno, la resolución por dos personas y las pantallas.
- Las listas son un doble declarado, con datos sintéticos.

## Desvíos del plan
- La comparación del documento se hace en `kyc` y no en cumplimiento (D6): se sumaron tres microtareas.
- La normalización se mudó a `plataforma:comun-dominio`, porque la usan dos servicios.

## Riesgos residuales
- El umbral de parecido de nombres (0,9) es una propuesta: lo fija Cumplimiento.

## Decisiones y ambigüedades
- Si falta la extensión de un lado, la coincidencia queda a revisar. A confirmar con Cumplimiento.
- Las decisiones provisorias D1 a D3 las lleva la orquestadora a Cumplimiento.
