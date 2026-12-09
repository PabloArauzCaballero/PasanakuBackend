/// Textos del dominio pasanaku (grupo, turno, aporte, entrega, transparencia,
/// reclamo). Nada de literales sueltos en las pantallas — es la misma disciplina que
/// `identidad` y `billetera` (regla "cero literales de diseño").
library;

class TextosPasanaku {
  // Grupo — crear
  static const tituloCrearGrupo = 'Organizar un grupo';
  static const nombreDelGrupo = 'Nombre del grupo';
  static const montoAporte = 'Monto de cada aporte';
  static const periodicidad = 'Cada cuánto se aporta';
  static const cupos = 'Cuántos cupos tiene';
  static const diaCobro = 'Día del mes en que se cobra';
  static const fechaDeInicio = 'Cuándo empieza';
  static const crearGrupoBoton = 'Crear grupo';
  static const creandoGrupo = 'Creando el grupo…';
  static const grupoCreadoTitulo = 'Grupo creado';
  static const grupoCreado =
      'Estamos dejando fija la tarifa del grupo. En un momento queda abierto para que se sume tu gente.';
  static const requisitosTitulo = 'Requisitos para organizar';
  static const requisitosAyuda =
      'Los umbrales los fija el contrato de habilitación de organizadores, no esta app.';
  static const capacitacionVencidaAviso =
      'Tu capacitación venció: no podés abrir grupos nuevos, pero los que ya tenés vigentes siguen en pie.';

  // Grupo — postular / pedir cupo
  static const tituloPedirCupo = 'Pedir mi cupo';
  static const pedirCupoBoton = 'Pedir mi cupo';
  static const cuposSolicitados = 'Cuántos cupos pedís';
  static const mensajeOpcional = 'Un mensaje para el organizador (opcional)';
  static const enviandoPedido = 'Enviando tu pedido…';
  static const pedidoEnviadoTitulo = 'Tu pedido de cupo';
  static const pasosDelPedido = [
    'Pedido enviado',
    'Decide el organizador',
    'Lo ves en tus grupos',
  ];
  static const cupoEnEspera = 'Pedí tu lugar en el grupo';
  static const quienDecide =
      'Quién decide: el organizador del grupo, con el puntaje de emparejamiento como guía.';
  static const enCuanto =
      'En cuánto: no hay plazo fijo. Si te acepta, el grupo aparece en tu lista de «Grupos».';
  static const queVeDeVos =
      'Qué ve de vos: tu puntaje y los motivos generales, nunca tus datos personales ni los de otros postulantes.';
  static const tresSalidas =
      'Tres salidas posibles: te acepta con el cupo, te rechaza con un motivo, o el grupo se cierra sin que responda.';
  static const cupoNoOcupadoAviso =
      'El organizador ve tu pedido y decide. Pedir no ocupa el cupo: el grupo aparece en tu lista recién cuando te acepte.';
  static const puntajeTitulo = 'Por qué te propusimos este puntaje';

  // Retiro (CU-65)
  static const tituloRetiro = 'Retirarme del grupo';
  static const motivoRetiro = 'Contanos por qué (obligatorio)';
  static const aceptoPlanDePago = 'Acepto un plan de pago si quedo debiendo';
  static const pedirRetiro = 'Solicitar el retiro';
  static const enviandoRetiro = 'Calculando tu posición…';
  static const posicionAcreedora =
      'Tu posición es ACREEDORA: se te liquida recién al cierre del ciclo, no antes.';
  static const posicionDeudora =
      'Tu posición es DEUDORA: tenés saldo pendiente con el grupo.';
  static const posicionNeutra = 'Tu posición es NEUTRA: no debés ni te deben.';

  // Turno
  static const tituloTurno = 'El turno del grupo';
  static const verificarPublicamente = 'Verificar afuera';
  static const sorteoTitulo = 'Cómo se sorteó el orden';
  static const calendarioTitulo = 'Calendario del ciclo';
  static const plazoGuardado =
      'Fecha límite guardada al calcularse; no se recalcula.';

  // Verificación pública (CU-61)
  static const tituloVerificacion = 'Verificación pública del sorteo';
  static const verificacionAyuda =
      'Cualquiera puede reproducir este sorteo con estos datos: nadie, ni la plataforma, pudo elegir el resultado después de conocerlo.';
  static const hashComprometido = 'Hash comprometido (antes de sortear)';
  static const semillaRevelada = 'Semilla revelada';
  static const ordenPublicado = 'Orden publicado';
  static const reproducir = 'Reproducir el sorteo';
  static const coincideSi = 'El orden reproducido coincide con el guardado.';
  static const coincideNo =
      'El orden reproducido NO coincide. Reportalo: esto es un hallazgo, no un detalle.';

