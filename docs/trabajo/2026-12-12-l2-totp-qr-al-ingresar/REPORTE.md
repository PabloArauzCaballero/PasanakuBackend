# Reporte — L2 · TOTP con QR al ingresar y rotación desde «Mi perfil»

> **AVANCE: 17 / 17 — 100,0 %.** Front verificado contra Prism y dobles declarados; sin prueba contra el servicio de identidad real desplegado (ver «No cubierto»).

- Fecha: 2026-12-12 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/l2-totp-qr-al-ingresar-20261212` · PR #946 (a `dev`)
- Peldaño de evidencia alcanzado:
  - identidad: `TESTED`, con integración contra PostgreSQL real (rol `svc_identidad`, RLS forzada) y regresión del servicio en verde (unit, web, integración).
  - backoffice: `TESTED` + prueba visual (3 viewports × 2 temas) contra Prism y dobles declarados. Sin `VERIFIED` de punta a punta: no hubo identidad real detrás del front.
  - **Peldaño del trabajo: `TESTED`** (regla 30.5: el más bajo).

## Qué quedó (en términos de usuario)

1. **Enrolamiento obligatorio.** Un operador con sesión y **sin** TOTP confirmado no monta ninguna pantalla del shell:
   la guardia `requiereAutenticador()` lo manda a `/ingreso/autenticador?volverA=…`, fuera del shell. Ahí genera el QR
   (reusa `ap-enrolamiento-totp` de la invitación y `ap-codigo-qr`), escribe el primer código y, cuando identidad lo
   confirma, sigue a `volverA`. La única otra salida es «Salir y hacerlo después» (cierra la sesión).
2. **«Mi perfil → Autenticador»** (`/perfil/autenticador`, enlace nuevo en el menú de usuario): el operador prueba un
   código de su autenticador actual, recibe el QR nuevo y lo confirma. El actual **sigue valiendo** hasta confirmar el
   nuevo; ahí identidad lo desactiva en la misma transacción.
3. **Identidad 2.4.0 (aditivo):** `GET /sesion/factores/totp` (`consultarFactorTotp`) y `POST /sesion/factores/totp/rotacion`
   (`iniciarRotacionTotp`, caso de uso nuevo `RotarTotp`). Rechazos: AP-CU04-04 código malo o reusado, AP-CU04-06 sin
   TOTP, AP-CU04-11 dentro del enfriamiento de ADR-038 §5 (`factorReinscritoDesde`, el mismo plazo que ya usa el step-up).

## Completado

| ID | Qué se logró (observable) | Comando de verificación | Resultado |
|---|---|---|---|
| H1.S1.M1 | Contrato 2.4.0 con las dos operaciones; el servicio compila | `./gradlew :servicios:identidad:compileJava` | PASS (exit 0) |
| H1.S1.M2 | `GET /sesion/factores/totp` devuelve el estado del titular del token, `no-store` | `webTest --tests *RotacionTotpWebTest` | PASS · [evidencia](evidencia/H1S1M2-M5-web.txt) |
| H1.S1.M3 | `RotarTotp`: enfriamiento → factor actual → código vigente → pendiente nuevo | `test --tests *RotarTotpTest` | PASS 5/5 · [evidencia](evidencia/H1S1M3-rotar-totp-unitario.txt) |
| H1.S1.M4 | Confirmar la rotación deja un solo TOTP activo (el nuevo); el viejo vale hasta confirmar | `integrationTest -Paportaya.pruebas.rol=svc_identidad --tests *CU04RotacionTotpTest --tests *CU04TotpTest` | PASS 10/10 · [evidencia](evidencia/H1S1M4-integracion-rol-real.txt) |
| H1.S1.M5 | `POST …/rotacion` 201 + `no-store`; 401 sin token; 403 rol sin permiso; 400 cuerpo con `usuarioId` o código mal formado; 422 con su código | `webTest` (5 clases que cargan `SesionController`) | PASS 34/34 · [evidencia](evidencia/H1S1M2-M5-web.txt) |
| H2.S1.M1 | Dominio del front: llamadas tipadas y estado cacheado por titular | `ng test` dirigido | PASS · [evidencia](evidencia/H2-ng-test-dirigido.txt) |
| H2.S1.M2 | Guardia del shell: sin TOTP → enrolamiento; falla cerrada ante 5xx; sin sesión no consulta | `ng test` (`requiere-autenticador.spec`) | PASS 5/5 |
| H2.S1.M3 | Pantalla obligatoria: QR, código, error en el campo, `volverA` seguro | `ng test` (`pantalla-de-autenticador-obligatorio.spec`) | PASS 6/6 |
| H2.S2.M1 | Pantalla de perfil: rotación completa, cancelar, AP-CU04-04 en el campo, AP-CU04-11 sin culpar al código | `ng test` (`pantalla-de-autenticador.spec`) | PASS 5/5 |
| H2.S2.M2 | «Mi perfil» en el menú de usuario | `ng test` (`shell-financiero.spec`) | PASS |
| H2.S3.M1 | Ejemplos Prism de las 2 operaciones (`confirmado: true` por omisión, semilla sintética) | `yarn workspace @aportaya/simulado test:front` | PASS 578/578 · [evidencia](evidencia/H2S3M1-simulado.txt) |
| H2.S3.M2 | E2E: sin TOTP no se llega al tablero; QR + código → tablero; capturas 3×2 | `playwright test autenticador-obligatorio` | PASS 7/7 · [evidencia](evidencia/H2S3-playwright.txt) |
| H2.S3.M3 | E2E: rotación desde el menú, con AP-CU04-11 a propósito | `playwright test perfil-autenticador` | PASS 1/1 |
| H3.S1.M1 | Gates completos, reporte y PR | ver «Evidencia» | PASS |
| H3.S1.M2 | Specs/e2e existentes ajustados al requisito nuevo y doble declarado en la matriz menú-guardias | `yarn test:front` · `playwright test shell.e2e` | PASS 1652/1652 · 3/3 |
| H3.S1.M3 | Operaciones nuevas sin el esquema `bearerAuth` indefinido | `playwright test perfil-autenticador` | PASS |
| H3.S1.M4 | Criterios en la bóveda de CU-04; catálogos y Postman regenerados | `verificar_criterios.py`, `verificar_seguridad.py` | PASS |

## A medias

Ninguna.

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| — | Ninguna microtarea del plan quedó pendiente | — |

## Evidencia

```text
$ ./gradlew :servicios:identidad:test :servicios:identidad:webTest --no-parallel
BUILD SUCCESSFUL in 52s
./gradlew :servicios:identidad:test -> BUILD SUCCESSFUL · clases 34 · tests 240 · fallas 0 · errores 0 · omitidos 0
./gradlew :servicios:identidad:webTest -> BUILD SUCCESSFUL · clases 34 · tests 226 · fallas 0 · errores 0 · omitidos 0

