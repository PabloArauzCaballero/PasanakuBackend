# E17: commits que no estaban en la septima (cbd97b840f)

ENTRO con otro commit, FALTA o NO VA por decision. Clasificado leyendo codigo, sin compilar cada uno.

| Commit | Estado | Tema | Evidencia o que falta | Depende de |
|---|---|---|---|---|
| 227ade23bd | ENTRO | comision cero del QR y espera 24 h | 417ba10459; servicios/nucleo-financiero/.../aplicacion/ComisionDelQrEnElLocal.java y test CuentaEnEsperaTest.java |  |
| 2da3f4e6fe | ENTRO | prueba de cotizar comision | Solo formato de una lista de casos en servicios/tarifas/.../web/CotizarComisionDeNucleoPactoWebTest.java; la prueba esta en la septima | 227ade23bd |
| b3defdaf21 | ENTRO | QR sin comision, espera, pacto de compra | 100% presente; servicios/nucleo-financiero/src/test/.../CU13PactoCompraTest.java, contratos/pactos/publicidad-nucleo-financiero.json | 227ade23bd |
| 163c42d37b | NO_VA | codigo al pagar cuota, pago automatico y mercado | Decision del dueno: esos actos no piden codigo |  |
| a09f42c23f | NO_VA | pacto con actos que verifica aportes | Depende de 163c42d37b (no entra) | 163c42d37b |
| 9b82179fde | NO_VA | documento de regresion | docs/generados, se regeneran |  |
| 8b516fd6ed | NO_VA | clientes Dart regenerados | docs/generados, se regeneran |  |
| 480046f9a1 | FALTA | tarifario y regla automatica: los pone en marcha otra persona | CU34PublicarTarifario: quien publica queda como aprobador; CU95DefinirAutomatizacion.activar no compara con quien definio; faltan columnas/restricciones y CU34DosPersonasTest, CU95DosPersonasTest |  |
| 9f9d119e5e | NO_VA | cuota tras recuperar la clave (con codigo) | Modifica PagarCuotaConfirmada/SegundoFactorDePago de 163c42d37b (no entra); el pago con saldo de la septima no pide codigo | 163c42d37b |
| ce3f252b28 | FALTA | mostrador sin el motivo de la medida | Falta permiso PARTICIPANTES_MEDIDA_MOTIVO_LEER y el recorte en identidad/web/RutasDeParticipantes. La otra mitad (quien pidio entrar no resuelve) SI esta: grupos/aplicacion/OrganizadorDecideIngreso.exigirQuienDecide |  |
| 391d21c78f | NO_VA | documento de la espera | docs/generados, se regeneran |  |
| 954bd59afc | FALTA | oficial de cumplimiento sin funciones operativas, por permisos | Falta cumplimiento/dominio/FuncionesOperativas.java; hoy ConfiguracionDeCumplimiento.rolesIncompatibles compara tres nombres de cargo |  |
| 57ff53134e | FALTA | regla automatica inmutable tras definirla; restriccion R-TAR-30 | Faltan los cambios en sql/40_reglas, CU34 y FuncionesOperativas (R-TAR-30 sigue libre) | 480046f9a1,954bd59afc |
| 1b10c18fd2 | FALTA | prueba del contenido fijo | Solo prueba: CU95DosPersonasTest no existe; va con 480046f9a1 | 480046f9a1 |
| d2ebb2890d | NO_VA | aviso de marca ilegible | Archivo SegundoFactorDePagoPorJwt de 163c42d37b (no entra) | 163c42d37b |
| 1d49c24d35 | NO_VA | recorrido documentado de la cuota | docs/generados, se regeneran |  |
| 5fa6c8347f | NO_VA | prueba de alta de proveedor con permisos sembrados | Solo cambio de prueba, sin funcionalidad; opcional al traer 75d0bf8729 | 75d0bf8729 |
| 593a0fb7ae | FALTA | permisos que ningun cargo debe tener | publicidad/web/PublicidadController y transparencia/web/ReputacionController siguen con PUBLICIDAD_ANUNCIANTES, SOPORTE, MODERADOR_CONTENIDO; faltan los permisos nuevos en 10-roles y PermisosSinCargoContratoTest |  |
| 75d0bf8729 | FALTA | proveedor de pago lo activa otra persona | Falta aportes/aplicacion/CU99ActivarProveedor.java; CU99EnrutarProveedor deja el proveedor activo en el alta |  |
| 8971ec12dd | FALTA | devengar y reintentar a mano con segunda persona | Falta inversiones/aplicacion/CorridasDeDosPersonas.java; OperacionesDeLaInversion ejecuta directo |  |
| f024b1d728 | NO_VA | numero de version de contrato | docs/generados, se regeneran (versiones) | 163c42d37b |
| f4d6366e83 | FALTA | cambio de administrador de grupo entre dos personas | Faltan grupos/aplicacion/PedirSustitucion, dominio/PedidoDeSustitucion, SolicitudDeSustitucionRepositorio, sql/10_tablas/02_grupos_turnos/solicitud_sustitucion.sql; SustituirAdministrador aplica en un solo acto | 954bd59afc |
| 96a08365a8 | FALTA | listas de vigilancia de cargos con las segundas personas | Pruebas/listas (SegregacionDeFuncionesTest, tareas-que-no-cierran.txt): van con los permisos nuevos | 480046f9a1,75d0bf8729,8971ec12dd,f4d6366e83 |
| a0591745b5 | FALTA | lista de tareas resueltas por permisos nuevos | apps/backoffice/.../tareas-que-no-cierran.txt: aplica despues de los permisos nuevos | 96a08365a8,593a0fb7ae |
| ba99469746 | FALTA | descripcion nueva de permisos en base ya sembrada | El mecanismo existe (af371d9d61) pero no las descripciones de PAGO_REEMBOLSAR y TESORERIA_OPERAR | 593a0fb7ae |
| d1f1be72bf | FALTA | generar cuotas a mano pide motivo y bitacora | aportes/web/AportesController.generarObligacionesDelPeriodo no recibe motivo; GenerarObligacionesDelPeriodo sin rastro nuevo |  |
| 9aa67b91a3 | FALTA | listar y rechazar lo que espera segunda persona | Faltan plataforma/web/CursorDePagina, ProveedoresPorActivarRepositorio, MapeoDeSustituciones y las rutas listar/rechazar (proveedor, sustitucion, corrida) | 75d0bf8729,8971ec12dd,f4d6366e83 |
| d40b47eb7f | ENTRO | permiso para aprobar compras sobre el tope | f4244a3239: CONTABILIDAD_ERP_APROBAR_COMPRA_GRANDE (cargo DIRECCION) en sql/60_semillas/10-roles-y-permisos.sql |  |
| 9b2844bde0 | NO_VA | version de contrato de tres propositos | Propositos de 163c42d37b (no entra); versiones | 163c42d37b |
| 919fa478dc | ENTRO | a quien cobrar la cuota automatica | 23274e703e: grupos/infraestructura/TitularParaCobroRepositorio.java, contratos/pactos/aportes-grupos-titular-para-cobro.json |  |
| d840bcd1b1 | FALTA | bandeja unica de segunda persona (backoffice) | Faltan por-autorizar/dominio/actos-de-produccion.ts, textos-de-actos.ts y ejemplos del simulado | 9aa67b91a3,75d0bf8729,8971ec12dd,f4d6366e83 |
| 243671f1ed | FALTA | pedido viejo de cambio de administrador no revive; lista del oficial | Depende de piezas ausentes (SolicitudDeSustitucionRepositorio, FuncionesOperativas); incluye prueba ReembolsosPendientesWebTest | f4d6366e83,954bd59afc,9aa67b91a3 |
| e652f8e3af | NO_VA | generados del tramo | docs/generados, se regeneran |  |
| 73ea576aaf | NO_VA | comentario recolocado | Sin funcionalidad |  |
| 0a734922ef | ENTRO | revocar acceso cierra siempre las sesiones | ac7db20684: identidad/aplicacion/CambiosDeRoles y CU08RevocarRol (cerrarSesionesDe); e2e visual-revocar-acceso |  |
| 6dba41eb88 | ENTRO | matriz negativa del rechazo de reembolso | aportes/src/test/.../web/ReembolsosPorAutorizarWebTest.java (100%) |  |
| 9687829a0b | FALTA | la persona consulta la medida sobre su cuenta | No existe GET /identidad/medidas-cuenta/mia ni CU134ConsultarMiMedida; la app movil (cuenta_suspendida/dominio/mi_medida.dart) la llama |  |
| 7747b7ee8e | FALTA | textos de la medida escritos para la persona | Faltan CU134ExplicarMedida, RutasDeLaMedida, TextosDeMedidaRepositorio, sql texto_de_medida_cuenta.sql | 9687829a0b |
| 32777a9098 | FALTA | la siembra puede encender un proveedor sin autor | Ajuste de la restriccion de activacion, que no existe | 75d0bf8729 |
| 7d98c8e87b | FALTA | solo la siembra enciende sin autor | Idem sql/40_reglas/restricciones.sql | 32777a9098 |
| 46d83ce77b | FALTA | nombres de pruebas de los textos | Solo pruebas/contrato; va con 7747b7ee8e | 7747b7ee8e |
| 2169bbb656 | NO_VA | versiones de contrato de la cuota | docs/generados, se regeneran (versiones) | 163c42d37b |
| 6b445a2e10 | FALTA | aviso de restriccion dice si se puede sacar dinero | Faltan eventos identidad.medida_cuenta_para_avisar y salidas_actualizadas y sus pactos | 7747b7ee8e |
| dcfcd9fe5f | NO_VA | plan y reporte | docs/generados, se regeneran |  |
| 2423dc0c3e | FALTA | desde cuando queda avisada la persona y lista de pendientes | Faltan CU134AvisarMedida, AvisosDeMedidaRepositorio, hecho_del_aviso_de_medida.sql, alarma | 6b445a2e10,7747b7ee8e |
| 793019eff3 | ENTRO | a quien cobrar la cuota automatica | 23274e703e (igual que 919fa478dc) |  |
| 3389a316a2 | FALTA | a quien cobrar: solo quien ya firmo | Hay base (23274e703e) pero TitularParaCobroRepositorio usa VINCULADOS, que incluye ACEPTADO_PENDIENTE_FIRMA; el commit limita a ACTIVO, EN_MORA, SUSPENDIDO |  |
| 3c15298034 | FALTA | columna de avisos en base existente y guia de alarma | sql/15_infra/columnas_agregadas y guia de topes: van con los avisos | 2423dc0c3e,29ccd5d13a |
| 77d8f58030 | ENTRO | consulta de titular en su repositorio | grupos/infraestructura/TitularParaCobroRepositorio.java (ff107a0d1f / 23274e703e) |  |
| 128b81459c | NO_VA | version de contrato de grupos | docs/generados, se regeneran (versiones) |  |
| 29ccd5d13a | FALTA | tope de correos por red al entrar, recuperar y reenviar | porRed solo cuenta en el alta: CU09PedirClaveOlvidada pide cupo sin red y DesafioLocal (ingreso) tampoco; falta CupoPorRedRepositorioTest |  |
| 73b6d4978e | FALTA | el reenvio dice de que negocio es | UsuariosDeSocioController.reenviarInvitacionDeSocio y AccesosDeIdentidadPorHttp.reenviar no llevan el negocio | 29ccd5d13a |
| affa0fdbeb | NO_VA | ejemplos del simulador de medidas | docs/generados, se regeneran (tras traer las rutas) | 2423dc0c3e |
| 0b1ab87049 | NO_VA | configuracion de pruebas sin duplicar | Solo configuracion de pruebas; sin funcionalidad | 73b6d4978e |
| 4ba828d9b6 | FALTA | con cuenta suspendida la persona ve sus cuotas | Pagar esta permitido (RutasDelCobroDeAportes), pero RutasDeObligacionesDelParticipante y la lista de mis grupos no son @PermitidoEnRestriccion (la app cuenta_suspendida/dominio/mis_cuotas.dart lo espera). La firma PAGO_CUOTA no hace falta |  |
| 471f188047 | FALTA | plazos de medida en hora de Bolivia | Ya cuenta dias habiles, pero PlazosDeMedida.limiteDescargo/limiteApelacion no convierten a la zona de Bolivia (solo la resolucion de apelacion) |  |
| 4aed5820d5 | FALTA | la firma depende del estado de la cuenta (defensa adicional) | Falta identidad/aplicacion/FirmaSegunLaCuenta.java; CU04StepUp no mira el estado. La excepcion PAGO_CUOTA depende de la decision sobre 163c42d37b y puede omitirse |  |
| a6d959320a | FALTA | ajuste de prueba de estados de cuenta | Solo prueba CU04CuentaSuspendidaFirmaTest | 4aed5820d5 |
| 5aed599bfb | NO_VA | union de prueba: imports y clientes | docs/generados, se regeneran |  |
| 7c5c351215 | NO_VA | plan y reporte | docs/generados, se regeneran |  |
| a88f6eb4f4 | FALTA | plazo calculado con todo lo anotado de los avisos | CU134AvisarMedida y AvisosDeMedidaRepositorio no existen | 2423dc0c3e,471f188047 |
| ed35191a4b | FALTA | alarma de medidas sin aviso en su contrato | plataforma/comun-pruebas AlarmasContratoTest; ejemplos se regeneran | 2423dc0c3e |
| 83fb8073d2 | FALTA | plazos de defensa y recalculo de los guardados | Falta identidad/infraestructura/FeriadosDeMedidas.java y el recalculo (pruebas CU134PlazoEnLaPazTest, CU134PlazosGuardadosTest) | 471f188047 |
| 789aeb3c11 | NO_VA | plan y reporte | docs/generados, se regeneran |  |
| 268f13c7aa | FALTA | lo que se busca de una persona no viaja en la URL | identidad.yaml conserva busqueda en listar/exportar personal y GET /usuarios/por-telefono; apps/backoffice/.../usuarios-internos.ts la sigue mandando |  |
| 6548ccdf17 | NO_VA | plan y reporte | docs/generados, se regeneran |  |
| 7b1a0e2c82 | NO_VA | como retomar | docs/generados, se regeneran |  |
| 384c7715df | NO_VA | punta al dia | docs/generados, se regeneran |  |
