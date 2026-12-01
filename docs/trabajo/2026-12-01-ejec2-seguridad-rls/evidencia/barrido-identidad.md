# Barrido B-04 — identidad con el rol real `svc_identidad`

Fecha 2026-12-01. PostgreSQL 16 real (Testcontainers, imagen `postgres:16` desde `mirror.gcr.io`), esquema de
`sql/aplicar.sql`. Datos sintéticos (teléfonos `+5917…`, correos `@ejemplo.test`).

## Cómo se corre

```text
./gradlew :servicios:identidad:integrationTest                                     # superusuario (CI de hoy)
./gradlew :servicios:identidad:integrationTest -Paportaya.pruebas.rol=svc_identidad  # modo barrido
python3 docs/trabajo/2026-12-01-ejec2-seguridad-rls/evidencia/clasificar.py servicios/identidad/build/test-results/integrationTest
```

`TransaccionesDePrueba` (test de identidad) hace `SET LOCAL ROLE svc_identidad` al abrir cada transacción de las
pruebas; las semillas de `FixturaDeIdentidad` y `BaseDeGobiernoCU08` corren como el dueño aun dentro de la transacción
(`SET LOCAL ROLE NONE` y vuelta). Los Spring Boot `Arranque*Test` no pasan por este gestor: **no cubiertos**.

`clasificar.py` toma cada fallo y marca el primer marco de `src/main` de identidad antes del primer marco de prueba
(columna 4). `-` = el fallo nace en código de prueba.

## Corridas

| Corrida | Archivo | Resultado |
|---|---|---|
| Superusuario, línea base `dev` da44e755 | `h2m1-modo-barrido-apagado.txt` | 59 clases · 310 tests · 0 fallos |
| Superusuario con el gestor nuevo y sin propiedad | `h2m1-modo-barrido-apagado.txt` | 59 · 310 · 0 |
| Barrido 1, semillas todavía como el rol del servicio | `barrido-1-crudo.txt` | 310 · **89 fallos** (32 de ellos nacen en `FixturaDeIdentidad.usuario` y tapan el camino real) |
| Barrido 2, semillas como dueño, **antes de corregir** | `barrido-2-antes-de-corregir.txt` | 310 · **59 fallos** |
| Superusuario **después** de corregir (incluye las 2 pruebas nuevas con rol real) | — (salida abajo) | 61 · 316 · 0 |
| Barrido 3 **después** de corregir | `barrido-3-despues.txt` | 316 · **48 fallos**, todos de prueba (tabla de abajo) |

```text
$ ./gradlew :servicios:identidad:spotlessApply :servicios:identidad:integrationTest --continue
EXIT=0
clases=61 tests=316 failures=0 errors=0 skipped=0
$ ./gradlew :servicios:identidad:integrationTest -Paportaya.pruebas.rol=svc_identidad --continue
EXIT=1
clases=61 tests=316 failures=48 errors=0 skipped=0
```

## Defectos de producción hallados (PRODUCT_BUG) — corregidos en identidad

| # | Camino | Qué pasaba con `svc_identidad` | Cómo se vio | Corrección | Prueba |
|---|---|---|---|---|---|
| P1 | `RecuperacionesDeAcceso.aprobar` (CU-09) | 42501 al consumir la evidencia step-up **si** el consumo no fija contexto | Prueba dirigida (la base de CU-09 usa un doble que no escribe la tabla) | Ya corregido por #556 (`ReglasDeGobierno.exigirStepUp`); sin cambio de producción | `CU09RecuperacionConRolRealTest` 3/3 |
| P2 | `CU134ConsultarParticipante.revelar` | 42501 `evidencia_step_up_consumida` | Prueba dirigida: 3/3 en rojo antes | Consumo dentro de `datos.conContexto` | `CU134StepUpConRolRealTest` |
| P3 | `EfectosDeMedida.exigirSegundoFactor` (CU-134 decidir, resolver, liberar entrega) | 42501 `evidencia_step_up_consumida` | Ídem | `Datos` en el constructor y consumo dentro de `conContexto` | `CU134StepUpConRolRealTest.decidirConElRolReal` |
| P4 | `FactorTotpRepositorio.iniciar` (CU-04 enrolar TOTP; invitación del operador) | `permission denied for table factor_mfa`: hacía `DELETE` y el rol no tiene DELETE (solo SELECT/INSERT/UPDATE) | Barrido 2: 5 fallos `CU04TotpTest` | Reusa la fila pendiente con `UPDATE` (pisa el secreto viejo) | `CU04TotpTest` en barrido 3: 0 fallos |
| P5 | `ConsumirInvitacion.ejecutar` (CU-69) | El token de otra persona queda oculto por RLS: el intento `CANAL_NO_COINCIDE` **no dejaba rastro** (hueco de auditoría, sin 500) | Barrido 2: `CU69AuditoriaDeIntentosTest` | La búsqueda del token va con `Datos.comoSistema`; la decisión sigue siendo de quien canjea | `CU69AuditoriaDeIntentosTest` en barrido 3: 0 fallos |

Cómo se descartó el falso positivo de los repositorios llamados directo (clase B de abajo): el llamador de producción
llama al repositorio dentro de `datos.conContexto`: `CU02ActualizarFechaExpiracion.java:30`, `EmitirAcceso.java:71-76`,
`GestionarUsuariosInternos.java:84` (alta) y `:212` (desbloqueo), `RecuperacionesDeAcceso.java:191` (trabajo de emisión), y
`EmisorDeInvitaciones.invitar` corre dentro del `conContexto` del alta; las pruebas de esos casos de uso pasan en el
barrido 3 (`CU08AltaConFechaRealTest`, `CU08GobiernoTest`, `CU09RecuperacionDeAccesoTest.criterio11`).

## Los 48 fallos que quedan en el barrido 3 — todos de prueba, ninguno de producción

| Clase | Cuántos | Qué son |
|---|---|---|
| A · restricción de base con SQL crudo dentro de la transacción | 30 | `CU0xRechazosTest`, `CU08Test.criterio5/6`, `CU09RecuperacionDeAccesoTest.criterio10/rechazaRSEG13`, `CU134Apelacion`, `CU134EntregaRetenida`, `CU04Test.criterio2/6`, `CU01Test`, `CU08FechaDeNacimientoDeLaBaseTest`, `BorradorOnboardingRepositorioTest`: escriben a propósito una fila inválida para ver el CHECK o trigger; con el rol del servicio la política de fila o el GRANT responde antes (o el UPDATE no ve la fila). Prueban la base, no el camino de la aplicación. |
| B · repositorio llamado sin `Datos.conContexto` | 18 | `UsuariosInternosRepositorioTest`, `UsuariosInternosLecturaRepositorioTest`, `CU09CuentaDeOperadorTest` (emisor directo), `EvidenciaStepUpConsumidaRepositorioTest`, `FechaDeExpiracionRepositorioTest`, `CU04CuentaNoHabilitadaTest`, `CU08CodigosDeRolVigentesTest`: la prueba se salta el caso de uso que fija el contexto. |

Decisión: no se reescriben esas 48 pruebas para el modo barrido (fuera del encargo; el modo es opcional y la suite de
CI sigue como superusuario). Queda como deuda: si se quiere el barrido en CI, cada una necesita su semilla como dueño
o pasar por el caso de uso.
