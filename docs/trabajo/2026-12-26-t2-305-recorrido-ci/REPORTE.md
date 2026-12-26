> **AVANCE: 7 / 7 — 100 %.**

# Reporte — Condición 305: el recorrido del dinero corre en la CI

- Fecha: 2026-12-26 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/t2-305-recorrido-ci-20261226`
- Peldaño: `REGRESSION_VERIFIED` en local. El trabajo de GitHub Actions no se corrió.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | El guardián da rojo con cero pruebas, todas omitidas, sin reporte o con el reporte cortado | `python3 -I scripts/ci/e2e_ejecutadas.py --self-test` | PASS, 7 casos · [guardian.txt](./evidencia/guardian.txt) |
| H1.S1.M2 | El trabajo `e2e-financiero` lo corre después de `e2eTest` | `yaml.safe_load` de `ci.yml` | PASS, el paso 18b se lee bien |
| H1.S1.M3 | Sin la clase nueva: Gradle verde, guardián rojo | `e2eTest` de los dos módulos + guardián | PASS, código 1 · [guardian.txt](./evidencia/guardian.txt) |
| H1.S2.M1 | Token de acceso firmado y proveedor con otro secreto | los usa la prueba de M2 | PASS |
| H1.S2.M2 | Carga, transferencia y reversa por HTTP, con PostgreSQL y Kafka reales | `:servicios:nucleo-financiero:e2eTest` | PASS, 2 pruebas · [corridas.txt](./evidencia/corridas.txt) |
| H1.S2.M3 | Cuatro mutaciones, las cuatro en rojo y revertidas | `e2eTest` con cada una | PASS · [mutaciones.txt](./evidencia/mutaciones.txt) |
| H1.S2.M4 | Regresión | `spotlessCheck`, `testBarrido`, cuatro clases de integración y dos unitarias | PASS, 30 de integración y 13 unitarias · [corridas.txt](./evidencia/corridas.txt) |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
```text
Sin la clase nueva:
BUILD SUCCESSFUL in 9s
MAL  :servicios:nucleo-financiero: 0 prueba(s) de punta a punta ejecutada(s)
ok   :plataforma:comun-mensajeria: 1 prueba(s) de punta a punta ejecutada(s)
guardian rc=1

Con la clase:
ok   :servicios:nucleo-financiero: 2 prueba(s) de punta a punta ejecutada(s)
ok   :plataforma:comun-mensajeria: 1 prueba(s) de punta a punta ejecutada(s)
```

| Mutación | Qué rompe | Cómo da rojo |
|---|---|---|
| A · la transferencia ignora la clave ya usada | idempotencia | esperaba 201, llegó 409: la base frena el duplicado |
| B · no se comprueba la firma del recibo | vía verificada | esperaba `AP-CU10-05`, no hubo error: acreditó |
| C · el evento de transferencia se emite dos veces | un evento por operación | esperaba 1 en Kafka, había 2 |
| D · el asiento lleva el doble del importe | libro mayor | esperaba 120.35, había 240.70 en cada lado |

### Los cinco puntos de dinero (regla 91.6)
1. **Asientos**, tal como los exige la prueba:
   - carga: `ACTIVO debe=500.10 haber=0.00` / `PASIVO debe=0.00 haber=500.10`;
   - transferencia: `PASIVO debe=120.35 haber=0.00` / `PASIVO debe=0.00 haber=120.35`.
2. **Idempotencia:** el pedido de carga, la acreditación, la transferencia y el pedido de reversa se repiten y devuelven el mismo identificador. La firma de la reversa también se repite. Los saldos y la cantidad de transacciones no cambian.
3. **Cuadre:** `SUM(haber - debe)` de `movimiento_contable` en la cuenta de saldos de usuarios, menos lo que había al empezar, es igual a la suma de las dos billeteras. Se comprueba después de cada paso.
4. **Reversa:** el contra-asiento tiene las dos líneas del original dadas vuelta, y el original sigue estando.
5. **Redondeo:** ninguna operación de este recorrido divide importes, así que no hay residuo. Los importes van como texto y `BigDecimal`.

## No cubierto
- El trabajo en GitHub Actions. Además, solo corre al empujar a `dev` o a mano: en un PR no protege.
- Los servicios `identidad`, `grupos` y `tarifas` de verdad. Son dobles: tokens y claves públicas (`EmisorDeEvidenciaDePrueba`), alias y tarifas (`OtrosServicios`).
- El banco y un proveedor de pagos real. El proveedor es el proceso de `herramientas/proveedor_simulado`.
- Caída de Kafka a mitad del recorrido, y pedidos simultáneos: las repeticiones son una detrás de otra.
- No se corrió la suite de integración completa del módulo, ni `SegundoFactorStepUp*` y `CU11RetiroConStepUpLigadoTest`, que usan el ayudante al que se le agregó un método.

## Desvíos del plan
- La base común quedó en `BaseDeRecorrido` para no pasar de 300 líneas por archivo.
- La mutación C se repitió: en la primera corrida el demonio de Gradle murió por falta de memoria en la máquina y ese resultado no vale.

## Riesgos residuales
- El relevo del outbox es «al menos una vez». La prueba exige un solo mensaje por operación con todo sano; un corte entre publicar y marcar puede repetirlo, y lo absorbe el consumidor.

## Decisiones y ambigüedades
- La carga se confirma consultando al proveedor y verificando la firma de su respuesta: el servicio no tiene webhook de recargas.
- El relevo viene apagado en las pruebas (`SinRelevoEnPruebas`); acá se enciende. También se crea el tema de sesiones cerradas, que en un despliegue crea `identidad`.
