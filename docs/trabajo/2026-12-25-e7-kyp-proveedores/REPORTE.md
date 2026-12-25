> **AVANCE: 75 / 78 — 96,2 %.**

Describe toda la rama de E7, no solo lo que entró en #977.

# Reporte — E7 · KYP del proveedor: alta, paquetes, accesos y subusuarios

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e7-kyp-proveedores-20261225` (unida con #977 `4b46e6a80`, que ya trae #993 `95a4a1553`, y con dev `6bbe43ddd`)
- Peldaño alcanzado: servidor y contratos `REGRESSION_VERIFIED` en publicidad, identidad y cumplimiento · pantallas `VERIFIED`
  contra los servicios reales, con capturas miradas. El peldaño del trabajo es el más bajo: **`VERIFIED`**.
- **Orden: #977 y #993 entran antes.** Sin #993, un operador que solo tiene Publicidad no pasa del ingreso al backoffice.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1 | Catorce cortes del flujo original identificados y reproducidos | `recorrido/reproduccion_original.py` | PASS · `evidencia/01-reproduccion.txt` |
| H2 | Esquema, reglas R-PUB-30 a R-PUB-34 y contratos; nadie pierde acceso al migrar | `aplicar.sql` + semillas ×2 sobre base vacía y sobre la de `dev` | PASS · `evidencia/03-pruebas-y-gates.txt` |
| H3.S1 | Expediente: editar con versión, representante por correo, beneficiarios finales y su control en listas; quien carga no aprueba | recorrido real, pasos 1 a 6 | PASS · `evidencia/02-recorrido-nuevo.txt` |
| H3.S2 | Paquetes exigidos en el servidor y en la base, también con dos altas a la vez | `*CU175*` y recorrido, paso 7 | PASS |
| H3.S3 | Invitación de un solo uso con segundo factor, reenvío, revocación inmediata, permisos por acción y sucursal | `*CU145*` y recorrido, pasos 8 a 13 | PASS |
| H3.S4 | Suben documentos y se registra la cuenta bancaria | recorrido, pasos 2 y 5 | PASS |
| H4.S1.M1 | Asistente único de siete pasos, retomable, recorrible entero solo con teclado | `e2e/socios/alta-con-teclado.e2e.ts` | PASS |
| H4.S1.M2–M4 | Paquetes en el backoffice, usuarios en el portal, capturas miradas y corregidas | E2E de `e2e/socios` y `e2e/capturas` | PASS |
| H5.S3 | Las fallas que ejecutó la revisora R4, cada una con su prueba; permiso de cuenta bancaria aparte de retirar | suites de publicidad | PASS |
| H5.S4.M1–M4 | Listas simuladas en TEST: por variable, marcadas, avisadas y rechazadas en producción | suites y recorrido, pasos 5 y 14 | PASS |
| H5.S4.M5 | Alta, aprobación, invitación y subusuario por las pantallas, contra los servicios reales | `recorrido/pantallas-reales.cjs` | **17 de 17 PASS** · `evidencia/04-pantallas-reales.txt` |
| H5.S4.M6 | El chat se entera por Kafka real de permisos, paquete y revocación | recorrido, paso 15 | PASS |
| H5.S4.M7–M8 | Observaciones menores de R4 y propuesta de paquetes | specs · `PROPUESTA-PAQUETES.md` | PASS |
| H5 | Recorrido real con matriz negativa, gates e integración con E3 | `recorrido/recorrido_nuevo.py` | **228 de 228 PASS** |
| H5.S5 | Unión con #977 y #993; dinero solo con todas las sucursales; sesión cortada bien explicada | suites, recorrido y pantallas sobre la unión | PASS |
| H5.S6.M1–M3 | El oficial resuelve coincidencias por pantalla, con cuatro ojos, y abre los documentos del alta | suites, recorrido 14, pantallas reales | PASS |
| H5.S6.M4–M5 | Personas sin rol: el operador se lo asigna en un paso. La bandeja avisa y filtra los negocios sin administrador | `*CU145*` y recorrido, paso 16 | PASS |
| H5.S6.M6 | Una persona expuesta que no lo declaró llega a la bandeja de alertas de Cumplimiento | `*CU03*` y recorrido, paso 17 | PASS |
| H5.S6.M7 | Un resultado dudoso con indicio de persona expuesta también llega a Cumplimiento, marcado «sin confirmar» | `*CU03AvisoDePep*`, `CUVerificacionAutomaticaTest` | PASS |
| H5.S7.M1–M5 | Una coincidencia confirmada frena al negocio aunque cambien las personas; solo Cumplimiento lo libera; quien es parte del negocio, o resolvió la coincidencia, no lo decide | suites (2340 pruebas, 0 fallas) y recorrido, paso 18 | PASS |
| H5.S7.M6 | Un pedido de datos repetido con la misma clave sale una vez | `IdempotenciaPersistidaTest` de cumplimiento y recorrido 18 | PASS |
| H5.S7.M7 | El oficial ve los negocios frenados y los libera; quien aprueba ve la coincidencia | specs, `e2e/coincidencias.e2e.ts`, `e2e/socios` | PASS, capturas miradas |
| H5.S7.M8 | Confirmar, cambiar de dueña, intentar aprobar y liberar, con servicios reales y Kafka | recorrido, paso 18 | PASS |
| H5.S8.M1–M3 | Quien del equipo se llama como la dueña de un negocio tiene su propio caso: lo resuelve otra persona con el documento, una vez; si no queda oficial libre, el supervisor. El homónimo que consulta primero no ocupa el lugar de la dueña | `CU143PosibleVinculoTest`, `NombreDePersonaTest` y recorrido, paso 19, con los dos oficiales llamándose igual | PASS |
| H5.S8.M4 | Pantalla «Equipo y dueños de negocios», que también le avisa a la persona del caso | specs y `e2e/vinculos.e2e.ts`, 7 de 7 | PASS, capturas miradas |
| H5.S8.M5 | El freno sale por Kafka y por una lectura de servicio, con versión y sin motivo | `CU143FrenoParaElDineroTest` y recorrido, paso 18 | PASS |
| H5.S8.M6 | El poder y los documentos sueltos, que pueden traer una cédula, los abre solo Cumplimiento, con motivo y rastro; el operador ve que están y su estado | `CU143DocumentosDelExpedienteTest`, `DocumentoDeSocioWebTest`, `e2e/coincidencias.e2e.ts` | PASS, capturas miradas |
| H5.S8.M7 | En tableta se ve entero si cada persona tiene acceso; antes lo tapaba la columna de acciones | `npx playwright test e2e/usuarios.e2e.ts` | PASS; sin el arreglo falla (394,8 contra 386,9 px) |
| H5.S8.M8 | Un aviso de Cumplimiento que llega antes de que el control esté anotado se reintenta y no se pierde; lo mismo un pedido de datos | `CU143AvisoAntesDelControlTest` | PASS, 5 casos; uno con Kafka real y la cola de fallos |
| H5.S8.M9 | Una coincidencia confirmada sin control anotado frena al negocio en el acto, sin fabricar un control; Cumplimiento la ve «Por aclarar» | `CU143CoincidenciaPorAclararTest`, spec y `e2e/coincidencias.e2e.ts` | PASS, 6 casos; capturas miradas en tres anchos y dos temas (pantalla contra doble) |
| H5.S8.M10 | Cumplimiento recibe un aviso (ALR-50) cuando un negocio queda «por aclarar»; solo cuenta, sin nombre ni motivo | `ensayo_alarmas.sh`, `AlarmasContratoTest` | PASS: suena, no se repite y se apaga al liberarlo |
| H5.S8.M11 | «Por aclarar» con cumplimiento, publicidad, PostgreSQL y Kafka reales; frena en 1,4 s, y si publicidad se cae después de la confirmación, al volver | `recorrido/recorrido_por_aclarar.py` | PASS, 30 de 30 · `evidencia/recorrido-por-aclarar.txt` |
| H5.S8.M12 | Antes de cada salida de plata de un negocio, publicidad confirma el freno con cumplimiento; si no puede, el retiro espera y sale solo después | suites de publicidad y cumplimiento, y ensayo real | PASS · `evidencia/freno-antes-de-cada-salida.txt` |
| H5.S8.M15 | Un freno que cumplimiento tiene y acá no se aplicó se cuenta (`aportaya.publicidad.freno.sin.aplicar`) y se registra con el id del negocio | `CU143FrenoParaElDineroTest` | PASS |
| H5.S3.M8 | Control de rol real de T1 | `verificar_rol_real.py` | salida 0 |

La matriz negativa del encargo, contra los servicios reales: otro negocio (403/404), subusuario sin permiso (403), sucursal
ajena (403/404/422), usuario revocado con la sesión abierta (el mismo token deja de entrar), sin sesión (401), escalar los
propios permisos (403 `AP-CU145-11`) y edición simultánea (una entra, la otra recibe 409 `AP-CU145-12`).

## A medias
### H5.S1.M3 — Reporte y PR
- Qué anda: reporte y evidencia. Qué no anda: el PR no está abierto. Qué falta: que se fusionen #977 y #993. Dónde quedó: esta rama.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H5.S8.M13 | TODO | Que E1 publique los retiros de un negocio desde una hora |
| H5.S8.M14 | TODO | Que E5 deje el reverso en espera cuando el negocio está frenado |

## Evidencia
- `evidencia/01-reproduccion.txt`, `02-recorrido-nuevo.txt`, `03-pruebas-y-gates.txt` y `04-pantallas-reales.txt`.
- Artifact de capturas: los publica el CI del PR: `backoffice-capturas-<sha>`, `backoffice-e2e-reporte` y `portal-socios-capturas`.
- Lo que cambió por mirar las capturas: «Nuevo socio» se desbordaba en los tres anchos; nombres de paso que se partían en
  móvil; «vence» en invitaciones ya vencidas; un estado cortado; botones de avance mal alineados; y los controles del cajón
  de permisos, que el foco por teclado no traía a la vista.

## Seguridad (regla 90.6)
| Amenaza | Control | Prueba |
|---|---|---|
| Borrar una coincidencia confirmada cambiando al dueño o al representante | `cribado_de_socio` guarda todos los controles; `FaltantesDelExpediente` y R-PUB-35 en la base | `CU143FrenoPorCoincidenciaTest`, recorrido 18 |
| Que alguien del negocio resuelva, libere o decida lo suyo | `PartesDelNegocio` y `es_parte_del_negocio` en la base | igual |
| Mover dinero del negocio desde una sola sucursal | `AccesoDelSocio` quita los permisos de dinero; `AP-CU145-17` al darlos | `CU145PermisosDelUsuarioTest`, recorrido 12 |
| Ver o tocar otro negocio | `RolesDelSocio.exigir` contra el vínculo en cada pedido; 404 | recorrido 10 |
| Escalar permisos o invitar a alguien que puede más | `ApoyoDeUsuariosDelSocio`, `AP-CU145-11` | `CU145PermisosDelUsuarioTest`, recorrido 10 |
| Que quien vende vea la cédula de una persona | `ExpedienteKyb.Documento.reservado`: solo NIT y matrícula quedan abiertos, un tipo nuevo nace cerrado | `losReservadosLosAbreCumplimiento`, `abrirReservado` |
| Quien carga se aprueba a sí mismo | servicio y R-PUB-30 en la base | `CU143CargarExpedienteTest`, recorrido 6 |
| Pasar el tope con dos altas a la vez | candado sobre la asignación, R-PUB-32 | `CU175PaquetesDeSocioTest` |
| Revocado con sesión viva | el permiso se lee de la base en cada pedido y se cierra la sesión | recorrido 12 |

Riesgo residual: el control en listas compara nombre y número del documento. Un documento sin cinco dígitos seguidos se
compara solo por nombre.

## Dinero (regla 91.6)
Este trabajo no genera asientos ni cambia importes: no toca `nucleo-financiero` ni el pago de una compra. Cambia **quién** puede
ver la billetera, retirar y confirmar entregas; eso está en la matriz negativa.

## No cubierto
- La pantalla del freno, contra los servicios reales: se miró con backend simulado; el mismo camino por HTTP sí es real (paso 18).
- Un dueño que además es personal se reconoce por el nombre (al menos dos palabras iguales): del personal no hay documento
  guardado. Con un nombre muy distinto al declarado no se lo reconoce; desde H5.S8 un homónimo tiene su propio caso, lo resuelve otra persona con el documento, y no afecta a la dueña verdadera.
- El aviso a la persona del caso está en la pantalla, no le llega una notificación: ningún servicio emite hoy avisos internos solo.
- Que nadie de Cumplimiento esté libre no se detecta: el supervisor ve y puede resolver todos los casos desde el principio.
- Que `nucleo-financiero` escuche el freno: es de E1. A un negocio frenado antes de este cambio no le sale aviso; se lee con `consultarFrenoDelSocio`.
- Aprobar justo mientras un control en listas está en camino: si después da coincidencia y se confirma, el negocio queda frenado; hasta entonces vende.
- Una coincidencia que aparece con el negocio ya aprobado lo saca de la tienda, pero no hay un control periódico de listas que la busque.
- Que `nucleo-financiero` use `consultarPermisosDeDinero`: es de E1. Hasta entonces, quien solo tiene «retirar» o solo
  «cuenta bancaria» puede mirar la billetera y nada más (falla cerrado).
- El correo real: el envío es simulado y el recorrido abre el enlace reemplazando su huella en la base local.
- Las listas de cumplimiento reales: no existe todavía una fuente. Todo lo probado usa las simuladas.
- Apagar publicidad de verdad al resolver una coincidencia: el 503 está probado con el cliente sin respuesta, no con el servicio caído.
- Las pantallas de personas sin rol y de negocios sin administrador se miraron con backend simulado; contra los servicios reales
  se probó el mismo camino por HTTP (paso 16).
- El aviso de persona expuesta se escribió en la salida de kyc: todavía no hay un verificador contratado que lo genere.
- El entorno TEST: no se accedió, por instrucción. Allí hay que cargar `CRIBADO_LISTAS_SIMULADAS=true`.
- Las pantallas reales se recorrieron en escritorio y tema claro; los tres anchos y dos temas, con backend simulado.
- Confirmar una entrega real estando limitado a una sucursal: probado contra PostgreSQL, no en el recorrido.
- La app sigue mostrando «Escribir» en negocios cuyo paquete no incluye chat: nadie del negocio puede atenderlo.
- Lector de pantalla con una persona; las pruebas automáticas de accesibilidad sí pasan.
- Carga y rendimiento.

- Quien aprueba el alta ya no puede leer el poder del representante. Que Cumplimiento lo revise antes de aprobar no lo exige nadie todavía (D16).
- Abrir un documento reservado, contra los servicios reales: probado contra PostgreSQL y por HTTP simulado.

## Desvíos del plan
- Por las pantallas reales apareció un defecto propio: guardar dos cosas seguidas mostraba «Otra persona cambió este
  expediente» sin que hubiera nadie más. La ficha usaba la versión vieja hasta volver a consultar. Corregido, con prueba.
- Se integró la rama de E3 tres veces; la última, `d6e7bb5c2`. Donde las dos resolvían lo mismo quedó lo de E3. Un vínculo sin rol no
  pasa por ninguna ruta, por decisión de la orquestadora: se le asigna uno.
- Se tocaron archivos del resto del portal (`nucleo/roles.ts`, `socio-activo.ts`, `guardas.ts` y los botones de productos,
  ventas, reseñas, sugerencias, perfil y sucursales). En la unión quedó la versión de E3; de esta rama, solo sugerencias y la
  regla de analítica.
- Se tocó el filtro de idempotencia de plataforma (C10): sin eso ningún archivo sube.
- **La confirmada de un representante que ya no está también frena.** La orquestadora pidió que no frenara. Un mismo control cubre a la
  empresa y a su representante, así que no se sabe por cuál coincidió, y eximirla dejaría quitarse el freno cambiando de representante
  (lo que cerró R5). La orquestadora lo confirmó. Separar el control de la empresa y el de la persona queda para la segunda pasada, con E18.

## Riesgos residuales
- **Una coincidencia «por aclarar» no sabe de quién es** (negocio, representante o beneficiario): se muestra a nombre del negocio. Si el control
  nunca aparece, el negocio sigue frenado hasta que otra persona de Cumplimiento lo libere. El aviso queda además en la cola de fallos, con un
  error en el registro: `docs/operacion/reproceso-cola-muerta.md`.
- **Requisito para encender los retiros de negocios:** que entre #1125 de E1 (`dd8909b50`), que trata el 503 `AP-CU143-08` como «esperar». Probado junto con
  esta rama: 10 negocios confirmados no salen y uno libre sale en la misma corrida.
- **Falta la alarma sobre `aportaya.publicidad.freno.sin.aplicar`:** la medida existe, pero todavía nadie recibe un aviso si se repite por minutos. Va con las
  alarmas reservadas de E6.
- **Sin cumplimiento no salen retiros de negocios.** Es lo buscado. Un retiro que se cruza en el mismo instante con la
  confirmación puede salir: hasta 0,15 s en el ensayo. Todavía no lo ve nadie en el caso; lo va a ver Cumplimiento (H5.S8.M13).
  **Un retiro que ya se mandó al banco no se frena con esto.**
- **Un aviso sin control anotado se reintenta 85 s y hace esperar a los que vienen atrás.** Se demoran el aviso y la bandeja; la salida de plata
  no depende de eso.
- **Un aviso sin `resueltoPor` frena igual, pero la base de `publicidad` no sabe quién confirmó** (P3 de R2). El contrato lo exige; solo
  puede faltar en uno emitido antes de cumplimiento 1.8.0. No se rechaza porque dejaría al negocio sin frenar. Que no la libere la misma
  persona lo sigue impidiendo cumplimiento, con su propio registro (`CU143LiberarCribado`); se pierde la segunda barrera.
- **ALR-50 queda apagada hasta que E6 tenga el aviso reservado** (decisión de la orquestadora) y avisa recién al unirse con la rama de E6, que trae el proceso que revisa las alarmas cada minuto y el rol que solo cuenta. Falta probar ahí la entrega en la campana. Además, ese proceso manda el código de toda alarma crítica por correo a los superusuarios: E6 tiene que exceptuar esta, para que fuera de Cumplimiento no se sepa de qué tipo es.
- **El esquema de #977 no se aplica sobre una base de `dev` existente**: falta declarar `transaccion_billetera.orden_inversion_id` como columna agregada (viene de #1007, avisado). Con ese arreglo en una copia, la migración de este trabajo pasó dos veces sobre `dev` con cuatro altas: recupera una confirmada ya borrada, frena a un negocio aprobado que la tenía y deja vendiendo al limpio.
- **Al migrar, un negocio que hoy vende puede quedar frenado** si tuvo una coincidencia confirmada que un cambio borró. Contarlos antes: `SELECT count(DISTINCT referencia_id) FROM cumplimiento.cribado_contraparte WHERE resultado = 'CONFIRMADA';`
- Un aviso de coincidencia resuelto por alguien que pasó a ser parte del negocio en el medio queda en la cola muerta y el negocio sigue frenado.
- En cumplimiento se prendió la clave de idempotencia para **todas** sus operaciones que escriben, no solo el pedido de datos.
- **Antes de pasar a TEST o producción hay que contar a las personas sin rol**: dejan de entrar hasta que se les asigne uno.
  `SELECT socio_comercial_id, count(*) FROM publicidad.representante_socio_comercial WHERE rol IS NULL AND estado = 'ACTIVO' GROUP BY 1;`
- Las alertas `PEP_NO_DECLARADA` y `PEP_SIN_CONFIRMAR` son filas de la semilla 08. Sin ellas el aviso no se pierde: queda en la cola muerta.
- «Sin administrador» cuenta a quien tiene el rol, aunque todavía no haya abierto su invitación.
- `ap-casilla` (de `packages/ui`) dibuja un guion y no un tilde al marcarse, y en una lista de permisos puede leerse como
  «parcial». Es un componente compartido: queda anotado, no se cambió.
- **Producción queda bloqueada para altas** hasta que Cumplimiento elija la fuente real de listas y se conecte. Es a propósito:
  sin fuente el control responde 503, y con las simuladas prendidas el servicio no arranca.
- En TEST las altas terminan solo si se carga `CRIBADO_LISTAS_SIMULADAS=true` (`despliegue/TEST.md`).
- `consultarPermisosDeDinero` y el rol que recibe `nucleo-financiero` ya excluyen a quien trabaja en algunas sucursales. Usuarios
  de hoy afectados: ninguno, porque en `dev` todavía no se puede limitar a nadie por sucursal.
- Sin `SOCIOS_CUENTAS_PIMIENTA` cargada en TEST, la cuenta bancaria vuelve a responder 503 (`despliegue/TEST.md`).

## Decisiones y ambigüedades
| # | Pregunta | Supuesto tomado | Confirma |
|---|---|---|---|
| D1 | Contenido y **precio** de cada paquete | Solo existe `GENERAL`, sin topes. Hay una propuesta para elegir: `PROPUESTA-PAQUETES.md` | Usuario |
| D2 | «Que no se choquen» | Aislamiento, versión en cada edición, autoría por persona, una persona en varios negocios | Usuario |
| D3 | Accesos sin catálogo cargado | Alcanza con aprobado y con paquete | Usuario |
| D4 | Teléfono y nacimiento de una cuenta nueva | Los declara quien invita | Usuario / legal |
| D5 | Umbral de 20 % y nivel de KYC exigido | Configuración | Cumplimiento |
| D6 | «Quien carga no aprueba» | Nadie que haya cargado algo del expediente | Usuario |
| D10 | Nivel de identidad del representante | **Decidido**: BASICO (documento, cinco fotos y revisión humana), declarado en la configuración | Usuario, trasladado por la orquestadora |
| D11 | Dinero y sucursales | **Provisorio, de la orquestadora:** ver el saldo, retirar y cambiar la cuenta, solo con todas las sucursales. Ventas limitada a una pierde el saldo | Usuario |
| D12 | Persona vinculada sin rol | **De la orquestadora, lo confirma R4:** no entra; el rol lo elige una persona, nunca el sistema | Usuario |
| D13 | Severidad de una persona expuesta que no lo declaró | ALTA, solo alerta: no bloquea ni recalifica a nadie | Cumplimiento |
| D15 | Quién del equipo es dueño de un negocio | **De la orquestadora:** manda el documento; llamarse igual frena hasta que una persona lo resuelva, parecerse solo abre el caso | Usuario / Cumplimiento |
| D16 | Quién revisa el poder del representante | Hoy alcanza con que esté presentado; lo abre solo Cumplimiento. Falta decidir si su visto bueno es obligatorio para aprobar | Usuario / Cumplimiento |
| D14 | Coincidencia confirmada | **Provisorio, de la orquestadora:** frena al negocio y solo Cumplimiento lo libera, con motivo | Usuario / Cumplimiento |
| D15 | ¿Puede liberar el mismo oficial que confirmó? | **Provisorio, de la orquestadora:** no; libera otra persona y ninguna de las dos aprueba. Sin segunda persona, sigue frenado | Cumplimiento |
| D7 | ¿Atención confirma entregas? | No, como decidió E3; se puede dar a medida | Usuario |
| D8 | Analítica para quien trabaja en algunas sucursales | No la ve: son números de todo el negocio | Usuario |
| D9 | Quitar el último acceso de una persona | Cierra también su sesión abierta en la app; su cuenta sigue | Usuario |
