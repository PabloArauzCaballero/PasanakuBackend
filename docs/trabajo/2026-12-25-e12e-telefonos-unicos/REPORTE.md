> **AVANCE: 4 / 4 — 100,0 %.**

# Reporte — Un teléfono distinto por fixtura en las pruebas de identidad (E12 · 5)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e12-autenticador-20261225-h5` · Peldaño: `REGRESSION_VERIFIED`

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | El rojo intermitente reproducido a voluntad: el primer operador con el número fijo de `CU09RechazosTest` | `integrationTest --tests CU136* --tests CU09RechazosTest` | Rojo por `uq_usuario_telefono_e164`: [choque-forzado.txt](evidencia/choque-forzado.txt) |
| H1.S1.M2 | `TelefonosDePrueba`: secuencia con un prefijo reservado (`+5916`) y una prueba que rechaza a quien lo escriba | `test --tests TelefonosDePruebaTest` | PASS |
| H1.S1.M3 | Las 49 clases que elegían el teléfono al azar usan el generador | búsqueda de teléfonos al azar | PASS: 0 |
| H1.S1.M4 | Identidad completa | [regresion.txt](evidencia/regresion.txt) | PASS, 0 fallos |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
```text
$ ./gradlew :servicios:identidad:integrationTest --tests *CU136GobernarCuentasDeServicioTest --tests *CU09RechazosTest   # operador() forzado a +59175000003 la primera vez
CU136GobernarCuentasDeServicioTest > Rechaza un vencimiento pasado o mas alla del tope, y la falta de step-up, sin escribir nada FAILED
    ]; ERROR: duplicate key value violates unique constraint "uq_usuario_telefono_e164"
        org.postgresql.util.PSQLException: ERROR: duplicate key value violates unique constraint "uq_usuario_telefono_e164"
16 tests completed, 1 failed
> Task :servicios:identidad:integrationTest FAILED
BUILD FAILED in 17s

$ ./gradlew :servicios:identidad:{test,webTest,contractTest,testBarrido,bootJar} y :integrationTest → BUILD SUCCESSFUL
grupo  pruebas fallos errores salteadas
contractTest 22 0 0 0
integrationTest 462 0 0 0
test 262 0 0 0
testBarrido 3 0 0 0
webTest 227 0 0 0
```
- Artifact de capturas: ninguno: sin cambio visual.

## No cubierto
- Otros servicios pueden tener el mismo patrón; no se revisaron.
- Una rama abierta que agregue otro teléfono al azar puede volver a chocar con uno fijo, pero no con los del generador.

## Desvíos del plan
- `BaseDeCorreoDelAlta` armaba también el documento con cinco dígitos al azar: ahora sale del mismo número único.

## Riesgos residuales
ninguno conocido

## Decisiones y ambigüedades
- Clase del fallo: `TEST_BUG`. No cambia código de producción, no se agregan reintentos y ninguna aserción se tocó.
