# E13 — Inventario de accesos, roles raíz y matriz de incompatibilidades

- Fecha: 2026-12-25 · Leído en `dev` `d3d7f9ca5` y en #993 (sin fusionar) · Peldaño: `DISCOVERED`: se leyó código y catálogo, no se ejecutó nada
- Evidencia: [`roles-y-permisos.txt`](evidencia/roles-y-permisos.txt) · [`conflictos-y-puertas.txt`](evidencia/conflictos-y-puertas.txt)

## 1. Lo que ya existe y se reusa

| Pieza | Dónde |
|---|---|
| 51 roles, 84 permisos, 278 concesiones; 35 roles son de personal interno | `infra/seeders/minimos/10-roles-y-permisos.json` |
| Pares incompatibles como dato, 6 filas | `identidad.par_incompatible`, `SegregacionDeFunciones` |
| Asignar y revocar rol con segundo factor, motivo y vencimiento; nadie se asigna a sí mismo | `GobiernoDeAccesos`, `ck_asignacion_no_autoasignada` |
| Dos personas para crear o cambiar un rol de riesgo alto | `CU135GobernarRoles`, `solicitud_cambio_rol` |
| Nunca queda la plataforma sin administrador de accesos | `ContinuidadDeAdministracion` |
| Baja, suspensión y vencimiento cierran las sesiones; el corte se publica a los servicios | `RetiroDeAccesos`, `CU08VencerAccesos`, `VigiaDeRevocaciones` |
| Informe de accesos vivos, por vencer y sin autenticador | `CU08InformeDeAccesos` |
| Directorio de participantes con justificación, contacto enmascarado y rastro; revelar un dato pide segundo factor | `CU134ConsultarParticipante` |
| Invitación por correo, autenticador, códigos de respaldo y siembra de una persona por rol | #993, `IDENTIDAD_SIEMBRA_OPERADORES` |

## 2. Lo que está mal o falta

| ID | Hallazgo | Prio |
|---|---|---|
| B-1 | **Los pares no ven todas las puertas.** Identidad agrega el código del rol a los permisos (`EmitirAcceso.java:93`) y hay rutas que piden el rol, no un permiso: 41 piden `ADMIN_PLATAFORMA`. Los pares solo comparan permisos | P0 |
| B-2 | **Quien concilia también acredita.** `conciliarCustodia` y `acreditarRecarga` piden las dos el rol `TESORERIA` | P0 |
| B-3 | **La base no garantiza los pares.** Hoy los controla solo el servicio. El control nuevo (R-SEG-21) los garantiza en la base, por todos los caminos y también con cambios simultáneos | P0 |
| B-4 | **`SUPER_ADMIN` y `ADMIN_PLATAFORMA` juntan lo incompatible:** administran accesos, restablecen credenciales, proponen y publican tarifas y tienen permisos de fondos. Ningún par lo prohíbe | P0 |
| B-5 | **El correo y el teléfono del personal viajan completos** en el listado y la ficha (`UsuarioInternoMapeador`) | P0 |
| B-6 | **La búsqueda de personas necesita más control.** El control nuevo: rastro de toda búsqueda sin guardar el dato buscado, tope por persona y coincidencia exacta en los datos de contacto | P0 |
| B-7 | **Los avisos de seguridad no salen por correo.** Nadie registra el correo como canal verificado y `notificaciones` los suprime (lo halló E12). Hoy además solo se avisa al afectado y a `OFICIAL_CUMPLIMIENTO`; Sistemas no figura | P0 |
| B-8 | En compras y presupuesto, la misma persona puede crear y aprobar: el servicio no lo compara y las tablas no guardan quién creó. Es de E14 | P1 |
| B-9 | 21 de los 84 permisos no los menciona el código de ningún servicio (entre ellos `TESORERIA_OPERAR`, `PAGO_REEMBOLSAR`, `FONDO_ADMINISTRAR`). Prohibir juntarlos no protege nada hasta que una ruta los pida | P1 |
| B-10 | `SUPER_ADMIN` no llega a unas 35 de las 107 lecturas del personal interno (conteo aproximado). Las pantallas de Contabilidad, Cumplimiento y Publicidad le quedan cerradas | P1 |
| B-11 | Revelar un dato no vence ni avisa a nadie | P1 |
| B-12 | Al revocar un rol se puede pedir que la sesión siga abierta (`cerrarSesiones=false`) | P1 |
| B-13 | No hay listado de accesos sin uso ni revisión periódica con constancia | P1 |
| B-14 | Siete roles duplican los permisos de otro, pero no abren las rutas que piden el código del original. `COMPLIANCE_ANALYST` parece igual a `ANALISTA_CUMPLIMIENTO` y no lo es | P1 |

