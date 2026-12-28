> **AVANCE: 4 / 9 — 44,4 %.**

- Fecha: 2026-12-28 (UTC). Plan: [PLAN.md](./PLAN.md). Rama: claude/f1-cierre-e17-20261227, sobre cbd97b840f.
- Peldaño: TESTED en identidad y en la carpeta cuenta_suspendida de la app.

## Completado
| ID | Que | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | `GET /identidad/medidas-cuenta/mia`; la titular lee su medida | `gradlew :servicios:identidad:integrationTest --tests '*CU134MiMedidaTest'` | rc=0 |
| H1.S1.M2 | Guion de rutas llamadas sin contrato | `python3 scripts/verificar_rutas_llamadas.py` | faltan: 0 |
| H1.S1.M3 | Doble de la app con los campos del contrato | `flutter test test/cuenta_suspendida` | 16 en verde |
| H1.S3.M2 | Lo que se busca de una persona no viaja en la direccion (identidad 2.44.0) | `gradlew :servicios:identidad:{webTest,contractTest} testBarrido` | rc=0 |

## A medias
ninguna

## Pendiente
| ID | Estado |
|---|---|
| H1.S2.M1, H1.S2.M2, H1.S3.M1, H1.S4.M1, H1.S4.M2 | TODO |

## Evidencia
Salidas en el comando de cada fila. Sin capturas: sin cambio visual.

## No cubierto
- integrationTest completo de identidad corrio con 775 pruebas y 4 fallas; las 4 se corrigieron y se repitieron solo sus dos clases.
- Backoffice: se retiro una funcion sin usos (buscado con grep); no se compilo ni se corrieron sus pruebas.
- Nada verificado en un ambiente desplegado.

## Desvios
- El primer aviso a la coordinadora dio CU134 en verde sin que sus pruebas de integracion hubieran corrido. Corrieron despues y destaparon que la ruta contestaba siempre sin medida; corregido en 531c147672.

## Riesgos
- identidad 2.44.0 rompe `GET /usuarios/por-telefono` (contesta 410) y rechaza `busqueda` en la direccion. No encontre llamadas en apps ni servicios.

## Decisiones
- El codigo de la operacion retirada es AP-CU69-21: AP-CU69-20 ya lo usa grupos.
