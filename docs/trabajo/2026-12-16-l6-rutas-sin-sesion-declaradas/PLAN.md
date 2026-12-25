# Plan — Rutas sin sesión de L6 declaradas en la matriz de autorización

- Fecha: 2026-12-16 · Repos afectados: PasanakuBackend · Rama: `codex/backoffice-seguridad-rotacion-20261215` (PR #960, pedido explícito de Pablo) · Predecesor: `docs/trabajo/2026-12-16-test-fallo-consulta-reporte/`
- Resultado observable: en el CI de #960, `MatrizDeAutorizacionContratoTest` deja de señalar `registrarDespliegue` y `registrarRespaldo` como rutas sin sesión que escriben sin control.
- Kill-test: `./gradlew :plataforma:comun-pruebas:contractTest --tests '*MatrizDeAutorizacionContratoTest'` sigue listando alguna de las dos rutas de `auditoria`.

## Hallazgos (fase 1)
- Hecho: `POST /plataforma/despliegues/registros` (`registrarDespliegue`) y `POST /plataforma/respaldos/registros` (`registrarRespaldo`) son `@Publico` (`servicios/auditoria/.../web/PlataformaController.java:54` y `:61`). Los llama el autodespliegue del host, que no tiene usuario.
- Hecho: el control existe y se aplica ANTES de escribir: `RegistrarOperacionDePlataforma` llama a `FirmaDeRegistro.firmaValida` (HMAC-SHA256, comparación en tiempo constante, rechaza sin secreto) y a `FirmaDeRegistro.dentroDeLaVentana` (10 min) y lanza `FirmaRechazada`; recién después escribe. La idempotencia por `claveEvento` está documentada en el contrato.
- Hecho: el 401 por firma rechazada ya tiene prueba (`servicios/auditoria/.../web/PlataformaWebTest.java:82`) y la firma tiene la suya (`FirmaDeRegistroTest.java`).
- Hecho: lo que falta es la DECLARACIÓN en `PoliticaDeAcceso.PUBLICAS_QUE_ESCRIBEN` (`plataforma/comun-pruebas/.../seguridad/PoliticaDeAcceso.java:41`). Por eso caen dos pruebas de la matriz: «toda ruta pública que cambia estado declara un control compensatorio» y «la lista de rutas sin sesión es exactamente la declarada».
- Hecho: la tercera prueba en rojo («operación de participante que nombra a una persona», tabla `AMBITO`) ya fallaba en `dev` con la misma aserción (job 150798748993). No es de L6.

## Alcance
- IN: `plataforma/comun-pruebas/src/test/java/bo/aportaya/plataforma/pruebas/seguridad/PoliticaDeAcceso.java` (dos entradas nuevas).
- OUT: el código de L6 (ya tiene el control), la tabla `AMBITO` y su prueba en rojo previa, la prueba de la matriz, cualquier otra ruta.
- Ambigüedades: la ruta es pública por diseño de L6 (autodespliegue sin usuario). Esa decisión ya está escrita en el `@Publico` y en el contrato; acá solo se la registra en la tabla. Confirmar con Pablo si prefiere otra autenticación (por ejemplo, una cuenta de servicio de L3) en lugar de la firma HMAC.

## H1 — Las dos rutas de L6 quedan declaradas con su control real
**CA:** Dado el contrato de `auditoria`, cuando corre la matriz de autorización, entonces `registrarDespliegue` y `registrarRespaldo` figuran como públicas que escriben, con el archivo y el patrón donde se exige la firma, y la matriz verifica que ese patrón existe.
**DoD:** `contractTest` de `comun-pruebas` sin fallos que nombren rutas de `auditoria` · kill-test del patrón · CI de #960.
**Estado:** HECHO — S1 2026-12-25: H1.S1 completa y CI de #960 verde (run 49915618003, `../2026-12-25-s1-ci-filas/evidencia/filas-l5-l8.txt`)

### H1.S1 — Declaración y verificación
**CA:** las dos entradas apuntan al código que de verdad exige la firma, no a una clase que podría quedar sin uso.
**DoD:** salidas en `evidencia/`.
**Estado:** HECHO — S1 2026-12-25: M1–M4 HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Línea base: correr la matriz antes del cambio | Quedan a la vista los 3 fallos y cuáles nombran a L6 | `./gradlew :plataforma:comun-pruebas:contractTest --tests '*MatrizDeAutorizacionContratoTest'` → 3 FAILED | HECHO — `evidencia/M1-linea-base.txt` |
| H1.S1.M2 | Agregar las dos entradas a `PUBLICAS_QUE_ESCRIBEN`, con archivo `RegistrarOperacionDePlataforma.java` y patrón `FirmaDeRegistro\.firmaValida` | Solo queda en rojo la prueba de `AMBITO` (previa) | mismo comando → 1 FAILED, ninguno nombra `auditoria` | HECHO — `evidencia/M2-con-declaracion.txt` |
| H1.S1.M3 | Kill-test del control: sin la llamada a `firmaValida`, la matriz cae | Quitar temporalmente la llamada hace fallar «control compensatorio»; se restaura | mismo comando con la línea comentada → FAILED que nombra `registrarDespliegue`; `git diff` vacío en `servicios/` al final | HECHO — `evidencia/M3-kill-test.txt` |
| H1.S1.M4 | Formato y CI de #960 | `spotlessCheck` en verde; en CI, `contractTest` ya no nombra rutas de `auditoria` | `./gradlew :plataforma:comun-pruebas:spotlessCheck` → exit 0 · log del job «Los cinco corredores» | HECHO — S1 2026-12-25: en el CI del HEAD de #960 (c7b05dd0, run 49915618003) el job «Los cinco corredores» (153849037956) corrió `./gradlew contractTest` → `:plataforma:comun-pruebas:contractTest` y BUILD SUCCESSFUL in 1m 25s, sin fallos que nombren `auditoria` (`../2026-12-25-s1-ci-filas/evidencia/filas-l5-l8.txt`) · spotless en verde (`evidencia/M4-formato-y-ci.txt`) · (antes) A MEDIAS por Docker Hub 429 |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| El job sigue en rojo por `AMBITO`, que ya fallaba en `dev` | #960 no queda verde solo con esto | Se reporta aparte, con la evidencia de `dev` |
| Patrón apuntado a una clase que existe pero no se usa | El control sería nominal | El patrón apunta al llamador, y M3 lo mata a propósito |
