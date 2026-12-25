# Auditoría de los `@KafkaListener` (42 sobre `dev` @ a1839f59f, 43 tras mezclar `dev` @ d3d7f9ca5)

Método: lectura de código (un agente de solo lectura) + `scripts/listar_topicos.py`. Los 42 están en `servicios/`.
**Verificado** = además lo confirmé yo en el código o con una prueba; el resto es lectura, sin ejercitar.

Manejo común (`plataforma/comun-mensajeria/.../ConfiguracionMensajeria.java:81-95`): 6 reintentos (~61 s) y a `<topico>.DLT`;
`IllegalArgumentException` va directo a la DLT. Un mensaje ilegible lanza en los 42: ahí no hay descarte silencioso.

Claves: «M+E» = marca en `evento_consumido` en la MISMA transacción que el efecto. Ruta = `servicios/<svc>/.../consumo/`.

| # | Listener (svc · clase:línea) | Tópico (sin `aportaya.`) | Productor | DLT | ¿Descarte silencioso? | Idempotencia |
|---|---|---|---|---|---|---|
|1|aportes · AportesNoAplicados:44|nucleo_financiero.aporte_no_aplicado|nucleo AvisosDeAportes:29|sí|no durable (D9)|M+E|
|2|aportes · GrupoIniciado:50|grupos.grupo_iniciado|grupos EventoDeInicio:96|sí|no|M+E|
|3|aportes · PeriodoAbierto:54|grupos.periodo_abierto|grupos PublicacionDePeriodoAbierto:57|sí|no|M+E|
|4|aportes · TransaccionesReversadas:52|nucleo_financiero.transaccion_reversada|nucleo EventosDelReverso:59|sí|no|M+E|
|5|auditoria · CambiosDeAcceso:76|patrón identidad.*|identidad (5 emisores)|sí|offset `latest` (D2)|M+E|
|6|auditoria · Indicadores:40|patrón *.indicador_calculado|PublicadorDeIndicadores:74|sí|D10, D2|M+E|
|7|conversaciones · EventosPublicados:45|conversaciones.evento_publicado|EventosDelChat:66|**faltaba** (D4)|no|difusión por versión|
|8|entregas · PeriodoRecaudado:39 (apagado)|aportes.periodo_recaudado|aportes AvisoDePeriodoRecaudado:72|sí|D2|marca + saga|
|9|entregas · TurnosAsignados:36 (apagado)|grupos.turnos_asignados|grupos PublicacionDeTurnos:28|sí|D2|M+E|
|10|garantia · CuotasEnMora:42|aportes.cuota_en_mora|aportes MoraDeCuotasVencidas:187|sí|no|M+E|
|11|garantia · Acuerdos:38|grupos.acuerdo_resuelto|grupos CU63Acordar:145|sí|D2|una disolución por grupo|
|12|garantia · Reversos:38|…transaccion_reversada|EventosDelReverso:59|sí|**sí (D1, corregido)**|M+E + clave|
|13|garantia · AportesAplicados:45|nucleo_financiero.aporte_aplicado|ConsumoDeAportes:252|sí|D2|M+E + clave|
|14|garantia · GrupoPerfecto:40|transparencia.grupo_perfecto_otorgado|OtorgarGrupoPerfecto:87|sí|D2|M+E|
|15|notificaciones · MensajesDeChat:76|conversaciones.mensaje_recibido|EventosDelChat:92|**faltaba** (D4)|no|M+E|
|16|notificaciones · AvisosDelCiclo:57|aportes.aporte_cobrado|AvisoDeAporteCobrado:57|sí|no|M+E|
|17|ídem:65|…aporte_aplicado|ConsumoDeAportes:252|sí|no|M+E|
|18|ídem:74|…aporte_no_aplicado|AvisosDeAportes:29|sí|fila `CREADA` huérfana posible|M+E|
|19|notificaciones · AvisosDeAcceso:42|identidad.aviso_de_acceso_solicitado|identidad (3 emisores)|**faltaba** (D4)|no|M+E|
|20|notificaciones · HechosConsultados:45 (apagado)|grupos.grupo_iniciado|EventoDeInicio:96|sí|intencional|marca + avisos|
|21|ídem:53|grupos.sorteo_revelado|**sin productor (D5)**|sí|—|—|
|22|ídem:60|entregas.desembolso_acreditado|AcreditacionDePago:72|sí|no|marca|
|23|nucleo · Asientos:45 (apagado)|8 tópicos que piden asiento|entregas, tarifas, garantia|sí|no|M+E|
|24|nucleo · Aportes:52|aportes.aporte_cobrado|AvisoDeAporteCobrado:57|sí|no|M+E + clave por pago|
|25|nucleo · DevolucionDelFondo:40 (apagado)|garantia.fondo_devuelto|CU29DevolverFondo:163|sí|no|M+E + clave|
|26|nucleo · Usuarios:33|identidad.usuario_registrado|identidad AperturaDelAlta:243|sí|no|M+E|
|27|nucleo · Reembolsos:38|aportes.reembolso_ejecutado|aportes AvisoDeReembolsoEjecutado:31|sí|**canal QR (D3)**|M+E + clave|
|28|nucleo · MayorDeSocios:41 (apagado)|3 tópicos de socios|nucleo, publicidad|sí|no|M+E|
|29|nucleo · Grupos:34|grupos.grupo_creado|grupos CU20CrearGrupo:133|sí|no|M+E|
|30|publicidad · Liberaciones:46|nucleo_financiero.retencion_liberada|CuerpoDelCierre:48|sí|D2|M+E|
|31|publicidad · socios/infraestructura/Cribados:52|cumplimiento.cribado_resuelto|CU143ResolverCribado:99|sí|D2|M+E|
|32|tarifas · ComisionDeOrdenCobrada:49|aportes.comision_de_orden_cobrada|AcreditacionDeOrdenDeCobro:96|sí|no|M+E|
|33|tarifas · GrupoIniciado:44|grupos.grupo_iniciado|EventoDeInicio:96|sí|no|M+E|
|34|tarifas · GruposCreados:44|grupos.grupo_creado|CU20CrearGrupo:133|sí|no|M+E|
|35|grupos · Revocaciones:41 (apagado)|organizador.habilitacion_revocada|**sin productor (D5)**|sí|—|marca + clave|
|36|grupos · PreciosCongelados:47|tarifas.tarifa_congelada|CongelarTarifaDelGrupo:89|sí|no|M+E|
|37|identidad · VerificacionesIniciadas:34|kyc.verificacion_iniciada|kyc AvisoDeVerificacionIniciada:40|sí|no|M+E|
|38|identidad · VerificacionesResueltas:34|kyc.verificacion_resuelta|kyc AvisoDeVerificacionResuelta|sí|**sí (D6, corregido)**|M+E|
|39|transparencia · CicloCerrado:42|grupos.ciclo_cerrado|CierreDelCicloDelGrupo:68|sí|D2, D7|M+E|
|40|transparencia · EntregaAcreditada:46|entregas.desembolso_acreditado|AcreditacionDePago:72|sí|D2|M+E|
|41|transparencia · PeriodoRecaudado:45|aportes.periodo_recaudado|AvisoDePeriodoRecaudado:72|sí|D2|M+E|
|42|transparencia · DisolucionCerrada:46|garantia.disolucion_cerrada|CU67DisolverGrupo:129|sí|D2|M+E|
|43|nucleo · ComisionDevuelta:38 (entró a `dev` durante el ensayo; revisión breve)|tarifas.comision_devuelta|CU33DevolverComision:205|sí|no (lo ilegible lanza)|M+E (ConsumoDeComisionDevuelta:100)|

