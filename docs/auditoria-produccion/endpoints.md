# Inventario de endpoints — generado por `scripts/inventario_endpoints.py`

> No editar a mano: se regenera con `python3 scripts/inventario_endpoints.py`. El CI falla (`--check`) si un endpoint implementado no esta en su OpenAPI, o viceversa (H2.S1 del carril PR4-seguridad).

**Total de endpoints relevados:** 514.

| Service | Method | Path | Permission | Ownership | Idempotency | Rate limit | MFA | Audit | Tests | Sensible |
|---|---|---|---|---|---|---|---|---|---|---|
| aportes | GET | `/aportes/grupos/{grupoId}/morosos` | SERVICIO_GRUPOS | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| aportes | GET | `/aportes/grupos/{grupoId}/primera-cuota` | SERVICIO_GRUPOS | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| aportes | GET | `/aportes/obligaciones/{obligacionId}` | BILLETERA_VER | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| aportes | POST | `/aportes/obligaciones/{obligacionId}/pago-con-saldo` | SIN_ANOTACION | revisar (id en la ruta) | si | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| aportes | POST | `/aportes/obligaciones/{obligacionId}/pagos` | BILLETERA_OPERAR | revisar (id en la ruta) | no | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| aportes | GET | `/aportes/participantes/{participanteId}/estado` | BILLETERA_VER | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| aportes | GET | `/aportes/participantes/{participanteId}/obligaciones-abiertas` | BILLETERA_VER | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| aportes | GET | `/aportes/periodos/{periodoId}/cuotas` | SERVICIO_GRUPOS | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| aportes | POST | `/aportes/periodos/{periodoId}/obligaciones` | ADMIN_PLATAFORMA | revisar (id en la ruta) | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| aportes | GET | `/aportes/periodos/{periodoId}/recaudo` | SIN_ANOTACION | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| aportes | GET | `/aportes/recaudo-diario` | SIN_ANOTACION | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| aportes | POST | `/pagos/enrutamiento` | BILLETERA_OPERAR | n/a | no | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| aportes | GET | `/pagos/proveedores` | SIN_ANOTACION | n/a | no | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| aportes | POST | `/pagos/proveedores` | ADMIN_PLATAFORMA | n/a | si | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| aportes | POST | `/pagos/reembolsos/{reembolsoId}/aprobacion` | REVERSO_AUTORIZAR | revisar (id en la ruta) | si | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| aportes | GET | `/pagos/webhooks-recibidos` | SIN_ANOTACION | n/a | no | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| aportes | POST | `/pagos/webhooks/{proveedorCodigo}` | PUBLICO | n/a | no | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| aportes | POST | `/pagos/{pagoId}/disputas` | SOPORTE | revisar (id en la ruta) | no | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| aportes | POST | `/pagos/{pagoId}/reembolsos` | BILLETERA_OPERAR | revisar (id en la ruta) | si | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| aportes | POST | `/qr/simulador/avisos-de-pago` | ADMIN_PLATAFORMA | n/a | no | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| aportes | POST | `/qr/simulador/grupos/{grupoId}/avisos-de-pago` | ADMIN_PLATAFORMA | revisar (id en la ruta) | no | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| aportes | GET | `/qr/simulador/grupos/{grupoId}/pagos` | ADMIN_PLATAFORMA | revisar (id en la ruta) | no | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| aportes | GET | `/qr/simulador/pagos/{pagoId}` | BILLETERA_VER | revisar (id en la ruta) | no | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| aportes | POST | `/qr/simulador/pagos/{pagoId}/aviso` | BILLETERA_OPERAR | revisar (id en la ruta) | no | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| auditoria | GET | `/auditoria/bitacora` | AUDITORIA_LEER | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| auditoria | GET | `/auditoria/bitacora/{id}` | AUDITORIA_LEER | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| auditoria | GET | `/auditoria/catalogos` | SIN_ANOTACION | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| auditoria | GET | `/auditoria/catalogos/{codigo}` | SIN_ANOTACION | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| auditoria | GET | `/auditoria/catalogos/{codigo}/elementos` | SIN_ANOTACION | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| auditoria | PATCH | `/auditoria/catalogos/{codigo}/elementos/{id}` | SIN_ANOTACION | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| auditoria | POST | `/auditoria/derechos` | DATOS_SENSIBLES_LEER | n/a | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| auditoria | GET | `/indicadores` | SIN_ANOTACION | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| auditoria | GET | `/indicadores/catalogo-de-datos` | SIN_ANOTACION | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| auditoria | GET | `/indicadores/catalogo-de-datos/resumen` | SIN_ANOTACION | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| auditoria | GET | `/indicadores/catalogo-de-datos/tablas` | SIN_ANOTACION | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| auditoria | GET | `/indicadores/catalogo-de-datos/tablas/{esquema}/{tabla}` | SIN_ANOTACION | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| auditoria | PUT | `/indicadores/catalogo-de-datos/{esquema}/{tabla}/columnas/{columna}/revision` | CATALOGO_DATOS_EDITAR | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| auditoria | PUT | `/indicadores/catalogo-de-datos/{esquema}/{tabla}/gobierno` | CATALOGO_DATOS_EDITAR | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| auditoria | GET | `/indicadores/operacion/endpoints` | SIN_ANOTACION | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| auditoria | GET | `/indicadores/operacion/incidentes` | SIN_ANOTACION | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| auditoria | GET | `/indicadores/operacion/outbox` | SIN_ANOTACION | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| auditoria | GET | `/indicadores/operacion/servicios` | SIN_ANOTACION | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| auditoria | GET | `/reportes` | AUDITORIA_LEER | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| auditoria | GET | `/reportes/ejecuciones` | AUDITORIA_LEER | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| auditoria | POST | `/reportes/exportaciones/{exportacionId}/descargas` | AUDITORIA_LEER | revisar (id en la ruta) | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| auditoria | POST | `/reportes/{definicionId}/ejecuciones` | AUDITORIA_LEER | revisar (id en la ruta) | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| conversaciones | GET | `/conversaciones` | PARTICIPANTE | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| conversaciones | POST | `/conversaciones` | PARTICIPANTE | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| conversaciones | GET | `/conversaciones/denuncias` | CONVERSACIONES_MODERAR | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| conversaciones | POST | `/conversaciones/denuncias/{denunciaId}/resolucion` | CONVERSACIONES_MODERAR | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| conversaciones | GET | `/conversaciones/preferencias` | SIN_ANOTACION | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| conversaciones | PUT | `/conversaciones/preferencias` | SIN_ANOTACION | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| conversaciones | GET | `/conversaciones/socios/{socioId}/bandeja` | SIN_ANOTACION | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| conversaciones | GET | `/conversaciones/socios/{socioId}/carpetas` | SIN_ANOTACION | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| conversaciones | POST | `/conversaciones/socios/{socioId}/carpetas` | SIN_ANOTACION | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| conversaciones | DELETE | `/conversaciones/socios/{socioId}/carpetas/{carpetaId}` | SIN_ANOTACION | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| conversaciones | PATCH | `/conversaciones/socios/{socioId}/carpetas/{carpetaId}` | SIN_ANOTACION | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| conversaciones | POST | `/conversaciones/tiempo-real/boletos` | SIN_ANOTACION | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| conversaciones | GET | `/conversaciones/{conversacionId}` | SIN_ANOTACION | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| conversaciones | POST | `/conversaciones/{conversacionId}/adjuntos` | SIN_ANOTACION | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| conversaciones | GET | `/conversaciones/{conversacionId}/adjuntos/{adjuntoId}` | SIN_ANOTACION | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| conversaciones | DELETE | `/conversaciones/{conversacionId}/bloqueo` | SIN_ANOTACION | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| conversaciones | PUT | `/conversaciones/{conversacionId}/bloqueo` | SIN_ANOTACION | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| conversaciones | PUT | `/conversaciones/{conversacionId}/carpeta` | SIN_ANOTACION | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| conversaciones | GET | `/conversaciones/{conversacionId}/eventos` | SIN_ANOTACION | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| conversaciones | POST | `/conversaciones/{conversacionId}/lectura` | SIN_ANOTACION | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| conversaciones | GET | `/conversaciones/{conversacionId}/mensajes` | SIN_ANOTACION | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| conversaciones | POST | `/conversaciones/{conversacionId}/mensajes` | SIN_ANOTACION | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| conversaciones | POST | `/conversaciones/{conversacionId}/mensajes/{mensajeId}/borrado` | SIN_ANOTACION | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| conversaciones | POST | `/conversaciones/{conversacionId}/mensajes/{mensajeId}/denuncia` | SIN_ANOTACION | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| conversaciones | DELETE | `/conversaciones/{conversacionId}/mensajes/{mensajeId}/reaccion` | SIN_ANOTACION | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| conversaciones | PUT | `/conversaciones/{conversacionId}/mensajes/{mensajeId}/reaccion` | SIN_ANOTACION | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| conversaciones | PUT | `/conversaciones/{conversacionId}/preferencias` | SIN_ANOTACION | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| cumplimiento | POST | `/cribados` | SERVICIO_PUBLICIDAD | n/a | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| cumplimiento | GET | `/cribados/{cribadoId}` | SIN_ANOTACION | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| cumplimiento | POST | `/cribados/{cribadoId}/resolucion` | OFICIAL_CUMPLIMIENTO | revisar (id en la ruta) | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| cumplimiento | GET | `/cumplimiento/alertas` | CUMPLIMIENTO_ALERTAS | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| cumplimiento | GET | `/cumplimiento/casos` | CUMPLIMIENTO_CASOS | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| cumplimiento | POST | `/cumplimiento/casos` | CUMPLIMIENTO_CASOS | n/a | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| cumplimiento | GET | `/cumplimiento/casos/{casoId}` | CUMPLIMIENTO_CASOS | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| cumplimiento | POST | `/cumplimiento/casos/{casoId}/decision` | CUMPLIMIENTO_CASOS_DECIDIR | revisar (id en la ruta) | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| cumplimiento | GET | `/cumplimiento/comites/actas` | SIN_ANOTACION | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| cumplimiento | POST | `/cumplimiento/comites/sesiones` | GOBIERNO_SESIONAR | n/a | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| cumplimiento | GET | `/cumplimiento/continuidad/pruebas` | SIN_ANOTACION | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| cumplimiento | POST | `/cumplimiento/continuidad/pruebas` | RESPONSABLE_RIESGOS | n/a | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| cumplimiento | GET | `/cumplimiento/contratos/vigentes` | SIN_ANOTACION | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| cumplimiento | POST | `/cumplimiento/contratos/{contratoId}/aceptaciones` | PARTICIPANTE | revisar (id en la ruta) | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| cumplimiento | GET | `/cumplimiento/riesgos/eventos` | SIN_ANOTACION | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| cumplimiento | POST | `/cumplimiento/riesgos/eventos` | RESPONSABLE_RIESGOS | n/a | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| cumplimiento | GET | `/cumplimiento/seguridad/incidentes` | SIN_ANOTACION | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| cumplimiento | POST | `/cumplimiento/seguridad/incidentes` | RESPONSABLE_SEGURIDAD | n/a | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| cumplimiento | POST | `/cumplimiento/seguridad/incidentes/{incidenteId}/notificaciones` | RESPONSABLE_SEGURIDAD | revisar (id en la ruta) | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| cumplimiento | POST | `/cumplimiento/seguridad/incidentes/{incidenteId}/reportes` | RESPONSABLE_SEGURIDAD | revisar (id en la ruta) | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| cumplimiento | POST | `/cumplimiento/usuarios/{usuarioId}/diligencia` | ANALISTA_CUMPLIMIENTO | revisar (id en la ruta) | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| cumplimiento | POST | `/cumplimiento/usuarios/{usuarioId}/pep` | PARTICIPANTE | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| cumplimiento | GET | `/licencia/alcance` | PARTICIPANTE | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| cumplimiento | GET | `/reclamos` | RECLAMO_VER | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| cumplimiento | GET | `/reclamos/usuarios/{usuarioId}/efecto` | RECLAMO_VER | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| cumplimiento | GET | `/reclamos/{reclamoId}` | RECLAMO_ATENDER | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| cumplimiento | POST | `/reclamos/{reclamoId}/respuesta` | RECLAMO_ATENDER | revisar (id en la ruta) | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| cumplimiento | GET | `/uif/reportes` | SIN_ANOTACION | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| cumplimiento | POST | `/uif/reportes` | CUMPLIMIENTO_REPORTAR | n/a | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| cumplimiento | POST | `/uif/reportes/envios` | CUMPLIMIENTO_REPORTAR | n/a | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| cumplimiento | GET | `/uif/requerimientos` | SIN_ANOTACION | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| cumplimiento | POST | `/uif/requerimientos` | OFICIAL_CUMPLIMIENTO | n/a | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| cumplimiento | POST | `/uif/requerimientos/{requerimientoId}/respuesta` | OFICIAL_CUMPLIMIENTO | revisar (id en la ruta) | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| entregas | POST | `/cuentas-bancarias` | BILLETERA_OPERAR | n/a | no | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| entregas | GET | `/cuentas-bancarias/mia` | BILLETERA_OPERAR | n/a | no | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| entregas | GET | `/cuentas-bancarias/{cuentaId}/disponibilidad` | BILLETERA_OPERAR | revisar (id en la ruta) | no | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| entregas | POST | `/cuentas-bancarias/{cuentaId}/principal` | BILLETERA_OPERAR | revisar (id en la ruta) | no | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| entregas | POST | `/cuentas-bancarias/{cuentaId}/verificacion` | BILLETERA_OPERAR | revisar (id en la ruta) | no | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| entregas | POST | `/cuentas-bancarias/{cuentaId}/verificacion-de-prueba` | SIN_ANOTACION | revisar (id en la ruta) | no | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| entregas | POST | `/cuentas-bancarias/{cuentaId}/verificacion-operador` | VERIFICACION_RESOLVER | revisar (id en la ruta) | si | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| entregas | GET | `/desembolsos` | SIN_ANOTACION | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| entregas | POST | `/desembolsos` | ENTREGA_EJECUTAR | n/a | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| entregas | GET | `/desembolsos/estado-de-las-firmas` | SIN_ANOTACION | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| entregas | POST | `/desembolsos/{ordenId}/anulacion` | ENTREGA_EJECUTAR | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| entregas | POST | `/desembolsos/{ordenId}/respuesta` | ENTREGA_EJECUTAR | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| entregas | GET | `/entregas` | SIN_ANOTACION | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| entregas | POST | `/entregas` | ENTREGA_EJECUTAR | n/a | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| entregas | GET | `/entregas/mi-cobro` | BILLETERA_OPERAR | n/a | no | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| entregas | POST | `/entregas/pozo-completo` | ENTREGA_EJECUTAR | n/a | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| entregas | GET | `/entregas/{entregaId}` | SIN_ANOTACION | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| entregas | POST | `/entregas/{entregaId}/autorizacion` | ENTREGA_AUTORIZAR | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| entregas | POST | `/entregas/{entregaId}/ejecucion` | ENTREGA_EJECUTAR | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| entregas | POST | `/entregas/{entregaId}/refondeo` | ENTREGA_EJECUTAR | revisar (id en la ruta) | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| erp | GET | `/erp/activos` | SIN_ANOTACION | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| erp | POST | `/erp/activos/{activoId}/depreciaciones` | CONTABILIDAD_ERP_ACTIVOS_FIJOS | revisar (id en la ruta) | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| erp | GET | `/erp/cuentas-por-cobrar` | SIN_ANOTACION | n/a | no | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| erp | POST | `/erp/cuentas-por-cobrar` | CONTABILIDAD_ERP_COBRAR | n/a | si | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| erp | POST | `/erp/cuentas-por-cobrar/{cuentaId}/cobros` | CONTABILIDAD_ERP_COBRAR | revisar (id en la ruta) | si | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| erp | GET | `/erp/ejercicios` | SIN_ANOTACION | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| erp | POST | `/erp/ejercicios` | CONTABILIDAD_ERP_CERRAR | n/a | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| erp | GET | `/erp/ejercicios/{ejercicioId}/periodos` | SIN_ANOTACION | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| erp | GET | `/erp/estados-financieros/{estadoFinancieroId}/documento` | CONTABILIDAD_ERP_REPORTES | revisar (id en la ruta) | no | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| erp | GET | `/erp/facturas-de-proveedor` | SIN_ANOTACION | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| erp | POST | `/erp/facturas-de-proveedor` | CONTABILIDAD_ERP_CUENTAS_POR_PAGAR | n/a | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| erp | POST | `/erp/facturas-de-proveedor/{facturaId}/pagos` | CONTABILIDAD_ERP_PAGAR | revisar (id en la ruta) | si | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| erp | GET | `/erp/ordenes-de-compra` | SIN_ANOTACION | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| erp | POST | `/erp/ordenes-de-compra` | CONTABILIDAD_ERP_COMPRAS | n/a | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| erp | POST | `/erp/ordenes-de-compra/{ordenId}/aprobacion` | CONTABILIDAD_ERP_COMPRAS | revisar (id en la ruta) | si | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| erp | GET | `/erp/partidas-presupuestarias` | SIN_ANOTACION | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| erp | GET | `/erp/periodos/vigente` | SIN_ANOTACION | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| erp | POST | `/erp/periodos/{periodoId}/cierre` | CONTABILIDAD_ERP_CERRAR | revisar (id en la ruta) | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| erp | POST | `/erp/periodos/{periodoId}/depreciaciones` | CONTABILIDAD_ERP_ACTIVOS_FIJOS | revisar (id en la ruta) | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| erp | POST | `/erp/periodos/{periodoId}/estados-financieros` | CONTABILIDAD_ERP_REPORTES | revisar (id en la ruta) | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| erp | GET | `/erp/plantillas-de-asiento/{plantillaId}/validacion` | CONTABILIDAD_ERP_REPORTES | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| erp | POST | `/erp/presupuestos` | CONTABILIDAD_ERP_PRESUPUESTO | n/a | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| erp | POST | `/erp/presupuestos/{presupuestoId}/aprobacion` | CONTABILIDAD_ERP_PRESUPUESTO | revisar (id en la ruta) | si | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| erp | POST | `/erp/terceros` | CONTABILIDAD_ERP_COMPRAS | n/a | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| garantia | GET | `/cobranza/restricciones/vigentes/{usuarioId}` | SIN_ANOTACION | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| garantia | POST | `/cobranza/restricciones/{restriccionId}/levantamiento` | GRUPO_ADMINISTRAR | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| garantia | POST | `/garantia/disoluciones/{disolucionId}/cierre` | GRUPO_ADMINISTRAR | revisar (id en la ruta) | no | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| garantia | POST | `/garantia/fondos/{grupoId}/devolucion` | GRUPO_ADMINISTRAR | revisar (id en la ruta) | no | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| garantia | POST | `/garantia/grupos/{grupoId}/disolucion` | GRUPO_ADMINISTRAR | revisar (id en la ruta) | no | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| garantia | POST | `/garantia/reemplazos/{reemplazoId}/aprobacion` | GRUPO_ADMINISTRAR | revisar (id en la ruta) | no | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| garantia | POST | `/garantia/reemplazos/{reemplazoId}/ejecucion` | GRUPO_ADMINISTRAR | revisar (id en la ruta) | no | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| garantia | POST | `/garantia/respaldo/coberturas` | ENTREGA_EJECUTAR | n/a | si | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| garantia | POST | `/garantia/respaldo/coberturas/{coberturaId}/reversa` | ADMIN_PLATAFORMA | revisar (id en la ruta) | si | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| garantia | POST | `/garantia/respaldo/recuperaciones` | ADMIN_PLATAFORMA | n/a | si | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| garantia | POST | `/garantia/respaldo/reservas` | ADMIN_PLATAFORMA | n/a | si | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| garantia | POST | `/garantia/respaldo/reservas/{reservaId}/ampliacion` | ADMIN_PLATAFORMA | revisar (id en la ruta) | si | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| garantia | POST | `/garantia/respaldo/reservas/{reservaId}/liberacion` | ADMIN_PLATAFORMA | revisar (id en la ruta) | si | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| garantia | GET | `/incumplimientos` | INCUMPLIMIENTO_RESOLVER | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| garantia | POST | `/incumplimientos` | GRUPO_ADMINISTRAR | n/a | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| garantia | GET | `/incumplimientos/{expedienteId}` | INCUMPLIMIENTO_RESOLVER | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| garantia | POST | `/incumplimientos/{expedienteId}/aval/ejecucion` | GRUPO_ADMINISTRAR | revisar (id en la ruta) | no | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| garantia | POST | `/incumplimientos/{expedienteId}/cobertura` | GRUPO_ADMINISTRAR | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| garantia | POST | `/incumplimientos/{expedienteId}/descargo` | PARTICIPANTE | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| garantia | POST | `/incumplimientos/{expedienteId}/descargo/resolucion` | INCUMPLIMIENTO_RESOLVER | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| garantia | POST | `/incumplimientos/{expedienteId}/reemplazo` | GRUPO_ADMINISTRAR | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| garantia | POST | `/incumplimientos/{expedienteId}/restriccion` | GRUPO_ADMINISTRAR | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| grupos | GET | `/acuerdos` | PARTICIPANTE | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| grupos | POST | `/acuerdos` | PARTICIPANTE | n/a | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| grupos | POST | `/acuerdos/{acuerdoId}/votos` | PARTICIPANTE | revisar (id en la ruta) | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| grupos | POST | `/grupos` | GRUPO_CREAR | n/a | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| grupos | GET | `/grupos/backoffice` | SIN_ANOTACION | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| grupos | GET | `/grupos/backoffice/{grupoId}` | SIN_ANOTACION | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| grupos | GET | `/grupos/calendario/calcular` | PARTICIPANTE | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| grupos | GET | `/grupos/calendario/vencimiento` | PARTICIPANTE | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| grupos | POST | `/grupos/enlace-del-grupo/consultar` | PARTICIPANTE | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| grupos | POST | `/grupos/enlace-del-grupo/solicitudes` | PARTICIPANTE | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| grupos | POST | `/grupos/invitaciones/enlace/aceptar` | PARTICIPANTE | n/a | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| grupos | POST | `/grupos/invitaciones/enlace/consultar` | PARTICIPANTE | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| grupos | GET | `/grupos/mis-limites` | PARTICIPANTE | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| grupos | GET | `/grupos/obligaciones/admisibilidad` | PARTICIPANTE | n/a | no | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| grupos | GET | `/grupos/participaciones` | PARTICIPANTE | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| grupos | GET | `/grupos/participantes/alias/{alias}` | BILLETERA_OPERAR | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| grupos | GET | `/grupos/participantes/{participanteId}/titular` | SERVICIO_GARANTIA | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| grupos | GET | `/grupos/participantes/{usuarioId}/actividad` | BILLETERA_VER | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| grupos | GET | `/grupos/periodos/{periodoId}/calendario-de-aportes` | ADMIN_PLATAFORMA | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| grupos | GET | `/grupos/solicitudes` | SOLICITUD_INGRESO_VER | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| grupos | GET | `/grupos/solicitudes-escaladas` | SOLICITUD_INGRESO_VER | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| grupos | POST | `/grupos/solicitudes/{solicitudId}/decision` | SIN_ANOTACION | revisar (id en la ruta) | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| grupos | GET | `/grupos/solicitudes/{solicitudId}/decisiones` | SIN_ANOTACION | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| grupos | POST | `/grupos/solicitudes/{solicitudId}/propuestas` | GRUPO_ADMINISTRAR | revisar (id en la ruta) | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| grupos | POST | `/grupos/solicitudes/{solicitudId}/resoluciones` | ADMIN_PLATAFORMA | revisar (id en la ruta) | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| grupos | GET | `/grupos/sorteos/{sorteoId}/paquete` | PUBLICO | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| grupos | POST | `/grupos/{grupoId}/administrador/sustitucion` | ADMIN_PLATAFORMA | revisar (id en la ruta) | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| grupos | POST | `/grupos/{grupoId}/cupos/{cupoId}/traspasos` | PARTICIPANTE | revisar (id en la ruta) | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| grupos | GET | `/grupos/{grupoId}/detalle` | PARTICIPANTE | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| grupos | POST | `/grupos/{grupoId}/enlace-del-grupo` | GRUPO_ADMINISTRAR | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| grupos | POST | `/grupos/{grupoId}/enlace-del-grupo/anulacion` | GRUPO_ADMINISTRAR | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| grupos | POST | `/grupos/{grupoId}/inicio` | GRUPO_ADMINISTRAR | revisar (id en la ruta) | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| grupos | GET | `/grupos/{grupoId}/integrantes/{usuarioId}/comparte` | PARTICIPANTE | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| grupos | POST | `/grupos/{grupoId}/invitaciones` | GRUPO_ADMINISTRAR | revisar (id en la ruta) | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| grupos | POST | `/grupos/{grupoId}/invitaciones/{invitacionId}/canje` | PARTICIPANTE | revisar (id en la ruta) | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| grupos | POST | `/grupos/{grupoId}/invitaciones/{invitacionId}/revocacion` | GRUPO_ADMINISTRAR | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| grupos | POST | `/grupos/{grupoId}/postulaciones` | PARTICIPANTE | revisar (id en la ruta) | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| grupos | POST | `/grupos/{grupoId}/reglamento/firma` | PARTICIPANTE | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| grupos | POST | `/grupos/{grupoId}/retiros` | PARTICIPANTE | revisar (id en la ruta) | si | borde (gateway, H7.S4 — Pablo) | si (retiro) | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| grupos | GET | `/grupos/{grupoId}/solicitudes` | GRUPO_ADMINISTRAR | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| identidad | POST | `/cuenta/clave` | SIN_ANOTACION | n/a | no | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| identidad | POST | `/cuenta/invitacion/completar` | PUBLICO | n/a | no | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| identidad | POST | `/cuenta/invitacion/consultar` | PUBLICO | n/a | no | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| identidad | POST | `/cuenta/invitacion/factor` | PUBLICO | n/a | no | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| identidad | GET | `/cuenta/recuperaciones` | SEGURIDAD_ACCESO_RESTABLECER | n/a | no | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| identidad | POST | `/cuenta/recuperaciones` | PUBLICO | n/a | no | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| identidad | POST | `/cuenta/recuperaciones/{id}/aprobacion` | SEGURIDAD_ACCESO_RESTABLECER | n/a | no | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| identidad | POST | `/cuenta/recuperaciones/{id}/rechazo` | SEGURIDAD_ACCESO_RESTABLECER | n/a | no | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| identidad | GET | `/cuentas-servicio` | SIN_ANOTACION | n/a | no | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| identidad | POST | `/cuentas-servicio` | SIN_ANOTACION | n/a | si | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| identidad | POST | `/cuentas-servicio/{cuentaId}/revocacion` | SIN_ANOTACION | revisar (id en la ruta) | si | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| identidad | POST | `/cuentas-servicio/{cuentaId}/rotacion` | SIN_ANOTACION | revisar (id en la ruta) | si | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| identidad | GET | `/identidad/contactos/grupos/{grupoId}/integrantes/{usuarioId}` | PARTICIPANTE | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| identidad | GET | `/identidad/medidas-cuenta/{expedienteId}` | SIN_ANOTACION | revisar (id en la ruta) | no | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| identidad | POST | `/identidad/medidas-cuenta/{expedienteId}/apelacion` | SIN_ANOTACION | revisar (id en la ruta) | si | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| identidad | POST | `/identidad/medidas-cuenta/{expedienteId}/apelacion/resolucion` | PARTICIPANTES_APELACION_RESOLVER | revisar (id en la ruta) | si | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| identidad | POST | `/identidad/medidas-cuenta/{expedienteId}/decision` | PARTICIPANTES_MEDIDA_DECIDIR | revisar (id en la ruta) | si | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| identidad | POST | `/identidad/medidas-cuenta/{expedienteId}/descargo` | SIN_ANOTACION | revisar (id en la ruta) | si | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| identidad | POST | `/identidad/medidas-cuenta/{expedienteId}/liberacion-de-entrega` | PARTICIPANTES_MEDIDA_DECIDIR | revisar (id en la ruta) | si | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| identidad | POST | `/identidad/medidas-cuenta/{expedienteId}/notificacion` | PARTICIPANTES_MEDIDA_PROPONER | revisar (id en la ruta) | si | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| identidad | POST | `/identidad/participantes/busquedas` | PARTICIPANTES_LEER | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| identidad | POST | `/identidad/participantes/{usuarioId}/ficha` | PARTICIPANTES_LEER | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| identidad | GET | `/identidad/participantes/{usuarioId}/medida-vigente` | PARTICIPANTES_MEDIDA_VIGENTE_LEER | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| identidad | POST | `/identidad/participantes/{usuarioId}/medidas` | PARTICIPANTES_MEDIDA_PROPONER | revisar (id en la ruta) | si | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| identidad | POST | `/identidad/participantes/{usuarioId}/revelaciones` | DATOS_SENSIBLES_LEER | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| identidad | GET | `/permisos` | SIN_ANOTACION | n/a | no | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| identidad | GET | `/roles` | SIN_ANOTACION | n/a | no | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| identidad | POST | `/roles` | ROLES_INTERNOS_GESTIONAR | n/a | si | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| identidad | GET | `/roles/solicitudes` | SIN_ANOTACION | n/a | no | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| identidad | POST | `/roles/solicitudes/{solicitudId}/aprobacion` | ROLES_INTERNOS_GESTIONAR | revisar (id en la ruta) | si | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| identidad | POST | `/roles/solicitudes/{solicitudId}/rechazo` | ROLES_INTERNOS_GESTIONAR | revisar (id en la ruta) | si | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| identidad | PATCH | `/roles/{rolId}` | ROLES_INTERNOS_GESTIONAR | revisar (id en la ruta) | si | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| identidad | POST | `/roles/{rolId}/retiro` | ROLES_INTERNOS_GESTIONAR | revisar (id en la ruta) | si | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| identidad | DELETE | `/sesion` | SIN_ANOTACION | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| identidad | POST | `/sesion/factores/totp` | SIN_ANOTACION | n/a | no | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| identidad | POST | `/sesion/factores/totp/{factorId}/confirmacion` | SIN_ANOTACION | revisar (id en la ruta) | no | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| identidad | POST | `/sesion/refrescar` | PUBLICO | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| identidad | POST | `/sesiones` | PUBLICO | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| identidad | POST | `/sesiones/desafios` | SIN_ANOTACION | n/a | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| identidad | POST | `/sesiones/desafios/{desafioId}/verificacion` | SIN_ANOTACION | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| identidad | POST | `/usuarios` | PUBLICO | n/a | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| identidad | POST | `/usuarios-de-socio/invitaciones` | SERVICIO_PUBLICIDAD | n/a | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| identidad | POST | `/usuarios-de-socio/{usuarioId}/revocacion` | SERVICIO_PUBLICIDAD | revisar (id en la ruta) | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| identidad | GET | `/usuarios-internos` | SIN_ANOTACION | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| identidad | POST | `/usuarios-internos` | SIN_ANOTACION | n/a | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| identidad | GET | `/usuarios-internos/accesos/informe` | SIN_ANOTACION | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| identidad | POST | `/usuarios-internos/asignaciones/{asignacionId}/revocacion` | SIN_ANOTACION | revisar (id en la ruta) | si | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| identidad | POST | `/usuarios-internos/nombres` | SIN_ANOTACION | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| identidad | GET | `/usuarios-internos/{id}` | SIN_ANOTACION | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| identidad | PATCH | `/usuarios-internos/{id}` | SIN_ANOTACION | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| identidad | POST | `/usuarios-internos/{id}/asignaciones` | SIN_ANOTACION | n/a | si | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| identidad | POST | `/usuarios-internos/{id}/baja` | SIN_ANOTACION | n/a | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| identidad | POST | `/usuarios-internos/{id}/desbloquear` | SIN_ANOTACION | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| identidad | PUT | `/usuarios-internos/{id}/roles` | SIN_ANOTACION | n/a | no | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| identidad | POST | `/usuarios/busquedas/por-telefono` | GRUPO_ADMINISTRAR | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| identidad | GET | `/usuarios/por-telefono` | GRUPO_ADMINISTRAR | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| identidad | POST | `/usuarios/titulares/consulta` | SERVICIO_KYC | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| identidad | POST | `/usuarios/tokens/invitacion` | GRUPO_ADMINISTRAR | n/a | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| identidad | POST | `/usuarios/tokens/invitacion/validar` | PARTICIPANTE | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| identidad | POST | `/usuarios/tokens/invitacion/{tokenId}/consumos` | PARTICIPANTE | revisar (id en la ruta) | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| identidad | POST | `/usuarios/tokens/invitacion/{tokenId}/revocacion` | GRUPO_ADMINISTRAR | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| identidad | POST | `/usuarios/verificaciones/correo` | PUBLICO | n/a | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| identidad | POST | `/usuarios/verificaciones/correo/{verificacionId}/comprobacion` | SERVICIO_KYC | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| identidad | POST | `/usuarios/verificaciones/correo/{verificacionId}/confirmacion` | PUBLICO | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| identidad | GET | `/usuarios/yo/foto-de-perfil` | PARTICIPANTE | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| identidad | PUT | `/usuarios/yo/foto-de-perfil` | PARTICIPANTE | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| identidad | GET | `/usuarios/yo/perfil` | PARTICIPANTE | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| identidad | GET | `/usuarios/{usuarioId}/kyc` | PARTICIPANTE | revisar (id en la ruta) | no | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| identidad | POST | `/usuarios/{usuarioId}/roles/organizador` | PARTICIPANTE | revisar (id en la ruta) | no | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| inversiones | GET | `/inversiones/corridas` | ADMIN_PLATAFORMA | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| inversiones | POST | `/inversiones/devengos` | ADMIN_PLATAFORMA | n/a | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| inversiones | POST | `/inversiones/instrucciones/reintento` | ADMIN_PLATAFORMA | n/a | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| inversiones | POST | `/inversiones/ordenes` | BILLETERA_OPERAR | n/a | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| inversiones | GET | `/inversiones/ordenes/{ordenId}` | BILLETERA_VER | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| inversiones | POST | `/inversiones/ordenes/{ordenId}/sincronizacion` | BILLETERA_OPERAR | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| inversiones | GET | `/inversiones/posiciones` | BILLETERA_VER | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| inversiones | GET | `/inversiones/posiciones/{posicionId}` | BILLETERA_VER | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| inversiones | GET | `/inversiones/posiciones/{posicionId}/comision` | BILLETERA_VER | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| inversiones | GET | `/inversiones/posiciones/{posicionId}/comprobantes` | BILLETERA_VER | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| inversiones | GET | `/inversiones/posiciones/{posicionId}/distribuciones` | BILLETERA_VER | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| inversiones | POST | `/inversiones/posiciones/{posicionId}/rescates` | BILLETERA_OPERAR | revisar (id en la ruta) | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| inversiones | GET | `/inversiones/productos` | BILLETERA_VER | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| inversiones | POST | `/inversiones/productos/sincronizacion` | ADMIN_PLATAFORMA | n/a | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| inversiones | GET | `/inversiones/productos/{codigo}` | BILLETERA_VER | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| inversiones | GET | `/inversiones/reportes/fiscal` | BILLETERA_VER | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| inversiones | GET | `/inversiones/reportes/fiscal/exportacion` | BILLETERA_VER | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| inversiones | POST | `/inversiones/rescates/{rescateId}/sincronizacion` | BILLETERA_OPERAR | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| inversiones | POST | `/inversiones/simulaciones/caja` | BILLETERA_VER | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| inversiones | POST | `/inversiones/valores-cuota/sincronizacion` | ADMIN_PLATAFORMA | n/a | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| kyc | GET | `/identidad/verificaciones` | VERIFICACION_RESOLVER | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| kyc | POST | `/identidad/verificaciones/{verificacionId}/decision` | VERIFICACION_RESOLVER | revisar (id en la ruta) | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| kyc | GET | `/identidad/verificaciones/{verificacionId}/fotos/{cara}` | VERIFICACION_RESOLVER | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| kyc | GET | `/identidad/verificaciones/{verificacionId}/fotos/{cara}/contenido` | VERIFICACION_RESOLVER | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| kyc | POST | `/kyc/altas/{usuarioId}/documento` | SERVICIO_IDENTIDAD | revisar (id en la ruta) | si | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| kyc | POST | `/kyc/borradores/consulta` | SERVICIO_IDENTIDAD | n/a | no | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| kyc | POST | `/kyc/borradores/eliminacion` | SERVICIO_IDENTIDAD | n/a | si | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| kyc | POST | `/kyc/diligencias-reforzadas/comprobacion` | SERVICIO_ORGANIZADOR | n/a | no | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| kyc | POST | `/kyc/documentos/disponibilidad` | SERVICIO_IDENTIDAD | n/a | no | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| kyc | PUT | `/usuarios/verificaciones/correo/{verificacionId}/borrador` | PUBLICO | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| kyc | PUT | `/usuarios/{usuarioId}/documento/fecha-expiracion` | PUBLICO | revisar (id en la ruta) | no | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| kyc | POST | `/usuarios/{usuarioId}/documentos` | PUBLICO | revisar (id en la ruta) | si | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| kyc | POST | `/usuarios/{usuarioId}/titularidad/verificacion` | SIN_ANOTACION | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| kyc | GET | `/usuarios/{usuarioId}/verificacion` | SIN_ANOTACION | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| kyc | POST | `/usuarios/{usuarioId}/verificacion` | PARTICIPANTE | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| notificaciones | POST | `/notificaciones` | SOPORTE | n/a | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| notificaciones | GET | `/notificaciones/avisos-internos` | SIN_ANOTACION | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| notificaciones | POST | `/notificaciones/avisos-internos` | ADMIN_PLATAFORMA | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| notificaciones | POST | `/notificaciones/avisos-internos/marcar-todos-leidos` | SIN_ANOTACION | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| notificaciones | POST | `/notificaciones/avisos-internos/{id}/leido` | SIN_ANOTACION | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| notificaciones | DELETE | `/notificaciones/canal-push` | PARTICIPANTE | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| notificaciones | PUT | `/notificaciones/canal-push` | PARTICIPANTE | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| notificaciones | GET | `/notificaciones/envios` | AUDITORIA_LEER | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| notificaciones | GET | `/notificaciones/plantillas` | AUDITORIA_LEER | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| notificaciones | GET | `/notificaciones/proveedores` | SIN_ANOTACION | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| notificaciones | POST | `/notificaciones/supresion/consultas` | GRUPO_ADMINISTRAR | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| notificaciones | GET | `/notificaciones/webhooks-recibidos` | SIN_ANOTACION | n/a | no | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| notificaciones | POST | `/notificaciones/webhooks/{proveedor}` | PUBLICO | n/a | no | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| nucleo-financiero | GET | `/billetera/bloqueos` | SIN_ANOTACION | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| nucleo-financiero | POST | `/billetera/bloqueos` | BLOQUEO_AUTORIDAD_REGISTRAR | n/a | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| nucleo-financiero | POST | `/billetera/bloqueos/{bloqueoId}/levantamiento` | BLOQUEO_AUTORIDAD_LEVANTAR | revisar (id en la ruta) | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| nucleo-financiero | POST | `/billetera/cierres` | BILLETERA_OPERAR | n/a | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| nucleo-financiero | POST | `/billetera/cotizaciones` | BILLETERA_OPERAR | n/a | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| nucleo-financiero | GET | `/billetera/cuentas/propia` | BILLETERA_VER | n/a | no | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| nucleo-financiero | POST | `/billetera/inversiones/acreditaciones` | SERVICIO_INVERSIONES | n/a | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| nucleo-financiero | POST | `/billetera/inversiones/debitos` | SERVICIO_INVERSIONES | n/a | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| nucleo-financiero | POST | `/billetera/qr` | BILLETERA_OPERAR | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| nucleo-financiero | POST | `/billetera/qr/lecturas` | BILLETERA_OPERAR | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| nucleo-financiero | POST | `/billetera/qr/pagos` | BILLETERA_OPERAR | n/a | si | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| nucleo-financiero | GET | `/billetera/recargas` | RECARGA_VER | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| nucleo-financiero | POST | `/billetera/recargas` | BILLETERA_OPERAR | n/a | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| nucleo-financiero | GET | `/billetera/recargas/{ordenId}` | BILLETERA_VER | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| nucleo-financiero | POST | `/billetera/recargas/{ordenId}/acreditacion` | TESORERIA | revisar (id en la ruta) | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| nucleo-financiero | GET | `/billetera/recargas/{ordenId}/operacion` | RECARGA_VER | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| nucleo-financiero | POST | `/billetera/retenciones` | BILLETERA_OPERAR | n/a | si | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| nucleo-financiero | POST | `/billetera/retenciones/{retencionId}/cierre` | BILLETERA_OPERAR | revisar (id en la ruta) | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| nucleo-financiero | POST | `/billetera/retenciones/{retencionId}/ejecucion-pendiente` | SERVICIO_PUBLICIDAD | revisar (id en la ruta) | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| nucleo-financiero | POST | `/billetera/retenciones/{retencionId}/liberacion-de-compra` | SERVICIO_PUBLICIDAD | revisar (id en la ruta) | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| nucleo-financiero | POST | `/billetera/retenciones/{retencionId}/liberacion-de-mercado` | SERVICIO_ENTREGAS | revisar (id en la ruta) | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| nucleo-financiero | POST | `/billetera/retenciones/{retencionId}/pago-a-aliado` | SERVICIO_PUBLICIDAD | revisar (id en la ruta) | si | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| nucleo-financiero | POST | `/billetera/retenciones/{retencionId}/pago-a-tercero` | SERVICIO_ENTREGAS | revisar (id en la ruta) | si | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| nucleo-financiero | GET | `/billetera/retiros` | RETIRO_APROBAR | n/a | no | borde (gateway, H7.S4 — Pablo) | si (retiro) | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| nucleo-financiero | POST | `/billetera/retiros` | BILLETERA_OPERAR | n/a | si | borde (gateway, H7.S4 — Pablo) | si (retiro) | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| nucleo-financiero | GET | `/billetera/retiros/{ordenId}` | SIN_ANOTACION | revisar (id en la ruta) | no | borde (gateway, H7.S4 — Pablo) | si (retiro) | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| nucleo-financiero | POST | `/billetera/retiros/{ordenId}/aprobacion` | RETIRO_APROBAR | revisar (id en la ruta) | si | borde (gateway, H7.S4 — Pablo) | si (retiro) | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| nucleo-financiero | POST | `/billetera/reversos` | REVERSO_AUTORIZAR | n/a | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| nucleo-financiero | POST | `/billetera/reversos/{solicitudId}/autorizacion` | REVERSO_AUTORIZAR | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| nucleo-financiero | POST | `/billetera/transferencias` | BILLETERA_OPERAR | n/a | si | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| nucleo-financiero | GET | `/billetera/{cuentaId}/consumo-de-limites` | SERVICIO_CUMPLIMIENTO | revisar (id en la ruta) | no | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| nucleo-financiero | GET | `/billetera/{cuentaId}/extracto` | BILLETERA_VER | revisar (id en la ruta) | no | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| nucleo-financiero | GET | `/billetera/{cuentaId}/movimientos` | SIN_ANOTACION | revisar (id en la ruta) | no | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| nucleo-financiero | GET | `/billetera/{cuentaId}/saldo` | SIN_ANOTACION | revisar (id en la ruta) | no | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| nucleo-financiero | GET | `/billeteras-de-socio/{socioId}` | PORTAL_SOCIO | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| nucleo-financiero | GET | `/billeteras-de-socio/{socioId}/cuenta-bancaria` | SIN_ANOTACION | revisar (id en la ruta) | no | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| nucleo-financiero | PUT | `/billeteras-de-socio/{socioId}/cuenta-bancaria` | SIN_ANOTACION | revisar (id en la ruta) | si | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| nucleo-financiero | POST | `/billeteras-de-socio/{socioId}/cuenta-bancaria/verificacion` | PUBLICIDAD_ANUNCIANTES | revisar (id en la ruta) | si | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| nucleo-financiero | GET | `/billeteras-de-socio/{socioId}/movimientos` | PORTAL_SOCIO | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| nucleo-financiero | GET | `/billeteras-de-socio/{socioId}/retiros` | PORTAL_SOCIO | revisar (id en la ruta) | no | borde (gateway, H7.S4 — Pablo) | si (retiro) | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| nucleo-financiero | POST | `/billeteras-de-socio/{socioId}/retiros` | PORTAL_SOCIO | revisar (id en la ruta) | si | borde (gateway, H7.S4 — Pablo) | si (retiro) | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| nucleo-financiero | GET | `/contabilidad/cierres-diarios` | AUDITORIA_LEER | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| nucleo-financiero | POST | `/contabilidad/cierres-diarios` | CONTABILIDAD | n/a | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| nucleo-financiero | GET | `/contabilidad/cuentas-contables` | SERVICIO_ERP | n/a | no | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| nucleo-financiero | GET | `/contabilidad/periodos/{periodoId}/saldos-del-libro` | SERVICIO_ERP | revisar (id en la ruta) | no | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| nucleo-financiero | GET | `/contabilidad/reversos` | AUDITORIA_LEER | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| nucleo-financiero | GET | `/custodia/conciliaciones` | AUDITORIA_LEER | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| nucleo-financiero | POST | `/custodia/conciliaciones` | TESORERIA | n/a | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| nucleo-financiero | POST | `/recargas-de-prueba/{ordenId}/pago` | SIN_ANOTACION | revisar (id en la ruta) | si | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| organizador | POST | `/automatizacion/reglas` | ADMIN_PLATAFORMA | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| organizador | POST | `/automatizacion/reglas/{reglaId}/activacion` | ADMIN_PLATAFORMA | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| organizador | POST | `/automatizacion/tareas` | ORGANIZADOR | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| organizador | POST | `/automatizacion/tareas/{tareaId}/aprobacion` | ORGANIZADOR | revisar (id en la ruta) | no | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| organizador | POST | `/automatizacion/tareas/{tareaId}/ejecuciones` | ORGANIZADOR | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| organizador | POST | `/organizadores/contratos/{contratoId}/firma` | ORGANIZADOR | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| organizador | POST | `/organizadores/contratos/{contratoId}/rescision` | ADMIN_PLATAFORMA | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| organizador | POST | `/organizadores/postulaciones` | PARTICIPANTE | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| organizador | GET | `/organizadores/postulaciones/bandeja` | ADMIN_PLATAFORMA | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| organizador | GET | `/organizadores/postulaciones/mia` | PARTICIPANTE | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| organizador | POST | `/organizadores/postulaciones/{solicitudId}/aprobacion` | ADMIN_PLATAFORMA | revisar (id en la ruta) | no | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| organizador | GET | `/organizadores/postulaciones/{solicitudId}/expediente` | ADMIN_PLATAFORMA | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| organizador | POST | `/organizadores/postulaciones/{solicitudId}/resolucion` | ADMIN_PLATAFORMA | revisar (id en la ruta) | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| organizador | POST | `/organizadores/postulaciones/{solicitudId}/revision` | ADMIN_PLATAFORMA | revisar (id en la ruta) | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| organizador | POST | `/organizadores/sanciones/{sancionId}/apelacion` | ORGANIZADOR | revisar (id en la ruta) | no | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| organizador | POST | `/organizadores/sanciones/{sancionId}/resolucion` | ADMIN_PLATAFORMA | revisar (id en la ruta) | no | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| organizador | GET | `/organizadores/usuarios/{usuarioId}/habilitacion` | GRUPO_CREAR | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| organizador | GET | `/organizadores/yo/habilitacion-basica` | PARTICIPANTE | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| organizador | POST | `/organizadores/yo/habilitacion-basica` | PARTICIPANTE | n/a | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| organizador | POST | `/organizadores/yo/habilitacion-basica/firma` | PARTICIPANTE | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| organizador | POST | `/organizadores/{organizadorId}/contratos` | ADMIN_PLATAFORMA | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| organizador | GET | `/organizadores/{organizadorId}/estado` | SERVICIO_PUBLICIDAD | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| organizador | POST | `/organizadores/{organizadorId}/evaluaciones` | ADMIN_PLATAFORMA | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| organizador | GET | `/organizadores/{organizadorId}/habilitacion` | SIN_ANOTACION | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| organizador | POST | `/organizadores/{organizadorId}/habilitacion` | ADMIN_PLATAFORMA | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| organizador | POST | `/organizadores/{organizadorId}/sanciones` | ADMIN_PLATAFORMA | revisar (id en la ruta) | no | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| publicidad | GET | `/publicidad/anunciantes` | PUBLICIDAD_ANUNCIANTES | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| publicidad | POST | `/publicidad/anunciantes` | PUBLICIDAD_ANUNCIANTES | n/a | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| publicidad | POST | `/publicidad/anuncios` | PUBLICIDAD_CAMPANA_GESTIONAR | n/a | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| publicidad | GET | `/publicidad/campanas` | PUBLICIDAD_APROBAR_CAMPANA | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| publicidad | POST | `/publicidad/campanas` | PUBLICIDAD_CAMPANA_GESTIONAR | n/a | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| publicidad | POST | `/publicidad/campanas/{campanaId}/aprobacion` | PUBLICIDAD_APROBAR_CAMPANA | revisar (id en la ruta) | si | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| publicidad | POST | `/publicidad/campanas/{campanaId}/rechazo` | PUBLICIDAD_APROBAR_CAMPANA | revisar (id en la ruta) | si | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| publicidad | GET | `/publicidad/catalogo` | PARTICIPANTE | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| publicidad | GET | `/publicidad/catalogo/{publicacionId}` | PARTICIPANTE | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| publicidad | GET | `/publicidad/catalogo/{publicacionId}/resenas` | PARTICIPANTE | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| publicidad | GET | `/publicidad/categorias` | SIN_ANOTACION | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| publicidad | POST | `/publicidad/compras` | PARTICIPANTE | n/a | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| publicidad | GET | `/publicidad/compras/mias` | PARTICIPANTE | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| publicidad | POST | `/publicidad/compras/{compraId}/cancelacion` | PARTICIPANTE | revisar (id en la ruta) | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| publicidad | POST | `/publicidad/compras/{compraId}/entrega` | PARTICIPANTE | revisar (id en la ruta) | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| publicidad | POST | `/publicidad/compras/{compraId}/resena` | PARTICIPANTE | revisar (id en la ruta) | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| publicidad | POST | `/publicidad/conversiones` | PUBLICIDAD_CAMPANA_GESTIONAR | n/a | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| publicidad | GET | `/publicidad/cuentas/{cuentaId}/consumo` | PUBLICIDAD_ANUNCIANTES | revisar (id en la ruta) | no | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| publicidad | POST | `/publicidad/cuentas/{cuentaId}/liquidaciones` | PUBLICIDAD_LIQUIDAR | revisar (id en la ruta) | si | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| publicidad | POST | `/publicidad/espacios/{espacioId}/entrega` | PUBLICIDAD_CAMPANA_GESTIONAR | revisar (id en la ruta) | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| publicidad | POST | `/publicidad/impresiones/{impresionId}/clic` | PUBLICIDAD_CAMPANA_GESTIONAR | revisar (id en la ruta) | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| publicidad | GET | `/publicidad/piezas-creativas` | PUBLICIDAD_MODERAR | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| publicidad | POST | `/publicidad/piezas-creativas` | PUBLICIDAD_ANUNCIANTES | n/a | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| publicidad | POST | `/publicidad/piezas-creativas/{piezaId}/revision` | PUBLICIDAD_MODERAR | revisar (id en la ruta) | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| publicidad | POST | `/publicidad/resenas/{resenaId}/denuncia` | PARTICIPANTE | revisar (id en la ruta) | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| publicidad | POST | `/publicidad/resenas/{resenaId}/respuesta` | PARTICIPANTE | revisar (id en la ruta) | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| publicidad | POST | `/publicidad/socios-comerciales` | PUBLICIDAD_ANUNCIANTES | n/a | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| publicidad | GET | `/publicidad/socios-comerciales/{socioId}` | PUBLICIDAD_ANUNCIANTES | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| publicidad | POST | `/publicidad/socios-comerciales/{socioId}/verificacion` | PUBLICIDAD_ANUNCIANTES | revisar (id en la ruta) | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| publicidad | GET | `/publicidad/socios/{socioId}` | PARTICIPANTE | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| publicidad | GET | `/publicidad/socios/{socioId}/catalogo` | PARTICIPANTE | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| publicidad | GET | `/publicidad/socios/{socioId}/resenas` | PARTICIPANTE | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| publicidad | GET | `/publicidad/socios/{socioId}/sugerencias` | PARTICIPANTE | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| publicidad | POST | `/publicidad/socios/{socioId}/sugerencias` | PARTICIPANTE | revisar (id en la ruta) | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| publicidad | POST | `/publicidad/socios/{socioId}/sugerencias/leidas` | PARTICIPANTE | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| publicidad | GET | `/publicidad/sugerencias/mias` | PARTICIPANTE | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| publicidad | GET | `/socios/expedientes` | PUBLICIDAD_ANUNCIANTES | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| publicidad | POST | `/socios/expedientes` | PUBLICIDAD_ANUNCIANTES | n/a | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| publicidad | GET | `/socios/expedientes/{socioId}` | PUBLICIDAD_ANUNCIANTES | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| publicidad | POST | `/socios/expedientes/{socioId}/cribado` | PUBLICIDAD_ANUNCIANTES | revisar (id en la ruta) | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| publicidad | POST | `/socios/expedientes/{socioId}/decision` | PUBLICIDAD_ANUNCIANTES | revisar (id en la ruta) | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| publicidad | POST | `/socios/expedientes/{socioId}/documentos` | PUBLICIDAD_ANUNCIANTES | revisar (id en la ruta) | si | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| publicidad | GET | `/socios/expedientes/{socioId}/documentos/{documentoId}/contenido` | PUBLICIDAD_ANUNCIANTES | revisar (id en la ruta) | no | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| publicidad | PUT | `/socios/expedientes/{socioId}/representante-legal` | PUBLICIDAD_ANUNCIANTES | revisar (id en la ruta) | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| publicidad | GET | `/socios/interno/{socioId}/representantes/{usuarioId}` | SERVICIO_NUCLEO_FINANCIERO | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| publicidad | GET | `/socios/mios` | PORTAL_SOCIO | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| publicidad | GET | `/socios/plantilla-de-catalogo` | SIN_ANOTACION | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| publicidad | GET | `/socios/{socioId}/analitica` | PORTAL_SOCIO | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| publicidad | POST | `/socios/{socioId}/importaciones` | SIN_ANOTACION | revisar (id en la ruta) | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| publicidad | GET | `/socios/{socioId}/importaciones/{importacionId}` | SIN_ANOTACION | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| publicidad | POST | `/socios/{socioId}/importaciones/{importacionId}/confirmacion` | SIN_ANOTACION | revisar (id en la ruta) | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| publicidad | POST | `/socios/{socioId}/importaciones/{importacionId}/descarte` | SIN_ANOTACION | revisar (id en la ruta) | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| publicidad | GET | `/socios/{socioId}/perfil` | PORTAL_SOCIO | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| publicidad | PATCH | `/socios/{socioId}/perfil` | PORTAL_SOCIO | revisar (id en la ruta) | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| publicidad | GET | `/socios/{socioId}/productos` | SIN_ANOTACION | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| publicidad | POST | `/socios/{socioId}/productos` | SIN_ANOTACION | revisar (id en la ruta) | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| publicidad | PATCH | `/socios/{socioId}/productos/{publicacionId}` | SIN_ANOTACION | revisar (id en la ruta) | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| publicidad | POST | `/socios/{socioId}/productos/{publicacionId}/estado` | SIN_ANOTACION | revisar (id en la ruta) | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| publicidad | POST | `/socios/{socioId}/productos/{publicacionId}/imagen` | SIN_ANOTACION | revisar (id en la ruta) | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| publicidad | GET | `/socios/{socioId}/resenas` | PORTAL_SOCIO | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| publicidad | POST | `/socios/{socioId}/resenas/{resenaId}/respuesta` | PORTAL_SOCIO | revisar (id en la ruta) | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| publicidad | GET | `/socios/{socioId}/sugerencias` | PORTAL_SOCIO | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| publicidad | POST | `/socios/{socioId}/sugerencias/{sugerenciaId}/lectura` | PORTAL_SOCIO | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| publicidad | GET | `/socios/{socioId}/usuarios` | SIN_ANOTACION | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| publicidad | POST | `/socios/{socioId}/usuarios` | SIN_ANOTACION | revisar (id en la ruta) | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| publicidad | PATCH | `/socios/{socioId}/usuarios/{representanteId}` | SIN_ANOTACION | revisar (id en la ruta) | si | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| publicidad | POST | `/socios/{socioId}/usuarios/{representanteId}/revocacion` | SIN_ANOTACION | revisar (id en la ruta) | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| publicidad | GET | `/socios/{socioId}/ventas` | PORTAL_SOCIO | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| tarifas | POST | `/comisiones/cotizaciones` | BILLETERA_OPERAR | n/a | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| tarifas | POST | `/comisiones/cotizaciones/{cotizacionId}/aceptacion` | BILLETERA_OPERAR | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| tarifas | POST | `/comisiones/devengos` | BILLETERA_OPERAR | n/a | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| tarifas | POST | `/comisiones/devengos/{devengoId}/cobros` | BILLETERA_OPERAR | revisar (id en la ruta) | no | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| tarifas | POST | `/comisiones/{devengoId}/devoluciones` | REVERSO_AUTORIZAR | revisar (id en la ruta) | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| tarifas | POST | `/facturas` | CONTABILIDAD | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| tarifas | GET | `/tarifas/costos-de-proveedor` | SIN_ANOTACION | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| tarifas | POST | `/tarifas/liquidaciones/{periodo}/cierre` | CONTABILIDAD | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| tarifas | GET | `/tarifas/parametros` | TARIFARIO_ADMINISTRAR | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| tarifas | POST | `/tarifas/parametros/versiones/{versionId}/aprobacion` | TARIFARIO_ADMINISTRAR | revisar (id en la ruta) | si | borde (gateway, H7.S4 — Pablo) | no aplica | critica (ver security-matrix.md) | ver *WebTest del servicio | si |
| tarifas | GET | `/tarifas/parametros/{codigo}/versiones` | TARIFARIO_ADMINISTRAR | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| tarifas | POST | `/tarifas/parametros/{codigo}/versiones` | TARIFARIO_ADMINISTRAR | n/a | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| tarifas | POST | `/tarifas/precios/resolver` | BILLETERA_VER | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| tarifas | POST | `/tarifas/segmentos` | CATALOGO_EDITAR | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| tarifas | GET | `/tarifas/tarifarios` | SIN_ANOTACION | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| tarifas | POST | `/tarifas/tarifarios` | TARIFARIO_PUBLICAR | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| tarifas | POST | `/tarifas/tarifarios/{tarifarioId}/vigencia` | TARIFARIO_PUBLICAR | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| tarifas | GET | `/tarifas/vigentes/{codigo}` | BILLETERA_VER | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| transparencia | GET | `/publico/grupos/{grupoId}/bloques` | PUBLICO | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| transparencia | GET | `/publico/grupos/{grupoId}/verificacion` | PUBLICO | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| transparencia | GET | `/publico/sorteos/{sorteoId}/verificacion` | PUBLICO | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| transparencia | POST | `/reputacion/bloques` | CADENA_SELLAR | n/a | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| transparencia | GET | `/reputacion/calificaciones/de-personas` | SERVICIO_GRUPOS | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| transparencia | POST | `/reputacion/certificados` | PARTICIPANTE | n/a | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| transparencia | POST | `/reputacion/certificados/{codigo}/revocacion` | PARTICIPANTE | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| transparencia | GET | `/reputacion/etapas` | SIN_ANOTACION | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| transparencia | GET | `/reputacion/etapas/de-personas` | SERVICIO_GRUPOS | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| transparencia | GET | `/reputacion/etapas/distribucion` | PARTICIPANTE | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| transparencia | POST | `/reputacion/eventos` | SOPORTE | n/a | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| transparencia | POST | `/reputacion/eventos/{eventoId}/compensacion` | SOPORTE | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| transparencia | GET | `/reputacion/grupos/{grupoId}/resumen-de-cierre` | PARTICIPANTE | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| transparencia | POST | `/reputacion/insignias/evaluacion` | SOPORTE | n/a | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| transparencia | POST | `/reputacion/insignias/{otorgadaId}/revocacion` | SOPORTE | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| transparencia | POST | `/reputacion/puntajes` | SOPORTE | n/a | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| transparencia | POST | `/reputacion/resenas` | PARTICIPANTE | n/a | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| transparencia | POST | `/reputacion/resenas/{resenaId}/moderacion` | MODERADOR_CONTENIDO | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| transparencia | POST | `/reputacion/riesgo/alertas/{alertaId}/cierre` | ANALISTA_CUMPLIMIENTO | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| transparencia | POST | `/reputacion/riesgo/evaluacion` | ANALISTA_CUMPLIMIENTO | n/a | si | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| transparencia | POST | `/reputacion/snapshots` | SOPORTE | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| transparencia | GET | `/reputacion/{usuarioId}/perfil-en-grupo/{grupoId}` | PARTICIPANTE | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| transparencia | GET | `/reputacion/{usuarioId}/puntaje` | PARTICIPANTE | revisar (id en la ruta) | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
| transparencia | GET | `/verificar/{codigo}` | PUBLICO | n/a | no | n/a | no aplica | no critica | ver *WebTest del servicio | no |