## 3. Roles raíz

Se usan los códigos que ya existen. No se crea ningún rol. «Datos» dice cómo ve los de otras personas.

| Área | Rol raíz | Para qué | Datos | No puede |
|---|---|---|---|---|
| Administración general | `SUPER_ADMIN` | Ver todas las pantallas y administrar accesos | Enmascarados | Mover dinero, publicar tarifas, revelar datos, restablecer credenciales |
| Dirección | `EXECUTIVE_READONLY` | Tableros | Solo totales | Ejecutar cualquier acto |
| Sistemas | `SYSTEMS_ADMIN` | Servicios, incidentes, automatizaciones | Enmascarados | Mover dinero, administrar accesos, revelar datos |
| Seguridad de la información | `RESPONSABLE_SEGURIDAD` | Restablecer accesos, aprobar excepciones | Enmascarados | Asignar roles, mover dinero |
| Administración de accesos y RR. HH. | `INTERNAL_IDENTITY_ADMIN` | Altas, bajas y roles | Enmascarados | Mover dinero, restablecer credenciales, aprobar sus excepciones |
| Riesgos | `RESPONSABLE_RIESGOS` | Autorizar entregas y reversos | Enmascarados | Ejecutar lo que autoriza |
| Cumplimiento | `OFICIAL_CUMPLIMIENTO` | Casos, reportes, bloqueos por autoridad | Revela con motivo | Mover dinero, levantar el bloqueo que registró |
| Tesorería | `TESORERIA` | Ejecutar entregas, pagos y recargas | Enmascarados | Autorizar, conciliar, cerrar períodos |
| Contabilidad | `CONTABILIDAD` | Facturas, conciliación y cierres | Enmascarados | Pagar o ejecutar entregas |
| Operaciones | `OPERATIONS_MANAGER` | Grupos, organizadores y admisiones | Enmascarados | Mover dinero |
| Soporte | `SOPORTE` | Reclamos y tickets | Enmascarados | Revelar datos, mover dinero |
| Marketing | `OPERADOR_PUBLICIDAD` | Anunciantes y campañas | Datos del negocio | Aprobar o moderar sus campañas |
| Comercial | `COMERCIAL` | Alianzas y propuesta de tarifas | Solo totales | Publicar la tarifa que propuso |
| Auditoría interna | `AUDITOR_INTERNO` | Leer todo y su rastro | Enmascarados | Ejecutar cualquier acto, tener otro rol |

Los demás roles internos quedan como especialidades de su área (analistas, supervisor de cumplimiento, aprobador y moderador de
publicidad, cobranza). Los duplicados, salvo `FINANCE_MANAGER` (D-8), dejan de ofrecerse para asignaciones nuevas; las vigentes siguen valiendo.

**Cargo `DIRECCION`** (2026-12-27, decisión del dueño; el único rol nuevo): aprueba las metas de los tableros. No es raíz (el
comodín de la siembra no lo invita), nace sin nadie asignado y se da con aprobación de otra persona.

