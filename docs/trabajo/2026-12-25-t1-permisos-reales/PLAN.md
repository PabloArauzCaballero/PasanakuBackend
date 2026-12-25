# Plan — Permisos reales de base en todos los servicios (T1)

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: hallazgos de E1 (QR) y E3 (marketplace)
- Rama: `claude/t1-permisos-reales-20261225` · Número reservado: ADR-093 · Revisa: R4
- Resultado observable: lo que una persona puede hacer en la app funciona con el rol de base con que corre el servicio
  desplegado (`svc_*`), lo ajeno se rechaza, y una prueba nueva no puede volver a esconderlo corriendo como dueño.
- Kill-test: correr la suite de integración de un servicio con la conexión en `svc_*`. Si algo que hoy está en verde da
  `42501` o «no existe», el defecto está vivo.

## Alcance
- IN: `plataforma/comun-pruebas` (mecanismo), `src/test` de los servicios, política o permiso mínimo de los servicios sin
  ejecutora (aportes, grupos, entregas, garantia, kyc, inversiones, transparencia, organizador, tarifas, cumplimiento,
  erp, auditoria), control en CI, ADR-093.
- OUT: corregir nucleo-financiero (E1), publicidad (E3, E7), conversaciones (E5), notificaciones (E6, E8) e identidad
  (E7, E12): se manda el caso reproducido a su dueña. Los asientos de entregas son de E1. `test`, `main` y el servidor.
- Prohibido como arreglo: permisos amplios, apagar políticas, o usar el dueño. El SQL sale de su fuente
  (`docs/Restricciones.md`, `scripts/modelo.py`, `scripts/generar_ddl.py`).

## Hechos (fase 1)
- Las bases de prueba (`BaseDe<Servicio>`) conectan con el usuario del contenedor, que es superusuario: omite RLS y GRANT.
- Ya hay pruebas sueltas con `SET LOCAL ROLE svc_*`. E3 agregó una conexión que nace con el rol (`options=-c role=...`).
- Las políticas de fila las arma `fn_seg_aplicar_rls()` (fuente: `docs/Restricciones.md`), negando por omisión.
- `verificar_matriz_negativa.py` ya exige una prueba negativa por operación, pero no mira con qué rol corre.

## Ambigüedades registradas
- **A confirmar con cumplimiento:** ¿un `BORRADO_PARCIAL` también debe frenarse con retención vigente? Supuesto: no, porque
  borra solo lo que el catálogo de retención ya liberó.
- Ninguna otra de negocio al abrir. Si un rechazo puede ser una regla deseada, se registra y no se abre el permiso.

## H1 — El mecanismo común, con un par de servicios
**CA:** Dado un servicio, cuando corre su suite de integración, entonces el código bajo prueba usa `svc_*` y solo las
fixturas usan al dueño.
**DoD:** suites de los servicios migrados en verde con el rol real.
**Estado:** HECHO

### H1.S1 — Conexión con el rol del servicio
**CA:** una sola clase de plataforma da las dos conexiones. **DoD:** su prueba en verde. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Clase común con la conexión del servicio y la del dueño | La del servicio ve `current_user = svc_x` y sufre RLS | `./gradlew :plataforma:comun-pruebas:integrationTest` → verde | HECHO |
| H1.S1.M2 | Relevar los 12 servicios sin ejecutora con el rol real, antes de corregir | Hay una lista de fallos por servicio | `./gradlew integrationTest --continue` de los 12 → `evidencia/relevamiento.txt` | HECHO |

## H2 — Los servicios sin ejecutora
**CA:** Dada una persona, cuando hace una operación propia con el rol real, entonces funciona; la ajena se rechaza.
**DoD:** `integrationTest` de cada servicio en verde con el rol real y deriva vacía.
**Estado:** HECHO

