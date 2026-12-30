import 'ticket.dart';

/// Los textos de pedir ayuda y reclamar (CU-160, CU-52), en voz de marca.
abstract final class TextosDeTickets {
  // Entradas desde Ayuda
  static const hablar = 'Hablar con AportaYa';
  static const escribinos = 'Escribinos';
  static const pedirAyuda = 'Pedir ayuda';
  static const pedirAyudaDetalle =
      'Contanos qué te pasa y seguimos la conversación en la app.';
  static const misTickets = 'Mis tickets';
  static const misTicketsDetalle = 'Lo que ya nos consultaste y su respuesta.';
  static const reclamar = 'Hacer un reclamo formal';
  static const reclamarDetalle =
      'Queda registrado con un número y un plazo de respuesta que fija la norma.';
  static const misReclamos = 'Mis reclamos';
  static const misReclamosDetalle =
      'En qué está cada uno y qué te respondimos.';

  // Lista
  static const cargandoTickets = 'Cargando tus tickets';
  static const sinTicketsTitulo = 'Todavía no nos consultaste nada';
  static const sinTickets =
      'Cuando pidas ayuda, la conversación con soporte queda acá.';
  static const verMas = 'Ver más tickets';
  static String sinLeer(int n) =>
      n == 1 ? '1 mensaje nuevo' : '$n mensajes nuevos';

  // Nuevo
  static const tema = '¿Sobre qué es?';
  static const temaEjemplo = 'Elegí un tema';
  static const temaAyuda = 'Nos sirve para que te conteste quien corresponde.';
  static const asunto = 'En pocas palabras';
  static const asuntoEjemplo = 'Mi pago no aparece';
  static const descripcion = 'Contanos qué pasó';
  static const descripcionAyuda =
      'Cuándo fue y qué esperabas que pasara. No escribas tu contraseña ni códigos: nunca te los vamos a pedir.';
  static const faltaTema = 'Elegí un tema.';
  static const faltaAsunto = 'Escribí al menos 3 letras.';
  static const faltaDescripcion = 'Contanos qué pasó.';
  static const enviarTicket = 'Enviar a soporte';
  static const fotoDespues =
      'Si tenés una foto o una captura, la podés mandar en la conversación.';
  static String sobre(String tipo) => switch (tipo) {
    'MOVIMIENTO' => 'Sobre un movimiento de tu billetera',
    'GRUPO' => 'Sobre tu pasanaku',
    'COMPRA' => 'Sobre una compra',
    _ => 'Sobre una operación tuya',
  };
  static const sobreDetalle =
      'Ya le decimos a soporte cuál es: no hace falta que copies ningún número.';
  static const quitarReferencia = 'Consultar por otra cosa';
  static const prefieroReclamar = '¿Querés dejar un reclamo formal?';
  static const prefieroReclamarDetalle =
      'Esto es una consulta: la seguimos conversando. Un reclamo formal lleva número y plazo de respuesta.';

  // Hilo
  static const cargandoHilo = 'Cargando la conversación';
  static const soporte = 'Soporte';
  static const vos = 'Vos';
  static const escribir = 'Escribí tu mensaje';
  static const adjuntar = 'Adjuntar una foto';
  static const enviar = 'Enviar mensaje';
  static const enviando = 'Enviando';
  static const fotosNoDisponibles =
      'No pudimos abrir tus fotos. Revisá que la app tenga permiso para verlas.';
  static const fotoLista = 'Foto lista para enviar';
  static const quitarFoto = 'Quitar la foto';
  static const foto = 'Foto';
  static const fotoNoCargo =
      'No pudimos mostrar la foto. Tocá para reintentar.';
  static const anteriores = 'Ver mensajes anteriores';
  static const cerrar = 'Ya está, cerrar';
  static const cerrarTitulo = '¿Cerramos este ticket?';
  static const cerrarDetalle =
      'No vas a poder escribir más acá. Si después necesitás algo, abrís uno nuevo.';
  static const cerrarConfirmar = 'Cerrar ticket';
  static const abrirOtro = 'Pedir ayuda de nuevo';