| Permiso de `DIRECCION` | Riesgo |
|---|---|
| `TABLERO_VER`, `TABLERO_FINANCIERO_VER`, `TABLERO_COMERCIAL_VER`, `TABLERO_SISTEMAS_VER` | Bajo |
| `TABLERO_META_APROBAR` (solo lo tiene `DIRECCION`) | Alto |
| `CONTABILIDAD_ERP_APROBAR_COMPRA_GRANDE` | Alto. Solo `DIRECCION`; incompatible con `CONTABILIDAD_ERP_COMPRAS`, `_CUENTAS_POR_PAGAR` y `_PAGAR` |

No mueve dinero, no administra personas y no tiene `AUDITORIA_LEER`. «Nadie aprueba su propia meta» es una regla por objeto y
vive en tableros, no en los pares incompatibles.

## 4. Matriz de incompatibilidades

Se conservan los 6 pares actuales. Los grupos se expanden a pares de permisos:

- **Accesos:** `ACCESOS_ADMINISTRAR`, `USUARIOS_INTERNOS_GESTIONAR`, `ROLES_INTERNOS_GESTIONAR`
- **Credenciales:** `SEGURIDAD_ACCESO_RESTABLECER`, `SEGURIDAD_FACTOR_REINSCRIBIR`
- **Dinero:** `ENTREGA_AUTORIZAR`, `ENTREGA_EJECUTAR`, `REVERSO_AUTORIZAR`, `PAGO_REEMBOLSAR`, `CONTABILIDAD_ERP_PAGAR`, `TESORERIA_OPERAR`, `FONDO_ADMINISTRAR`, `INVERSION_OPERAR`
- **Técnicos:** `AUTOMATIZACION_ADMINISTRAR`, `CATALOGO_EDITAR`, `CATALOGO_DATOS_EDITAR`, `CADENA_SELLAR`

| Nº | No se juntan | Por qué | ¿Excepción temporal? | Qué rol choca hoy |
|---|---|---|---|---|
| 1 | Accesos × Dinero | Quien reparte permisos podría darse el camino al dinero | Nunca | `SUPER_ADMIN`, `ADMIN_PLATAFORMA` |
| 2 | Credenciales × Dinero | Podría entrar como otra persona y pagar | Nunca | Los mismos dos |
| 3 | Accesos × Credenciales | Crea la cuenta y además se apropia de ella | Sí | Los mismos dos |
| 4 | Técnicos × Dinero | Quien opera los sistemas no opera el negocio | Nunca | Los mismos dos |
| 5 | `TARIFARIO_ADMINISTRAR` × `TARIFARIO_PUBLICAR` | Quien propone no publica | Sí | Los mismos dos |
| 6 | Conciliar × ejecutar entregas, pagar, reembolsar o acreditar recargas | Quien concilia no paga | Nunca | `TESORERIA`: hay que separar la conciliación |
| 7 | `CONTABILIDAD_ERP_CERRAR` × `ENTREGA_EJECUTAR` y `CONTABILIDAD_ERP_PAGAR` | Quien paga no cierra los libros | Sí | Ninguno |
| 8 | `REVERSO_AUTORIZAR` × `ENTREGA_EJECUTAR` | Quien ejecuta no autoriza deshacerlo | Sí | Ninguno |
| 9 | Proponer × decidir × resolver la apelación de una medida | Tres personas en el debido proceso | Nunca | Ninguno |
| 10 | `DATOS_SENSIBLES_LEER` × Accesos y Técnicos | Quien administra no ve datos completos | Sí | Ninguno |
| 11 | `AUDITOR_INTERNO` × cualquier otro rol interno | Quien audita no opera | Nunca | Se controla por rol |

Los cuatro ojos por acto (otra persona aprueba esta operación puntual) siguen aparte y no se reemplazan.

## 5. Decisiones técnicas tomadas

