# H7.S5.M2 — estado por fila del inventario D9 (2026-12-10, dec7)

Decisión tomada (a confirmar con Pablo, opción recomendada): cada servicio escribe su rastro con su propio rol; una fila por
persona listada; sin importes ni contenido en la fila; la IP del origen es obligatoria (falla cerrado). Pieza común:
`plataforma/comun-datos/.../RastroDeLectura.java` (prueba contra PostgreSQL real con rol `svc_garantia`: correcto, límite, inválido).

Hallazgo de diseño que explica por qué no todas las filas se pueden cerrar con el mismo patrón: la política
`pol_registro_acceso_datos_reservado` solo deja insertar a un rol privilegiado (`BACKOFFICE`, `CUMPLIMIENTO`, `AUDITOR`), y
`pol_registro_acceso_datos_propio` solo deja la fila donde consultor = afectado = sesión (`sql/40_reglas/restricciones.sql:2125-2143`).
Una lectura hecha por un participante, un organizador o por otro servicio (token de servicio) sobre datos de OTRA persona no puede
escribir su rastro con el rol de la sesión: el `INSERT` caería en RLS y la lectura fallaría cerrada, o sea, rompería el flujo de producto.

| # | Operación | Estado dec7 | Evidencia / causa |
|---|---|---|---|
| 3, 4 | nucleo-financiero saldo y movimientos ajenos | HECHO (dec4) | `CU13BilleteraAjenaTest` 7/7 |
| 5 | nucleo-financiero · bandeja de retiros | HECHO | `CU11BandejaTest` 8/8 (3 nuevos) · `h1-f5-retiros.txt` |
| 6 | nucleo-financiero · bandeja de recargas | HECHO | `CU10BandejaDeRecargasTest` 5/5 (1 nuevo) · `h1-f6-recargas.txt` |
| 9 | nucleo-financiero · bloqueos por autoridad | HECHO | `CU17ListadoTest` 5/5 (1 nuevo) · `h1-f9-bloqueos.txt` |
| 12 | identidad · informe de accesos | HECHO | `CU08BajaYVencimientoTest` 7/7 (1 nuevo) · `h1-f12-informe.txt` |
| 14, 15 | garantia · expediente y cola de descargos | HECHO | `CU25LecturaDeExpedienteTest` 8/8 (1 nuevo) · `h1-f14-garantia.txt` |
| 7, 8 | nucleo-financiero · cuenta y billetera del socio (CU-148/149) | A MEDIAS | el afectado es un socio comercial (negocio), no una persona; `usuario_afectado_id` exige un usuario: falta definir a qué usuario del socio se le atribuye (decisión de modelo, no tomada) |
| 10, 11, 13 | identidad · usuarios internos, recuperaciones, medida | A MEDIAS | operador-facing, mismo patrón que la fila 12; no se alcanzó en la sesión |
| 19–22 | cumplimiento · alertas, casos, cribado, reclamos | A MEDIAS | operador-facing, mismo patrón; no se alcanzó |
| 23 | organizador · habilitaciones | A MEDIAS | D25 elimina el organizador profesional: se descarta con la decisión, no se instrumenta |
| 24–27 | publicidad · expedientes, usuarios del socio, socio, auditoria bitácora | A MEDIAS | operador-facing, mismo patrón; no se alcanzó |
| 1, 2, 16, 17, 18 | lecturas con sesión de participante/organizador (contacto en grupo, búsqueda por teléfono, restricción de un tercero, solicitudes y admisiones) | A MEDIAS | RLS: ver el hallazgo de arriba; exige una política `INSERT` nueva para el contexto de sistema (cambio de esquema por modelo + prueba) |
| 28, 29, 30 | servicio a servicio (transparencia, grupos, kyc) | A MEDIAS | el rastro lo debe escribir el servicio llamador que lee para una persona; misma política nueva |

Lo que quedó en A MEDIAS no se implementó en esta sesión: no hay ningún parche parcial.
