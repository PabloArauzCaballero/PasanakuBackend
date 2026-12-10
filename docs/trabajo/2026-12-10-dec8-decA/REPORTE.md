> **AVANCE: 4 / 5 filas de mi lista en HECHO — 80,0 %** (H1.S2.M7 de tanda2-l2, H1.S1.M4 de dec3-tanda2-2, H2.S1.M1 de dec4-recarga-tanda2 y H1.S1.M6 de dec7-tanda2-b; la quinta, H1.S1.M4 de dec5-tanda2, queda A MEDIAS: su parte de disolución está cerrada pero la fila agrupa la parte del anunciante, que cierra decB). Las cinco son la misma obra (CU-67). Sin filas nuevas.

- Fecha: 2026-12-10 · Plan: [PLAN.md](./PLAN.md) (una línea, sin microtareas; el estado vive en los 5 planes de origen) · Rama: `claude/dec8-decA-20261210` (sobre `pablo/tren3-20261210`)
- Peldaño de evidencia alcanzado: **`VERIFIED` para las lecturas y el consumidor contra PostgreSQL real y servidores locales por HTTP**; **no `REGRESSION_VERIFIED` de todo el sistema** (ver «No cubierto»). Dueños simulados: ninguno en las lecturas (tienen su prueba con base real); en la disolución completa los tres dueños son **dobles de red declarados** (regla 65), cada uno con su propia prueba real.

## Decisión registrada — «Pablo, 2026-12-10» (CONFIRMADA, ya no es supuesto)
Cifras de disolución del CU-67, según la decisión de Pablo del 2026-12-10:
1. **«recibido» = entrega neta** (D23): `monto_neto_a_entregar` de las entregas efectivamente `ENTREGADA` o `CONFIRMADA`; nunca la bolsa bruta.
2. **«aportado» = aportes cobrados y confirmados, SIN recargos ni cobertura del fondo** (D24): pagos `ACREDITADO` (estado vigente por historial) de obligaciones `APORTE_PERIODICO`, canal distinto de `FONDO_GARANTIA`.
3. **«masa» = suma desde el mayor** (regla 91.1.5), nunca el saldo de la billetera: `haber − debe` de los asientos no borrador del grupo en las cuentas lógicas `SALDO_GRUPOS` y `POZO_GRUPO`.
4. **Prelación**: cálculo simple `aportado − recibido` por cupo, sin prelación especial (si Contabilidad pide otra, se cambia después).

## Completado
| ID | Qué se logró (observable) | Comando de verificación | Resultado |
|---|---|---|---|
| tanda2-l2 H1.S2.M7 | Garantía disuelve con las cifras de aportes, entregas y el mayor (no las del cuerpo) vía `CifrasDeLosDuenosPorHttp`; tres lecturas de servicio con pacto | `./gradlew :servicios:garantia:integrationTest --tests '*DisolucionConCifrasRealesResilienciaTest'` | PASS 4/0 · [evidencia](./evidencia/pruebas-cu67-cifras-de-duenos.txt) |
| dec3-tanda2-2 H1.S1.M4 | Mismo cierre: el doble de tres niveles de dec3 sigue 3/0 y ahora existe la integración real contra los tres dueños | `./gradlew :servicios:garantia:test :servicios:garantia:webTest :servicios:garantia:integrationTest` | PASS 113/0 + 78/0 + 188/0 |
| dec4-recarga-tanda2 H2.S1.M1 | Los tres productores con su pacto (`garantia-aportes-aportado-del-grupo`, `garantia-entregas-recibido-del-grupo`, `garantia-nucleo-financiero-masa-del-grupo`) | `./gradlew :servicios:{aportes,entregas,nucleo-financiero}:webTest --tests '*DelGrupoPactoWebTest'` | PASS 5/0 + 5/0 + 5/0 |
| dec7-tanda2-b H1.S1.M6 | Decisión registrada e implementada en los tres productores | ver arriba | PASS |