1. **B-1:** las rutas internas pasan a pedir un permiso. Donde hoy piden un rol se agrega el permiso, conviven los dos y después se
   saca el rol. Una prueba de barrido rechaza rutas nuevas que pidan un código de rol interno. Cada cambio en un servicio ajeno se
   pide a su dueña. Mientras tanto, los pares se evalúan sobre permisos **y** roles.
2. **B-2:** permisos nuevos `CUSTODIA_CONCILIAR`, para Contabilidad, y `RECARGA_ACREDITAR`, para Tesorería.
3. **B-3:** disparador en la base sobre `asignacion_rol` y `rol_permiso`, con candado por persona para el caso simultáneo. Antes de
   activarlo, una consulta de solo lectura lista a quienes ya están en conflicto. No se revoca nada en silencio.
4. **Excepción:** tabla propia con pedido, motivo, quién aprueba y vencimiento obligatorio. La aprueba alguien que no la pidió ni la
   recibe. La excepción **es** la asignación del segundo rol, con su vencimiento: al vencer cae ese rol y queda el de siempre. Las
   reglas marcadas «Nunca» las rechaza la base aunque exista una excepción aprobada.
5. **B-10:** un permiso de solo lectura, `LECTURA_GENERAL`, como alternativa en las lecturas del personal interno. No abre ninguna
   escritura. Una lectura solo lo acepta si su respuesta ya sale enmascarada.
6. **B-5, B-6:** enmascarado en el servidor. Por contacto se busca solo por valor exacto, con límite por persona, rastro también sin
   resultados y la misma respuesta enmascarada.
7. **B-7:** se registra como verificado el correo de quien aceptó la invitación, porque ese acto prueba que controla la casilla. Hay
   que acordarlo con E12. El aviso lleva qué pasó, cuándo y un enlace al backoffice; ningún nombre ni dato.
8. **B-12:** revocar cierra siempre la sesión. Todos los servicios usan `comun-web`, que lee la lista de sesiones cerradas y rechaza si
   no la tiene (`ValidadorDeRevocacion`). Identidad la publica cada 0,25 s; falta medir el corte real en cada servicio.
9. **Vencimiento:** los permisos viajan en el token. Un token nunca dura más que el rol o la excepción que lo habilita, así que al vencer
   deja de valer sin esperar a la tarea programada.
10. **Quién asigna qué:** nadie se asigna a sí mismo ni aprueba su excepción. Exigir «no otorgar lo que no tenés» no sirve acá: quien
    administra accesos no debe tener permisos de dinero para poder darlos. Lo reemplazan dos personas para dar cualquier rol con un
    permiso `ALTO` o `CRITICO`, el mismo umbral que CU-135. Quien aprueba no pidió ni recibe.
11. **Caminos indirectos:** el disparador calcula la unión de todos los roles vigentes. Cambiar los permisos de un rol, reactivar una
    asignación o alargar su vigencia pasan por el mismo control. No hay roles heredados ni permisos sueltos.
12. **Lista cerrada de avisos:** dar o quitar un rol `ALTO` o `CRITICO`; excepción pedida, aprobada y vencida; alta, baja, suspensión y
    reactivación de un operador; cambio de permisos de un rol; restablecer una clave o un autenticador; revelar un dato; cambio del
    correo de un superusuario, que se avisa también al correo anterior. El asunto tampoco lleva datos.
13. **Nombre completo:** la ficha del participante lo devuelve entero. En la parte B sale abreviado, como en el listado.
14. **Auditoría:** la fila 11 rige también para `AUDITOR_READONLY`, y las asignaciones vigentes de los duplicados entran en el control.
15. **Aviso sin destinatarios:** si no queda ningún superusuario activo con correo, el hecho ocurre igual, queda registrado y se
    enciende la alarma. No se bloquea una baja urgente porque falle un correo.

### Permisos para el ERP (pedido de E14)

