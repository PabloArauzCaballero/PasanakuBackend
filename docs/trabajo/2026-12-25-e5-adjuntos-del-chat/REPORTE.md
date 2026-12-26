# Reporte — Las fotos y los audios del chat se ven

> **AVANCE: 14 / 14 — 100 %.**

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Ramas: `claude/e5-soporte-20261225-h25` (H1), `-h28` (H2), `-h30` (H3) y `-h31` (H4)
- Peldaño de evidencia alcanzado: `TESTED`. Falta la prueba con la app y todos los servicios juntos.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | `conversaciones` 0.4.0 tiene la ruta que la app ya pedía | `scripts/regenerar.sh` | PASS, segunda corrida sin cambios |
| H1.S1.M2 | La foto y el audio llegan enteros a las dos partes | `:servicios:conversaciones:integrationTest` | PASS |
| H1.S1.M3 | Una persona ajena y quien dejó el negocio reciben 404 | ídem | PASS |
| H1.S1.M4 | El tipo es el detectado al subir y el navegador no ejecuta nada | `:servicios:conversaciones:webTest` | PASS |
| H2.S1.M1 | `ImagenSinMetadatos` pasa a `comun-dominio`, con sus pruebas y los bordes de cada formato | `:plataforma:comun-dominio:check` | PASS |
| H2.S1.M2 | Los audios M4A salen sin ubicación ni etiquetas | `:plataforma:comun-archivos:check` | PASS |
| H2.S1.M3 | Chat, soporte y perfil entregan limpio, contra MinIO real | `*CU152SinUbicacionMinioRealTest` | PASS |
| H2.S1.M4 | El enlace directo se niega si el archivo guardado lleva datos | ídem | PASS |
| H3.S1.M1 | Los audios de Android (`mp42`) entran igual que los de iPhone; un video con esa marca, no | `:plataforma:comun-archivos:check` | PASS |
| H3.S1.M2 | Tope de ocho niveles al leer un MP4 | ídem | PASS |
| H3.S1.M3 | Lo mismo por el chat | `:servicios:conversaciones:integrationTest` | PASS |
| H4.S1.M1 | El portal pide los bytes al servicio y los muestra desde el navegador | `ng test` de `chat-socios`: 107 | PASS |
| H4.S1.M2 | Si un adjunto no llega, lo dice y cómo reintentar | ídem | PASS |
| H4.S1.M3 | Con la política nueva el audio suena; con la anterior el navegador lo bloqueaba | Chromium con la política de `nginx.desplegado.conf` | PASS |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
```text
./gradlew :servicios:conversaciones:check :servicios:conversaciones:integrationTest :servicios:auditoria:test
BUILD SUCCESSFUL in 5m 1s
```
```text
Con archivos de ffmpeg (codificador real, marca mp42 y M4A), md5 del sonido decodificado
android  original 4bc9fe5ffba5cc3469183609f742f9ad  limpio 4bc9fe5ffba5cc3469183609f742f9ad
iphone   original f8e7f1ce8d8c256c25fd480ae125099c  limpio f8e7f1ce8d8c256c25fd480ae125099c
video    RECHAZADO
```
- Artifact de capturas: ninguno, sin cambio visual.

## Seguridad
- Amenaza: que alguien de afuera abra la foto de una conversación con solo tener su dirección.
- Control: `CU152Adjuntos.leible` comprueba en cada pedido que la persona participa y que el adjunto es de esa conversación; la lectura deja rastro. Los topes, 10 MB la foto y 5 MB el audio, se aplican al subir.
- Prueba: `CU152AdjuntosTest` y `CU152AdjuntosMinioRealTest`.
- Riesgo residual: un archivo ya descargado queda en el teléfono de quien lo abrió.

## No cubierto
- **Sin teléfono real.** La marca de Android sale del código fuente de Android 8, 11 y 14 y de `record_android` 2.3.0; un fabricante podría cambiarla.
- El portal contra el servicio corriendo: se probó contra el doble de `chat-socios`.
- La app contra el servicio corriendo: lo prueba el equipo de TEST con una foto y un audio.

- Audios AAC y Ogg: se entregan como están. La app graba M4A.
- Lo que ya está guardado sigue con sus datos en el almacén; se limpia cada vez que se entrega.
- Datos reales de teléfonos: los archivos de prueba son sintéticos, con la estructura de cada formato.

## Desvíos del plan
ninguno

## Riesgos residuales
- Para limpiar, el servicio lee el archivo entero: hasta 10 MB por foto en cada entrega. El tope de cuántas a la vez llega con las condiciones 111 y 127.
- Una foto o un audio que no se pueden leer por dentro no se entregan (503), aunque algún visor los abriera: no se sabe qué llevan.
- `verAdjunto` sigue existiendo hasta que ningún cliente lo use.

## Decisiones y ambigüedades
- El chat es con el negocio, no con una sucursal: lo ve todo ADMIN o ATENCION activo de ese negocio. Otro negocio y quien solo vende reciben 404 (`CU152AdjuntosTest`). Separarlo por sucursal sería una decisión de negocio.
- Al traer el commit chocó solo el plan de soporte; quedó el texto que ya estaba en la unión.
