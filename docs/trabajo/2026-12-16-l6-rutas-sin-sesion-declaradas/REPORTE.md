# Reporte — Rutas sin sesión de L6 declaradas en la matriz de autorización

> **AVANCE: 4 / 4 — 100,0 %.** Actualizado por S1 el 2026-12-25: H1.S1.M4 cerrada con el CI verde del HEAD de #960 (contractTest en «Los cinco corredores», run 49915618003); ver [../2026-12-25-s1-ci-filas/REPORTE.md](../2026-12-25-s1-ci-filas/REPORTE.md).
>
> (antes) **AVANCE: 3 / 4 — 75,0 %.** El CI de #960 no pudo verificar el cambio: el runner no logra bajar `postgres:16` de Docker Hub (3 intentos). En local la matriz pasa de 3 fallos a 1 (el previo de `AMBITO`).

- Fecha: 2026-12-16 · Plan: [PLAN.md](./PLAN.md) · Rama: `codex/backoffice-seguridad-rotacion-20261215` (PR #960) · Commit: `865f3f569`
- Peldaño de evidencia alcanzado: `TESTED` (matriz de autorización en local, con kill-test). El cambio es una declaración en una prueba: no cambia comportamiento de runtime.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Línea base reproducida: 8 tests, 3 fallos, dos nombran las rutas de L6 | `./gradlew :plataforma:comun-pruebas:contractTest --tests '*MatrizDeAutorizacionContratoTest'` | PASS (reproduce) — `evidencia/M1-linea-base.txt` |
| H1.S1.M2 | `registrarDespliegue` y `registrarRespaldo` declaradas en `PUBLICAS_QUE_ESCRIBEN`, apuntando al llamador que exige la firma | mismo comando | PASS: 3 → 1 fallo; el que queda es `AMBITO`, previo, y no nombra `auditoria` — `evidencia/M2-con-declaracion.txt` |
| H1.S1.M3 | Kill-test: sin la llamada a `FirmaDeRegistro.firmaValida`, la matriz cae nombrando las dos rutas; el código se restauró | mismo comando con el patrón roto | PASS — `evidencia/M3-kill-test.txt` |

## A medias
### H1.S1.M4 — Formato y CI de #960
- Qué anda: `./gradlew :plataforma:comun-pruebas:spotlessCheck` → exit 0. En local, la matriz con el cambio da 1 fallo (`AMBITO`, previo) y ninguno nombra `auditoria`.
- Qué no anda: el job «Los cinco corredores» no llegó a correr `contractTest` con el cambio. Falla en «Initialize containers»: `docker pull postgres:16` responde `429 Too Many Requests` y `authentication required - incorrect username or password` (runs 49886682703 y 49893103671, 3 jobs).
- Qué falta exactamente: que el runner pueda bajar `postgres:16` (esperar a que Docker Hub levante el límite, o revisar la credencial de Docker Hub del CI) y relanzar «Los cinco corredores»; el resultado esperado es `contractTest` en rojo SOLO por `AMBITO`.
- Dónde quedó: rama `codex/backoffice-seguridad-rotacion-20261215`, commits `865f3f569` (código) y `be980355f` (reporte); compila y la matriz corre en local.

## Pendiente
ninguno (M4 está en A MEDIAS)

## Evidencia
```text
$ ./gradlew -q :plataforma:comun-pruebas:contractTest --tests '*MatrizDeAutorizacionContratoTest'
antes:   8 tests completed, 3 failed   (dos nombran auditoria POST /plataforma/{despliegues,respaldos}/registros)
despues: 8 tests completed, 1 failed   ([entradas de PoliticaDeAcceso.AMBITO que ya no corresponden a ninguna operacion])
kill-test (patron roto): 8 tests completed, 2 failed — «el control «FirmaDeRegistro\.firmaValida» ya no esta en …RegistrarOperacionDePlataforma.java»

$ ./gradlew -q :plataforma:comun-pruebas:spotlessCheck
exit=0
```
- Artifact de capturas: ninguno: sin cambio visual.

## No cubierto
- La matriz con este cambio no corrió en el CI (Docker Hub). Solo hay evidencia local.
- No se ejercitaron las dos rutas en runtime en esta sesión: el control HMAC ya tenía sus pruebas (`PlataformaWebTest` «firma rechazada: 401», `FirmaDeRegistroTest`), que no se tocaron.
- No se revisó el script del host que firma y llama a estas rutas.

## Desvíos del plan
- Hubo que relanzar el CI dos veces: un push de solo documentación canceló la primera corrida, y las siguientes cayeron por Docker Hub. No se siguió relanzando para no insistir contra un límite de descargas.

## Riesgos residuales
- **`contractTest` sigue en rojo** por `MatrizDeAutorizacionContratoTest` → «entradas de `PoliticaDeAcceso.AMBITO` que ya no corresponden a ninguna operación». Ya fallaba en `dev` con la misma aserción (job 150798748993). No es de L6; queda fuera de alcance.
- Seguridad (regla 90.6):
  - Amenaza: cualquiera que conozca la URL registra despliegues o respaldos falsos en el tablero de sistemas, o repite uno viejo.
  - Control: `RegistrarOperacionDePlataforma` exige `FirmaDeRegistro.firmaValida` (HMAC-SHA256 con `APORTAYA_OPERACION_SECRETO_DE_REGISTRO`, comparación en tiempo constante, sin secreto rechaza todo) y `dentroDeLaVentana` (10 min) antes de escribir; idempotencia por `claveEvento`.
  - Prueba: `PlataformaWebTest` (401 con firma rechazada, 400 con cuerpo inválido) y, desde ahora, la matriz con kill-test.
  - Riesgo residual: un secreto filtrado deja registrar eventos falsos hasta rotarlo; solo afecta al registro de operaciones de plataforma, no a dinero.

## Decisiones y ambigüedades
- El patrón apunta al llamador (`RegistrarOperacionDePlataforma.java`) y no a `FirmaDeRegistro.java`: así la matriz cae si alguien deja de llamar a la firma, no solo si borra la clase.
- Se mantuvo la decisión de L6 de dejar las rutas públicas con firma HMAC. Confirmar con Pablo si prefiere autenticar el autodespliegue con una cuenta de servicio (carril L3) en lugar de la firma.
- Se empujó a la rama de #960 (de Codex) por pedido explícito de Pablo; commit nuevo, sin reescribir historia.