## Defectos

| Id | Gravedad | Qué pasa | Dónde | Estado |
|---|---|---|---|---|
| D1 | alta, dinero | El reverso que llega antes que su aporte se descartaba; el fondo quedaba acreditado con dinero reversado | `garantia/.../IngresoAlFondo.java` | **corregido** |
| D2 | alta | `entregas`, `garantia`, `transparencia`, `publicidad` y `auditoria` sin `auto-offset-reset: earliest`: un grupo nuevo o con offsets vencidos salta lo ya publicado, sin log | `application.yml` de cada uno | **para N1** (es configuración) |
| D3 | alta, dinero | Reembolso de un cobro QR: el cobro acredita al grupo (`ConsumoDeAportes`), el reembolso responde `CANAL_SIN_BILLETERA` y no revierte billetera ni mayor | `nucleo-financiero/.../ConsumoDeReembolsos.java` | **DECISION_REQUIRED** (Contabilidad: la contrapartida; el espejo del asiento original sería la cuenta puente) |
| D4 | media-alta | 3 tópicos sin `.DLT` (declarados con constante) | `scripts/listar_topicos.py` | **corregido** |
| D5 | media | `grupos.sorteo_revelado` y `organizador.habilitacion_revocada` no tienen productor: el aviso de sorteo y la sustitución nunca ocurren | listeners 21 y 35 | abierto (decisión de producto) |
| D6 | media | La KYC `APROBADA` que llega antes que la «iniciada» no activaba y la cuenta quedaba `PENDIENTE_VERIFICACION` para siempre | `identidad/.../ActivacionPorVerificacionKyc.java` | **corregido** |
| D7 | media | «Grupo perfecto» pide reintentar en 300 s; el manejador agota en ~61 s y va a DLT | `plataforma/comun-mensajeria` | para N1 |
| D9 | baja | Compensación no aplicable: solo un `WARN` | `CU21CompensarAporte.java:103` | abierto |
| D10 | baja | Indicador sin definición se consume con `WARN` | `RegistroDeIndicadores.java:70` | abierto |

Eventos de dinero que nadie escucha (a decidir, no verifiqué que otro camino los cubra): `aportes.aporte_revertido`,
`aportes.aporte_compensado`, `tarifas.comision_cobrada` (`tarifas.comision_devuelta` ya tiene oyente), `nucleo_financiero.cargo_a_revertir`,
`nucleo_financiero.restitucion_requerida`.
