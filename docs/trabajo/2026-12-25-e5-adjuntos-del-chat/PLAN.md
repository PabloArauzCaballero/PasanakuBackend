# Plan — Las fotos y los audios del chat se ven

- Fecha: 2026-12-25 · Repos afectados: pasanakubackend · Ramas: `claude/e5-soporte-20261225-h25` (H1) y `-h28` (H2) · Predecesor: `2026-12-25-e5-soporte`
- Resultado observable: quien participa de una conversación ve la foto y escucha el audio que le mandaron.
- Kill-test: subir una foto, pedir sus bytes como la otra parte y recibir 404.

## Alcance
- IN: `verContenidoDeAdjunto` en `conversaciones` 0.4.0, que la app ya pedía, y sus pruebas.
- OUT: retirar `verAdjunto`; el resto de `-h2`.
- Ambigüedades registradas: ninguna.

## H1 — Los adjuntos llegan
**CA:** Dada una foto o un audio enviados, cuando los abre quien participa, entonces llegan enteros; a cualquier otra persona, 404. **DoD:** `check` e `integrationTest` de `conversaciones`. **Estado:** HECHO
### H1.S1 — Servidor
**CA:** ídem. **DoD:** ídem. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Traer la operación (`c481a129b`) y subir el contrato | la ruta existe y los generados están al día | `scripts/regenerar.sh` dos veces, sin cambios | HECHO |
| H1.S1.M2 | Foto y audio enteros contra MinIO, para las dos partes | los mismos bytes y el tipo detectado al subir | `CU152AdjuntosMinioRealTest` | HECHO |
| H1.S1.M3 | Una persona ajena y quien ya no trabaja en el negocio no los ven | 404 | ídem | HECHO |
| H1.S1.M4 | El navegador no ejecuta nada | tipo fijo, `nosniff`, `sandbox`, sin caché | `MensajesWebTest` | HECHO |

## H2 — Nadie ve dónde se sacó la foto (condición 285, solo al entregar)
**CA:** Dada una foto o un audio con ubicación, cuando los recibe otra persona, entonces llegan sin ella y se ven u oyen igual. **DoD:** `check` e `integrationTest`. **Estado:** HECHO
### H2.S1 — Almacén
**CA:** ídem. **DoD:** ídem. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Una sola pieza para fotos, compartida con `publicidad` | sin copias; `publicidad` sigue igual | pruebas de `comun-dominio` y `publicidad` | HECHO |
| H2.S1.M2 | Audios M4A | se van las etiquetas y el sonido no se corre | `AudioSinRastroTest` | HECHO |
| H2.S1.M3 | Chat, soporte y perfil entregan limpio lo nuevo y lo viejo | el original no cambia; el largo es el de lo entregado | `CU152SinUbicacionMinioRealTest` | HECHO |
| H2.S1.M4 | El enlace directo no entrega un original con datos | sin enlace si el archivo los lleva | ídem | HECHO |

Al subir lo limpia la condición 111, de otra sesión: no va acá.

## H3 — Entran los audios que graba la app en Android y en iPhone (condición 296)
**CA:** Dado un audio grabado con la app en cualquiera de los dos teléfonos, cuando se manda por el chat, entonces entra; un video, no. **DoD:** `check` de `comun-archivos` e integración de `conversaciones`. **Estado:** HECHO
### H3.S1 — Reconocerlos
**CA:** ídem. **DoD:** ídem. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Lista cerrada: `M4A ` (iPhone) y `mp42` (Android), solo si todas las pistas son de sonido | 1 s y 5 MB entran; video, cortado y otra marca, no | `AudioDeTelefonoTest` | HECHO |
| H3.S1.M2 | Un archivo con miles de cajas anidadas se rechaza | sin agotar la pila | ídem | HECHO |
| H3.S1.M3 | Por el chat, con MinIO y PostgreSQL | el de Android entra y sale sin ubicación; el disfrazado, 422 | `CU152SinUbicacionMinioRealTest` | HECHO |

El chat de soporte admite solo fotos: ahí no hay audios.

## H4 — El negocio ve las fotos y escucha los audios en su portal
**CA:** Dado un mensaje con foto o audio, cuando el negocio abre la conversación en el portal, entonces lo ve o lo escucha; si no llega, se lo dice. **DoD:** `ng test` de `chat-socios` y prueba con la política de contenido del sitio. **Estado:** HECHO
### H4.S1 — Portal
**CA:** ídem. **DoD:** ídem. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Pedir los bytes al servicio, una vez por adjunto, y soltarlos al cerrar | no usa el enlace al almacén | `conversacion-abierta.spec.ts` | HECHO |
| H4.S1.M2 | Decir que no llegó, en vez de «Cargando» para siempre | foto y audio | ídem | HECHO |
| H4.S1.M3 | La política del sitio deja oír el audio | `media-src blob:` en los dos nginx | navegador con esa política | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Queda otra ruta que la app pide y el servidor no tiene | otra pantalla en 404 | se compararon todas; no hay otra |
