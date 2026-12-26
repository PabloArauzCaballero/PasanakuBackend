# Plan — El operador confirma su correo al entrar

- Fecha: 2026-12-25 · Repos afectados: pasanakubackend · Predecesor: `2026-12-25-e12b-correo-verificado` (#1070), sobre #1080 y #1097
- Resultado observable: quien entra al backoffice sin haber confirmado nunca su correo lo confirma antes de seguir, y Sistemas ve cuántos administradores faltan
- Kill-test: un administrador con una cuenta vieja entra, nadie le pide el correo y no recibe los avisos de seguridad

## Alcance
- IN: tres operaciones en `/sesion/correo`, pantalla y guardia, indicador del tablero de sistemas, alarma ALR-06, texto distinto del aviso de acceso para el dueño y para cumplimiento
- OUT: cambiar el correo de una cuenta; un mecanismo de código nuevo
- Ambigüedades registradas: ver el reporte

## Hallazgos
- El código que confirma un correo ya existe (`VERIFICACION_CORREO`, el del alta). El de #1080 cambia la clave y exige un correo ya confirmado: no sirve para confirmarlo.
- Un `SUPER_ADMIN` sin correo confirmado ni siquiera entra. Su salida es «No puedo entrar»: usar ese enlace también lo confirma.

## H1 — Confirmar el correo
**CA:** confirma con un código y, si el correo falla, entra igual. **DoD:** la tabla. **Estado:** HECHO
### H1.S1 — Servicio
**CA:** nadie confirma un correo ajeno. **DoD:** la tabla. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Consultar, pedir y confirmar | cinco criterios de CU-194 con el rol real | `CU194ConfirmarMiCorreoTest` → verde | HECHO |
| H1.S1.M2 | Contrato HTTP y permisos | 401, 403 y 400 sin llegar al caso de uso | `CorreoDeLaCuentaWebTest`, `SeguridadWebTest` → verde | HECHO |
### H1.S2 — Backoffice
**CA:** se pide antes de entrar y nadie queda afuera. **DoD:** la tabla. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Guardia y pantalla | con el correo caído se puede seguir | specs y `confirmar-mi-correo.e2e.ts` → verde | HECHO |

## H2 — Que se note
**CA:** si falta alguien, suena. **DoD:** la tabla. **Estado:** HECHO
### H2.S1 — Indicador, alarma y textos
**CA:** un número y una alarma. **DoD:** la tabla. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Indicador del tablero | cuenta una vez a cada administrador y muestra el cero | `CUIndicadoresDeIdentidadTest` → verde | HECHO |
| H2.S1.M2 | ALR-06 con su procedimiento | la regla cumple el contrato de alarmas | `AlarmasContratoTest` → verde | HECHO |
| H2.S1.M3 | Textos separados del aviso de acceso | cumplimiento no lee «tu acceso» | `CU80TextoDelAvisoDeAccesoTest` → verde | HECHO |

## H3 — Nadie queda afuera
**CA:** con Gmail caído y ningún superadministrador confirmado hay un camino escrito y probado, con los tres factores. **DoD:** la tabla. **Estado:** HECHO
### H3.S1 — Rescate
**CA:** ningún atajo abre la sesión. **DoD:** la tabla. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Probar el peor caso y sus salidas | sin correo no entra; con cada salida, sí | `RescateSinCorreoRepositorioTest` → verde | HECHO |
| H3.S1.M2 | Activar el primer autenticador también confirma el correo | un `SUPER_ADMIN` recién activado entra | la misma → verde | HECHO |
| H3.S1.M3 | El paso escrito | lo revisa D1 | `ingreso-al-backoffice.md` | HECHO |
| H3.S1.M4 | El indicador baja por el camino real (P3 de R4) | confirmar y registrar lo baja | `CU194ConfirmarMiCorreoTest` → verde | HECHO |
