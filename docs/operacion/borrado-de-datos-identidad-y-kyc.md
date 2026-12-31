# Borrado de datos · qué hace `identidad` y qué pasa con lo de `kyc`

Parte de CU-07. Diseño general: [condición 248](../trabajo/2026-12-25-e18-derechos-de-datos/DISENO-ejecucion-del-borrado.md).
Interruptor: `BORRADO_DE_DATOS_HABILITADO` (apagado). **Hoy no se ejecuta por ningún camino**: nadie emite la orden.

Destinos: **SE BORRA** (la fila queda sin el secreto o sin la clave del archivo) · **SE CONSERVA** (con el porqué) ·
**FRENADO** (no hay plazo ni decisión escrita: no se toca hasta que la haya) · **SIN DATOS DE LA PERSONA**.

Ningún asiento, movimiento ni bitácora se edita ni se borra (regla 91). Los plazos son los de `auditoria.politica_retencion`
(meses activos + históricos, desde que termina la relación); no se agrega ninguno.

| Tabla | Destino | Por qué |
|---|---|---|
| `identidad.credencial_acceso` | SE BORRA | La clave se reemplaza por una que nadie conoce (diseño 248: `identidad` borra credenciales) |
| `identidad.historial_credencial` | SE BORRA | Igual que la clave vigente |
| `identidad.factor_mfa` | SE BORRA | Se vacía el secreto y se desactiva; la fila no se elimina |
| `identidad.dispositivo` | SE BORRA | Se quita el aviso al teléfono y la confianza. La huella, el modelo y la plataforma: FRENADO (antifraude, sin plazo escrito) |
| `identidad.sesion` | SE BORRA | Se cierran las abiertas. La fila SE CONSERVA 6+12 meses (política `sesion`) |
| `identidad.usuario` | SE BORRA | Solo la foto de perfil (el archivo, todas sus versiones). Nombre, teléfono, correo y nacimiento: FRENADO |
| `identidad.intento_autenticacion` | SE CONSERVA | Política `intento_autenticacion`, 12+24 meses |
| `identidad.intento_validacion_token` | SE CONSERVA | Solo se agrega; va con el intento |
| `identidad.token_verificacion` | SE CONSERVA | Política `token_verificacion`, 3+6 meses |
| `identidad.usuario_interno` | FRENADO | Personal: la baja laboral es otro trámite; sin plazo escrito |
| `identidad.direccion_usuario` | FRENADO | Puede ser parte del expediente de cliente (60+120); falta que lo diga Legal |
| `identidad.perfil_financiero` | FRENADO | Puede ser parte de la debida diligencia; falta que lo diga Legal |
| `identidad.referencia_personal` | FRENADO | Datos de terceros; sin plazo escrito |
| `identidad.consentimiento` | FRENADO | Prueba de lo aceptado; sin plazo escrito |
| `identidad.preferencia_notificacion` | FRENADO | Puede probar un consentimiento de contacto; sin plazo escrito |
| `identidad.solicitud_baja` | FRENADO | Sin plazo escrito |
| `identidad.recuperacion_asistida` | FRENADO | Correo y fotos de identidad; sin plazo escrito |
| `identidad.solicitud_recuperacion_acceso` | FRENADO | Sin plazo escrito |
| `identidad.envio_de_correo` | FRENADO | Sin plazo escrito |
| `identidad.progreso_tutorial` | FRENADO | No identifica por sí solo; sin plazo escrito |
| `identidad.tope_de_consulta` | FRENADO | Contador de control; sin plazo escrito |
| `identidad.reputacion_usuario` | SE CONSERVA | Por `usuario_id`; respalda el orden de cobro (política `registro_incumplimiento`) |
| `identidad.asignacion_rol` | SE CONSERVA | Quién dio qué acceso a quién |
| `identidad.decision_de_acceso` | SE CONSERVA | Decisiones de acceso, por identificador |
| `identidad.excepcion_segregacion` | SE CONSERVA | Control interno, por identificador |
| `identidad.revision_de_acceso` | SE CONSERVA | Quién revisó los accesos y cuándo; control interno, por identificador. Solo se agrega |
| `identidad.solicitud_de_ficha` | SE CONSERVA | Control interno del personal, por identificador |
| `identidad.solicitud_cambio_rol` | SE CONSERVA | Control interno, por identificador |
| `identidad.desafio_step_up` | SE CONSERVA | Prueba del segundo factor de un acto |
| `identidad.evidencia_step_up_consumida` | SE CONSERVA | Solo se agrega |
| `identidad.expediente_medida_cuenta` | SE CONSERVA | Debido proceso (abierto, frena el borrado) |
| `identidad.apelacion_medida_cuenta` | SE CONSERVA | Debido proceso |
| `identidad.evidencia_medida_cuenta` | SE CONSERVA | Solo se agrega |
| `identidad.historial_estado_medida_cuenta` | SE CONSERVA | Solo se agrega |
| `identidad.hecho_del_aviso_de_medida` | SE CONSERVA | Solo se agrega |
| `identidad.bloqueo_cuenta` | SE CONSERVA | Seguridad de la cuenta (vigente, frena) |
| `identidad.restriccion_usuario` | SE CONSERVA | Restricciones (vigente, frena) |
| `identidad.evento_dominio` | FRENADO | Cargas de eventos; diseño 248: decide Legal |
| `identidad.evento_apartado` | FRENADO | Igual |
| `identidad.evento_consumido` | SIN DATOS DE LA PERSONA | Identificadores de mensajes |
| `identidad.alcance_invitacion` | SE CONSERVA | A qué negocio se invitó, por identificador |
| `identidad.cuenta_servicio` | SIN DATOS DE LA PERSONA | Cuentas de servicios |
| `identidad.par_incompatible` | SIN DATOS DE LA PERSONA | Catálogo |
| `identidad.permiso` | SIN DATOS DE LA PERSONA | Catálogo |
| `identidad.rol` | SIN DATOS DE LA PERSONA | Catálogo |
| `identidad.rol_permiso` | SIN DATOS DE LA PERSONA | Catálogo |
| `identidad.politica_medida_cuenta` | SIN DATOS DE LA PERSONA | Catálogo |
| `identidad.politica_token` | SIN DATOS DE LA PERSONA | Catálogo |
| `identidad.texto_de_medida_cuenta` | SIN DATOS DE LA PERSONA | Textos |
| `identidad.shedlock` | SIN DATOS DE LA PERSONA | Candados de tareas |
| `kyc.documento_identidad` | SE CONSERVA | Política `documento_identidad`, 60+120 meses; al vencer, anonimizar (con sus imágenes) |
| `kyc.verificacion_kyc` | SE CONSERVA | Respaldo de la debida diligencia; las imágenes que nombra: FRENADO (sin política propia) |
| `kyc.foto_expediente` | FRENADO | Sin política propia; falta que Legal diga si son el respaldo de `documento_identidad` |
| `kyc.borrador_onboarding` | FRENADO | Alta sin terminar; sin plazo escrito |
| `kyc.evento_dominio` | FRENADO | Igual que en `identidad` |
| `kyc.evento_apartado` | FRENADO | Igual |
| `kyc.evento_consumido` | SIN DATOS DE LA PERSONA | Identificadores de mensajes |
| `kyc.shedlock` | SIN DATOS DE LA PERSONA | Candados de tareas |

`kyc` no borra nada hoy: lo suyo está conservado o frenado, y ningún plazo de 60+120 meses venció.

## Contrato con los demás

- **Orden** (la emite `auditoria`, falta): `procesoId`, `usuarioId`, `propuestoPor`, `confirmadoPor`, `modo` (`SIMULACION` | `REAL`).
- **Impedimentos** (`ImpedimentosDeBorrado`): cada uno de `aportes`, `conversaciones`, `cumplimiento`, `entregas`, `erp`,
  `garantia`, `grupos`, `inversiones`, `nucleo-financiero`, `publicidad` y `tarifas` contesta `PUEDE`, `TODAVIA_NO` o
  `NO_SE_PUEDE` sobre plata, grupos sin terminar, deudas, medidas y reclamos. Sin respuesta es que no.
- **Archivos** (`BorradoDeArchivos`, de plataforma, falta): borrar todas las versiones y comprobar que no quede ninguna.
- **Constancia** (`identidad.borrado_ejecutado`): `procesoId`, `modo`, `resultado`, `ejecutadoEn` y, solo en simulación,
  `conteos`. Sin persona.

No se enciende hasta que existan la orden, las respuestas y el borrado de archivos, y estén contestados los FRENADO.
