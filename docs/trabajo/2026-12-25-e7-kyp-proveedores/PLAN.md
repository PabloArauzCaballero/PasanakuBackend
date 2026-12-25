# Plan — E7 · KYP del proveedor: alta, paquetes, accesos y subusuarios

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: `2026-12-05-marketplace-socios` (Ola 2)
- Rama: `claude/e7-kyp-proveedores-20261225`
- «Proveedor» = el negocio que vende en el marketplace (`socio_comercial` en el código).
- Resultado observable: un operador da de alta un negocio con un solo asistente, otro lo aprueba, se le
  habilita un paquete, su administrador entra por invitación con segundo factor y crea subusuarios con
  permisos por acción y por sucursal, sin que un negocio vea ni toque lo de otro.
- Kill-test: con los servicios reales levantados, un correo **sin cuenta previa** termina con sesión en el
  portal de **su** negocio, y recibe 404 en cualquier otro.

## Diagnóstico: dónde se corta hoy

| # | Corte | Evidencia en el código | Efecto |
|---|---|---|---|
| C1 | El backoffice **no tiene alta**: la bandeja no ofrece «nuevo» y ningún cliente llama a `abrirExpedienteDeSocio` | `rutas/publicidad/socios/bandeja-de-socios.ts`, `dominio/expedientes.ts` | El flujo no puede ni empezar |
| C2 | La ficha **no permite designar representante** (solo muestra «el negocio tiene que designarlo»); la API pide un UUID | `ficha-de-socio.ts`, `EntradaRepresentanteLegal` | Nunca se cumple `REPRESENTANTE_LEGAL` |
| C3 | El **cribado falla siempre**: exige representante, pero publicidad no manda su nombre y cumplimiento responde 422 `AP-CU143-12`, que se traduce a 503 «no respondió» | `CribadoPorHttp.java`, `CU143CribarContraparte.java:89` | Ningún expediente se puede aprobar |
| C4 | Un NIT o domicilio mal cargado **no se corrige**: no hay edición | contrato `/socios/expedientes` | Expediente muerto |
| C5 | Las credenciales exigen **un producto ya cargado** (`AP-CU145-02`) antes del primer administrador | `UsuariosDelSocioRepositorio.versionInicialLista` | Contradice el orden pedido |
| C6 | Invitar un correo **sin cuenta** responde 501 → 503 | `InvitacionesDeSocio.CuentaNuevaPendiente` (L3-A7) | Un negocio nuevo no puede recibir acceso |
| C7 | El correo apunta a `/acceso/invitacion`, y el portal solo tiene `/invitacion`: la ruta desconocida redirige y **pierde el token** | `EmisorDeInvitaciones.enlace`, `apps/portal-socios/src/app/app.routes.ts` | Aun recibiendo el correo, no se puede entrar |
| C8 | A quien ya tiene segundo factor no se le manda nada, y la pantalla dice «Invitación enviada» | `Invitado(…, invitacionEnviada=false)` se descarta | La persona no se entera |
| C9 | No hay reenvío ni estado de la invitación | contrato 1.4.0 | Una invitación vencida no tiene salida |
| C10 | **Subir un documento responde 400** siempre: el filtro de idempotencia lee el cuerpo entero para su huella y Tomcat ya no encuentra las partes del multipart | `FiltroDeIdempotenciaPersistida.java`; `evidencia/01-reproduccion.txt` paso 2 | Tampoco suben imágenes de producto ni catálogos (afecta a E3) |
| C11 | **Designar representante responde 503** siempre: `consultarNivelKyc` exige el permiso `PARTICIPANTE`, que la cuenta de servicio no tiene | `UsuariosController.consultarNivelKyc`; paso 3; log «el rol BACKOFFICE no tiene PARTICIPANTE» | Igual que C2, aun por API |
| C12 | **Registrar la cuenta bancaria responde 503**: falta `SOCIOS_CUENTAS_PIMIENTA` en los compose | `HuellaDeCuenta.java`, `scripts/generar_compose.py`; paso 5 | Nunca se cumple `CUENTA_BANCARIA_VERIFICADA` |
| C13 | Con representante designado, **la ficha da 500**: las políticas de fila de la base ocultan al rol real del servicio el rastro de lectura y los vínculos | `sqlstate 42501`; las pruebas corrían como superusuario | Nadie del negocio vería el portal |
| C14 | (propio, encontrado por el recorrido) el cribado de un beneficiario mandaba su id como si fuera una cuenta | `fk_cribado_contraparte_usuario_id` | 503 al pedir el control en listas |

