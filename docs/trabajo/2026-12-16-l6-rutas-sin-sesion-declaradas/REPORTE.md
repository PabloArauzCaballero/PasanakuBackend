# Reporte — Rutas sin sesión de L6 declaradas en la matriz de autorización

> **AVANCE: 3 / 4 — 75,0 %.** (M4, el CI de #960, en curso al escribir esta versión)

- Fecha: 2026-12-16 · Plan: [PLAN.md](./PLAN.md) · Rama: `codex/backoffice-seguridad-rotacion-20261215` (PR #960) · Commit: `865f3f569`
- Peldaño de evidencia alcanzado: `TESTED` (matriz de autorización en local, con kill-test). El cambio es una declaración en una prueba: no cambia comportamiento de runtime.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Línea base reproducida: 8 tests, 3 fallos, dos nombran las rutas de L6 | `./gradlew :plataforma:comun-pruebas:contractTest --tests '*MatrizDeAutorizacionContratoTest'` | PASS (reproduce) — `evidencia/M1-linea-base.txt` |
| H1.S1.M2 | `registrarDespliegue` y `registrarRespaldo` declaradas en `PUBLICAS_QUE_ESCRIBEN`, apuntando al llamador que exige la firma | mismo comando | PASS: 3 → 1 fallo; el que queda es `AMBITO`, previo, y no nombra `auditoria` — `evidencia/M2-con-declaracion.txt` |
| H1.S1.M3 | Kill-test: sin la llamada a `FirmaDeRegistro.firmaValida`, la matriz cae nombrando las dos rutas; el código se restauró | mismo comando con el patrón roto | PASS — `evidencia/M3-kill-test.txt` |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M4 | EN CURSO | `spotlessCheck` ya en verde; falta que termine el paso `15 · contractTest` del CI sobre `865f3f569` |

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
- No se ejercitaron las dos rutas en runtime en esta sesión: el control HMAC ya tenía sus pruebas (`PlataformaWebTest` «firma rechazada: 401», `FirmaDeRegistroTest`), que no se tocaron.
- No se revisó el script del host que firma y llama a estas rutas.

## Desvíos del plan
ninguno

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
