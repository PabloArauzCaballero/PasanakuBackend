# D9 — lecturas de datos sensibles: quién deja rastro en el servidor

Método: búsqueda por permiso/ruta en `servicios/*/src/main` (`DATOS_SENSIBLES_LEER`, `BILLETERA_VER_TERCEROS`, `registro_acceso_datos`).
**Alcance del inventario: por permiso, no exhaustivo** — una lectura sensible detrás de otro permiso no aparece acá (ver «No cubierto» del REPORTE).

| Lectura | Servicio · ruta | ¿Rastro en el servidor? | Prueba |
|---|---|---|---|
| Ficha de participante (teléfono/correo enmascarados) y búsqueda (CU-134) | identidad · `CU134ConsultarParticipante` | Sí, misma transacción, `registro_acceso_datos` | `CU134Test` (8) + `CU134BitacoraDeLecturaTest` (3, nuevo) |
| Titulares para kyc (nombre, teléfono, correo) | identidad · `ConsultarTitulares` | Sí, a nombre del operador | existente (`CUConsultarTitularesConRolRealTest`) |
| Cotejo de titularidad (sí/no, nunca el dato) | kyc → identidad | Sí, lectura propia | existente |
| **Extracto de la billetera de OTRA persona** (`BILLETERA_VER_TERCEROS`) | nucleo-financiero · `emitirExtracto` | **No → ahora sí** (`CU15EmitirExtracto`, `tipo_dato=HISTORIAL_PAGOS`) | `CU15Test` (+2, nuevos) |
| `POST /extraccion/accesos` desde el navegador | backoffice (interceptor, apagado) | Era el front quien registraba, y el endpoint no existe | **descartado**: interceptor y su spec eliminados |

Separación de bitácoras: la lectura va a `comun.registro_acceso_datos`; la escritura, a `comun.bitacora_evento`. Prueba: `CU134BitacoraDeLecturaTest#separadaDeLaBitacoraDeEscritura`.
Sin contenido: el rastro guarda quién, de quién, clase de dato, operación, cantidad, origen y una justificación fija; nunca el valor leído.
