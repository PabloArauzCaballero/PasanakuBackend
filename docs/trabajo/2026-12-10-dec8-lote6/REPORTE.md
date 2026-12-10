# Reporte — dec8 lote6

> **AVANCE: 2 / 14 — 14,3 %.**

- Fecha: 2026-12-10 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec8-lote6-20261210`
- Peldaño de evidencia alcanzado: `TESTED` (H1.S2.M1, gates). Nada llegó a `VERIFIED` en dispositivo.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S2.M1 (dec5) | Cuatro ojos PEP y controles regulatorios: las dos filas origen ya estaban HECHO desde dec6; re-ejecutado | `./gradlew :servicios:cumplimiento:test --tests *CU02SegundaRevisionTest --tests *CU02Test` | PASS, Postgres 16 real (`evidencia/H1S2M1-cumplimiento-test.txt`) |
| H3.S1.M2 (impl4-tanda2) | Merge con `origin/dev`, gates y PR | `git merge origin/dev`; `./gradlew testBarrido`; scripts de gates | «Already up to date»; BUILD SUCCESSFUL 1m 39s; sin diff (`evidencia/testBarrido.txt`, `evidencia/gates-py.txt`) |

## A medias
Las 12 filas restantes siguen A MEDIAS; cada una conserva sus cuatro respuestas en su plan de origen, con una nota dec8.
- H6.S2.M3, H6.S3.M8, H10.S2.M2, H10.S2.M4, H1.S1.M4, H1.S1.M6, H1.S1.M8 (dec3), H1.S1.M7 y H1.S1.M8 (dec6): exigen teléfono físico (Android gama media, iPhone, cámara y rostro reales, arranque en frío nativo). No hay doble válido de una medición de cuadros ni de un rostro (regla 65, caso hardware). Sin cambios de código.
- H1.S1.M9 (dec3): el backoffice no está servido en el contenedor; capturas en tres viewports sin hacer.
- H1.S3.M9 y H1.S4.M4 (tanda2-l4l6): el resto de las fichas L4/L6 requiere pactos de contrato entre servicios (M15–M19), el endpoint de exportación con permiso y bitácora (M09, depende de F3.L5.M40), Flutter (M05) y decisiones de negocio. No se alcanzaron en esta tanda; sin cambios de código.

## Pendiente
Ninguna fila nueva (regla 1 de la tanda).

## Evidencia
`evidencia/H1S2M1-cumplimiento-test.txt`, `evidencia/gates-py.txt`, `evidencia/testBarrido.txt`.

## No cubierto
Todo lo que exige dispositivo; Playwright y Flutter no corridos (sin Flutter en el contenedor). La matriz negativa reporta 12 huecos preexistentes (sin tocar EXCEPCIONES).

## Desvíos del plan
H1.S3.M9 y H1.S4.M4 no se avanzaron: su alcance es de varias tandas y cruza servicios.

## Riesgos residuales
Ninguno nuevo.

## Decisiones y ambigüedades
Supuesto a confirmar con Pablo: el segundo revisor PEP sale del token y se rechaza si es el mismo actor que el primero.