  // Aporte (CU-21)
  static const tituloAportar = 'Aportar este período';
  static const aportarBoton = 'Aportar';
  static const bolsaAcumulada = 'Bolsa acumulada';
  static const comision = 'Comisión';
  static const descuentoPorNivel = 'Descuento por tu nivel';
  static const neto = 'Neto a recibir el turno';
  static const aportando = 'Cobrando tu aporte…';
  static const aporteConfirmado = 'Tu aporte quedó registrado';
  // H6.S2.M9: espera honesta (regla 91.3): no está pagado hasta que el servidor lo confirma.
  static const aporteEnProceso = 'Tu aporte está en proceso';
  static const aporteEnProcesoDetalle =
      'Todavía no está confirmado: cuenta como pagado cuando la pasarela lo confirma. No hace falta que pagues de nuevo; te avisamos apenas se acredite.';
  static const aporteParcial = 'Registramos una parte de tu aporte';
  static String aporteParcialDetalle(String importe) =>
      'Todavía falta $importe para completar la cuota.';
  static const pasoPedidoRegistrado = 'Pedido registrado';
  static const pasoConfirmaLaPasarela = 'Confirma la pasarela';
  static const pasoAporteAcreditado = 'Aporte acreditado';
  static const aporteDelPeriodo = 'Aporte de este período';
  static const loFijaElReglamento = 'Lo fija el reglamento de tu grupo.';
  static const seCobraDelSaldo =
      'Se paga con el saldo de tu billetera. Cobramos solo lo que queda pendiente de esta cuota.';
  static const pagoYaRegistrado =
      'Ya habíamos registrado este pago: no se cobró dos veces.';

  // Entrega (CU-22)
  static const tituloEntrega = 'Recibir el fondo';
  static const cuentaDestino = 'Cuenta de destino';
  static const solicitarEntrega = 'Solicitar la entrega';
  static const entregaEnCurso = 'Tu entrega está en curso.';

  // Mora / incumplimiento — SIEMPRE en hechos, nunca en probabilidad
  static const tituloMora = 'Estado de tu aporte';
  static const tituloMisGrupos = 'Tus grupos';
  // Las dos partes de «Grupos», con su tope (2026-10-20).
  static String seccionOrganizas(int n, int? tope) =>
      tope == null ? 'Organizás · $n' : 'Organizás · $n de $tope';
  static String seccionParticipas(int n, int? tope) =>
      tope == null ? 'Participás · $n' : 'Participás · $n de $tope';
  static const sinGruposOrganizados = 'Todavía no organizás ningún grupo.';
  static const sinGruposParticipados = 'Todavía no participás en otros grupos.';
  static const saludoMisGrupos = 'Pasanakus';
  static const etiquetaAportePorPeriodo = 'Aporte por período';
  static const verEstadoDelGrupo = 'Ver el estado del grupo';
  static const grupoSinNombre = 'Grupo';
  static const organizasEsteGrupo = 'Organizás este grupo';
  static const participasEnEsteGrupo = 'Participás en este grupo';
  static String diasDesdeVencimiento(int dias) => dias <= 0
      ? 'Tu aporte vence hoy.'
      : 'Tu aporte está a $dias día${dias == 1 ? '' : 's'} de su plazo, vencido el';
  static const comoRegularizar = 'Cómo regularizar';
  static const alDia = 'Estás al día con este grupo.';
  static const sinParticipacion =
      'Todavía no participás en ningún grupo. Unite con el QR o el enlace que te mandó el organizador, u organizá uno con tu gente.';
  static const sinRestriccion = 'No tenés restricciones vigentes.';
  static const pagarParaLevantar = 'Pagar mi cuota';
  // Tarjeta de aporte (ADR-053): cada cifra con su nombre a la vista.
  static const alDiaTitulo = 'Estás al día';
  static const etiquetaDeudaVigente = 'Deuda vigente con el grupo';
  static const etiquetaPorAportar = 'Por aportar este período';
  static const etiquetaObligacionesAbiertas = 'Obligaciones abiertas';
  static const tituloRestriccion = 'Tenés una restricción vigente';
  static String levantaRestriccion(String monto) =>
      'Se levanta pagando $monto.';
  static const restriccionSinMonto =
      'No figura un monto pendiente para levantarla.';
  static const tituloMiPuntaje = 'Tu puntaje de reputación';
  static const tituloSinHistorial = 'Recién empezás';
  static const etiquetaPuntaje = 'Tu puntaje';
  static const etiquetaNivel = 'Tu nivel';
  static const origenDelPuntaje =
      'Lo calculamos a partir de tu historial en AportaYa.';
  static const sinHistorial =
      'Todavía no tenés historial suficiente para un puntaje — no es una sanción, es que recién empezás.';

  // Transparencia (CU-72/73)
  static const tituloTransparencia = 'Transparencia del grupo';
  static const cadenaVerificada = 'La cadena de bloques del grupo verifica.';
  static const cadenaRota =
      'La cadena no verifica desde el bloque señalado. Es un hallazgo, se escaló.';
  static const verificarCadena = 'Verificar la cadena';

  // Reclamo (CU-52/53)
  static const tituloReclamo = 'Hacer un reclamo';
  static const numeroDeReclamo = 'Reclamo número';
  static const fechaLimiteReclamo = 'Fecha límite de respuesta';
  static const segundaInstanciaDisponible =
      'Si no estás conforme con la respuesta, podés pedir una segunda instancia, y después acudir a la ASFI.';
  static const enviarReclamo = 'Enviar reclamo';
  static const motivoDelReclamo = 'Contanos qué pasó';
  static const contratoPendienteHueco =
      'Todavía no podemos enviar tu reclamo: el contrato de esta operación no está publicado. Contactá a soporte.';

  // Mercado / D-20
  static const topeDelMercado =
      'Este grupo está a punto de superar el 5 % del mercado permitido.';
  static const puntajeInsuficiente =
      'Tu puntaje no alcanza el mínimo para ver este mercado.';
  static const verTuNivel = 'Ver tu nivel';

  // Comunes
  static const volverAIntentar = 'Volver a intentar';
  static const cargando = 'Cargando…';
}