### H2.S1 — Un servicio por fila
**CA:** toda la suite del servicio corre con su rol. **DoD:** `./gradlew :servicios:<x>:integrationTest`. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H2.S1.M1 | aportes | Suite con `svc_aportes`, roto corregido | `./gradlew :servicios:aportes:integrationTest` | HECHO |
| H2.S1.M2 | grupos | Suite con `svc_grupos`, roto corregido | `./gradlew :servicios:grupos:integrationTest` | HECHO |
| H2.S1.M3 | entregas | Suite con `svc_entregas`, roto corregido | `./gradlew :servicios:entregas:integrationTest` | HECHO |
| H2.S1.M4 | garantia | Suite con `svc_garantia`, roto corregido | `./gradlew :servicios:garantia:integrationTest` | HECHO |
| H2.S1.M5 | kyc | Suite con `svc_kyc`, roto corregido | `./gradlew :servicios:kyc:integrationTest` | HECHO |
| H2.S1.M6 | inversiones | Suite con `svc_inversiones`, roto corregido | `./gradlew :servicios:inversiones:integrationTest` | HECHO |
| H2.S1.M7 | transparencia | Suite con `svc_transparencia`, roto corregido | `./gradlew :servicios:transparencia:integrationTest` | HECHO |
| H2.S1.M8 | organizador | Suite con `svc_organizador`, roto corregido | `./gradlew :servicios:organizador:integrationTest` | HECHO |
| H2.S1.M9 | tarifas | Suite con `svc_tarifas`, roto corregido | `./gradlew :servicios:tarifas:integrationTest` | HECHO |
| H2.S1.M10 | cumplimiento | Suite con `svc_cumplimiento`, roto corregido | `./gradlew :servicios:cumplimiento:integrationTest` | HECHO |
| H2.S1.M11 | erp | Suite con `svc_erp`, roto corregido | `./gradlew :servicios:erp:integrationTest` | HECHO |
| H2.S1.M12 | auditoria | Suite con `svc_auditoria`, roto corregido | `./gradlew :servicios:auditoria:integrationTest` | HECHO |

### H2.S2 — Defectos del producto encontrados al relevar (agregados al plan durante el trabajo)
**CA:** la persona (o el personal) puede completar la operación con el rol real, y lo ajeno se rechaza.
**DoD:** la prueba que lo mostró en rojo, en verde. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H2.S2.M1 | inversiones: ordenar, ver, sincronizar y rescatar una inversión daba 42501 a toda persona | La persona invierte y rescata; otra persona no la ve | `./gradlew :servicios:inversiones:integrationTest` | HECHO |
| H2.S2.M2 | grupos: al retirarse, la persona quedaba ACTIVA con su cupo libre y su liquidación emitida | Queda RETIRADA y un segundo pedido se rechaza | `./gradlew :servicios:grupos:integrationTest --tests '*CU65*'` | HECHO |
| H2.S2.M3 | erp: pagar una factura y cobrar una cuenta daba 42501 por un `FOR UPDATE` sobre tabla append-only | Se registran, y dos pagos simultáneos no se pasan del saldo | `./gradlew :servicios:erp:integrationTest --tests '*CU10[34]*'` | HECHO |
| H2.S2.M4 | auditoria: pedir la supresión de datos daba 42501 en el trigger de retención | La solicitud se registra y la retención legal se respeta | `./gradlew :servicios:auditoria:integrationTest --tests '*CU07*'` | HECHO |
| H2.S2.M5 | kyc: corregir la fecha de vencimiento del documento propio respondía «no hay un expediente abierto» | La fecha propia se guarda; la ajena es 403 | `./gradlew :servicios:kyc:integrationTest --tests '*CU02Expediente*'` | HECHO |
| H2.S2.M6 | garantia: quien administra el grupo no podía proponer un reemplazo (404 sobre su propio expediente) | Propone, aprueba y ejecuta; otro grupo recibe 404 | `./gradlew :servicios:garantia:integrationTest --tests '*CU66*'` | HECHO |
| H2.S2.M7 | Pruebas de lecturas de la persona sin cobertura con rol real (grupos y aportes) | Lo propio se ve y lo ajeno no | `./gradlew :servicios:grupos:integrationTest --tests '*LecturasDeLaPersona*'` | HECHO |
| H2.S2.M8 | garantia: apelar la propia sanción daba 42501, y a la persona restringida se le informaba que no lo estaba | Apela y ve su restricción; la ajena se rechaza | `./gradlew :servicios:garantia:integrationTest --tests '*CU2[5-7]*'` | HECHO |
| H2.S2.M9 | cumplimiento: el detector de operaciones inusuales leía cero reglas como sistema | Con una regla vigente, alerta | `./gradlew :servicios:cumplimiento:integrationTest` | HECHO |
| H2.S2.M10 | organizador y tarifas: operaciones de la persona sin prueba con rol real | Aprobar una tarea y leer el tarifario corren con `svc_*` | `./gradlew :servicios:organizador:integrationTest :servicios:tarifas:integrationTest --tests '*RolReal*'` | HECHO |
| H2.S2.M11 | publicidad (pedido de la orquestadora): comprar a un aliado y administrar un negocio daban 42501 o 404 | Lo propio funciona; otra persona, otro negocio y un vínculo revocado se rechazan | `./gradlew :servicios:publicidad:integrationTest --tests '*RolReal*'` | HECHO |
| H2.S2.M12 | auditoria (P1 de R4): la retención legal vigente no frenaba un borrado total | La base lo rechaza y CU-07 responde AP-CU07-03 | `./gradlew :servicios:auditoria:integrationTest --tests '*CU07*'` | HECHO |

