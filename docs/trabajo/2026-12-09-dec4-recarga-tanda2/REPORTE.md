# Reporte — dec4: recarga simulada y cierre de tanda2 (productores reales del sello)

> **AVANCE: 6 / 10 — 60,0 %.** Cerré el sello de transparencia con productores y adaptador reales (H1, 5 microtareas) y el recuento de los planes (H3.S1.M4). Las otras 4 siguen abiertas con causa: 3 BLOQUEADAS (2 por decisión de negocio que no puedo tomar, 1 por falta de dispositivo/stack en este entorno) y 1 A MEDIAS que exige a Pablo en persona (iPhone).

- Fecha: 2026-12-09 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec4-recarga-tanda2-20261209` (desde `origin/dev` 91187c954, con `origin/dev` mergeado al final sin conflictos)
- Peldaño de evidencia alcanzado: **`TESTED`** en nucleo-financiero, aportes y transparencia (tests dirigidos contra PostgreSQL 16 real y servidores HTTP reales). **No `VERIFIED`**: nunca estuvieron los tres procesos arriba a la vez. Sin cambio visual: la prueba visual no aplica.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | nucleo-financiero publica `consultarHechosDelGrupo` (solo `SERVICIO_TRANSPARENCIA`) | `:servicios:nucleo-financiero:webTest --tests '*HechosDelGrupoPactoWebTest'` · `integrationTest --tests '*HechosDelGrupoRepositorioTest'` | 4/0 y 4/0 · `evidencia/H1S1M1-productor-hechos.txt` |
| H1.S1.M2 | aportes publica `consultarExcepcionesDelGrupo` (R-BIL-12) | `:servicios:aportes:webTest --tests '*ExcepcionesDelGrupoPactoWebTest'` · `integrationTest --tests '*CU72ExcepcionesDelGrupoTest'` | 4/0 y 3/0 · `evidencia/H1S1M2-productor-excepciones.txt` |
| H1.S2.M1 | `HechosDelMayorPorHttp`: credencial de servicio, timeout, circuito, falla cerrado | `:servicios:transparencia:test --tests '*HechosDelMayorPorHttpTest'` | 5/0 |
| H1.S2.M2 | caso de uso real + adaptador real + PostgreSQL real, con los dueños apagados | `integrationTest --tests '*SelloDelMayorRealResilienciaTest'` | 3/0 |
| H1.S2.M3 | ruta `sellarBloqueDesdeElMayor` (`sellarBloque` deprecada) y variables de la cuenta de servicio en `generar_compose.py` | `webTest --tests '*SelloDesdeElMayorWebTest'`; `test`+`webTest`+`integrationTest` de transparencia | 4/0; 286/0 · `evidencia/H1S2-consumidor-transparencia.txt` |
| H3.S1.M4 | recuento de los planes | `python3 .claude/hooks/plan_status.py --path <PLAN>` | l3l5 20/32 · dec3-tanda2-2 7/8 · l2 25/27 · recarga 32/55 · cierre-tanda2 1/5 |

Efecto sobre las filas que me asignaron: **l3l5 H1.S2.M6 → HECHO** y **dec3-tanda2-2 H1.S1.M7 → HECHO**. La parte «disparo programado» de M6 se separó en la fila nueva **l3l5 H1.S2.M13** (TODO) en vez de forzar HECHO.

## A medias
### H3.S1.M3 — recarga H7.S2.M4 (recorrido desde la app en TEST, con capturas)
- Qué anda: el recorrido por API en TEST con la cuenta sintética (pedir → pago de prueba → saldo 0,00 → 25,00, una vez), ya en `evidencia/cierre-1208-recarga-en-vivo-test.txt`.
- Qué no anda: no hay capturas desde la app.
- Qué falta exactamente: correr el recorrido en TestFlight o emulador y adjuntar capturas. Es de Pablo en persona (iPhone); queda como está.
- Dónde quedó: sin cambios.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H2.S1.M1 (= l2 H1.S2.M7, dec3 H1.S1.M4) | BLOQUEADO · DECISION_REQUIRED | Contabilidad/Pablo definen las cuatro cifras de la disolución y la prelación (ver Decisiones). SIMULACION-65 ya corrida en dec3 (3/0). |
| H3.S1.M1 (= recarga H4.S3.M3) | BLOQUEADO · DECISION_REQUIRED | Pablo/Justin: valor del «saldo máximo» y desenlace del pago que lo excede. Los otros 8 escenarios están hechos (10/0). |
| H3.S1.M2 (= recarga H7.S2.M3) | BLOQUEADO · entorno | Un runner con Flutter + Patrol + emulador y el stack local o TEST. SIMULACION-65 ya corrida (h5s1m5, h5s2m34). |
| l3l5 H1.S2.M13 (nueva) | TODO | Evento del periodo cerrado/entrega/disolución, consumidor idempotente en transparencia y su prueba con el dueño apagado. |
| l3l5 H1.S2.M12 | BLOQUEADO · DECISION_REQUIRED (Pablo) | Quién actúa por un anunciante. No es mía; queda como está. |

## Evidencia
Todo en [`evidencia/`](./evidencia/). Resumen literal:

```text
$ ./gradlew :servicios:{nucleo-financiero,aportes,transparencia}:spotlessCheck ...:testBarrido   (post-merge con origin/dev) -> exit 0
$ ./gradlew :servicios:nucleo-financiero:webTest --tests '*HechosDelGrupoPactoWebTest' :servicios:aportes:webTest --tests '*ExcepcionesDelGrupoPactoWebTest' :servicios:transparencia:webTest :servicios:transparencia:test --tests '*HechosDelMayorPorHttpTest' -> exit 0
$ ./gradlew :servicios:nucleo-financiero:integrationTest --tests '*HechosDelGrupoRepositorioTest' ... :servicios:aportes:integrationTest --tests '*CU72ExcepcionesDelGrupoTest' ... :servicios:transparencia:integrationTest --tests '*SelloDelMayorRealResilienciaTest' '*SelloDesdeElMayorResilienciaTest' '*ArranqueTest' -> exit 0
HechosDelGrupoRepositorioTest 4/0 · LibroDelPeriodoRepositorioTest 3/0 · CU72ExcepcionesDelGrupoTest 3/0 · CU51RecaudoDiarioTest 5/0
SelloDelMayorRealResilienciaTest 3/0 · SelloDesdeElMayorResilienciaTest 3/0 · ArranqueTest 1/0
(antes del merge) transparencia test+webTest+integrationTest 286/0 · nucleo-financiero webTest 169/0 · aportes webTest 128/0
$ python3 scripts/verificar_criterios.py -> Sin divergencias entre la boveda y el codigo.
generar_semillas/postman/catalogo_operaciones/compose(+--coolify)/generateOpenApiClients/simulado build -> git status limpio tras el merge
```

**Evidencia 98.8 (cruce de servicios):**
1. Saltos: `transparencia → nucleo-financiero` (hechos) y `transparencia → aportes` (excepciones), paralelos y sin encadenar; ninguno llama a un tercero.
2. Prueba de contrato: pactos `transparencia-nucleo-financiero-hechos-del-grupo` y `transparencia-aportes-excepciones-del-grupo`; lado productor (`HechosDelGrupoPactoWebTest`, `ExcepcionesDelGrupoPactoWebTest`) y consumidor (`HechosDelMayorPorHttpTest`), ambos 4/0 y 5/0.
3. Duplicado: las dos lecturas son de solo lectura, el efecto no se duplica. El sello en sí no cambió su idempotencia (ver No cubierto).
4. Dueño caído: **servidor HTTP real apagado** en `SelloDelMayorRealResilienciaTest` y `HechosDelMayorPorHttpTest.caida` (circuito OPEN tras la ventana). No es un contenedor apagado.
5. Traza con `correlationId` cruzando servicios: **no ejercitada** (ver No cubierto).
6. Inconsistente si falla en el medio: nada; la lectura va antes de abrir la transacción de sellado y un fallo no escribe (la prueba comprueba 0 bloques).

**Regla 91.6:** el cambio lee el mayor, no calcula, mueve ni deduce importes. Asientos generados: ninguno. Idempotencia/reversa/redondeo: no aplican. Lo que sí se verificó: el importe viaja como cadena de dos decimales con su moneda (`debe.BOB`), y las monedas nunca se suman (un asiento no mezcla monedas, R-AUD-12, comprobado contra la base).

**Seguridad (90.6):** amenaza: un llamador forja los hechos que el sello firma, o un servicio no autorizado lee el mayor/aportes. Control: `@Permiso("SERVICIO_TRANSPARENCIA")` más repetición por rol en el caso de uso (`ConsultarHechosDelGrupo`, `ConsultarExcepcionesDelGrupo`); el cuerpo nuevo no acepta hechos (400). Test negativo: 403 para `SERVICIO_ERP`, `SERVICIO_ENTREGAS`, `CONTABILIDAD`, `BACKOFFICE`, `PARTICIPANTE`, sin permisos; 401 sin token. Riesgo residual: la cuenta de servicio no se aprovisionó en TEST.

**Deriva de esquema (97.2):** no cambié esquema ni semillas de catálogo salvo el rol `SERVICIO_TRANSPARENCIA` (una fila en `10-roles-y-permisos`, generada desde `infra/seeders`). No toqué la base fuera de lo generado.

## No cubierto
- Los tres procesos (transparencia, nucleo-financiero, aportes) arriba a la vez, y la cuenta `SERVICIO_TRANSPARENCIA` en TEST (el script de aprovisionamiento la contempla; no se ejecutó).
- Traza distribuida con `correlationId` y la prueba con un contenedor apagado (se apagó un servidor HTTP).
- Idempotencia del propio `sellarBloqueDesdeElMayor` ante un reintento con la misma `Idempotency-Key`: heredada de CU-72, no la probé.
- `integrationTest` completo de nucleo-financiero y aportes (corrí solo las clases dirigidas y las vecinas); regresión completa de módulos.
- `flutter analyze`/`flutter test`, `test:e2e`, `humo:recorrido`: no hay Flutter ni dispositivo ni stack.
- Cliente Angular de nucleo-financiero/aportes/transparencia: los generadores corrieron; no lo compilé en un front.

## Desvíos del plan
- El plan tenía 4 microtareas de código; terminé con 5 al descubrir que faltaba un productor (aportes, para las excepciones de conciliación). Se registró en el plan.
- Los tests de integración míos fallaron cuatro veces por mi fixtura (FK a grupo, REVERSADO enlazado, un asiento no mezcla monedas, estado de pago válido) y se corrigió **la fixtura**, sin tocar aserciones de producto.
- `gradlew.bat`: el árbol traía solo un cambio de fin de línea (CRLF). Lo guardé en `git stash` ("gradlew.bat crlf previo a sesion") y tomé la versión de `origin/dev`; el stash sigue disponible.
- Un `git checkout -f` fue bloqueado por el clasificador del entorno y no se reintentó: se usó stash + `switch --merge`.

## Riesgos residuales
- Hecho = asiento con origen PAGO/ENTREGA/COBERTURA. El resto de los asientos (AJUSTE, COMISION, BILLETERA, DEPRECIACION_ACTIVO, COBRO_CXC, FACTURA_PROVEEDOR) **no entra al sello**. Un periodo con solo ajustes se rechaza como «bloque vacío» (AP-CU72-06).
- `sellarBloque` (hechos en el cuerpo) sigue vivo y deprecado: quien tenga `CADENA_SELLAR` aún puede sellar lo que mande. Ningún cliente del monorepo lo llama (grep vacío en `apps/` y `packages/`); falta que Pablo fije la fecha de retiro.
- Sin credencial cargada, transparencia arranca y responde 503 al sello (falla cerrado); no es un arranque fallido.

## Decisiones y ambigüedades
- **Qué es un «hecho» sellable** (a confirmar con Pablo/Contabilidad): se tomó el catálogo cerrado `registro_sellado` (97.4.7) y se filtró el mayor a sus tres tipos con origen. Para sellar otros asientos hay que ampliar el CHECK por el modelo. Citas: regla 97.5.2 (no inventar relaciones de catálogo).
- **Cifras de la disolución (CU-67)** — pregunta a Contabilidad/Pablo: (1) «recibido» ¿es la entrega neta o la bolsa bruta con deducciones (D23)? (2) «aportado» ¿incluye recargos y lo cubierto por el fondo (D24)? (3) «masa disponible» ¿es el saldo de la billetera del grupo o una suma del mayor? (4) ¿se implementa la prelación del CU-67 (deudas propias, reposición al fondo, costos, devolución a prorrata, remanente) o el cálculo simple aportado−recibido? Sin eso no escribo tres lecturas de dinero (97.5.4, 91.1).
- **EXCEDE_SALDO_MAXIMO** — pregunta a Pablo/Justin: valor del límite y desenlace. D1–D32 no lo cubren (D32 son parámetros de tarifa).
- Plazo de retiro de `sellarBloque`: lo fija Pablo (98.1.3 pide fecha declarada; no inventé una).
- Disparo programado del sello: cadencia/eventos a definir con quien dueña el cierre de periodo (grupos). Fila nueva H1.S2.M13.