| Función | Permiso | Estado |
|---|---|---|
| Pedir una compra | `CONTABILIDAD_ERP_COMPRAS` | Existe; deja de aprobar |
| Aprobar la orden | `CONTABILIDAD_ERP_COMPRAS_APROBAR` | Nuevo |
| Cargar una factura | `CONTABILIDAD_ERP_CUENTAS_POR_PAGAR` | Existe; deja de aprobar |
| Aprobar la factura | `CONTABILIDAD_ERP_FACTURAS_APROBAR` | Nuevo; hereda el par con `CONTABILIDAD_ERP_PAGAR` |
| Pagar | `CONTABILIDAD_ERP_PAGAR` | Existe |
| Armar el presupuesto | `CONTABILIDAD_ERP_PRESUPUESTO` | Existe; deja de aprobar |
| Aprobar el presupuesto | `CONTABILIDAD_ERP_PRESUPUESTO_APROBAR` | Nuevo |
| Cobrar | `CONTABILIDAD_ERP_COBRAR` | Existe |
| Nota de crédito | `CONTABILIDAD_ERP_NOTA_CREDITO` | Nuevo |
| Dar por perdida una deuda | `CONTABILIDAD_ERP_INCOBRABLE` | Nuevo |
| Cargar el extracto y conciliar | `CONTABILIDAD_ERP_CONCILIAR` | Nuevo; incompatible con pagar |

Cada función de una misma línea (pedir, aprobar, pagar; armar, aprobar; cobrar, nota de crédito, incobrable) es incompatible con las otras.

## 6. Dudas para el usuario

| Nº | Pregunta | Recomendación |
|---|---|---|
| D-1 | ¿El administrador general puede ejecutar algo o solo mirar? | Que vea todo y administre accesos, sin mover dinero, publicar tarifas, revelar datos ni restablecer credenciales. «Todos los permisos» en una sola persona anula la segregación que se pidió |
| D-2 | ¿Quién propone y quién publica una tarifa? Hoy Comercial propone y solo publican los dos superadministradores | Jefatura financiera propone y Contabilidad publica; Comercial solo consulta. Quien tiene meta de venta no debería mover el precio (observación de E14; corrige la primera versión, que dejaba proponer a Comercial) |
| D-3 | ¿Quién puede ver un dato completo y por cuánto tiempo? Hoy pueden siete roles | Cumplimiento, Riesgos (fraude) y Punto de Reclamo; un dato por vez, 15 minutos, con aviso a Seguridad |
| D-4 | ¿Cuánto dura como máximo una excepción y quién la aprueba? | 24 horas; la aprueba Seguridad de la información |
| D-5 | ¿A qué roles les llegan sí o sí los correos de Sistemas? | `SUPER_ADMIN`, `SYSTEMS_ADMIN` y `RESPONSABLE_SEGURIDAD`; además Cumplimiento, que ya los recibe |
| D-6 | ¿Cuándo un acceso se considera sin uso y cada cuánto se revisan todos? | Aviso a los 30 días, suspensión a los 60 y revisión cada tres meses |
| D-7 | En producción, ¿habrá una persona distinta por rol? | Sí. Una sola casilla con alias sirve solo para TEST: si una persona tiene todas las cuentas, la segregación no existe. Mínimo, dos personas en Seguridad y dos que administren accesos |
| D-8 | ¿Quién aprueba compras, facturas y presupuesto? Hoy Contabilidad hace todo | `FINANCE_MANAGER` (Jefatura financiera): aprueba y deja de pagar, cobrar y ejecutar, que queda en Tesorería. Deja de ser un duplicado |

Los plazos de D-3, D-4 y D-6 son propuestas, no exigencias de una norma. Tiene que confirmarlos Cumplimiento.

## 6-bis. Decisiones del dueño (2026-12-27): D-1 y D-7

**D-1, aplicada por la siembra.** El administrador general (`SUPER_ADMIN` y `ADMIN_PLATAFORMA`) ve todo y da accesos, pero no
mueve plata, no revela datos ocultos ni restablece claves.