Productores (cada uno con sus tres niveles: correcto / límite / inválido):
- aportes `GET /aportes/grupos/{grupoId}/aportado-por-participante` — `CU67AportadoDelGrupoTest` (PostgreSQL real) 4/0; `AportadoDelGrupoPactoWebTest` 5/0.
- entregas `GET /entregas/grupos/{grupoId}/recibido-por-participante` — `CU67RecibidoDelGrupoTest` (PostgreSQL real) 4/0; `RecibidoDelGrupoPactoWebTest` 5/0.
- nucleo-financiero `GET /contabilidad/grupos/{grupoId}/masa` — `MasaDelGrupoRepositorioTest` (PostgreSQL real) 4/0; `MasaDelGrupoPactoWebTest` 5/0.
- Los tres: solo `SERVICIO_GARANTIA` (otras identidades → 403, sin token → 401; prueba negativa real con la ruta literal, **sin tocar `EXCEPCIONES`** de `verificar_matriz_negativa.py`: los huecos bajaron de 15 a 12, los 12 son de otros servicios y ya estaban).
- Consumidor: `CifrasDeLosDuenosPorHttpTest` 7/0 (los ejemplos de los tres pactos, otro grupo, total que no suma, participante repetido, negativo, moneda mixta, masa ausente o negativa, sin credencial, cada dueño caído, circuito por dueño).

Prueba de duplicado/idempotencia, caída de cada dueño y cuadre: ver [consultas-y-cuadre-91-6.txt](./evidencia/consultas-y-cuadre-91-6.txt) (los cinco puntos de la regla 91.6).

## A medias
### dec5-tanda2 H1.S1.M4 — fila agrupada «DECISION_REQUIRED de negocio» (solo la parte de disolución es mía)
- Qué anda: la parte de disolución del CU-67 (decisión de Pablo 2026-12-10 implementada: tres productores con pacto, consumidor, `DisolucionConCifrasRealesResilienciaTest` 4/0 y el resto de la evidencia de arriba).
- Qué no anda: la parte del anunciante (quién actúa por un anunciante) y los códigos que reemplazan a las cuentas 9.x siguen sin decisión; no son de esta sesión.
- Qué falta exactamente: que la sesión decB cierre la parte del anunciante (y Contabilidad confirme los códigos 9.x); entonces la fila se cierra sin tocar la disolución.
- Dónde quedó: rama `claude/dec8-decA-20261210`; compila y sus pruebas pasan. Marcarla HECHO desde acá habría sido cerrar trabajo ajeno.

## Pendiente
Ninguna fila de mi lista sin tocar.

## Evidencia
```text
$ python3 scripts/verificar_criterios.py       -> Sin divergencias entre la boveda y el codigo.
$ python3 scripts/verificar_matriz_negativa.py -> exit 0 (TOTAL con=280 huecos=12; antes con=277 huecos=15)
$ python3 scripts/verificar_boveda.py          -> TODO OK
$ ./gradlew testBarrido                         -> BUILD SUCCESSFUL (tamano-archivo: AportesController se partio para no pasar de 300 lineas)
$ ./gradlew spotlessApply                       -> sin diferencias pendientes
$ python3 scripts/generar_gateway.py --verificar -> exit 0
generar_catalogo_operaciones.py · generar_postman.py · catalogo_de_datos.py --escribir -> regenerados y commiteados (sin diff al final)
Regresion (una por modulo, de a una, base PostgreSQL 16 rehecha antes de cada modulo):
  garantia   test 113/0 · webTest 78/0 · integrationTest 188/0
  aportes    test 106/0 · webTest 134/0 · integrationTest 295/0
  entregas   test 73/0  · webTest 122/0 · integrationTest 243/0
  nucleo-fin test 151/0 · webTest 161/0 · integrationTest 697 tests, 6 FALLAN (ENVIRONMENT, ver Desvíos): CU40Test#R-LIM-01, CU13PactoInversionesTest#cuadre y 4 de AutorizacionNegativaTest (RLS). Ninguna toca esta obra y fallan igual en `origin/pablo/tren3-20261210` sin mis cambios (evidencia/baseline-nucleo-sin-mis-cambios.txt)
```
Índice: `evidencia/pruebas-cu67-cifras-de-duenos.txt` (casos por prueba) y `evidencia/consultas-y-cuadre-91-6.txt` (91.6).

