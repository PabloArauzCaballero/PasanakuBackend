> **AVANCE: 5 / 6 — 83,3 %.**

# Reporte — Última unión para TEST (#1196)

- Fecha: 2026-12-26 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e13-union-arreglos-20261226`, sobre `7db59ce4c`
- Peldaño de evidencia: `TESTED`. El primer CI dio rojo en cuatro pantallas; falta el CI de esta punta.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Segunda tanda, #1189 y #1200 adentro; sin la cuota ni la 286 | `git merge-base --is-ancestor` | PASS |
| H1.S1.M2 | Corrida chica, 281, 302 y 303 adentro | `git merge-base --is-ancestor` | PASS |
| H1.S1.M3 | Compila todo con sus pruebas; generados al día | `regenerar.sh`, `gradlew testClasses` | PASS sobre `7db59ce4c` |
| H1.S1.M4 | Backoffice: tipos, lint, 2.388 unitarias, 121 de accesibilidad y build de 465,70 kB | `yarn workspace @aportaya/backoffice …` | PASS sobre `0c1e3ad9d` |
| H1.S1.M5 | Altas, gasto y cobro, generar un estado y la guía entran con la fuente del CI | `playwright test`, cuatro archivos | PASS, 45, sobre `0c1e3ad9d` |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M6 | TODO | Que termine el CI de esta punta |

## Evidencia
```text
generados rc=0
compila rc=0
visuales rc=0 · 45 passed
unitarias rc=0 · Tests 2388 passed
lint rc=0
```
Suites completas con base, sobre `ad6d00b34`, 0 fallas: grupos 908, notificaciones 698, organizador 151, publicidad 912, tarifas 445,
transparencia 388, auditoría 517. Con la 303: tarifas 448 y cumplimiento 711.
- Artifact de capturas: los del CI de #1196.

## No cubierto
- Entre `0c1e3ad9d` y `7db59ce4c` entraron la 302 y una espera de una prueba de accesibilidad. Sus suites las corrió su autora; las de esta unión las corre el CI.
- Nada se aplicó a TEST.

## Desvíos del plan
- `83e57687c` (volver a pedir la guía si no se pudo bajar) salió entera, comportamiento y prueba juntos: su prueba dio rojo en el CI de `16d7ae1b8` y acá pasa. La causa no está demostrada. Vuelve en el paso 2 (313); para sumarla de nuevo hay que revertir ese revert.
- La corrida chica iba a ir aparte y entró en #1196.

## Riesgos residuales
- Nuestros contenedores tienen la fuente Inter y el CI no: un desborde puede pasar acá y fallar allá. Queda para el paso 2.
- Con la mensajería interna detenida, un acceso ya emitido puede seguir hasta 15 minutos. La pantalla lo avisa.

## Decisiones y ambigüedades
- Las condiciones del despliegue están en la descripción de #1196.