| Cargo | Pierde | Gana |
|---|---|---|
| `SUPER_ADMIN` | `SEGURIDAD_ACCESO_RESTABLECER`, `SEGURIDAD_FACTOR_REINSCRIBIR`, `FONDO_ADMINISTRAR`, `INVERSION_OPERAR` | nada |
| `ADMIN_PLATAFORMA` | lo anterior y `INVERSIONES_PROCESAR`, `OBLIGACIONES_GENERAR`, `PROVEEDOR_PAGO_REGISTRAR`, `PAGO_SIMULAR` | nada |
| `TESORERIA` | nada | `INVERSIONES_PROCESAR`, `OBLIGACIONES_GENERAR`, `PROVEEDOR_PAGO_REGISTRAR`, `PAGO_SIMULAR` |
| `FINANCE_MANAGER` | nada | `INVERSIONES_PROCESAR`, `OBLIGACIONES_GENERAR`, `PROVEEDOR_PAGO_REGISTRAR` |

- La primera vez se aplica solo con **dos** personas activas en `RESPONSABLE_SEGURIDAD` y **una** en `TESORERIA`. Si faltan, no cambia
  nada y la siembra dice cuál falta. Después de dar los cargos: `psql -v ON_ERROR_STOP=1 -f sql/60_semillas/sembrar.sql`.
- Aplicada, ninguna siembra devuelve las tareas (R-SEG-32). Si un cargo queda bajo su mínimo, avisa la siembra y suena ALR-78.
  Seguridad no baja de dos personas sin nombrar antes a otra (R-SEG-33). Sin salida desde la pantalla:
  `docs/operacion/emergencia-de-accesos.md`.
- El pago simulado solo existe con perfil `local` o `test`: en producción la ruta no se crea (ya probado en `aportes`).
- Pares incompatibles: ninguno de los cuatro permisos que recibe Tesorería está en un par. Queda para mirar que Tesorería da de alta
  proveedores de pago y además paga en el ERP (`CONTABILIDAD_ERP_PAGAR`): no hay par definido y no se inventó.

**D-7.** En producción, una persona distinta por cargo, con dos como mínimo en Seguridad y dos que otorguen accesos. En TEST alcanza
una casilla con alias, una cuenta por cargo: `casilla+seguridad1` y `casilla+seguridad2` (`RESPONSABLE_SEGURIDAD`),
`casilla+tesoreria` (`TESORERIA`), `casilla+finanzas` (`FINANCE_MANAGER`), `casilla+contabilidad` (`CONTABILIDAD`),
`casilla+cumplimiento` (`OFICIAL_CUMPLIMIENTO`), `casilla+accesos1` y `casilla+accesos2` (`INTERNAL_IDENTITY_ADMIN`).

**Pendientes de la misma decisión, sin aplicar:** D-2 (parámetros y tarifario) y quién decide una identidad (H2.S1.M9).

## 7. Fuentes

- [NIST, propuesta de estándar RBAC](https://csrc.nist.gov/csrc/media/projects/role-based-access-control/documents/rbac-std-draft.pdf): separación estática (al asignar) y dinámica (en la sesión). Se elige la estática.
- [NIST SP 800-53 rev. 5](https://nvlpubs.nist.gov/nistpubs/SpecialPublications/NIST.SP.800-53r5.pdf): AC-5, separación de funciones; AC-6, menor privilegio; AC-6(7), revisión periódica con plazo que fija cada organización.
- Consultadas en resultados de búsqueda, sin leer los documentos completos.
- **Sin verificar:** COSO e ISO 27001 no se consultaron en su fuente. ASFI tiene un Reglamento para la Gestión de Seguridad de la
  Información, con cambios en 2026, y no se encontró su texto sobre accesos. Lo tiene que contrastar Cumplimiento.
