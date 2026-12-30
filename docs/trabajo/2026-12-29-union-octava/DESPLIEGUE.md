# Guía de despliegue de la octava

El servidor se toca **una sola vez**, con todo adentro. Nada de esto se corrió contra TEST.

## Antes
1. Respaldo de la base, comprobado.
2. Consultas previas (solo lectura). **Si alguna de las dos primeras da filas, no se despliega hasta resolverlas entre dos personas.**
   - `despliegue/diagnosticos/reembolsos_ejecutados_sin_devolver.sql`
   - pedidos de datos personales abiertos y repetidos por persona (los frena `uq_soldatos_abierta`)
   - `despliegue/diagnosticos/comisiones_cobradas_sin_factura.sql`
   - billeteras LIMITADA, CONGELADA o CERRADA
   - pagos automáticos encendidos de quien todavía no firmó: se cobrarían al firmar
3. Los impuestos tienen que estar cargados: una comisión gravada sin IVA para su fecha ahora se rechaza.

## Orden
1. `sql/aplicar.sql`, en una ventana corta: bloquea `bitacora_evento` hasta el final.
2. Semillas.
3. Nombrar dos personas en Seguridad, una en Tesorería, una en Finanzas y dos en Contabilidad; volver a sembrar y comprobar que
   `decision_de_acceso` tenga D-1 **y** D-2. Si faltan solo sale un aviso, y los administradores conservan plata, tarifas y claves. Tiene que haber alguien activo en Cumplimiento.
4. `plazos-de-medida-contar.sql`, revisar y recién ahí `plazos-de-medida-recalcular.sql`.
5. Tópicos de Kafka: `bash despliegue/host/crear-topicos.sh` desde el código que se despliega. El Kafka de TEST no los crea solo.
6. Regenerar el borde (Kong) con las rutas nuevas.
7. identidad y kyc.
8. aportes primero. Después núcleo financiero junto con el portal de negocios (`SOCIOS_RETIRO_EXIGIR_LIGADO` queda fijo en
   `true`), y garantía. Con el núcleo nuevo y aportes viejo, una devolución pendiente quedaría anotada como hecha.
9. Cumplimiento sale en la misma ventana que el esquema: el servicio anterior responde 500 en `notificarTitulares`.
   notificaciones antes que cumplimiento; **cumplimiento antes que tarifas**.
10. `erp` y `publicidad` juntos; auditoría, el resto, backoffice, alarmas y al final la app.

## Variables
- `TRANSFERENCIA_EXIGIR_SEGUNDO_FACTOR` sale en `false` por omisión: **ponerla en `true`** para que transferir pida código.
- Opcionales con valor por omisión: `TIPO_CAMBIO_MANUAL_DESVIO_MAXIMO`, `TIPO_CAMBIO_ANTIGUEDAD_MAXIMA_DIAS`, `IDENTIDAD_CORREO_INGRESO_POR_RED`, `IDENTIDAD_CORREO_RECUPERACION_POR_RED`, `IDENTIDAD_MEDIDAS_CORREO_ALCANZA`, `CRIBADO_HUELLA_CLAVE`, `URL_COMPROBAR_EXTRACTO`, `CUENTA_LOGICA_RESTITUCION_*` (vacías).
- `CRIBADO_HUELLA_CLAVE`, si se carga, necesita 32 caracteres o más: con menos, cumplimiento no arranca.
- `PERFIL_SPRING` con alias de cargos: solo `local` o `test`.
- Quedan **apagados**: `CRIBADO_PERSONAS_HABILITADO`, `BORRADO_DE_DATOS_HABILITADO`, `RESTITUCION_ASUMIR_PERDIDA_HABILITADO`, `REVERSO_DE_CUOTA_CON_QR_HABILITADO`, `REEMBOLSO_DE_OTROS_CANALES_HABILITADO`, `TARIFAS_PREAVISO_DESDE_CONSTANCIA`, `MODELO_A_HABILITADO`, `SOCIOS_RETIROS_HABILITADOS` y los demás que ya lo estaban.

## Vuelta atrás
Sin ensayar. Lo sabido por los reportes de cada PR: con el esquema nuevo, el cumplimiento anterior responde 500 en
`notificarTitulares`. No volver atrás con reembolsos en `APROBADO`: el servicio anterior no los termina. El camino seguro es
restaurar el respaldo del paso 1.
