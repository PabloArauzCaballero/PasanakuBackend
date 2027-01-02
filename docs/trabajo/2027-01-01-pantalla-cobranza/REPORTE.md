# Reporte — pantalla para levantar una restricción de cobranza y cierre de filas

> **AVANCE: 17 / 17 — 100 %.**

- Fecha: 2027-01-01 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-pantalla-cobranza-20270101` · PR 1292 (borrador)
- Peldaño: `VERIFIED` en la pila de GitHub Actions (servicios reales y base desechable; banco, correo y almacén son dobles). No es TEST.
- La CI del último commit se mira en el PR: no está en este archivo porque corre después de escribirlo.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1–M3 | Listado paginado y levantamiento acotado (garantia 7.7.0); otro cargo 403, sin sesión 401; rastro de lectura | `webTest`, `integrationTest` (`CU27CobranzaTest`), `curl` sin sesión | en verde; `listado=401 levantamiento=401` |
| H1.S1.M4 | Generados y gates del contrato | `scripts/regenerar.sh`, `scripts/verificar_*.py`, corrida 53172073262 | trabajos de servidor y contratos en verde |
| H1.S2.M1–M2 | Pantalla con motivo obligatorio, confirmación, sin doble envío, sus estados y vuelta a la página anterior si queda vacía | `restricciones-de-cobranza.spec.ts` | 13 en verde, con axe |
| H1.S2.M3 | Una sola definición de deuda viva (`DeudaRepositorio.VIVAS`) en la lista y en la consulta propia; castigada y sin confirmar se dicen como tales | `CU27DeudaDeLaRestriccionTest` | `evidencia/deuda-rojo-verde.txt` |
| H1.S2.M6 | Otro expediente abierto sin fila de deuda deja el total sin confirmar: nunca «sin deuda» | `CU27DeudaDeLaRestriccionTest` | rojo 2 sin el cambio; `*CU27*` 47 en verde |
| H1.S2.M7 | El aviso de la app dice lo dado por perdido y lo sin confirmar; promete «pagando» y ofrece pagar solo con `pagarLaLevanta` | `pantalla_mi_estado_montos_test.dart`, `restriccion_con_accion_test.dart` | en verde |
| H1.S2.M4 | Una restricción vencida no se levanta ni emite evento | `CU27CobranzaTest` | mismo archivo |
| H1.S2.M5 | Móvil, tablet y escritorio en claro y oscuro, sin desborde de la página; capturas miradas | `guiones/g7_cobranza.cjs`, corrida 53177486989 | `evidencia/g7-cobranza.txt` |
| H1.S3.M1–M2 | COLLECTIONS_AGENT y COLLECTIONS_MANAGER levantan, cada uno, la restricción de una persona distinta con deuda viva: importe en la lista y aviso en el diálogo | igual | `TAREA HECHA` los dos |
| H2.S1.M1 | MERCHANT_OPERATIONS: menú solo con Tablero | `g6_consulta.cjs` | `evidencia/g6-comercios.txt` |
| H2.S1.M2 | QA_ENGINEER ve cifras de tráfico por ruta con OpenTelemetry | `guiones/g8_sistemas.cjs` | `evidencia/g8-sistemas.txt` |
| H2.S1.M3 | Suite completa de la app en Linux (sobre `ff657ec07e`, corrida 53164013252) | `yarn workspace @aportaya/movil test:suite` | `evidencia/suite-app.txt` |
| H2.S1.M4 | Filas de los 37 cargos | diff | cada plan |

## A medias
ninguna

## Pendiente
Ninguna fila de este plan. `2026-12-27-tanda-seis` H1.S2.M4 no se tocó: pide un visto sobre un SHA que no quedó registrado.

## Evidencia
```text
g7      TAREA HECHA COLLECTIONS_AGENT · TAREA HECHA COLLECTIONS_MANAGER · lista con Bs 320,00 y Bs 510,00
rojo    con el comportamiento anterior: 12 pruebas, 7 fallan · con el cambio: *CU27* 44 pruebas, 0 fallas
sesión  listado=401 levantamiento=401
app     3532 tests passed, 4 skipped
```
Las capturas quedan en el artefacto `recorrido-cargos` de la corrida 53177486989; el repositorio no las versiona.

## No cubierto
- TEST, teléfono real, lector de pantalla.
- El aviso nuevo de la app no tiene captura ni golden propio: se probó con pruebas de pantalla.
- En la Mac, cuatro pruebas de `mi_cuenta_de_cobro_test.dart` fallan también sin los cambios de esta rama en la app; no se investigó la causa.
- En el recorrido no hubo deuda dada por perdida ni sin confirmar: se probaron contra la base y en el spec.
- En la Mac no corren las pruebas que piden Docker (Kafka, arranque); corren en la CI.
- El singular «1 restricción» se corrigió mirando las capturas; se probó en specs, no en un recorrido nuevo.
- Las tarjetas de tráfico y latencia de períodos cerrados del tablero de sistemas siguen «fuente no disponible»: se calculan al cerrar el día.

## Desvíos del plan
- Las precondiciones del recorrido se escriben por SQL en la base desechable, con los disparadores encendidos.
- El flujo de Actions del recorrido se usó desde la rama y se quitó: solo con `workflow_dispatch` no se podía correr fuera de la rama principal y dependía de guiones de carpetas de trabajo. Los guiones quedan como evidencia.
- La primera corrida del recorrido dio desbordes móviles intermitentes (109 px) al medir en medio del cambio de ancho; el guion ahora pide movimiento reducido y espera el repintado.
- La corrida 53172073262 falló en `flutter analyze` de un test de `diseno_flutter` que esta rama no toca; el mismo código analiza limpio en la Mac.

## Riesgos residuales
- A 768 px la columna fija de acciones de la tabla compartida tapa «Motivo» hasta desplazar en horizontal.
- La persona se muestra por identificador: es difícil de reconocer, a cambio de no mostrar nombre ni documento.
- La búsqueda es solo sobre la página cargada.
- `abonar` sigue sin alcanzar deudas `JUDICIALIZADA` (comportamiento previo, no es de esta pantalla).
- Sin fila de deuda el importe es el monto involucrado del expediente, sin descontar pagos que no hayan dejado fila.

## Decisiones y ambigüedades
- El alcance de la pantalla se decidió con criterio cerrado. A confirmar con el dueño.
- Nadie ve ni levanta su propia restricción. A confirmar con el dueño.
- En el menú, Reclamos pasó a un grupo «Reclamos y cobranza» para no pasar de ocho pestañas.
- La tarea de cada cargo se eligió por sus permisos; falta que Operaciones la confirme.