## H3 — Los servicios con ejecutora
**CA:** su dueña tiene el caso reproducido. **DoD:** mensaje enviado y evidencia en disco. **Estado:** HECHO

### H3.S1 — Reproducir y avisar
**CA:** cada caso tiene operación, error y prueba. **DoD:** `evidencia/ajenos.txt`. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Relevar los 5 servicios ajenos con el rol real sin editarlos en la rama | Lista de rechazos por operación | suites en árbol temporal → `evidencia/ajenos.txt` | HECHO |
| H3.S1.M2 | Avisar a cada dueña | Un mensaje por dueña con sus casos | `send_message` entregado | HECHO |

## H4 — Que no vuelva a pasar
**CA:** Dada una prueba nueva que conecta el código como dueño, cuando corre CI, entonces falla y dice qué usar.
**DoD:** control en CI con su autoprueba. **Estado:** HECHO

### H4.S1 — Control y decisión
**CA:** el control falla ante el caso malo y pasa con el árbol actual. **DoD:** autoprueba verde. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Control que exige el rol real por operación | Falla con una operación sin prueba con rol real | `python3 scripts/verificar_rol_real.py --self-test` | HECHO |
| H4.S1.M2 | Paso en CI | El paso corre en el job de bóveda | `grep verificar_rol_real .github/workflows/ci.yml` | HECHO |
| H4.S1.M3 | ADR-093 | La decisión está escrita e indexada | `python3 scripts/verificar_boveda.py` | HECHO |

## H5 — Operaciones que quedaron sin prueba con su rol real (en local; #989 está congelado)
**CA:** Dada una operación sin prueba con rol real, cuando se la ejercita con `svc_*` y su sesión real, entonces funciona o
el defecto queda corregido (servicio propio) o en manos de su dueña (servicio ajeno).
**DoD:** `python3 scripts/verificar_rol_real.py --huecos` sin las operaciones cubiertas. **Estado:** A MEDIAS

### H5.S1 — Las 46 de los servicios propios
**CA:** ninguna queda sin prueba. **DoD:** suites en verde. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H5.S1.M1 | Consulta de solo lectura: retiros pedidos cuyo participante sigue activo | Distingue afectados de los que no lo son | probada en local con 6 casos sintéticos: 2 afectados | HECHO |
| H5.S1.M2 | El control reconoce la operación cuando el controlador delega en un ayudante web | `consultarMisLimites` deja de contarse como hueco | `python3 scripts/verificar_rol_real.py --self-test` | HECHO |
| H5.S1.M3 | grupos y aportes (16, dos de la persona) | Con prueba y rol real | `./gradlew :servicios:grupos:integrationTest :servicios:aportes:integrationTest` | HECHO |
| H5.S1.M4 | cumplimiento (12) | Con prueba y rol real | `./gradlew :servicios:cumplimiento:integrationTest` | HECHO |
| H5.S1.M5 | auditoria (10) | Con prueba y rol real, salvo 2 que leen Prometheus y no tocan la base | `./gradlew :servicios:auditoria:integrationTest` | HECHO |
| H5.S1.M6 | entregas, garantia, erp y transparencia (8) | Con prueba y rol real | las cuatro suites | HECHO |

### H5.S2 — Servicios ajenos: dinero y datos de una persona, fuera de la rama de otra ejecutora
**CA:** cada una probada en local, y lo roto avisado a su dueña. **DoD:** `evidencia/ajenos.txt`. **Estado:** A MEDIAS

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H5.S2.M1 | Elegir las operaciones: mueven dinero o muestran datos de una persona, y nadie las tiene en su rama | Hay una lista con su motivo | `evidencia/ajenos.txt` | HECHO |
| H5.S2.M2 | Ejercitarlas con su rol real | Cada una funciona o tiene su caso enviado | suite del servicio | A MEDIAS: 50 de 51 con resultado; falta `cambiarClave` (identidad), cuya fixtura no llega a ejercitarla |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Suites largas en 4 núcleos | Lentitud | Una sola invocación de Gradle con pocos trabajadores |
| Conflicto con E1 en `entregas`, y con E3/E5/E7 en `restricciones.sql` | Fusión | Cambios mínimos; el SQL se regenera |
| Un fallo que es de la prueba y no del producto | Abrir permisos de más | Clasificar cada fallo antes de tocar la política |