C10 a C14 solo se vieron recorriendo el flujo con los servicios reales levantados (`evidencia/01-reproduccion.txt`).

`PORTAL_SOCIO` solo en el rol `ANUNCIANTE` **no** corta el ingreso: identidad asigna ese rol al invitar
(`asegurarRol`). El corte real es C6/C7. Las suites pasaban porque publicidad prueba contra dobles que
aceptan lo que los servicios reales rechazan (C3, C6).

## Estándares consultados y cómo cambiaron el diseño

| Fuente | Qué dice | Qué cambió |
|---|---|---|
| D.S. 4904 (Bolivia), art. 17 — <https://bolivia.infoleyes.com/norma/8011/decreto-supremo-4904> (leído 2026-12-25) | Beneficiario final en cascada: a) participación ≥ **20 %**; b) control por otros medios; c) máximo cargo gerencial | `criterio` codificado y umbral 20 en configuración, no el 25 % que GAFI da de ejemplo |
| GAFI, R.10 y R.24 (el PDF oficial respondió 403; visto solo por fuentes secundarias, p. ej. <https://www.openownership.org/en/blog/fatf-recommendation-24-global-standards-on-beneficial-ownership-are-rising/>) | La información del beneficiario final se verifica | Los beneficiarios también se criban; sin eso no se aprueba |
| OWASP Authorization Cheat Sheet — <https://cheatsheetseries.owasp.org/cheatsheets/Authorization_Cheat_Sheet.html> | Denegar por omisión, validar en cada pedido, preferir atributos y relaciones a solo roles | Permiso por acción + sucursal leído de la base en **cada** pedido; el rol queda como plantilla |
| OWASP Multi-Tenant Cheat Sheet — <https://cheatsheetseries.owasp.org/cheatsheets/Multi_Tenant_Security_Cheat_Sheet.html> | El tenant del cliente no es confiable; se verifica la membresía y se falla cerrado | `socioId` de la URL siempre contra el vínculo activo; ajeno = 404 |
| NIST SP 800-162 — <https://nvlpubs.nist.gov/nistpubs/specialpublications/nist.sp.800-162.pdf> | Decidir por atributos de sujeto, objeto y operación | Un punto único de decisión: `AccesoDelSocio.exigir(permiso, sucursal)` |
| RFC 9110 §13.1.1 — <https://www.rfc-editor.org/rfc/rfc9110.txt> y RFC 6585 §3 | Escritura condicional contra el «lost update» | `version` obligatoria en cada edición; vieja → 409 `VERSION_DESACTUALIZADA`. 409 y no 412: es el código que el proyecto ya usa para conflicto de estado |

## Alcance
- IN: `rutas/publicidad/socios` y sus rutas; en publicidad: expedientes, usuarios del socio, paquetes y
  autorización; en identidad: usuarios de socio; en el portal: `rutas/usuarios` y `rutas/acceso`; contratos y SQL.
- OUT: productos, sucursales, compras, galería, guardados y el resto del portal (E3); `nucleo/menu.ts` (E5);
  `ElevacionASuperAdmin`, `EmitirAcceso`, `RenovarSesion`, `UsuarioRepositorio` (S2, #970); servidor de TEST.

### Ambigüedades y decisiones pendientes
| # | Pregunta | Supuesto tomado | Confirma |
|---|---|---|---|
| D1 | Contenido y **precio** de cada paquete | Se siembra **un** paquete `GENERAL` sin topes, igual a lo que hoy puede todo negocio. Los demás se crean desde el backoffice. No existe campo de precio | Usuario |
| D2 | «Que no se choquen» | Aislamiento entre negocios; versión en cada edición; autoría por persona; nadie comparte usuario; una persona en varios negocios | Usuario |
| D3 | Orden credenciales/catálogo: el pedido del 2026-12-05 exigía catálogo antes | Manda el pedido nuevo: alcanza con aprobado + paquete | Usuario |
| D4 | Datos para una cuenta nueva (L3-A7) | Los declara quien invita (teléfono y fecha de nacimiento), como GU-17 con los operadores; solo si el correo no tiene cuenta | Usuario / legal |
| D5 | Umbral 20 % y si alcanza el nivel de KYC exigido | Configuración | Cumplimiento |
| D10 | Nivel de identidad del representante: ¿alcanza BASICO o hay que construir cómo se obtiene INTERMEDIO? | **Decidido** (2026-12-25, trasladado por la orquestadora): BASICO, declarado en la configuración | Usuario |
| D11 | ¿Quien trabaja en algunas sucursales puede ver o mover el dinero del negocio? | **No** (decisión provisoria de la orquestadora, 2026-12-25; el usuario puede cambiarla) | Usuario |
| D6 | «Quien carga no aprueba» | No aprueba nadie que haya cargado **algo** del expediente, no solo quien lo abrió | Usuario |

## H1 — Reproducción real
**CA:** Dado el código sin cambios y los servicios reales, cuando se recorre el flujo, entonces cada corte queda con su respuesta literal.
**DoD:** `evidencia/01-reproduccion.txt`.
### H1.S1 — Recorrido contra servicios reales
**CA:** igual al hito. **DoD:** igual al hito.
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Recorrer el alta por HTTP contra el código original | C3, C5, C6 con su código literal | `evidencia/01-reproduccion.txt` | HECHO |

## H2 — Modelo, reglas y contratos
**CA:** Dada una base existente, cuando se aplica el esquema dos veces, entonces no cambia nada la segunda y nadie pierde acceso.
**DoD:** `aplicar.sql` ×2, semillas ×2, humo, `verificar_boveda.py`.
### H2.S1 — Esquema
**CA:** las tablas y reglas existen y rechazan lo inválido. **DoD:** generador sin diff y humo en verde.
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Tablas de beneficiarios, actuaciones, paquetes, permisos y sucursales por usuario; `version` | Existen con comentario | `generar_ddl.py` + `aplicar.sql` | HECHO |
| H2.S1.M2 | R-PUB-30..34: quien carga no aprueba, topes del paquete, un paquete vigente, permisos coherentes | La base rechaza sin pasar por Java | pruebas de integración | HECHO |
| H2.S1.M3 | Migrar vínculos y negocios actuales | Cada rol queda con sus permisos equivalentes; cada negocio activo con `GENERAL` | prueba de migración | HECHO |
| H2.S1.M4 | Contratos `publicidad` e `identidad` | Genera servidor y clientes | `compileJava` | HECHO |

## H3 — Servidor
**CA:** Dada la matriz negativa completa, cuando se ejecuta, entonces cada caso se rechaza con su código y no cambia nada.
**DoD:** pruebas de publicidad e identidad en verde.
### H3.S1 — Expediente
**CA:** un expediente se completa, corrige, criba y resuelve. **DoD:** `*CU143*`.
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Editar datos con versión | Cambiar NIT o razón social invalida el cribado; versión vieja 409 | `*CU143*` | HECHO |
| H3.S1.M2 | Representante por correo, con su nombre al cribado (C2, C3) | cumplimiento real responde 201 | recorrido real | HECHO |
| H3.S1.M3 | Beneficiarios finales y su cribado | La cascada del art. 17 se valida | `*CU143*` | HECHO |
| H3.S1.M4 | Quien cargó no aprueba (D6) | 403 `AP-CU143-06` | `*CU143*` | HECHO |
### H3.S2 — Paquetes
**CA:** el tope se cumple aunque dos personas carguen a la vez. **DoD:** `*Paquetes*`.
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H3.S2.M1 | Catálogo de paquetes con versión | Crear, editar y retirar | `*Paquetes*` | HECHO |
| H3.S2.M2 | Asignación con historia | Uno vigente por negocio, solo si está aprobado | `*Paquetes*` | HECHO |
| H3.S2.M3 | Interfaz para E3 | `LimitesDelPaquete` y `AccesoDelSocio.exigir` publicados | mensaje a la orquestadora | HECHO |
### H3.S3 — Accesos y subusuarios
**CA:** nadie otorga lo que no tiene. **DoD:** `*CU145*` en los dos servicios.
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H3.S3.M1 | Identidad: cuenta nueva, búsqueda, estado, reenvío, enlace correcto (C6–C9) | Un correo sin cuenta recibe un enlace que abre | `*CU145*` identidad | HECHO |
| H3.S3.M2 | Permisos por acción y sucursal, plantillas y a medida | Sin permiso 403, ajeno 404 | `*CU145*` publicidad | HECHO |
| H3.S3.M3 | Anti-escalada, último administrador **con acceso activo**, versión | 403 / 409 | `*CU145*` publicidad | HECHO |

### H3.S4 — Lo que cortaba fuera de los socios
**CA:** documento, representante y cuenta responden 2xx con los servicios reales. **DoD:** recorrido real.
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H3.S4.M1 | C10: multipart con `Idempotency-Key` (archivo de plataforma, cambio mínimo, avisado a la orquestadora) | 201, y el reintento con otro boundary repite la respuesta | prueba con Tomcat real | HECHO |
| H3.S4.M2 | C12: la pimienta de cuentas en los compose | 200 al registrar la cuenta | recorrido real | HECHO |

## H4 — Pantallas
**CA:** Dado el asistente, cuando se sale y se vuelve, entonces retoma en el primer paso pendiente.
**DoD:** specs, lint, typecheck y capturas miradas en 3 anchos × 2 temas.
### H4.S1 — Backoffice y portal
**CA:** cuatro estados resueltos en cada vista. **DoD:** igual al hito.
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Asistente único con pasos y estado | Se recorre entero con teclado | `e2e/socios/alta-con-teclado.e2e.ts` | HECHO |
| H4.S1.M2 | Paquetes en el backoffice | Crear, editar y asignar | specs backoffice | HECHO |
| H4.S1.M3 | Portal: usuarios y permisos | Invitar, editar, reenviar, revocar, conflicto de versión | specs portal | HECHO |
| H4.S1.M4 | Capturas miradas y corregidas | Sin P0/P1 propios | artifact | HECHO |

## H5 — Verificación y entrega
**CA:** Dados los servicios reales, cuando se corre el recorrido completo, entonces termina con un subusuario operando.
**DoD:** `evidencia/`, `REPORTE.md`, PR a `dev`.
### H5.S1 — Recorrido y gates
**CA:** igual al hito. **DoD:** igual al hito.
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H5.S1.M1 | Recorrido real con matriz negativa | Los siete casos del encargo | `evidencia/` | HECHO |
| H5.S1.M2 | Gates del CI en local | Verde o declarado | `evidencia/` | HECHO |
| H5.S1.M3 | Reporte y PR | PR abierto, sin fusionar | URL | A MEDIAS |

### H5.S2 — Integración con E3 (agregada: sus sucursales reales en lugar del doble)
**CA:** cada operación del negocio exige su permiso, su sucursal y el cupo del paquete. **DoD:** suites de publicidad y portal.
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H5.S2.M1 | Productos, fotos, importación, ventas, entregas y sucursales por permiso y sucursal | Sin permiso 403, sucursal ajena 404 | `:servicios:publicidad:integrationTest` | HECHO |
| H5.S2.M2 | Tope de sucursales y sucursal del mismo negocio en la base (R-PUB-32, R-PUB-33) | La base rechaza sin pasar por Java | `*CU168*`, `*CU145*` | HECHO |
| H5.S2.M3 | El menú y los botones del portal por permiso | A medida ve solo lo suyo | specs del portal | HECHO |
| H5.S2.M4 | Chat según permiso y paquete | El aviso a conversaciones no habilita de más | `*CU145DifundirMiembros*` | HECHO |

### H5.S3 — Revisión de R4 y unión con #977 (agregada)
**CA:** cada falla ejecutada por la revisora deja de ocurrir y tiene su prueba. **DoD:** suites y recorrido real en verde.
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H5.S3.M1 | Dos invitaciones a la vez a la misma persona | Una entra entera, la otra 409 | `CU145InvitacionesSimultaneasTest` | HECHO |
| H5.S3.M2 | Decidir y designar sobre lo que se miró | Documento reemplazado → 409 | `CU143CargarExpedienteTest` y recorrido 6 | HECHO |
| H5.S3.M3 | Permiso en CU-141 y CU-142 | Sin permiso 403 | `CU141CU142ActorAjenoTest` | HECHO |
| H5.S3.M4 | Cambiar la cuenta bancaria, aparte de retirar | Quien solo retira no la cambia | `CU145InvitacionesSimultaneasTest` | HECHO |
| H5.S3.M5 | CU-165 → CU-175 | Sin número repetido | `verificar_boveda.py` | HECHO |
| H5.S3.M6 | Unión sobre `3b9c6bf41` | El esquema aplica sobre vacía, `dev` y #977 | `migra` ×3 | HECHO |
| H5.S3.M7 | Que el alta termine con una persona verificada de verdad | El representante cumple el nivel | recorrido 0 a 3 | HECHO |
| H5.S3.M8 | Pruebas con rol real según `verificar_rol_real.py` de T1 | El verificador pasa | sobre la unión con #977 (`d6e7bb5c2`): salida 0 | HECHO |

### H5.S4 — Listas simuladas en TEST y pantallas contra servicios reales (agregada)
**CA:** un alta termina en TEST con datos inventados, avisando siempre que el control no fue real. **DoD:** suites, recorrido y pantallas reales.
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H5.S4.M1 | Prenderlas solo por variable; en producción no arranca | Sin variable, 503 | `DobleDeListasSoloFueraDeProduccionTest` | HECHO |
| H5.S4.M2 | Cada resultado guarda que fue simulado; en producción no alcanza para aprobar | La marca no se puede cambiar | `CU143CribadoDeContraparteTest`, `CU143ListasSimuladasTest` | HECHO |
| H5.S4.M3 | Cartel en el control y en la decisión | Se ve también ya aprobado | `aviso-de-listas-simuladas.spec.ts`, capturas | HECHO |
| H5.S4.M4 | Sin coincidencia, con coincidencia y fuente caída, con datos inventados | Los tres responden distinto | recorrido, pasos 5 y 14 | HECHO |
| H5.S4.M5 | Las pantallas contra los servicios reales | Alta, aprobación, invitación y subusuario sin simulado | `recorrido/pantallas-reales.cjs` | HECHO |
| H5.S4.M6 | El aviso al chat por Kafka real | Permiso, paquete y revocación llegan al chat | recorrido, paso 15 | HECHO |
| H5.S4.M7 | Observaciones menores de R4 | Decidir sin versión → 400; mensaje de teléfono neutro; una sola espera de animaciones | `ExpedienteDeSocioWebTest`, specs | HECHO |
| H5.S4.M8 | Propuesta de paquetes para que elija el usuario | Contenido y topes, sin precios | `PROPUESTA-PAQUETES.md` | HECHO |

### H5.S5 — Unión con #977 y #993, y dinero por sucursal (agregada)
**CA:** las dos ramas conviven sin perder comportamiento y nadie limitado a una sucursal toca el dinero del negocio. **DoD:** suites, recorrido y pantallas sobre la unión.
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H5.S5.M1 | Unir `d6e7bb5c2` y `c5aa4103e` | Compila, suites en verde | publicidad, identidad, cumplimiento, conversaciones | HECHO |
| H5.S5.M2 | Saldo, retiro y cuenta bancaria solo con todas las sucursales (D11) | 422 al darlo; al usarlo no vale aunque la fila exista | `CU145PermisosDelUsuarioTest`, recorrido 12 y 15 | HECHO |
| H5.S5.M3 | El portal no ofrece dinero a quien trabaja en algunas sucursales | Se desmarca y se explica | `editor-de-acceso.spec.ts` | HECHO |
| H5.S5.M4 | Sesión cortada: va al ingreso y dice qué pasó | No dice «no representás a ningún negocio» | specs y pantallas reales, paso 11 | HECHO |

### H5.S6 — Coincidencias, personas sin rol y aviso de persona expuesta (agregada, pedida por la orquestadora)
**CA:** ninguna coincidencia, persona sin rol ni negocio sin administrador queda sin alguien que lo vea y pueda resolverlo. **DoD:** suites, recorrido y pantallas reales.
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H5.S6.M1 | El oficial descarta, confirma o pide datos, con motivo y evidencia | Quien cargó no decide; quien carga no ve el motivo | `CU143DecidirCoincidenciaTest`, recorrido 14 | HECHO |
| H5.S6.M2 | Pantalla del oficial | Tres anchos, dos temas, teclado | `e2e/coincidencias.e2e.ts`, pantallas reales | HECHO |
| H5.S6.M3 | Abrir los documentos de un alta | El oficial y el operador los descargan | `seccion-de-documentos.spec.ts`, pantallas reales | HECHO |
| H5.S6.M4 | Un vínculo sin rol no pasa; el operador le da uno en un paso | Reglas de invitar, versión y bitácora | `CU145AsignarRolTest`, recorrido 16 | HECHO |
| H5.S6.M5 | Negocio sin administrador visible en la bandeja | Aunque no esté en lo cargado | `bandeja-de-socios.spec.ts`, recorrido 16 | HECHO |
| H5.S6.M6 | Cumplimiento escucha `kyc.verificacion_requiere_cumplimiento` | Una alerta por persona, aunque el aviso se repita | `CU03AvisoDePepTest`, recorrido 17 | HECHO |
| H5.S6.M7 | Un resultado dudoso con indicio también avisa, «sin confirmar» (commit aparte) | No bloquea a nadie | `CUVerificacionAutomaticaTest`, `CU03AvisoDePepTest` | HECHO |

M7 de H5.S3 se destrabó con la decisión D10: BASICO, el nivel que kyc otorga.

### H5.S7 — Freno por coincidencia y quién es parte del negocio (agregada: dos P1 de R5, regla fijada por la orquestadora)
**CA:** Dado un negocio con una coincidencia confirmada, cuando cambian al dueño, al representante o los datos, entonces sigue frenado hasta que Cumplimiento lo libera. **DoD:** suites y recorrido, paso 18. **Estado:** HECHO
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H5.S7.M1 | Cada control en listas queda guardado; el nuevo se suma | Cambiar de dueño o representante no borra ninguno (R-PUB-35) | `CU143FrenoPorCoincidenciaTest` | HECHO |
| H5.S7.M2 | Solo Cumplimiento libera, con motivo, evidencia y rastro | Sigue confirmada; una vez | `CU143DecidirCoincidenciaTest` | HECHO |
| H5.S7.M3 | Dueño, representante o usuario del negocio no resuelve nada de él | Servidor y base, una prueba por condición | `CU143FrenoPorCoincidenciaTest` | HECHO |
| H5.S7.M4 | Quien resolvió o liberó una coincidencia no aprueba | 403 y R-PUB-35 | `CU143FrenoPorCoincidenciaTest` | HECHO |
| H5.S7.M5 | Designar por identificador no acepta personal interno | 404, como por correo | `CU143FrenoPorCoincidenciaTest` | HECHO |
| H5.S7.M6 | Un pedido de datos repetido sale una vez | La clave se guarda en cumplimiento | `IdempotenciaPersistidaTest` | HECHO |
| H5.S7.M7 | El oficial ve los frenados y los libera; quien aprueba ve la coincidencia | Tres anchos, dos temas | specs y `e2e/coincidencias.e2e.ts` | HECHO |
| H5.S7.M8 | Todo eso contra los servicios reales | Confirmar, cambiar de dueño, intentar aprobar, liberar | recorrido, paso 18 | HECHO |

### H5.S8 — Homónimos y freno para la plata (agregada: dos P2 de R5 y pedido de E1)
**CA:** Dado alguien del equipo que se llama como la dueña de un negocio, cuando consulta antes que ella, entonces cada una
tiene su propio caso, no decide hasta que otra persona lo resuelva con el documento, y nadie queda trabado sin salida.
**DoD:** pruebas dirigidas y regresión de publicidad en verde · pantalla en tres anchos y dos temas mirada.

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H5.S8.M1 | Un caso por persona y dueño, con el documento como identidad; se quita la atadura por nombre | El homónimo que consulta primero no ocupa el lugar de la dueña | `CU143PosibleVinculoTest` | HECHO |
| H5.S8.M2 | Comparación sin tildes, orden ni partículas, y con errores de tipeo | Igual frena hasta resolver; parecido solo abre el caso | `NombreDePersonaTest` | HECHO |
| H5.S8.M3 | Lo resuelve otra persona, una vez, también en la base; el supervisor puede si no queda oficial libre | 403, 409 y R-PUB-35 | `CU143PosibleVinculoTest`, `CoincidenciasDeSocioWebTest` | HECHO |
| H5.S8.M4 | Pantalla «Equipo y dueños de negocios», con aviso a quien es del caso | Tres anchos, dos temas | `bandeja-de-vinculos.spec.ts`, `e2e/vinculos.e2e.ts` | HECHO |
| H5.S8.M5 | El freno llega a quien mueve plata: dos eventos y `frenado` en la consulta de permisos | Frenar y liberar avisan una vez, con versión creciente | `CU143FrenoParaElDineroTest` y pactos | HECHO |
| H5.S8.M6 | El operador ve que el poder y los documentos sueltos están presentados, y no los abre; los abre Cumplimiento con motivo (condición 116) | 403 `AP-CU143-18` y rastro con el motivo | `CU143DocumentosDelExpedienteTest`, `DocumentoDeSocioWebTest`, `seccion-de-documentos.spec.ts` | HECHO |
| H5.S8.M7 | En tableta, la columna de acciones de «Usuarios» del portal no tapa el estado de acceso (lo encontró E9) | El chip termina antes de donde empiezan las acciones, a 768 px | `apps/portal-socios/e2e/usuarios.e2e.ts` | HECHO |
| H5.S8.M8 | El aviso de Cumplimiento que llega antes de anotar el control no se pierde (condición 168, parte B; la encontró T1) | Se reintenta con tope; si nunca aparece, cola de fallos; uno viejo se atiende sin efecto | `CU143AvisoAntesDelControlTest` | HECHO |
| H5.S8.M9 | Una confirmada sin control anotado frena en el acto con una marca «por aclarar», sin fabricar un control (decisión de la orquestadora sobre la condición 168, parte B) | Queda frenado y visible para Cumplimiento; se levanta sola solo con un resultado negativo pedido después, o a mano por otra persona | `CU143CoincidenciaPorAclararTest`, `e2e/coincidencias.e2e.ts` | HECHO |
| H5.S8.M10 | Un aviso a Cumplimiento, por las alarmas comunes de E6, cuando un negocio queda «por aclarar» (pedido de la orquestadora) | Suena con un caso y se apaga al resolverlo; no dice qué negocio ni por qué | `despliegue/ensayos/alarmas/ensayo_alarmas.sh`, `AlarmasContratoTest` | HECHO |
| H5.S8.M11 | «Por aclarar» con cumplimiento y publicidad reales, y con publicidad caída en el medio (pedido de la orquestadora) | Frena, solo la libera otra persona, y ningún aviso se pierde ni se repite | `recorrido/recorrido_por_aclarar.py` → 0 fallas | HECHO |
| H5.S8.M12 | El freno se confirma con cumplimiento antes de cada salida de plata de un negocio (condición 196) | «Libre» se contesta solo si cumplimiento lo dice en el momento; si no, 503 y el retiro espera | `CU143FrenoParaElDineroTest`, `FrenoEnCumplimientoPorHttpTest`, `CU143DecidirCoincidenciaTest`, `CribadosDecisionWebTest` y ensayo real | HECHO |
| H5.S8.M13 | Cumplimiento ve en el caso qué retiros salieron después de la hora de confirmación (pedido de la orquestadora) | Con un retiro que se cruzó, figura con su hora; sin ninguno, lo dice | specs, prueba contra el contrato de E1 y capturas | TODO |
| H5.S8.M14 | Cumplimiento libera una sola devolución de un negocio frenado, por otra persona que la que confirmó (provisorio, lo confirma Cumplimiento) | Sale esa devolución y el negocio sigue frenado | pruebas de cumplimiento y recorrido con lo de E5 | TODO |
| H5.S8.M15 | Si el aviso de freno se pierde, queda a la vista (P3 de R4) | Se cuenta y se registra cada vez que cumplimiento dice frenado y acá figura libre | `CU143FrenoParaElDineroTest` | HECHO |

## Riesgos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| E3 cambia productos y portal en paralelo | Conflictos | La base exige los topes; la interfaz se publica pronto |
| La rama de E3 (#977) se incluye en esta | El PR trae sus cambios hasta que se fusione el suyo | Fusionar #977 primero |

## Para la unión con #977 y con los permisos de E13 (acordado, sin hacer)
- `pedirDatosDeCribado` pasa a `CRIBADO_RESOLVER` y va en `rutas-convertidas.txt`, con los cargos que ganan acceso marcados con `*`.
- `liberarCribado` sigue con el cargo `OFICIAL_CUMPLIMIENTO` hasta que Cumplimiento diga quién libera, y va en `rutas-por-rol.txt`.
- Corregir 8 fallas de `cumplimiento:webTest`: `CribadosDecisionWebTest` (2) y `PermisosDeCumplimientoWebTest` (6, falta el doble de `CU143DecidirCoincidencia`).
- Publicidad 7.0.0 provisoria. Traer de la condición 116 el arreglo del 500 al abrir un documento, y renumerar `AP-CU143-16` a `-18`.
- **Interruptor de reemplazo y disolución (condición 185):** al unir, tomar la versión de E12 (`claude/e12-autenticador-20261225-h24`). El constructor
  recibe texto (`"true"` enciende, todo lo demás apaga): cambiar `(true)` por `("true")` en `BaseDeGarantia`, `CU66DebidoProcesoTest` y
  `CU67ApagadaYVistaPreviaTest`. `CU66ProponerReemplazo` tiene que llamar a `exigirReemplazo()`. E12 suma AP-CU66-12, AP-CU67-09 y el estado
  `CANCELADA`; conservar mis AP-CU66-07, -08, -10, -11 y AP-CU67-08.
- **ALR-50:** conservar `reglas.yml` y `AlarmasContratoTest` de E6 y sumar la regla, su tipo, la prueba de reserva y la guía. E6 borra `apagada`
  cuando tenga el aviso reservado, y prueba la entrega en la campana.
