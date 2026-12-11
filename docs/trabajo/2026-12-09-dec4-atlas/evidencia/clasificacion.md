# Clasificación de las filas abiertas (regla 65, tres niveles)

Capturas miradas (6 de 342, muestra): `/ayuda` 390 claro, `/sistemas/proveedores` 390 oscuro, `/operacion/reversos` 768 oscuro. Resto: revisión automática (URL final, h1, desborde, red, consola).

## Hallazgos del recorrido (no corregidos: fuera de alcance, regla 00 §3)
1. `/ayuda` a 390 px: desborde horizontal de 252 px (claro y oscuro); las dos filas de filtros salen del contenedor y ensanchan la página.
2. 502 en `/sistemas/proveedores`, `/sistemas/webhooks`, `/configuracion/tarifario`, `/configuracion/mensajeria`: servicios `notificaciones` y `tarifas` no están en el stack de 8 (ENVIRONMENT). La UI muestra error accionable con código de seguimiento (visto en captura).
3. `/cumplimiento`: 404 en `GET /api/v1/identidad/verificaciones`: ese endpoint es del servicio `kyc` (no levantado) y el proxy local lo manda a `identidad` (ENVIRONMENT).
4. 18 rutas redirigidas: 7 por permiso del rol ADMIN (coincide con el consolidado previo) y las raíces `/operacion`, `/cumplimiento`, `/sistemas` hacia su primera sección.

## Filas de dispositivo
| Fila | Clase | Doble de tres niveles | Pendiente contra lo real |
|---|---|---|---|
| H10.S2.M2 alta completa (dorso→fase 4) | ENVIRONMENT (cámara/escáner nativos) | Según el reporte de dec3, hay dobles de escáner/vida en tests de widget; NO re-ejecutados en esta sesión; web llega a fase 2 | Android/iOS con cámara |
| H10.S2.M4 candado, arranque en frío | DECISION_REQUIRED + ENVIRONMENT | `bloquearAlArrancar` es no-op en web por diseño; no se cambia sin Pablo | Pablo: ¿bloquear también en web? Android/iOS |
| H6.S3.M8 rendimiento gama media | ENVIRONMENT | No existe doble válido de medición de cuadros (declarado en dec3) | `flutter run --profile` en Android gama media |
| H6.S2.M3 umbrales de pose | De Pablo, teléfono real | — | Pablo, 10 altas |
| Campaña H3.S3.M1 (H7.S1.M3 etc.) | ENVIRONMENT (`kyc`, almacén, imágenes) | No se simuló en esta sesión (sin ejecutar); declarado pendiente | Levantar `kyc` + almacén |


---
## Actualización 2026-12-11 (dec11-lote19) — regla 65, dobles ejecutados con Flutter 3.44.8

Entorno: Flutter 3.44.8 (`git clone -b 3.44.8`), clientes Dart y tokens generados. Salidas literales en `docs/trabajo/2026-12-11-dec11-lote19/evidencia/`.

| Fila | Clase | Doble (apps/movil) | Correcto / Límite / Inválido | Resultado | Pendiente contra lo real |
|---|---|---|---|---|---|
| H10.S2.M2 alta (pose, escáner, vida) | ENVIRONMENT (cámara/escáner nativos) | `test/unidad/juez_de_pose_test.dart`, `test/identidad/fotos_de_identidad_test.dart`, `prueba_de_vida_ciclo_de_vida_test.dart`, `test/widget/paso_capturas_test.dart`, `test/web/camara_web_test.dart` | correcto: de frente sostenido dispara · límite: bordes del giro 28 sí / 27 no / 71 de más, un cuadro menos no dispara · inválido: sin cara, dos caras, lejos, descentrado, ojos cerrados | `flutter-pose-escaner-vida.txt` 26/26; suite completa `flutter test test/identidad` 228/228 (`flutter-identidad.txt`) | rostro y escáner reales en teléfono |
| H10.S2.M4 candado | DECISION_REQUIRED (supuesto: la web no bloquea al arrancar, a confirmar con Pablo) + ENVIRONMENT | `test/unidad/control_de_bloqueo_test.dart` | correcto / límite web (`bloquearAlArrancar` no-op con `kIsWeb`) / inválido | `flutter-candado-rendimiento.txt` | Face ID/huella reales |
| H6.S3.M8 rendimiento gama media | ENVIRONMENT (dispositivo) | `test/rendimiento/costo_por_cuadro_test.dart` + `informe_de_cuadros_doble_test.dart`: el medidor de cuadros es doble | correcto (cuadro rápido) / límite (40 movimientos) / inválido (el medidor SÍ detecta un cuadro lento) | 15/15 en `flutter-candado-rendimiento.txt` | `flutter run --profile` en Android de gama media: fuera del alcance de la nube (fila de origen: 2026-10-11-alta-atlas-sesion-premium H6.S3.M8) |
| Campaña H3.S3.M1 (kyc + almacén) | ya no es ENVIRONMENT | stack real, no doble: kyc + MinIO | alta con 5 fotos a MinIO 201 → aprobación 200 → `ACTIVO/BASICO` → login 200 → credencial mala 422 | `kyc-minio-h7s1m3-salida.txt` | Kong real |

Hallazgos de la sección «Hallazgos del recorrido» de arriba, re-verificados el 2026-12-11 con `kyc`, `notificaciones` y `tarifas` arriba: los 502 de `/sistemas/proveedores`, `/sistemas/webhooks`, `/configuracion/tarifario`, `/configuracion/mensajeria` y el 404 de `/cumplimiento` desaparecieron (eran ENVIRONMENT); el desborde de `/ayuda` a 390 px es 0 px en las 6 combinaciones (ver `recorrido-matriz.json`).
