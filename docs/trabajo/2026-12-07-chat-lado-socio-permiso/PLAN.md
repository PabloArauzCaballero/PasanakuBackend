# Plan — Chat lado SOCIO: el permiso de ruta no deja entrar al usuario de socio

- Fecha: 2026-12-07 · Repos afectados: PasanakuBackend (servicios/conversaciones) · Predecesor: Ola 3 chat (CU-151..158)
- Resultado observable: un usuario de socio (rol global ANUNCIANTE con PORTAL_SOCIO, miembro ACTIVO ADMIN/ATENCION) puede operar el chat del lado SOCIO; hoy recibe 403 AP-SEG-01 en `POST /conversaciones/{id}/mensajes`.
- Kill-test: test web con sesion `ANUNCIANTE`+`PORTAL_SOCIO` envia mensaje -> hoy 403 (debe fallar ANTES del arreglo).

## Hechos (descubrimiento)
- `GuardiaDePermiso` (plataforma/comun-web/.../seguridad/GuardiaDePermiso.java) pasa si rol == codigo o permisos contiene el codigo; `@PermisoAlternativo` es la segunda via (usado en identidad, publicidad, aportes, etc.).
- Todas las rutas de `servicios/conversaciones/.../web/Rutas*.java` llevan `@Permiso("PARTICIPANTE")`.
- La autorizacion por objeto vive en `aplicacion/chat/AccesoPorBase.java` (lado SOCIO: miembro activo ADMIN/ATENCION; VENTAS y extranos -> 404). No se toca.
- Docker no esta disponible en este contenedor: los tests con Testcontainers (integrationTest) no se pueden correr aqui.

## Alcance
- IN: `@PermisoAlternativo("PORTAL_SOCIO")` en las operaciones que usa el lado SOCIO; descripcion 403 en `conversaciones.yaml`; tests web (guardia + matriz negativa) y de integracion (acceso por objeto); hallazgos en otros servicios solo anotados.
- OUT: `iniciarConversacion` y `listarMisConversaciones` (cliente); AccesoPorBase; otros servicios (publicidad, nucleo-financiero) — solo se anotan.
- Ambiguedades: ninguna bloqueante. Supuesto: denunciar, boleto de tiempo real y preferencias globales tambien las usa el lado SOCIO -> se abren a PORTAL_SOCIO.

## H1 — El lado SOCIO opera el chat con un usuario de socio normal
**CA:** Dado un usuario ANUNCIANTE/PORTAL_SOCIO miembro ADMIN del socio, cuando opera bandeja, mensajes, adjuntos, lectura, eventos, reaccion, borrado, bloqueo y preferencias, entonces la guardia lo deja pasar y AccesoPorBase decide por objeto (404 si no corresponde). Un rol sin PARTICIPANTE ni PORTAL_SOCIO sigue 403; sin token 401; iniciarConversacion sigue solo PARTICIPANTE.
**DoD:** webTest del servicio en verde (salida en evidencia/), integrationTest de acceso por objeto escrito (BLOCKED por Docker si no corre), gates del repo.
**Estado:** TODO

### H1.S1 — Reproduccion y matriz de guardia (web)
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Test web que reproduce el 403 (ANUNCIANTE+PORTAL_SOCIO envia mensaje) | falla antes del arreglo con 403 | `gradlew :servicios:conversaciones:webTest --tests *LadoSocio*` -> rojo | HECHO |
| H1.S1.M2 | Matriz negativa web: sin token 401, rol sin ambos 403, iniciarConversacion 403 para PORTAL_SOCIO, cliente igual | binario | mismo comando | HECHO |

### H1.S2 — Arreglo
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | `@PermisoAlternativo("PORTAL_SOCIO")` en las rutas del lado SOCIO | M1 y M2 en verde | webTest en verde | HECHO |
| H1.S2.M2 | conversaciones.yaml: descripcion 403 de esas operaciones, sin cambiar el contrato | el generador compila | `gradlew :servicios:conversaciones:compileJava` exit 0 | HECHO |

### H1.S3 — Acceso por objeto (integracion, base real)
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S3.M1 | Test: miembro de OTRO socio, VENTAS, sin membresia -> 404 (noEncontrado); ADMIN -> envia | binario | `integrationTest --tests *AccesoDelLadoSocio*` (requiere Docker) | HECHO — [evidencia/05](evidencia/05-integracion-testcontainers.txt), 3/3 contra Testcontainers |

### H1.S4 — Cierre
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S4.M1 | Hallazgos en otros servicios del lado socio + gates + REPORTE.md + PR a dev | PR abierto, sin merge | `gh api` | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigacion |
|---|---|---|
| Sin Docker, integrationTest no corre | H1.S3 queda sin verificar en runtime | Declarar BLOQUEADO/A MEDIAS con evidencia; CI lo corre |

