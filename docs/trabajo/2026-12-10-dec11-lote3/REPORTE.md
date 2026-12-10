# Reporte — dec11 lote3 · anexo L4, primera mitad (H1.S3.M9 de `2026-11-21-tanda2-l4l6`: fichas M04, M08, M09, M11, M15)

> **AVANCE: 5 / 5 fichas de esta mitad — 100,0 %.** (M04, M08, M09, M11 y M15 de F1.L4; la otra mitad —M16, M17, M19, M21, M23, M24— es de otra sesión y el orquestador une las dos. El estado de la fila H1.S3.M9 NO se cambió aquí, como pide el encargo.)

- Fecha: 2026-12-10 · Plan: [PLAN.md](./PLAN.md) (una línea, apunta a la fila; sin microtareas nuevas) · Rama: `claude/dec11-lote3-20261210` (desde `origin/pablo/tren6-20261210`, con `origin/dev` mergeado)
- Peldaño de evidencia alcanzado: **backend `REGRESSION_VERIFIED`** (pruebas dirigidas con PostgreSQL real + regresión de los módulos tocados + gates, abajo) con el «No cubierto» declarado; **UI de M04 `VERIFIED_FUNCTIONAL_ONLY`** (la pantalla ya existía; prueba visual con backend simulado, declarado).
- Doble declarado (regla 65): ninguno nuevo en producción de código. En pruebas: la lista de sesiones cerradas se alimenta directo en `CU11RetiroConSesionCerradaTest` (en vez del evento de Kafka) y el token de identidad se firma con una clave de prueba y la forma que emite identidad.

## Completado

| ID | Qué se logró (observable) | Comando de verificación | Resultado |
|---|---|---|---|
| F1.L4.M11 | Los pares de permisos incompatibles son **dato**: tabla `identidad.par_incompatible` (FK a `permiso`, `UNIQUE (a,b)`, `CHECK a<b`), sembrada con los 6 pares de P-3; `SegregacionDeFunciones` ya no tiene lista escrita, decide con los pares que lee `AccesosRepositorio.paresIncompatibles`. Cada par produce rechazo; la FK impide un código inexistente. | `./gradlew :servicios:identidad:integrationTest --tests '*CU08ParesIncompatiblesTest' --tests '*CU08RechazosTest' --tests '*CU08Test'` + `psql` 2.ª corrida del seeder | PASS · [pruebas-dirigidas.txt](./evidencia/pruebas-dirigidas.txt) · [M11.txt](./evidencia/M11.txt) · [M11-M08-verificacion-datos.txt](./evidencia/M11-M08-verificacion-datos.txt) (6 → 6 pares, 0 huérfanos, 0 duplicados) |
| F1.L4.M08 | Políticas de fila **una por operación** (`_sel/_ins/_upd/_del`): `FOR ALL … USING(lectura)` dejaba al titular borrar/escribir sus filas de solo lectura. `asignacion_rol, verificacion_kyc, reputacion_usuario, perfil_financiero, factor_mfa, token_verificacion, aceptacion_contrato` pasan a `lectura_por_titular`; en `usuario` el titular solo edita idioma, zona horaria y avatar (trigger R-SEG-20). Los servicios que escribían esas tablas con el contexto del titular escriben ahora como sistema (`ContextoSesion.comoSistema()`: mismo actor, rol de sistema) tras validar al actor. | `./gradlew :servicios:identidad:integrationTest --tests '*CU08RlsPorOperacionTest' :servicios:cumplimiento:integrationTest --tests '*CUCumplimientoAceptacionRolRealTest'` | PASS · 11 + 1 pruebas con `SET LOCAL ROLE svc_*` y `app.rol=PARTICIPANTE`: un caso por tabla (lectura 1 fila, UPDATE toca 0, INSERT rechazado por RLS) para las 8 tablas |
| F1.L4.M09 | El rol de sesión sale del **departamento real** de los roles vigentes: un operador de COMERCIAL (`ANUNCIANTE`) abre sesión con rol `OPERADOR` (que `fn_seg_rol_privilegiado()` no reconoce) y no ve datos de otro participante; `perfilDe` respeta `vigente_hasta` igual que `PermisosEfectivos`. | `./gradlew :servicios:identidad:integrationTest --tests '*CU04RolDeSesionPorAmbitoTest'` | PASS · 4 pruebas con RLS real: matriz rol de sesión → dato ajeno (BACKOFFICE/CUMPLIMIENTO/AUDITOR ven; OPERADOR/PARTICIPANTE no) y rol vencido |
| F1.L4.M15 | El token de acceso lleva `iss=aportaya-identidad` y `aud` (una `aportaya-<servicio>` por servicio); cada servicio exige la suya (`ValidadorDeEmisorYAudiencia` en el decodificador compartido; `iss`/`aud` ajeno o ausente → 401). El refresh se guarda como **HMAC-SHA256 con pepper** (`HuellaDeRefresco`), con canje de los refrescos viejos (SHA-256) una vez. La sesión cerrada ya se rechazaba en todos los servicios (`ValidadorDeRevocacion`, GU-15): se prueba «logout → retiro 401» contra el servidor real de nucleo-financiero. Pacto nuevo: `contratos/pactos/identidad-servicios-token-de-acceso.json`. | `./gradlew :plataforma:comun-web:test :servicios:identidad:test :servicios:identidad:integrationTest --tests '*CU04RenovacionTest' :servicios:nucleo-financiero:integrationTest --tests '*CU11RetiroConSesionCerradaTest'` | PASS · ValidadorDeEmisorYAudienciaTest 5, EmisorDeAccesoAudienciaTest 4 (incluye el pacto y que la lista de audiencias = los servicios del repo), CU04RenovacionTest 11, CU11RetiroConSesionCerradaTest 2 |
| F1.L4.M04 | El alta de operador **no crea clave provisional** (`generarContrasenaProvisional` y su credencial borradas); la persona abre su invitación de un solo uso (ya existía: `InvitacionesDeCuenta`, `/acceso/invitacion` del backoffice), elige su clave y enrola el TOTP, y **ahí nace su credencial** (`CredencialRepositorio.fijarClave`). Enlace usado/vencido/falso/de otro propósito: mismo rechazo. | `./gradlew :servicios:identidad:integrationTest --tests '*CU09PrimerAccesoSinClaveProvisionalTest' --tests '*UsuariosInternosRepositorioTest' --tests '*CU09CuentaDeOperadorTest'` + `yarn playwright test e2e/visual-cuenta.e2e.ts -g "invitación"` | PASS · 3 + 3 + 6 pruebas de backend; UI: 30 pasaron (5 estados × 3 viewports × 2 temas) · [M04-playwright-visual-cuenta.txt](./evidencia/M04-playwright-visual-cuenta.txt) · capturas en [capturas/](./evidencia/capturas/) |

