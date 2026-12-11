# Plan — Logo Aporteo (diseño propio) en la app y el ícono del launcher

- Fecha: 2026-12-11 · Repos afectados: PasanakuBackend (monorepo fuente; PasanakuFrontend es espejo `sync: dev`)
- Rama: `richard-p/logo-aporteo` (desde `origin/dev` `6ea246d1`) · Responsable: **Richard-P**
- Predecesor: ninguno
- Resultado observable: quien instala la app ve en el launcher el isotipo de Aporteo (arcos blanco/naranja
  sobre verde) y, al abrirla, la portada y la pantalla de inicio de sesión muestran el logo con título
  «APORTEO — Juntos aportamos, juntos avanzamos.» diseñado por el equipo.
- Kill-test: abrir la portada y ver todavía el cuadro naranja con «AportaYa», o ver en `mipmap-*` el ícono viejo.

## Fuentes (provistas por el usuario en la sesión, 2026-12-11)
- `logo-con-titulo` 1080×1080 RGBA, fondo `#005A39`, isotipo + «APORTEO» + lema.
- `isotipo` 1080×1080 RGBA, fondo `#005A39`, solo los arcos.
- Procedencia: diseño propio del equipo entregado por el usuario. Maestros en `herramientas/marca-aporteo/`.

## Alcance
- IN: maestros + script generador; versiones sin fondo para la app; `BandaDeMarca` (portada) usa el logo con
  título; `BandaDeIngreso` (iniciar sesión) usa el isotipo; ícono Android (legacy + adaptativo), iOS y web de Flutter.
- OUT: landing pública y apps Angular web y portal (el backoffice entra solo en su panel de ingreso, H1.S3); splash nativo; textos «AportaYa» del resto de la app;
  `PintorDeMarca` (sigue usándose en menú lateral, refresco, apertura).
- Ambigüedades registradas:
  - «logo con el título para la página»: no está claro si «la página» es la landing o la web Angular.
    Supuesto: en este trabajo se aplica a la app (portada + inicio de sesión) y se deja la web como pendiente a
    confirmar con Richard-P/Pablo, porque el logo es blanco sobre verde y las cabeceras web son claras.
  - Nombre: el logo dice «Aporteo»; muchos textos dicen «AportaYa». No se renombra la app en este trabajo.

## H1 — La marca de Aporteo reemplaza al logo viejo en la app
**CA:** Dado el APK/IPA construido desde la rama, cuando se instala y se abre, entonces el launcher muestra el
isotipo nuevo y la portada/inicio de sesión muestran el logo nuevo, en claro y oscuro.
**DoD:** `flutter analyze` sin errores nuevos · goldens/tests de identidad en verde · capturas inspeccionadas.
**Estado:** A MEDIAS (todo verificado salvo H1.S4.M1, que espera decisión de Pablo)

### H1.S1 — Recursos de imagen
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Maestros + script `generar.py` que quita el fondo `#005A39` y produce PNG sin fondo 1x/2x/3x | Los PNG tienen alfa 0 en las esquinas y conservan blanco/naranja | `python3 herramientas/marca-aporteo/generar.py` → lista de archivos; inspección de captura | HECHO (evidencia/generar.txt, esquinas alfa 0, vista previa inspeccionada) |
| H1.S1.M2 | Íconos de launcher Android (mipmap legacy + `mipmap-anydpi-v26` adaptativo), iOS (sin alfa) y web | Tamaños correctos por densidad | `file` sobre cada PNG → dimensiones esperadas | HECHO (evidencia/generar.txt) |

### H1.S2 — Pantallas
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | `LogoAporteo`/`IsotipoAporteo` en `aportaya_diseno` (Image.asset del paquete, con semántica «Aporteo») | Widget renderiza el PNG | test de widget | HECHO (renderiza en capturas y goldens; evidencia/analyze.txt) |
| H1.S2.M2 | `BandaDeMarca` usa `LogoAporteo` | La portada muestra el logo nuevo | captura 3 viewports × 2 temas | HECHO (capturas 360/600/1024 × claro/oscuro inspeccionadas; logo 144 px en pantallas < 800 px de alto) |
| H1.S2.M3 | `BandaDeIngreso` usa `IsotipoAporteo` | Iniciar sesión muestra el isotipo nuevo | captura | HECHO (capturas inspeccionadas) |
| H1.S2.M4 | Regresión: `flutter analyze` + tests de identidad/goldens afectados | Verde, o goldens regenerados declarados | salida pegada | HECHO (31+2 goldens regenerados; goldens 492/492 dos corridas, test:front 1618/1618, a11y 32/32) |

### H1.S3 — Login del backoffice (pedido agregado por el usuario a mitad de sesión)
**CA:** Dado el ingreso del backoffice en escritorio (≥1024 px), cuando se abre, entonces el panel verde de la izquierda
muestra el logo Aporteo con título en lugar del símbolo + «AportaYa».
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S3.M1 | `generar.py` escribe `apps/backoffice/public/marca/logo-aporteo.png`; `PanelDeMarca` lo usa con alt, ancho/alto fijos | El panel muestra el logo nuevo | spec de `pantalla-de-ingreso` en verde + captura escritorio | HECHO (typecheck 0, lint 0, spec 13/13, captura 1366 claro/oscuro) |
| H1.S3.M2 | Debajo de 1024 px el panel se oculta y queda el símbolo viejo sobre la tarjeta: se reemplaza por el isotipo con su fondo verde (como el ícono de la app) en `pantalla-de-ingreso` y `marco-de-acceso` | En 390 y 820 px se ve el isotipo nuevo | captura 390/820 × claro/oscuro | HECHO (capturas 390/820 claro/oscuro) |

### H1.S4 — Guard de CI `sin_capturas.sh` (descubierto a mitad de camino)
El guard rechaza toda imagen nueva fuera de su allowlist (íconos, goldens, landing). Los 10 PNG de marca nuevos
(`packages/diseno_flutter/assets/marca/**`, `apps/backoffice/public/marca/*`, `herramientas/marca-aporteo/maestros/*`)
son recursos del producto, no capturas, pero no están en la allowlist. Las excepciones previas las decidió Pablo.
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S4.M1 | Excepción acotada para los PNG de marca en `scripts/ci/sin_capturas.sh` | El guard sale 0 en la rama | `bash scripts/ci/sin_capturas.sh origin/dev` → exit 0 | BLOQUEADO — DECISION_REQUIRED: cambiar la política del guard es decisión de Pablo (la edición fue denegada en la sesión). Destraba: Pablo aprueba la excepción o indica otra ubicación para los recursos |

## Hallazgos durante la ejecución
- `PasanakuBackend` es el monorepo fuente; `PasanakuFrontend` es espejo (`sync: dev <sha>`). Se trabajó solo en el fuente.
- Los goldens de portada/ingreso eran no deterministas con la imagen: la caché de imágenes persiste entre tests del
  mismo archivo. Se agregó `precargarImagenesDeMarca` en `apps/movil/test/comun.dart` (llamada desde `asentar`).
- `h8_portada_mfa_oscuro_test` (360×740, texto 130 %) detectó que el logo a 200 px empujaba las garantías debajo de
  los botones: por eso el logo baja a 144 px en pantallas de menos de 800 px de alto.

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Goldens de portada cambian | CI rojo | Regenerar los goldens afectados y declararlo |
| Recorte del adaptativo en Samsung | Ícono cortado | Foreground dentro de la zona segura (66/108) |
