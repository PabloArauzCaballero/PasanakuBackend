# Inventario de llamadas HTTP del portal del socio (apps/portal-socios) — 2026-12-07

Fuentes: `apps/portal-socios/src/app/nucleo/api-del-socio.ts` (escrituras), `crearUrlDelSocio` + `httpResource` de cada vista (lecturas), `socio-activo.ts`, `acceso.ts`, `refresco-de-sesion.ts`, `salir.ts`. Contrato: `servicios/*/src/main/resources/openapi/*.yaml`. Guardia: anotaciones `@Permiso`/`@PermisoAlternativo`/`@Publico` en `servicios/*/src/main/java`.
Usuario evaluado: rol global ANUNCIANTE; permisos del rol (`sql/60_semillas/10-roles-y-permisos.sql:193,313`): `PUBLICIDAD_CAMPANA_GESTIONAR`, `PORTAL_SOCIO`. Regla de `GuardiaDePermiso`: pasa si el rol o un permiso del token es el código de `@Permiso` o de `@PermisoAlternativo`.
Excluido a pedido: `packages/chat-socios` -> `servicios/conversaciones` (lo arregla #727). Esas rutas no figuran abajo.
Nota: las filas 27, 28, 30–34 que el script marcó REVISAR se resolvieron a mano (ver tabla final); el script no ve anotaciones con nombre completo (`@bo.aportaya...Permiso`) ni `@Publico`.

## Salida del script (sin corregir)
| # | Llamada del portal | Origen | Servicio | operationId | Guardia actual | ANUNCIANTE pasa |
|---|---|---|---|---|---|---|
| 1 | GET /socios/mios | socio-activo.ts | publicidad | listarMisSocios | @Permiso("PORTAL_SOCIO") | SI |
| 2 | GET /socios/{socioId}/perfil | vista-de-perfil.ts | publicidad | verPerfilDelPortal | @Permiso("PORTAL_SOCIO") | SI |
| 3 | PATCH /socios/{socioId}/perfil | api-del-socio.ts | publicidad | editarPerfilDelSocio | @Permiso("PORTAL_SOCIO") | SI |
| 4 | GET /socios/{socioId}/productos | vista-de-productos.ts | publicidad | listarProductosDelSocio | @Permiso("PORTAL_SOCIO")     @PermisoAlternativo("PUBLICIDAD_ANUNCIANTES") | SI |
| 5 | POST /socios/{socioId}/productos | api-del-socio.ts | publicidad | crearProductoDelSocio | @Permiso("PORTAL_SOCIO")     @PermisoAlternativo("PUBLICIDAD_ANUNCIANTES") | SI |
| 6 | PATCH /socios/{socioId}/productos/{publicacionId} | api-del-socio.ts | publicidad | editarProductoDelSocio | @Permiso("PORTAL_SOCIO")     @PermisoAlternativo("PUBLICIDAD_ANUNCIANTES") | SI |
| 7 | POST /socios/{socioId}/productos/{publicacionId}/estado | api-del-socio.ts | publicidad | cambiarEstadoDeProducto | @Permiso("PORTAL_SOCIO")     @PermisoAlternativo("PUBLICIDAD_ANUNCIANTES") | SI |
| 8 | POST /socios/{socioId}/productos/{publicacionId}/imagen | api-del-socio.ts | publicidad | subirImagenDeProducto | @Permiso("PORTAL_SOCIO")     @PermisoAlternativo("PUBLICIDAD_ANUNCIANTES") | SI |
| 9 | POST /socios/{socioId}/importaciones | api-del-socio.ts | publicidad | cargarImportacionDeCatalogo | @Permiso("PORTAL_SOCIO")     @PermisoAlternativo("PUBLICIDAD_ANUNCIANTES") | SI |
| 10 | POST /socios/{socioId}/importaciones/{importacionId}/confirmacion | api-del-socio.ts | publicidad | confirmarImportacionDeCatalogo | @Permiso("PORTAL_SOCIO")     @PermisoAlternativo("PUBLICIDAD_ANUNCIANTES") | SI |
| 11 | POST /socios/{socioId}/importaciones/{importacionId}/descarte | api-del-socio.ts | publicidad | descartarImportacionDeCatalogo | @Permiso("PORTAL_SOCIO")     @PermisoAlternativo("PUBLICIDAD_ANUNCIANTES") | SI |
| 12 | GET /socios/{socioId}/ventas | vista-de-ventas.ts | publicidad | listarVentasDelSocio | @Permiso("PORTAL_SOCIO") | SI |
| 13 | GET /socios/{socioId}/resenas | vista-de-resenas.ts | publicidad | listarResenasDelPortal | @Permiso("PORTAL_SOCIO") | SI |
| 14 | POST /socios/{socioId}/resenas/{resenaId}/respuesta | api-del-socio.ts | publicidad | responderResenaDesdeElPortal | @Permiso("PORTAL_SOCIO") | SI |
| 15 | GET /socios/{socioId}/sugerencias | vista-de-sugerencias.ts | publicidad | listarSugerenciasDelPortal | @Permiso("PORTAL_SOCIO") | SI |
| 16 | POST /socios/{socioId}/sugerencias/{sugerenciaId}/lectura | api-del-socio.ts | publicidad | marcarSugerenciaLeida | @Permiso("PORTAL_SOCIO") | SI |
| 17 | GET /socios/{socioId}/analitica | vista-de-analitica.ts | publicidad | verAnaliticaDelSocio | @Permiso("PORTAL_SOCIO") | SI |
| 18 | GET /socios/{socioId}/usuarios | vista-de-usuarios.ts | publicidad | listarUsuariosDelSocio | @Permiso("PORTAL_SOCIO")     @PermisoAlternativo("PUBLICIDAD_ANUNCIANTES") | SI |
| 19 | POST /socios/{socioId}/usuarios | api-del-socio.ts | publicidad | invitarUsuarioDelSocio | @Permiso("PORTAL_SOCIO")     @PermisoAlternativo("PUBLICIDAD_ANUNCIANTES") | SI |
| 20 | PATCH /socios/{socioId}/usuarios/{usuarioId} | api-del-socio.ts | publicidad | cambiarRolDeUsuarioDelSocio | @Permiso("PORTAL_SOCIO")     @PermisoAlternativo("PUBLICIDAD_ANUNCIANTES") | SI |
| 21 | POST /socios/{socioId}/usuarios/{usuarioId}/revocacion | api-del-socio.ts | publicidad | revocarUsuarioDelSocio | @Permiso("PORTAL_SOCIO")     @PermisoAlternativo("PUBLICIDAD_ANUNCIANTES") | SI |
| 22 | GET /publicidad/categorias | vista-de-productos.ts:112 | publicidad | listarCategoriasDeLaTienda | @Permiso("PARTICIPANTE") | NO 403 |
| 23 | GET /billeteras-de-socio/{socioId} | vista-de-billetera.ts / vista-de-retiro.ts | nucleo-financiero | consultarBilleteraDeSocio | @Permiso("PORTAL_SOCIO") | SI |
| 24 | GET /billeteras-de-socio/{socioId}/movimientos | vista-de-billetera.ts | nucleo-financiero | listarMovimientosDeSocio | @Permiso("PORTAL_SOCIO") | SI |
| 25 | GET /billeteras-de-socio/{socioId}/retiros | vista-de-billetera.ts | nucleo-financiero | listarRetirosDeSocio | @Permiso("PORTAL_SOCIO") | SI |
| 26 | POST /billeteras-de-socio/{socioId}/retiros | api-del-socio.ts | nucleo-financiero | solicitarRetiroDeSocio | @Permiso("PORTAL_SOCIO") | SI |
| 27 | POST /sesiones | acceso.ts | identidad | autenticar | (sin anotacion @Permiso: ver nota) | REVISAR |
| 28 | POST /sesion/refrescar | refresco-de-sesion.ts | identidad | renovarSesion | (sin anotacion @Permiso: ver nota) | REVISAR |
| 29 | DELETE /sesion | salir.ts | identidad | cerrarSesion | @Permiso("PARTICIPANTE")     @PermisoAlternativo({"BACKOFFICE"}) | NO 403 |
| 30 | POST /sesiones/desafios | api-del-socio.ts | identidad | abrirDesafioDeStepUp | (sin anotacion @Permiso: ver nota) | REVISAR |
| 31 | POST /sesiones/desafios/{desafioId}/verificacion | api-del-socio.ts | identidad | verificarDesafioDeStepUp | (sin anotacion @Permiso: ver nota) | REVISAR |
| 32 | POST /cuenta/invitacion/consultar | acceso.ts | identidad | consultarInvitacion | (sin anotacion @Permiso: ver nota) | REVISAR |
| 33 | POST /cuenta/invitacion/factor | acceso.ts | identidad | iniciarFactorDeInvitacion | (sin anotacion @Permiso: ver nota) | REVISAR |
| 34 | POST /cuenta/invitacion/completar | acceso.ts | identidad | completarInvitacion | (sin anotacion @Permiso: ver nota) | REVISAR |

## Resolución manual de las filas REVISAR
| # | operationId | Guardia real (archivo:línea) | ANUNCIANTE pasa |
|---|---|---|---|
| 27 | autenticar | `@Publico` `SesionesController.java:94` | SI (ruta pública) |
| 28 | renovarSesion | `@Publico` `SesionController.java:68` | SI (ruta pública, cookie de refresh) |
| 30 | abrirDesafioDeStepUp | `@Permiso("PARTICIPANTE")` + `@PermisoAlternativo("BACKOFFICE")` `SesionesController.java:129-131` | **NO 403** |
| 31 | verificarDesafioDeStepUp | `@Permiso("PARTICIPANTE")` + `@PermisoAlternativo("BACKOFFICE")` `SesionesController.java:161-163` | **NO 403** |
| 32-34 | consultarInvitacion / iniciarFactorDeInvitacion / completarInvitacion | `@Publico` `CuentaController.java:76,90,104` | SI (ruta pública, token de un solo uso) |

## Resultado: operaciones del portal que hoy dan 403 al usuario de socio (4)
| operationId | Ruta | Qué rompe en el portal | Objeto protegido hoy |
|---|---|---|---|
| listarCategoriasDeLaTienda | GET /publicidad/categorias | «Nuevo producto» sin categorías (no se puede crear producto) | n/a: catálogo interno codificado, sin dato de persona ni parámetro de objeto |
| cerrarSesion | DELETE /sesion | «Salir» no cierra la sesión en el servidor | `sesion.actual().usuarioId()` + `idDeLaSesion()` del token: solo la propia |
| abrirDesafioDeStepUp | POST /sesiones/desafios | Retiro de billetera (CU-149) no puede abrir el desafío TOTP | el desafío se abre para `ctx.usuarioId()` (propio); `ADMIN` exige rol BACKOFFICE (`SesionesController.java:136-139`) |
| verificarDesafioDeStepUp | POST /sesiones/desafios/{id}/verificacion | idem: no se obtiene la evidencia | `CU04StepUp.verificar`: solo lo consume su dueño (`a.usuarioId().equals(ctx.usuarioId())`, REV-13 B3) |

Las otras 30 llamadas pasan la guardia (PORTAL_SOCIO, o `@Publico`). Las 3 rutas de publicidad que #727 anotó como rotas (`responderResena`, `listarSugerenciasDelSocio`, `marcarSugerenciasLeidas`) NO las llama el portal: usa `responderResenaDesdeElPortal`, `listarSugerenciasDelPortal`, `marcarSugerenciaLeida` (PORTAL_SOCIO). Siguen con PARTICIPANTE y no se tocan.