Cada fila va con su salida literal en `evidencia/` (índice abajo). Los criterios nuevos están en la bóveda (CU-04, CU-08, CU-09) y `verificar_criterios.py` da «Sin divergencias entre la boveda y el codigo».

## A medias

ninguna.

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| Pares nuevos de segregación para P-13 (reembolsos, reversos, cierre de billetera), PEP, LFT y UIF (los menciona el anexo en F1.L4.M11) | `DECISION_REQUIRED` | Pablo/Cumplimiento: P-13 pide **dos actos de dos personas**, que se valida al actuar, no un par de permisos; el CA de ejemplo del anexo (`REVERSO_AUTORIZAR` + «el permiso incompatible») no nombra el otro permiso y no existe uno en el catálogo. No se inventaron pares (regla 97.5.2). El mecanismo ya los admite: es una fila en el seeder. |
| Distinguir `CUMPLIMIENTO` y `AUDITOR` de `BACKOFFICE` en el rol de sesión (el anexo lo sugiere) | `DESCARTADO` por ahora (supuesto) | Pablo: hoy BACKOFFICE/CUMPLIMIENTO/AUDITOR siguen entrando como `BACKOFFICE` (como antes) porque varios servicios (entregas, grupos, organizador, garantia, nucleo-financiero, cumplimiento) comparan `rol == "BACKOFFICE"`; separar el rol cambiaría esas decisiones. |
| Retirar la compatibilidad del refresh SHA-256 | `TODO` (contraer) | Fecha de retiro a fijar: tras la vida máxima de un refresh (política `REFRESCO_SESION`); entonces se quita `sha256` de `HuellaDeRefresco`. |

## Evidencia

