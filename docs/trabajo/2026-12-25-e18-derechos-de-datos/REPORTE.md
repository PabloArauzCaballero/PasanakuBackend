> **AVANCE: 14 / 14 — 100 %.**

# Reporte — Pedir y atender los derechos sobre datos personales (CU-07, condición 247, E18)

- Fecha: 2026-12-26 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e18-derechos-de-datos-20261225`, sobre `dev`
- Peldaño de evidencia: REGRESSION_VERIFIED en local. No se probó en un servidor. Va a PRODUCCIÓN, después de TEST.

Una persona pide desde la app ver, corregir, llevarse, oponerse o borrar sus datos, y ahí ve el plazo y la respuesta. Cumplimiento
trabaja una cola en el backoffice. Borrar exige dos personas, y la solicitud queda en proceso hasta que conste que se hizo.
La ejecución en cada servicio es la condición 248: acá va su [diseño](./DISENO-ejecucion-del-borrado.md), sin código.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | El titular sale de la sesión; repetir la clave devuelve el mismo pedido; uno abierto por derecho (AP-CU07-04) | `:servicios:auditoria:integrationTest --tests '*CU07*'` | PASS |
| H1.S1.M2 | Cada uno ve lo suyo; la base no le deja escribirlo | `… --tests '*AtenderDerechos*'` | PASS |
| H1.S1.M3 | 401 sin token, 403 sin el permiso propio, en las ocho operaciones | `:servicios:auditoria:webTest --tests '*Derechos*'` | PASS |
| H1.S2.M1 | «Mis datos» en el perfil, con cargando, vacío, error y lista | `bash apps/movil/scripts/test_front.sh` | PASS |
| H1.S2.M2 | Cada error en su campo, sin doble envío, lo escrito no se pierde | el mismo | PASS |
| H1.S2.M3 | Antes de pedir borrar dice qué se guarda, cuánto y por qué | el mismo | PASS |
| H2.S1.M1 | Cola por vencimiento, de a páginas, con la persona enmascarada | `… --tests '*AtenderDerechos*'` | PASS |
| H2.S1.M2 | Abrir una solicitud deja rastro de quién la abrió | `… --tests '*CU07*'` | PASS |
| H2.S1.M3 | Responder cierra una vez; nadie atiende la propia | `… --tests '*AtenderDerechos*'` | PASS |
| H2.S1.M4 | Pantalla de cola, detalle, respuesta y las dos firmas | `corepack yarn test:front`, `test:a11y`, `playwright test e2e/visual-derechos-de-datos` | PASS |
| H2.S1.M5 | Una propone y otra confirma; sin constancia no se cierra como cumplido, ni por el servicio ni por la base (R-SEG-23) | `… --tests '*CU07*' --tests '*AtenderDerechos*'` | PASS |
| H2.S1.M6 | Ni el servicio ni el dueño de la base pueden quitar una confirmación, cambiar lo que se pidió o borrar una solicitud (R-SEG-23) | `… --tests '*AtenderDerechos*'` | PASS |
| H2.S1.M7 | La respuesta se elige de una lista con texto fijo; la nota interna no le llega a la persona | el mismo y `webTest --tests '*Derechos*'` | PASS |
| H3.S1.M1 | Diseño de la ejecución: evento, constancia por servicio, qué se conserva, reintentos y prueba de integridad | `python3 scripts/verificar_boveda.py` | 0 fallas |

## A medias
ninguna

## Pendiente
ninguna dentro de este plan. La ejecución del borrado (248) se reparte después de TEST.

## Evidencia
- [`evidencia/pruebas.txt`](./evidencia/pruebas.txt) y [`evidencia/esquema.txt`](./evidencia/esquema.txt).
- Capturas miradas: 30 de la app y 54 del backoffice, en tres anchos y dos temas. No están en el repo; van como artifact cuando haya PR.

### Quién pierde y quién gana acceso
- `POST /auditoria/derechos` pasa de `DATOS_SENSIBLES_LEER` a `DERECHOS_DATOS_ATENDER`. **PUNTO_RECLAMO, RISK_ANALYST y FRAUD_ANALYST dejan
  de poder cargar una solicitud.** Fue decisión de la orquestadora: atiende solo Cumplimiento.
- Lo reciben OFICIAL_CUMPLIMIENTO, ANALISTA_CUMPLIMIENTO, COMPLIANCE_MANAGER y COMPLIANCE_ANALYST. Es un permiso de riesgo ALTO: dar un
  cargo que lo tiene pasa por dos personas.
- `matriz-de-roles.spec.ts` sigue en verde.

### Seguridad (regla 90.6)
| Amenaza | Control | Prueba |
|---|---|---|
| Ver o cambiar el pedido de otra persona | El titular sale del token; la base solo le deja leer lo suyo | `AtenderDerechosRepositorioTest`, con el rol del servicio |
| Que una sola persona borre los datos de alguien | Dos firmas distintas, ninguna del titular, exigidas por la base | `CU07RechazosTest` |
| Decirle a alguien que se borró sin que haya pasado | La base no deja cerrar sin la constancia | `AtenderDerechosRepositorioTest` |
| Que la cola muestre de más | Persona enmascarada y sin su texto; abrir deja rastro | `DerechosControllerWebTest`, `CU07Test` |
| Que la respuesta delate una revisión | Texto fijo, igual para todos en ver y llevarse; la persona no recibe el registro de accesos ni la nota interna | `AtenderDerechosRepositorioTest`, `DerechosControllerWebTest` |
| Que alguien quite una firma en la base | El disparador lo rechaza, también al dueño | `AtenderDerechosRepositorioTest` |

Riesgo residual: la copia de los datos se arma y se entrega a mano, y ahí puede ir algo de más; el paquete automático tiene que probarse con dos personas, una con un caso reservado y otra sin. Lo que escribe la persona es texto libre y puede traer datos de más; solo lo ve quien abre la solicitud.

## No cubierto
- Todo junto en un servidor.
- El paquete de datos de «ver» y «llevarme mis datos» lo arma una persona; no hay descarga automática.
- La persona no recibe un aviso cuando se le contesta: lo ve al entrar a «Mis datos».

## Desvíos del plan
- H2.S1.M6 y M7 salieron de la revisión de R4 (2026-12-26). El diseño de la 248 va por su tercera versión, con R3 y R4.
- Se sumó H2.S1.M5 (dos firmas y constancia) y H3 (diseño) por decisión de la orquestadora.
- El plan preveía `DATOS_SENSIBLES_LEER`; se hizo un permiso propio.

## Riesgos residuales
- Un borrado aprobado queda en proceso hasta que exista la 248. Si el plazo de 15 días hábiles vence antes, la solicitud se ve vencida. Por
  eso la 248 tiene que salir antes, o junto, con esta en PRODUCCIÓN.

## Decisiones y ambigüedades
| Tema | Supuesto tomado | A quién confirmar |
|---|---|---|
| Plazo de 15 días hábiles | Compromiso de AportaYa, sin norma citada | Legal |
| Qué se conserva, cuánto y con qué base | Lo que dice el catálogo de retención | Legal |
| Quién atiende | Solo Cumplimiento, provisorio | Orquestadora |
