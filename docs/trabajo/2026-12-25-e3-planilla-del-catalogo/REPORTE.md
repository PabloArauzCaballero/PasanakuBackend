> **AVANCE: 8 / 8 — 100 %.**

# Reporte — La planilla del catálogo se puede usar

- Fecha: 2026-12-26 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e3-marketplace-servidor-20261225`
- Peldaño de evidencia alcanzado: `VERIFIED` en el servidor; `TESTED` en el portal (backend simulado)

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | El tope se avisa al cargar; si el lugar se ocupa antes de confirmar, no se crea nada | `integrationTest` de publicidad, completa | PASS |
| H1.S1.M2 | El CSV de Excel en español se lee | `test --tests '*LectorDePlanilla*'` | PASS |
| H1.S1.M3 | Plantilla para bajar, columnas en el orden del servidor y ZIP pedido | `yarn test` del portal | PASS: 179 |
| H1.S1.M4 | Pantalla en tres anchos y dos temas | `test:e2e` del portal, completa | PASS: 69, capturas miradas |
| H1.S1.M5 | Plantilla del servidor completada, subida y confirmada, con coma y con punto y coma | recorrido con servicios reales | PASS |
| H1.S1.M6 | Se completan los centavos y se acepta la coma decimal cuando el CSV usa punto y coma; un separador de miles nunca se adivina | `test --tests '*LectorDePlanilla*'` | PASS: 12 casos |
| H1.S1.M7 | «Guardalo como CSV UTF-8 o como libro de Excel» | `yarn test` del portal | PASS: 180 |
| H1.S1.M8 | Título de 3 a 120 letras también por planilla | `test --tests '*ValidadorDeFila*'` | PASS |

## A medias
Ninguna.

## Pendiente
Ninguno.

## Evidencia
```text
[planilla] plantilla csv [titulo,texto,precio,stock,entregaEstimadaDias,categoria,imagen,vigenteHasta], xlsx b'PK'
 sin importacion en el paquete: AP-CU175-06 {'noIncluido': 'IMPORTACION'}
 sin lugar (6 vivos): AP-CU175-05 {'pedidos': 3, 'maximo': 6, 'tope': 'PRODUCTOS', 'usados': 6}, vivos 6
 con ',': LISTA · confirmar 200, otra vez 200, vivos 9 · con ';': LISTA · confirmar 200, otra vez 200, vivos 12
```
- Capturas: salen con la suite del portal en CI (`importar--*`).

## No cubierto
Una planilla guardada con Excel: E9 la completó y guardó con LibreOffice, en pantalla y con servicios reales, y creó los
productos (sobre 235a10bbf). M6 a M8 no se repitieron con servicios reales.

## Desvíos del plan
Los rechazos de la importación pasaron a `RechazoDeImportacion`, por el tope de tamaño de las clases.

## Riesgos residuales
Un precio con separador de miles sigue siendo un error de la celda, explicado: nunca se adivina un importe.

## Decisiones y ambigüedades
La ficha CU-144 exige imagen por fila y la pantalla la daba por opcional: se siguió la ficha. A confirmar con el usuario si
conviene permitir productos sin imagen también por planilla, como en el alta de a uno.
