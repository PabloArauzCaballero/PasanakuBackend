# Plan — Autenticador del backoffice y usuarios por correo (E12)

- Fecha: 2026-12-25 · Repo: PasanakuBackend · Rama: `claude/e12-autenticador-20261225`, desde `claude/s2-triple-factor-20261225` (#970)
- Resultado observable: una persona recibe su invitación por correo, define su clave, activa Google Authenticator, guarda sus códigos de respaldo y entra. Si no tiene autenticador, lo activa al ingresar sin que nadie toque la base.
- Kill-test: un operador con clave correcta y sin TOTP recibe `AP-CU04-06` y no tiene ninguna salida desde la pantalla.

## Hechos (con ruta)
- `CU04Autenticar` rechaza con `AP-CU04-06` al operador sin TOTP y `/sesion/factores/totp` exige sesión: callejón sin salida.
- La invitación (`InvitacionesDeCuenta`) ya fija clave y TOTP con un token opaco de un solo uso, guardado como HMAC.
- `EmisorDeInvitaciones` ya exige `URL_BACKOFFICE`, pero acepta localhost con el perfil `local`, **que es el que corre TEST**.
- `CorreoDeAccesoRepositorio` solo reconoce el token `VERIFICACION_CORREO`: un SUPER_ADMIN invitado queda sin correo verificado y no puede entrar (`AP-CU04-07`).
- `factor_mfa.tipo` ya admite `RESPALDO` y nadie lo escribe. No hace falta tabla nueva.
- La recuperación con otra persona, motivo, 24 h de espera y aviso existe (`RecuperacionesDeAcceso`). No cierra sesiones al aprobar ni la frena el dueño.

## Estándares consultados y qué cambiaron
| Fuente | Qué dice | Cambio |
|---|---|---|
| NIST SP 800-63B-4, look-up secrets y §4.2 | Un solo uso, guardados con hash; con menos de 112 bits exige hash de contraseña con sal; recuperación con 64 bits o más; límite de intentos; aviso | Códigos de 120 bits con HMAC y pimienta, un uso, cuentan para el bloqueo y avisan |
| OWASP Multifactor Authentication | Reautenticar con un factor existente para cambiarlo; avisar por otro canal; demoras en cuentas de alto valor | Regenerar códigos exige TOTP vigente; espera y aviso en recuperación |
| RFC 6238 §5.2 | Un código TOTP no se acepta dos veces | Ya cumplido, se conserva |

## Alcance
- IN: `servicios/identidad` (enrolamiento, respaldo, invitación, recuperación, siembra), su contrato de forma localizada, política de token, backoffice `ingreso`, `acceso`, `perfil` y la ficha del usuario interno, compose, guía de ingreso, ADR-092, CU-194 a 197.
- OUT: `CU04StepUp.java`, `LigaduraDeRetiro.java`, `identidad/socios/**`, app móvil, servidor de TEST, ramas `test` y `main`.
- Supuestos a confirmar: (S1) el código de respaldo sirve para ingresar y cambiar de autenticador, no para el step-up. (S2) la siembra no corre con perfil productivo. (S3) el autoenrolamiento vale solo si la cuenta nunca confirmó un TOTP; después, solo recuperación con otra persona. (S4) no se aprueba un cambio de autenticador hasta 72 h después de recuperar la clave.

## H1 — Primer ingreso sin callejón
**CA:** Dado un operador sin autenticador, cuando prueba clave y código de su correo, entonces recibe un permiso corto que solo sirve para enrolar, y ningún otro endpoint lo acepta. **DoD:** integración con `svc_identidad` y capa web en verde. **Estado:** HECHO
### H1.S1 — Servidor
**CA:** el permiso es de un solo uso y vence. **DoD:** `CU194*Test`. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Clave correcta sin TOTP envía código al correo registrado | `AP-CU04-14`, sin sesión | `CU194SesionDeEnrolamientoTest` | HECHO |
| H1.S1.M2 | Clave + código del correo emite el permiso (token opaco, 10 min) | sin token de acceso ni fila en `sesion` | `CU194SesionDeEnrolamientoTest` | HECHO |
| H1.S1.M3 | El permiso enrola una vez y no reemplaza un TOTP existente | segundo uso y cuenta con TOTP → `AP-CU09-04` | `CU194SesionDeEnrolamientoTest` | HECHO |
| H1.S1.M4 | Ningún otro endpoint lo acepta | 401 en rutas protegidas | `ArranquePermisoDeEnrolamientoTest` (recorre todas las rutas protegidas) | HECHO |
| H1.S1.M5 | Aceptar la invitación deja el correo verificado | SUPER_ADMIN invitado entra con los tres factores | `CU197InvitacionTest` | HECHO |
### H1.S2 — Backoffice
**CA:** se enrola desde el ingreso. **DoD:** pruebas de pantalla y capturas miradas. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Ingreso: código del correo, QR, clave manual, confirmar | llega a «ya podés entrar» | `pantalla-de-ingreso.enrolamiento.spec.ts` | HECHO |

## H2 — Códigos de respaldo
**CA:** Dado un operador que activa su TOTP, cuando confirma, entonces ve una vez diez códigos, cada uno sirve una vez y la base solo guarda su hash. **DoD:** `CU195*Test`. **Estado:** HECHO
### H2.S1 — Servidor y pantalla
**CA:** un solo uso, incluso en paralelo. **DoD:** integración y pantalla. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Generar al confirmar (invitación, sesión y rotación) | 10 códigos; en base, solo hash | `CU195CodigosDeRespaldoTest` | HECHO |
| H2.S1.M2 | Ingresar con un código | abre sesión; reuso y carrera de dos → uno solo | `CU195CodigosDeRespaldoTest` | HECHO |
| H2.S1.M3 | Un código de respaldo NO cambia el autenticador (corregida tras la revisión de R4) | `AP-CU04-04`, sin gastar el código | `CU195CodigosDeRespaldoTest` | HECHO |
| H2.S1.M4 | Regenerar con TOTP vigente | los anteriores dejan de servir y se avisa | `CU195CodigosDeRespaldoTest` | HECHO |
| H2.S1.M5 | Pantallas: mostrar una vez, usar y regenerar | copiar, descargar y confirmar que se guardaron | specs del backoffice | HECHO |

## H3 — Recuperación que no sea un atajo
**CA:** Dado un pedido de cambio de autenticador, cuando otra persona lo aprueba, entonces se cierran las sesiones; y si el dueño entra con su TOTP, el pedido se cancela. **DoD:** `CU196*Test`. **Estado:** HECHO
### H3.S1 — Servidor
**CA:** ninguna vía con solo el correo. **DoD:** `CU196RecuperacionTest`. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Cerrar sesiones al aprobar `FACTOR` | 0 sesiones vivas | `CU196RecuperacionTest` | HECHO |
| H3.S1.M2 | Ingreso del dueño con TOTP cancela el pedido vivo | `VENCIDA` y enlace invalidado | `CU196RecuperacionTest` | HECHO |
| H3.S1.M4 | Con la clave recién recuperada no hay primer enrolamiento (agregada tras R4, P2-1) | `AP-CU09-13` hasta 72 h | `CU194SesionDeEnrolamientoTest` | HECHO |
| H3.S1.M3 | No aprobar `FACTOR` con una recuperación de clave viva o reciente | `AP-CU09-13` | `CU196RecuperacionTest` | HECHO |

## H4 — Invitaciones por correo
**CA:** Dado un operador invitado, cuando un administrador mira su ficha, entonces ve si el correo salió y puede reenviarlo. **DoD:** `CU197*Test`. **Estado:** HECHO
### H4.S1 — Servidor y pantalla
**CA:** estado real, reenvío con límite. **DoD:** integración, web y pantalla. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H4.S1.M1 | `URL_BACKOFFICE`: localhost solo en entorno descartable, https en el resto | con perfil `local` desplegado no arranca | `UrlDelBackofficeTest` | HECHO |
| H4.S1.M2 | Registrar que el correo salió | `ENVIADO` solo si el proveedor aceptó | `CU197InvitacionTest` | HECHO |
| H4.S1.M3 | Consultar y reenviar | el enlace anterior muere; espera y tope diario | `CU197InvitacionTest` | HECHO |
| H4.S1.M4 | Matriz negativa web | 401 y 403 sin permiso | `InvitacionDeOperadorWebTest` | HECHO |
| H4.S1.M5 | Ficha del usuario interno | estado y botón de reenvío | spec del backoffice | HECHO |

## H5 — Siembra de un usuario por rol
**CA:** Dada una lista fuera del repositorio, cuando arranca identidad, entonces invita a una persona por rol, y la segunda corrida no crea ni reenvía. **DoD:** `CU197SiembraTest`. **Estado:** HECHO
### H5.S1 — Servidor
**CA:** idempotente y sin contraseñas. **DoD:** integración con `svc_identidad`. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H5.S1.M1 | Leer la lista (variable o archivo) y expandir alias por rol | errores sin mostrar el correo | `ListaDeSiembraTest` | HECHO |
| H5.S1.M2 | Crear, asignar rol e invitar | sin credencial en base | `CU197SiembraTest` | HECHO |
| H5.S1.M3 | Segunda corrida y dos réplicas | 0 altas, 0 correos | `CU197SiembraTest` | HECHO |
| H5.S1.M4 | Variables en el compose | compose generado sin diferencias | `generar_compose.py` | HECHO |

## H6 — Cierre
**CA:** otra persona lo revisa y el usuario sabe cómo entrar. **DoD:** gates y reporte. **Estado:** A MEDIAS
### H6.S1 — Documentación y gates
**CA:** gates en verde. **DoD:** salidas pegadas. **Estado:** A MEDIAS
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H6.S1.M1 | ADR-092 y CU-194 a 197 | bóveda y criterios sin errores | `verificar_boveda.py`, `verificar_criterios.py` | HECHO |
| H6.S1.M2 | Guía de ingreso paso a paso | variables, orden y qué ver en cada paso | lectura de `docs/operacion/ingreso-al-backoffice.md` | HECHO |
| H6.S1.M3 | Regresión de identidad y backoffice | 0 fallos | Gradle y `test:front` | HECHO |
| H6.S1.M4 | Capturas en tres anchos y dos temas | miradas, sin versionar | Playwright | HECHO |
| H6.S1.M6 | Recuperación real con dos personas, desde la pantalla (agregada tras R4) | aprueba otra, se corta la sesión, 24 h sin firmar | guion local, salida en `evidencia/recorrido-real.txt` | HECHO |
| H6.S1.M7 | El aviso de seguridad llega al correo | correo recibido | guion local con `notificaciones` | A MEDIAS (2026-12-30): anda: el canal de correo se registra y el aviso obligatorio de seguridad llega a un doble local de Gmail. Falta: el correo recibido de verdad que pide el DoD, con la cuenta real de envío. [recorrido](../2026-12-25-e13-roles-segregacion/evidencia/h3-h4-correo-recorrido.txt) |
| H6.S1.M5 | Recorrido real con el servicio, la base, Kafka y el navegador (agregada en curso) | una persona invitada por la siembra entra con su autenticador | guion local, salida en `evidencia/recorrido-real.txt` | HECHO |

## Riesgos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| #970 cambia antes de entrar | conflicto | no se edita lo suyo; se fusiona `dev` al entrar |
| E1 y E7 editan identidad | conflicto en el contrato | cambios en bloques propios |
| Gmail no entrega | nadie entra | estado visible y la siembra reintenta solo lo que nunca salió |