$ ./gradlew :servicios:identidad:integrationTest --no-parallel   (APORTAYA_TEST_DB_URL=127.0.0.1:5433, sql/aplicar.sql)
BUILD SUCCESSFUL in 5m 59s

$ ./gradlew :servicios:identidad:integrationTest -Paportaya.pruebas.rol=svc_identidad --tests '*CU04RotacionTotpTest' --tests '*CU04TotpTest'
BUILD SUCCESSFUL in 11s
bo.aportaya.identidad.CU04RotacionTotpTest tests 4 fail 0 err 0 skip 0
bo.aportaya.identidad.CU04TotpTest tests 6 fail 0 err 0 skip 0

$ yarn typecheck → rc=0 · npx eslint <archivos tocados> → rc=0 · python3 scripts/verificar_frontend.py backoffice → TODO OK

$ yarn workspace @aportaya/backoffice test:front   (suite completa)
 Test Files  228 passed (228)
      Tests  1652 passed (1652)

$ CI=1 npx playwright test autenticador-obligatorio perfil-autenticador --retries=0
  8 passed (59.0s)
$ CI=1 npx playwright test shell.e2e tablero-y-permisos restaurar-sesion.e2e   (regresión del shell)
  14 passed + shell.e2e:49 re-corrido tras ajustar la lista del menú: 3 passed