  // Reclamo de entrega de un negocio (CU-162)
  static const reclamoDice = 'Lo que dice el negocio';
  static const reclamoImporte = 'Dinero retenido de tu compra';
  static const reclamoContesta = 'Contanos qué pasó con tu compra';
  static String reclamoHasta(String cuando) =>
      'Escribinos acá hasta el $cuando. Mientras tanto el dinero sigue retenido y no podés cancelar la compra. Si la recibiste, mostrale el código al negocio.';
  static const reclamoRevision = 'Estamos revisando lo que dijeron los dos';
  static const reclamoRetenido =
      'Lo decide el equipo. Hasta entonces el dinero sigue retenido y no podés cancelar la compra.';
  static const reclamoNegocio = 'Lo resolvimos a favor del negocio';
  static const reclamoNegocioDetalle =
      'El pago al negocio se está procesando. En la conversación te contamos por qué.';
  static const reclamoCliente = 'Lo resolvimos a tu favor';
  static const reclamoClienteDetalle =
      'El dinero de la compra vuelve a tu billetera. Puede tardar unos minutos en verse disponible.';
  static const reclamoCerrado = 'La entrega se confirmó con tu código';
  static const reclamoCerradoDetalle =
      'El reclamo del negocio quedó cerrado: no tenés que hacer nada.';

  static ({String titulo, String detalle}) aviso(
    EstadoDeTicket e,
    AtencionDeSoporte? atencion,
  ) => switch (e) {
    EstadoDeTicket.abierto => (
      titulo: 'Recibimos tu consulta',
      detalle: atencion == null
          ? 'Te respondemos acá apenas la tome alguien del equipo.'
          : cuandoContesta(atencion),
    ),
    EstadoDeTicket.esperandoPersona => (
      titulo: 'Necesitamos algo más de vos',
      detalle: 'Contestanos acá para poder seguir.',
    ),
    EstadoDeTicket.resuelto => (
      titulo: 'Lo dimos por resuelto',
      detalle: 'Si no quedó bien, escribinos acá y lo volvemos a abrir.',
    ),
    EstadoDeTicket.cerrado => (
      titulo: 'Este ticket está cerrado',
      detalle: 'Podés leerlo cuando quieras. Para algo nuevo, abrí otro.',
    ),
    _ => (
      titulo: 'Lo está viendo alguien del equipo',
      detalle: 'Te respondemos por acá.',
    ),
  };

  static const encuesta = '¿Cómo te atendimos?';
  static const encuestaFalta = 'Elegí de una a cinco estrellas.';
  static const encuestaComentario = 'Contanos más (opcional)';
  static const encuestaAyuda = 'Lo lee el equipo de soporte.';
  static const encuestaEnviar = 'Enviar calificación';
  static const encuestaGracias = 'Gracias por contarnos';
  static String encuestaDiste(int n) =>
      'Calificaste la atención con $n de 5 ${n == 1 ? 'estrella' : 'estrellas'}.';

  static const _dias = {
    'LUNES': 'lunes',
    'MARTES': 'martes',
    'MIERCOLES': 'miércoles',
    'JUEVES': 'jueves',
    'VIERNES': 'viernes',
    'SABADO': 'sábado',
    'DOMINGO': 'domingo',
  };

  static String horario(AtencionDeSoporte a) {
    final d = [for (final x in a.dias) _dias[x] ?? x.toLowerCase()];
    final orden = _dias.keys.toList();
    final indices = [for (final x in a.dias) orden.indexOf(x)];
    final seguidos =
        d.length > 2 && indices.last - indices.first == d.length - 1;
    final dias = d.length == 1
        ? d.first
        : seguidos
        ? '${d.first} a ${d.last}'
        : '${d.take(d.length - 1).join(', ')} y ${d.last}';
    return 'Atendemos de $dias, de ${a.desde} a ${a.hasta}.';
  }

  static String cuandoContesta(AtencionDeSoporte a) {
    final m = a.primeraRespuestaMinutos;
    final plazo = m < 60
        ? '$m minutos'
        : m < 120
        ? '1 hora'
        : '${m ~/ 60} horas';
    final cierre = a.abiertoAhora
        ? ''
        : ' Ahora está cerrado: la vemos al abrir.';
    return '${horario(a)} La primera respuesta llega en hasta $plazo de atención.$cierre';
  }
}