## No cubierto
- **Mapeo contable A5 (Contabilidad)**: `SALDO_GRUPOS` tiene mapeo en BOB pero `POZO_GRUPO` no tiene valor por omisión (solo el mapeo sintético de TEST). Con ambas cuentas sin mapear la lectura de la masa **no informa la moneda** y garantía responde 503: no se inventó una cuenta (97.5.4). Qué cuentas componen exactamente «la masa» (¿solo `SALDO_GRUPOS` + `POZO_GRUPO`?) y si se suman sin doble conteo lo confirma Contabilidad. **Supuesto a confirmar con Pablo/Contabilidad.**
- **El controlador `iniciarDisolucion` sigue aceptando las cifras en el cuerpo** (contrato aditivo, tal como decidió Pablo): `CU67DisolverConCifrasDeSusDuenos` + `CifrasDeLosDuenosPorHttp` están implementados, probados y registrados como bean, pero ninguna ruta pública los invoca todavía; conectarlos y retirar el cuerpo es el contrato 3.0.0 (rompe consumidores) y requiere coordinar orden de despliegue.
- Un solo grupo con **una sola moneda con actividad** (si hay BOB y USD con movimiento, falla cerrado: no se suman monedas).
- No se ejercitó el HTTP real entre los servicios levantados (tres JVM): la integración de punta a punta es contra servidores locales con la forma de los pactos. No se apagó un contenedor real (98.8.4): se apagó el doble de red de cada dueño. No hay traza con `correlationId` cruzando los tres (no se levantó el stack).
- Ejemplos del servidor simulado (`packages/simulado`) y cliente Dart no regenerados: `yarn` 4 / Corepack no está disponible sin red en este contenedor. Los gates pedidos de la tanda no los incluyen.
- Despliegue: variables `URL_ENTREGAS` y `URL_NUCLEO_FINANCIERO` ahora las usa garantía (compose regenerado); falta la credencial `SERVICIO_GARANTIA` en el entorno donde se encienda.
- El acceso a las lecturas por `SERVICIO_GARANTIA` no deja todavía rastro de auditoría de lectura separado (90.2.7): las rutas devuelven cifras agregadas por participante (identificadores, sin nombres ni cuentas).

## Desvíos del plan
- `AportesController` pasó de 277 a 310 líneas y el barrido (`tamano-archivo`) lo rechazó: la ruta nueva vive en `RutasDelAportadoParaGarantia` (misma técnica que ya usaban `RutasDeObligacionesDelParticipante` y `RutasDelLibroParaErp`).
- La primera corrida de `aportes:integrationTest` dio 288 fallos por **ENVIRONMENT** (no producto): reproducido, la base de prueba compartida quedó con grupos retenidos por billeteras `GRUPO` de las pruebas de nucleo-financiero y `DELETE FROM grupos.grupo` fallaba. Con la base rehecha antes de cada módulo (CI usa una por servicio): 295/0.

- `nucleo-financiero:integrationTest`: 697 tests, 6 en rojo, **clasificados ENVIRONMENT con reproducción**: las mismas clases (`CU40Test`, `CU13PactoInversionesTest`, `AutorizacionNegativaTest`) fallan en un checkout limpio de `origin/pablo/tren3-20261210` SIN mis cambios, contra la misma base (usuario `pasanaku` es superusuario: salta las políticas RLS y `fn_lim_evaluar` no se resuelve con el rol de prueba). No se tocaron ni se debilitaron. **Esto significa que el módulo nucleo-financiero NO queda `REGRESSION_VERIFIED`**: la regresión de ese módulo debe correrse en CI con la base por servicio.

## Riesgos residuales y deuda
- La suma de la masa depende del mapeo contable (A5): hoy, sin ese mapeo definitivo, la disolución real no se puede calcular en producción (falla cerrado, que es lo seguro).
- Sin prelación: si hay deudas propias, reposición al fondo y costos, la liquidación `aportado − recibido` no las descuenta (decisión de Pablo; revisable).
- Tres saltos en serie desde garantía (cada uno con timeout y circuito): latencia aditiva en una operación poco frecuente; no es una cadena (los dueños no se llaman entre sí).

## Decisiones y ambigüedades
- Decisión de Pablo 2026-12-10 (confirmada, ver arriba). Suposiciones mías, **a confirmar con Pablo/Contabilidad**: (a) las cuentas lógicas de la masa son `SALDO_GRUPOS` y `POZO_GRUPO` (las dos que ya usa el mayor para el dinero del grupo); (b) «recibido» cuenta entregas `ENTREGADA` y `CONFIRMADA` (no `AUTORIZADA`/`EN_PROCESO_DESEMBOLSO`); (c) «aportado» solo `APORTE_PERIODICO`, excluyendo reposiciones, aportes al fondo y comisiones.
- Códigos de error nuevos (`AP-CU67-21/22/23`, defensa en profundidad de la identidad de servicio en cada dueño).