Índice de `evidencia/`: `M11.txt` (seeder idempotente + pares), `M11-M08-verificacion-datos.txt` (consultas de verificación 97.7.4, políticas por operación, deriva jOOQ↔base), `pruebas-dirigidas.txt` (XML del runner por clase), `regresion-completa-final.txt` (todos los módulos, HEAD final) y `regresion-completa-full4.txt` (corrida intermedia), `barrido-baseline-fallos.txt` / `barrido-mi-rama-fallos.txt` (modo barrido `-Paportaya.pruebas.rol=svc_identidad`, base vs. esta rama), `gates-python.txt`, `M04-playwright-visual-cuenta.txt`, `capturas/`.

```text
$ ./gradlew test webTest integrationTest testBarrido contractTest --no-parallel --continue     (HEAD final, tras el 2.º merge con origin/dev)
  BUILD SUCCESSFUL in 31m 50s — 0 líneas FAILED (evidencia/regresion-completa-final.txt)

$ (corrida intermedia, tras el 1.er merge; evidencia/regresion-completa-full4.txt)
  identidad:integrationTest   400 tests, 3 fallos: BuscarPorTelefonoRepositorioTest.limite, CU01VerificacionCorreoTest x2
  cumplimiento:testBarrido    1 fallo: tamano-archivo (CUCumplimientoRolRealTest 327 líneas) -> arreglado (clase separada)
$ ./gradlew :servicios:cumplimiento:testBarrido :servicios:cumplimiento:integrationTest --tests '*CUCumplimiento*' :servicios:identidad:testBarrido :servicios:identidad:integrationTest
  BUILD SUCCESSFUL in 1m 35s      (identidad:integrationTest completo: los 3 anteriores pasan)
$ (en el árbol base origin/pablo/tren6-20261210, sin mis cambios) ./gradlew :servicios:identidad:integrationTest
  377 tests, 5 fallos: los MISMOS 3 (+ 2 de EsquemaAlDia por usar la base ya migrada de este entorno)
```

Los 3 fallos de `identidad:integrationTest` son **preexistentes y dependen del orden de las clases**: las pruebas de `EscenarioDeCU134` crean personas con teléfonos correlativos desde `+59170000001` (`TELEFONO = AtomicInteger(70000000)`) y no las dan de baja; `BuscarPorTelefonoRepositorioTest.limite` busca justamente `+59170000001` (lo encuentra) y las dos de `CU01VerificacionCorreoTest` chocan con el cupo del piloto (100 personas, AP-CU01-14) cuando corren después. Reproducido en el árbol base de este entorno (`/tmp/base_norm.log`: los mismos 3). Clasificación: `TEST_BUG`/`DATA` preexistente, no tocado (fuera de alcance); anotado en riesgos. Que pasen o no en una corrida depende del orden en que el runner descubre las clases.

## No cubierto

- **UI de M04**: la prueba visual corre con el backend **simulado** (`page.route`, declarado en `visual-cuenta.e2e.ts`); no hay E2E con backend real del primer ingreso. De las 30 capturas se **miraron** 3 (datos/móvil/claro, QR/tablet/oscuro, errores/escritorio/claro); las otras 27 pasaron la prueba pero no se inspeccionaron una por una.
- **M15 cruza servicios (regla 98.8)**: hay prueba de contrato de productor (`EmisorDeAccesoAudienciaTest`) y de consumidor (`ValidadorDeEmisorYAudienciaTest`) y el 401 contra el servidor real de nucleo-financiero; **no** se ejercitó con todos los servicios levantados (stack completo), ni «apagar el servicio B», ni traza con `correlationId` (no hay mensajes en juego). Qué queda inconsistente si falla a mitad: nada; es validación sin estado. Despliegue: primero identidad, después los demás (token v2 solo agrega claims); un token v1 vivo vence en 14 min.
- **Cada servicio con su `aud`**: solo se probó el rechazo real en nucleo-financiero y los dobles de grupos/garantia/entregas; los otros servicios heredan el decodificador compartido pero no tienen su propia prueba de `aud` ajena.
- **Modo barrido** de identidad: de 400 pruebas, 52 fallan, **49 ya fallaban en el árbol base** (51 allí) por la misma causa (fixtures que escriben bajo el rol del servicio); las 3 pruebas nuevas de `CU09PrimerAcceso…` fallan en barrido por la limitación idéntica de su clase base (`El operador … no tiene un correo institucional registrado`), igual que `CU09CuentaDeOperadorTest`.
- **M08, `aceptacion_contrato` y KYC**: el rechazo del titular se probó con `svc_cumplimiento`/`svc_kyc` y su fila de ejemplo; no se recorrieron los 14 servicios restantes que podrían escribir esas tablas con el contexto del titular (se barrieron los módulos identidad, kyc y cumplimiento con su regresión; el resto por búsqueda en el código).
- **Seeds de producción**: no se aplicó nada a TEST/producción (acciones destructivas fuera de alcance); la tabla es aditiva (`CREATE TABLE IF NOT EXISTS`).

