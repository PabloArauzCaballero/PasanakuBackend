# Evidencia dec3 — app Flutter compilada para web contra el stack local

- Stack: `evidencia/stack.txt` (8 servicios `UP`), `ensayo/` (pasarela con CORS) y `ensayo/guiones/` (Playwright, un guion por fila).
- App: `flutter build web --profile --dart-define=API=http://127.0.0.1:8090/api/v1` con Flutter 3.44.8 (`evidencia/build-web.txt`). El build `--release` rechaza `http` en loopback por diseño (`validarGateway`); por eso `--profile`.
- Esto es la app en **Chromium (web)**, no en Android/iOS: no cubre cámara nativa, escáner de documentos, push, biometría ni rendimiento en gama media.
- Las capturas se miraron una por una (guía en los tres viewports y dos temas, error de ingreso, escáner, cuenta B tras salir).
