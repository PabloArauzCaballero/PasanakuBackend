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