## Desvíos del plan

- **M08: `GRANT UPDATE (col)` → trigger.** El anexo pide `GRANT UPDATE (col)` en `usuario`; un GRANT es por rol de base y `svc_identidad` actualiza `estado`, `nivel_kyc` y la verificación del teléfono cuando actúa como sistema (ingreso, KYC, baja). Se dejó el trigger `fn_seg_usuario_columnas_del_titular` (R-SEG-20), que mira **quién actúa** (sesión de participante real). Mismo efecto exigido por el CA, otro mecanismo. Supuesto a confirmar con Pablo.
- **M09/M15: aud global → aud por servicio.** `kyc`, `conversaciones` e `inversiones` traían `aportaya.jwt.audiencia: aportaya` («Q-05: global») sin que nada la usara; ahora `aportaya-<servicio>` (kyc acepta además `aportaya-kyc-servicio`, la audiencia de la credencial de servicio de identidad, que el pacto del token de alta exige distinta de `aportaya-kyc`). La plantilla `nuevo_servicio.py` quedó igual.
- **M04:** el backend de la invitación y la pantalla ya existían (`InvitacionesDeCuenta`, `/acceso/invitacion`); lo que faltaba era quitar la clave provisional y hacer que la primera credencial nazca al completar. No se creó pantalla nueva (regla 95.1).
- Los tests nuevos de `CU04/CU08/CU09` llevan en `@DisplayName` el texto de un escenario Gherkin agregado a la bóveda (CU-04, CU-08, CU-09), no un prefijo que esquive el gate.

## Riesgos residuales y deuda

- **Cupo del piloto y teléfonos correlativos** (preexistente): las pruebas de `EscenarioDeCU134` dejan personas en el contenedor compartido; mis clases dan de baja sus usuarios al terminar para no sumarles. Conviene que `EscenarioDeCU134` limpie lo que crea (fuera de alcance, no tocado).
- **Politica `pol_calificacion_turno_titular`** (`grupos`) sigue siendo `FOR ALL` con la misma forma que M08 corrige; no estaba en la lista del anexo. Anotado, no tocado.
- **Escrituras bajo contexto del titular** que no tengan prueba con rol real podrían fallar con 42501 en producción tras M08. Se corrigieron las que las pruebas con rol real revelaron (`EnrolarTotp`, `EmitirTokenDeInvitacion`, `ConsumirInvitacion`, `CU05AceptarContrato`); el barrido de identidad no muestra regresiones nuevas.
- **Rol de sesión `OPERADOR`**: los operadores de COMERCIAL pierden las rutas que se abrían solo por `@PermisoAlternativo("BACKOFFICE")` (intencional: era el escalamiento). Verificar con Pablo que ningún flujo de publicidad dependía de eso.
- **Despliegue de M15**: orden obligatorio identidad → resto; un servicio nuevo debe agregarse a `ReclamosDeIdentidad.AUDIENCIAS_DE_ACCESO` (una prueba lo exige).

## Decisiones y ambigüedades (supuestos a confirmar con Pablo)

1. **Pares de P-13/PEP/LFT/UIF**: no se inventaron (ver Pendiente). Confirmar con Pablo/Cumplimiento qué permisos se oponen.
2. **Departamentos con acceso a datos ajenos** (`PerfilDeAcceso.DEPARTAMENTOS_CON_ACCESO_A_DATOS`: SISTEMAS, CUMPLIMIENTO, AUDITORIA, SOPORTE, RIESGOS, OPERACIONES, FINANZAS). COMERCIAL y EJECUTIVO quedan sin acceso (denegar por omisión). Confirmar la lista con Pablo.
3. **M08 por trigger y no por `GRANT`** (ver Desvíos).
4. **Compatibilidad del refresh viejo**: se acepta el SHA-256 una vez; fecha de retiro a fijar.