$ python3 scripts/generar_gateway.py --verificar · inventario_endpoints.py --check · verificar_matriz_negativa.py ·
  verificar_pruebas_web.py · verificar_contratos_limites.py → rc=0
$ python3 scripts/verificar_seguridad.py → TODO OK · 19 aviso(s)   (ninguno nuevo de este trabajo)
$ python3 scripts/verificar_criterios.py → Sin divergencias entre la boveda y el codigo.
```

- Índice: `evidencia/H1S1M2-M5-web.txt`, `H1S1M3-rotar-totp-unitario.txt`, `H1S1M4-integracion-rol-real.txt`,
  `H2-ng-test-dirigido.txt`, `H2S3M1-simulado.txt`, `H2S3-playwright.txt`, `H3-identidad-test-webtest.txt`,
  `H3-gates-front.txt`, `H3-suite-front-y-regresion-e2e.txt`.
- Artifact de capturas: **no publicado todavía.** Las 8 capturas (`autenticador-qr-{movil,tablet,escritorio}-{claro,oscuro}.png`,
  `perfil-rotacion-qr-escritorio-claro.png`, `perfil-rotacion-listo-escritorio-claro.png`) se tomaron en
  `.playwright/l2-capturas/` (ignorado por git, regla 95.7.1) y **se miraron**: QR legible en los 3 anchos y los 2 temas,
  sin desborde horizontal (el e2e lo afirma), tema oscuro legible a la vista (contraste no medido). Tras mirarlas se agregó un
  rótulo visible sobre las 6 casillas («Escribí el código de 6 dígitos…»), porque la etiqueta de `ap-campo-otp` es solo
  accesible; se re-capturó. Se regeneran con el mismo comando de Playwright; quedan para el artifact del CI del PR.

## Seguridad (regla 90.6)

| Amenaza | Control | Dónde | Prueba |
|---|---|---|---|
| Sesión robada cambia el factor de la víctima | La rotación exige un código **vigente** del TOTP actual (step-up en línea) con antirreuso por paso, consumido en transacción propia | `RotarTotp.java`, `VerificadorTotp.validar` | `CU04RotacionTotpTest.codigoReusado`, `RotarTotpTest.rechazaCodigoMalo` |
| Rotar justo después de una reinscripción asistida (ADR-038 §5) | AP-CU04-11 con `factorReinscritoDesde` y el mismo `enfriamiento-factor` (PT24H) | `RotarTotp.java` | `CU04RotacionTotpTest.enEnfriamiento` (base real), `RotarTotpTest` |
| IDOR: rotar o consultar el factor de otro | El titular sale del token; el cuerpo con `usuarioId` se rechaza 400 AP-VAL-02 | `SesionController.java` | `RotacionTotpWebTest.cuerpoConUsuarioRechazado` |
| Quedar afuera por una rotación abandonada | El factor viejo se desactiva recién al confirmar el nuevo, en la misma transacción | `EnrolarTotp.confirmar`, `FactorTotpRepositorio.desactivarOtros` | `CU04RotacionTotpTest.rotacionCompleta` |
| La semilla en caché o en logs | `Cache-Control: no-store`; nunca se loguea | `SesionController.creado` | `RotacionTotpWebTest.rotarConElTitularDelToken` |
| Redirección abierta con `volverA` | Solo rutas internas, nunca `//…` ni `/ingreso…` | `pantalla-de-autenticador-obligatorio.ts` | spec «límite: volverA externo…» |

Riesgo residual en la sección siguiente.

## No cubierto

- **Identidad real detrás del front.** Los e2e corren contra Prism + dobles declarados (`/sesion/refrescar`, estado del
  TOTP, confirmación, un 422 a propósito). El ciclo completo backoffice → Kong → identidad → PostgreSQL no se ejercitó.
- **La aplicación de autenticación real** leyendo el QR: el QR se renderizó y se miró, no se escaneó con un teléfono.
- **D39 en TEST del lado del servidor.** La guardia es UX (regla 95.6.1): con el interruptor de D39 encendido, el
  servidor sigue aceptando las llamadas de un operador sin TOTP aunque el front no le muestre nada. En producción lo
  impide R-SEG-10 (sin TOTP no hay sesión).
