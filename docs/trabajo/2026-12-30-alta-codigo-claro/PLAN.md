# Plan — el paso del código del alta se entiende sin buscar

- Fecha: 2026-12-30 · Repo: AportaYa (`apps/movil`) · Rama: `claude/f1-alta-codigo-claro-20261230`
- Resultado observable: en el paso del código la persona ve a dónde buscar, que puede estar en spam y qué hacer si ya tiene cuenta.
- Kill-test: una pantalla que afirme que el código salió, o un error del servidor sin texto en pantalla.

## Alcance
- IN: `PasoCorreo`, sus textos, el texto de «sin conexión» del pedido del código y sus pruebas.
- OUT: contrato y servidor (la pantalla es igual exista o no la cuenta), envío de correo en TEST, otros goldens.

## H1 — Paso del código claro
**CA:** dado el paso del código, cuando la persona lo abre, entonces ve el correo enmascarado, el aviso de spam y «Ya tengo una cuenta» sin desplazar.
**DoD:** `flutter analyze` sin problemas y `alta_codigo_correo_test.dart` en verde.

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Título, destino, spam y bloque de cuenta | visibles en claro, oscuro y texto al 200 % | prueba dirigida | HECHO |
| H1.S1.M2 | Errores del pedido del código | cada caso se ve y se reintenta | 14 casos en verde | HECHO |
| H1.S1.M3 | Goldens del paso regenerados en Linux | 6 imágenes nuevas, ninguna otra cambia | imagen Linux 3.44.8 y comparación | HECHO |
| H1.S1.M4 | Bloque de cuenta compacto y casillas visibles con teclado | 360 dp, texto 130 %, teclado abierto | prueba dirigida | HECHO |
| H1.S1.M5 | Suite completa de la app en Linux sin fallas | todo en verde | `flutter test` | HECHO (2027-01-01): `yarn workspace @aportaya/movil test:suite` en Linux: «3532 tests passed, 4 skipped», corrida 53157913842 (`../2027-01-01-pantalla-cobranza/evidencia/suite-app.txt`) |
