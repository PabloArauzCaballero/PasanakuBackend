> **AVANCE: 6 / 6 — 100,0 %.** (microtareas de este plan: solo huecos de la matriz negativa). **En los planes de origen NINGUNA fila abierta cambió de estado**: `2026-10-08-endurecimiento-integral` sigue 102/118 y las demás siguen A MEDIAS/BLOQUEADO por lo que dice «A medias». `A MEDIAS` cuenta como no hecha.

- Fecha: 2026-12-10 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec5-resto-20261210` (desde `origin/pablo/tren-20261209`, con `origin/dev` mergeado sin conflictos)
- Peldaño de evidencia: **TESTED** para las 6 pruebas nuevas y el arreglo de garantía (tests dirigidos contra Postgres real o `webTest`). Nada llegó a `VERIFIED`/`REGRESSION_VERIFIED`: no se corrió la regresión completa de los módulos tocados ni el stack integrado.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Huecos de kyc, entregas y notificaciones (104→100). Detector reconoce `multipart()` como POST | `webTest`/`integrationTest` dirigidos + `verificar_matriz_negativa.py` | PASS · `evidencia/H1S1M1-matriz.txt` |
| H1.S1.M2 | inversiones y rutas públicas/catálogo con excepción declarada y motivo (100→89) | `integrationTest inversiones CU123Test` (7/7) | PASS · `evidencia/H1S1M2-matriz.txt` |
| H1.S1.M4 | **Hallazgo + arreglo**: `POST /cobranza/restricciones/{id}/levantamiento` exigía `GRUPO_ADMINISTRAR` (cualquier organizador podía levantar la restricción de cualquier deudor; el caso de uso no cruza la restricción con ningún grupo). CU-27 dice «cobranza o cumplimiento». Ahora `COBRANZA_GESTIONAR` | `webTest garantia` (70/70) | PASS · `evidencia/H1S1M3-levantar-restriccion.txt` |
| H1.S1.M5 | nucleo-financiero: cuenta bancaria de socio ajeno (404 AP-CU148-03 / 403 AP-CU149-02) y liberación de retención solo por servicio de entregas | `integrationTest CU149CuentaDelNegocioTest` (10/10) · `webTest CuentaPropiaWebTest` (5/5) | PASS · `evidencia/H1S1M5-nucleo-financiero.txt` |
| H1.S1.M6 | aportes: vínculos declarados a `obligacionAjena` (422 AP-CU21-06) y `webhookFirmaInvalida` (401); `cobroDeCuotaRetirado` excepción | `webTest aportes` (16 + 5) | PASS · `evidencia/H1S1M6-aportes.txt` |
| H1.S1.M3 | Triage del resto de filas (abajo) | — | este reporte |

Matriz negativa: **104 → 82 huecos** (`python3 scripts/verificar_matriz_negativa.py` → `TOTAL con=213 huecos=82`); tope bajado en `matriz-negativa-tope.json`.
Gates: `testBarrido` PASS en kyc, entregas, notificaciones, garantia, nucleo-financiero, aportes; `verificar_criterios.py` «Sin divergencias»; `catalogo_de_datos.py --escribir`, `generar_ddl`, `generar_catalogo_operaciones`, `generar_postman`, `generar_gateway` sin diff tras el commit (la colección de garantía se regeneró por el cambio de permiso y se commiteó).

## A medias
### Filas de origen (ninguna cambió; se declara por qué)
- **H3.S1.M4, H12.S1.M2, H12.S1.M4, H14.S1.M1, H14.S1.M4, H14.S1.M5, H16.S1.M2, H2.S1.M2 (dec3)** — Qué anda: lo ya registrado (stack de 15 servicios + Kong sano en dec4, `packages/simulado` 557/557, pausa `PILOTO_MAX_*=0` contra Postgres real). Qué no anda: el arnés `despliegue/ensayos/integracion/{mundo,acciones,h14,recorridos}.py` usa `garantia.capacidad_respaldo`, `reserva_respaldo`, `cobertura_respaldo`, retiradas por ADR-056; sin él no hay ciclo F01–F21. Qué falta exactamente: reescribir esos 4 archivos (≈1 400 líneas) al modelo vigente (fondo del grupo, aporte al fondo, devolución al cierre), con flujos nuevos que hay que derivar de ADR-056 y de los endpoints de garantía actuales; luego levantar el stack (`ciclo_central_stack.sh`; en este contenedor no hay imágenes ni caché de Gradle y `construir_imagenes.sh` falla por la CA del proxy) y correr; WCAG con lector y capturas de saldos exigen navegador. No se hizo en este turno: el diseño del ciclo nuevo es trabajo propio, no un doble de contrato, y no se presentó un doble como si fuera el arnés. Dónde quedó: sin cambios de código en esos archivos.
- **H2.S2.M2 (recorrido-real-local)** — sin avance: rutas con parámetro, móvil/tablet/oscuro y mutaciones requieren el stack + navegador.
- **H3.S1.M5 (impl3)** — la contracción de `subasta_cupo`/`puja_subasta`/`oferta_turno`/`cesion_derecho` exige conteo de filas vivas en TEST con respaldo restaurado: lo hace Pablo (regla 97.3.6, operación destructiva).
- **H1.S1.M3 de dec3-correcciones-a (matriz negativa)** — de 120 a 82 huecos; quedan 82 en auditoria 5, conversaciones 7, cumplimiento 5, erp 5, grupos 8, identidad 13, organizador 8, publicidad 17, tarifas 5, transparencia 4 (ver `docs/auditoria-produccion/matriz-negativa.md`). La mayoría son operaciones de backoffice con permiso global (no hay «objeto ajeno»), pero NO se declararon excepciones en bloque: cada una requiere leer su caso de uso. Siguiente paso concreto: revisar servicio por servicio, como se hizo con garantia.
- **H7.S2.M3 / H7.S2.M4, H4.S3.M3, H1.S3.M5, H6.S1.M10, H3.S1.M2 deep-link, H1.S3.M1/H1.S6.M3/H1.S8.M4 TestFlight** — sin cambios: dispositivo/emulador (patrol), TEST desde la Mac, ejecución de comandos por Pablo (D20), iPhone de Pablo, o DECISION_REQUIRED registrada. Se dejan como están, tal como pidió el encargo.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H15.S1.M1–M5, H16.S1.M3, H16.S1.M4 | BLOQUEADO (D30/D31) | decisión de Pablo; no se tocan |
| H17.S7.M3 | BLOQUEADO | clave SSH del dueño; simulado en 3 niveles en su fila |

## Evidencia
`evidencia/`: `H1S1M1-matriz.txt`, `H1S1M2-matriz.txt`, `H1S1M3-levantar-restriccion.txt`, `H1S1M5-nucleo-financiero.txt`, `H1S1M6-aportes.txt`. Entorno: Postgres 16 en `127.0.0.1:5433` con `sql/aplicar.sql` aplicado (rc=0) para `generateJooq` e `integrationTest`; Docker con imágenes de `mirror.gcr.io/library`.

## No cubierto
- Ninguna regresión completa de garantia, kyc, entregas, notificaciones, nucleo-financiero ni aportes (solo `webTest`/`integrationTest` dirigidos y `testBarrido`).
- Las pruebas de entregas (`RespuestaDeDesembolsoAutorizacionWebTest`) y notificaciones (`webhookAjenoConFirmaInvalidaRechazado`) son de permiso/firma con el caso de uso mockeado, **no** de objeto ajeno contra la base: cuentan para la matriz porque la ruta no tiene dueño de recurso (retirada / webhook), pero no prueban persistencia.
- El cambio de permiso de `levantarRestriccion` no se ejercitó extremo a extremo: **no se verificó que el backoffice de cobranza tenga `COBRANZA_GESTIONAR` en sesión real ni que el cliente del backoffice llame con ese rol**. El 4-ojos `MISMO_OPERADOR` (AP-CU27-04) sigue «reservado» en el contrato y no está implementado.
- Sin prueba visual: no hubo cambio de UI. Sin traza distribuida ni prueba de caída (no se cruzó ningún servicio).

## Desvíos del plan
Se agregaron H1.S1.M4–M6 (regla 20.6.6): el hallazgo de `levantarRestriccion` y dos cierres que aparecieron al leer los casos de uso. La prueba de entregas se movió a su propia clase porque `BarridoTest` limita los archivos a 300 líneas. El detector y el script de la matriz cambiaron (ver Decisiones).

## Riesgos residuales
1. **Hallazgo sin arreglar (BOLA, severidad baja)**: `GET /grupos/participantes/{usuarioId}/actividad` (`consultarActividad`) exige solo `BILLETERA_VER`; cualquier participante autenticado obtiene el *conteo de grupos activos* de otra persona. La usa nucleo-financiero al cerrar la billetera (`HechosPorHttp.java:124`) reenviando el token de la persona. Arreglo probable: exigir `usuarioId == sesión` o identidad de servicio; no se hizo porque no está confirmado si el backoffice cierra billeteras de terceros con su propio token. Confirmar con Pablo / dueño de `grupos`.
2. Las excepciones declaradas (10) y los vínculos declarados (5) en `scripts/verificar_matriz_negativa.py` son juicio humano revisado en el código, no verificación mecánica; el script solo comprueba que el archivo y el método existan.
3. `levantarRestriccion`: ver «No cubierto».

## Decisiones y ambigüedades
- Se amplió `scripts/verificar_matriz_negativa.py` con `EXCEPCIONES` (ruta con identificador pero sin recurso de persona/grupo: catálogos, rutas `@Publico` de verificación, rutas retiradas con 410 incondicional) y `VINCULOS_DECLARADOS`. Se probó una ampliación de `RE_DENEGADO` por código de error y se **revirtió**: daba falsos positivos (5 operaciones vinculadas a pruebas de idempotencia o permisos que no eran de objeto ajeno). La CA original de H1.S2.M3 prevé «excepción declarada». Confirmar el criterio con quien mantiene la puerta.
- Cambio de permiso en garantía tomado de CU-27 (`docs/CasosDeUso/CU-27 …`, «quien levanta es cobranza o cumplimiento») y de la descripción del propio permiso `COBRANZA_GESTIONAR` («CU-26, CU-27»). A confirmar con Pablo, y con cumplimiento si debe poder levantarla también (el seed no da `COBRANZA_GESTIONAR` a roles de cumplimiento).
- Procesos al cerrar: `dockerd` y el contenedor `pg5433` iniciados por mí.