- **Regresión e2e completa del backoffice** (todas las `*.e2e.ts`): se corrieron las mías y las del shell, restauración
  de sesión y tablero; no la suite entera.
- `integrationTest` completo de identidad corrió como superusuario; en modo barrido (rol real) solo las 2 clases de TOTP.

## Desvíos del plan

1. **Step-up en línea en vez de evidencia v2** (ambigüedad A1): no se agregó un acto a `ActoDeGobierno` (enum compartido
   y espejado en `rutas/sistemas`, de otros carriles).
2. Se tocaron archivos **fuera de la lista del carril**, con cambio mínimo y por necesidad: `app.routes.ts` (enchufe de la
   guardia + 2 rutas), `layout/menu-de-usuario.ts` (entrada «Mi perfil»), `layout/shell-financiero.spec.ts`,
   `e2e/shell.e2e.ts` (lista del menú), `nucleo/menu-y-guardias.spec.ts` (doble del estado del TOTP), 4 pruebas web de
   identidad (doble de `RotarTotp`), la bóveda de CU-04, y los **generados** que exige CI (`operaciones.json` en
   `rutas/sistemas/operaciones/dominio`, `catalogo-operaciones.json` de auditoría, colecciones Postman de identidad).
   **Si otro carril regenera esos tres generados, el conflicto se resuelve regenerando**, no a mano.
3. Las dos operaciones nuevas **no declaran** `security: bearerAuth`: ese esquema no está definido en `identidad.yaml`
   y Prism responde 401 a cualquier operación que lo use (lo comprobé con `curl`; también le pasa a
   `confirmarEnrolamientoTotp`, preexistente). Se siguió la forma de la mayoría de las operaciones con sesión
   (p. ej. `/usuarios/yo/perfil`). La autenticación la sigue exigiendo el servidor (`@Permiso`, 401 probado).

## Riesgos residuales

| Riesgo | Impacto | Nota |
|---|---|---|
| Fuerza bruta del código actual con una sesión robada | Cambio de factor | Cada intento gasta el paso (antirreuso), pero **la ruta `identidad--sesion` de Kong no tiene `rate-limiting`** (lo revisé en `despliegue/kong/kong.desplegado.yml`) y la rotación no cuenta intentos. Con ±1 paso, cada intento acierta con probabilidad 3/10⁶. Propuesta: tope de intentos de rotación por usuario o `rate-limiting` en la ruta (Kong es de otro carril) |
| La rotación propia no abre enfriamiento | Una sesión robada que además tiene el teléfono podría rotar y actuar enseguida | Ambigüedad A2; guardar el plazo exige columna nueva (cambio de modelo) |
| Sin evento propio de rotación | La auditoría ve `identidad.factor_enrolado` y el factor viejo inactivo, pero no un hecho «rotado» | Agregar un evento nuevo es cambio de contrato asíncrono |
| `confirmarEnrolamientoTotp` sigue con `security: bearerAuth` indefinido | En Prism responde 401 siempre | Preexistente, fuera de mi alcance; anotado |
| Leyenda del `fieldset` de `ap-enrolamiento-totp` en móvil | La leyenda larga se parte en dos líneas sobre el borde | Componente reusado sin cambios (también en la invitación) |

## Decisiones y ambigüedades

| # | Decisión / supuesto | Confirmar con |
|---|---|---|
| A1 | Step-up de la rotación = código vigente del TOTP actual (no evidencia v2 atada) | Pablo |
| A2 | La rotación propia no abre enfriamiento; sí se bloquea durante el de una reinscripción asistida | Pablo |
| A3 | La guardia falla cerrada (sin respuesta del estado → pantalla de enrolamiento con reintento) | Pablo |
| D4 | La pantalla obligatoria ofrece «Salir y hacerlo después» (cierra la sesión): sin TOTP no hay otra salida | Pablo |

## Procesos al cerrar

`dockerd` y el contenedor `pg5433` (PostgreSQL 16, base descartable con `sql/aplicar.sql`) los levanté yo para jOOQ y la
integración; se bajan al cerrar el turno. Prism y `ng serve` los levantó y bajó Playwright (`CI=1`, sin reuso).
