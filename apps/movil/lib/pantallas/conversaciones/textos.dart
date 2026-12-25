import 'dominio/fallos.dart';
import 'dominio/catalogos.dart';

/// Los textos del chat del cliente (voz de AportaYa, voseo). Ningún texto del
/// servidor llega a la pantalla: los fallos se traducen por motivo.
abstract final class TextosDelChat {
  static const titulo = 'Mensajes';
  static String abrirMensajes(int sinLeer) => switch (sinLeer) {
    0 => 'Mensajes',
    1 => 'Mensajes, 1 sin leer',
    _ => 'Mensajes, $sinLeer sin leer',
  };
  static const cargando = 'Cargando tus mensajes';
  static const tituloVacio = 'Todavía no hablaste con ningún comercio';
  static const vacio =
      'Cuando le escribas a un comercio desde una oferta o desde su página, la conversación aparece acá.';
  static const irATienda = 'Ir a la tienda';
  static const escribirAlSocio = 'Enviar mensaje';
  static const verElProducto = 'Ver la oferta';
  static const abriendo = 'Abriendo la conversación';
  static const foto = 'Foto';
  static const instantanea = 'Instantánea';
  static const ubicacion = 'Ubicación';
  static const eliminado = 'Mensaje eliminado';
  static const retirado = 'Mensaje retirado por moderación';
  static const ayer = 'ayer';
  static const adjuntoEnCamino = 'Enviando adjunto';
  static const acciones = 'Acciones del mensaje';
  static const borrarParaMi = 'Borrar para mí';
  static const borrarParaTodos = 'Borrar para todos';
  static const denunciar = 'Denunciar';
  static const galeria = 'Foto de la galería';
  static const camara = 'Sacar una foto';
  static const ahoraNo = 'Ahora no';
  static const abrirAjustes = 'Abrir Ajustes';
  static const editar = 'Editar';
  static const descartar = 'Descartar';
  static const sinCamara = 'Falta el permiso de la cámara';
  static const sinCamaraDetalle =
      'Para sacar una foto, AportaYa necesita la cámara. Podés activarla en Ajustes, o elegir una foto de tu galería.';
  static const sinMicrofono = 'Falta el permiso del micrófono';
  static const sinMicrofonoDetalle =
      'Para grabar un audio, AportaYa necesita el micrófono. Podés activarlo en Ajustes, o escribir tu mensaje.';
  static const reintentar = 'Reintentar';
  static const ajustes = 'Ajustes de la conversación';
  static const ajustesDelChat = 'Ajustes de los mensajes';
  static const vistoGlobal = 'Mostrar «visto» en todos tus chats';
  static const vistoGlobalDetalle =
      'Si lo apagás, ningún socio ve cuándo leíste sus mensajes. Cada chat puede apagarlo por separado.';
  static const denunciarTitulo = '¿Por qué denunciás este mensaje?';
  static const detalleOpcional = 'Contanos más (opcional)';
  static const denunciaEnviada =
      'Gracias. Lo vamos a revisar; mientras tanto el mensaje queda en revisión.';
  static const motivos = {
    MotivoDenuncia.acoso: 'Acoso o insultos',
    MotivoDenuncia.fraude: 'Fraude o estafa',
    MotivoDenuncia.contenidoSexual: 'Contenido sexual',
    MotivoDenuncia.spam: 'Spam o publicidad',
    MotivoDenuncia.datosPersonales: 'Expone datos personales',
    MotivoDenuncia.otro: 'Otro motivo',
  };
  static const bloquear = 'Bloquear';
  static const bloquearDetalle =
      'No vas a recibir mensajes de este socio ni vas a poder escribirle.';
  static const bloqueadaPorElSocio =
      'El socio bloqueó esta conversación; solo él puede desbloquearla.';
  static const mostrarVisto = 'Mostrar «visto»';
  static const mostrarVistoDetalle =
      'Si lo apagás, el socio no ve cuándo leíste sus mensajes.';
  static const silenciar = 'Silenciar avisos';
  static const silencios = {
    Silencio.ninguno: 'No silenciar',
    Silencio.ochoHoras: '8 horas',
    Silencio.unaSemana: '1 semana',
    Silencio.siempre: 'Siempre',
  };
  static const enviarUbicacion = 'Enviar ubicación';
  static const miUbicacion = 'Usar mi ubicación';
  static const tocaElMapa = 'Tocá el mapa para marcar el punto.';
  static const etiquetaOpcional =
      'Texto (opcional), por ejemplo «puerta verde»';
  static const sinGps =
      'No pudimos leer tu ubicación. Marcá el punto tocando el mapa.';
  static const sinUbicacion = 'Falta el permiso de ubicación';
  static const sinUbicacionDetalle =
      'Para mandar dónde estás, AportaYa necesita la ubicación. Podés activarla en Ajustes, o marcar el punto en el mapa.';
  static const audioNoSuena =
      'No pudimos reproducir este audio. Probá de nuevo en un momento.';
  static const fotoNoCargo = 'No se pudo cargar la foto. Tocá para reintentar.';
  static String grabando(String transcurrido) => '$transcurrido de 5:00';
  static const cargandoHilo = 'Cargando la conversación';
  static const cargandoAnteriores = 'Cargando mensajes anteriores';
  static const cargandoMasChats = 'Cargando más chats';
  static const hiloVacio = 'Todavía no hay mensajes';
  static const hiloVacioDetalle =
      'Escribí tu consulta abajo. El socio te responde por acá.';
  static String quedan(int minutos) =>
      minutos <= 1 ? 'te queda menos de 1 min' : 'te quedan $minutos min';
  static String audio(String duracion) => 'Audio de $duracion';
  static String vos(String texto) => 'Vos: $texto';
}

/// Qué le decimos a la persona según lo que pasó, con qué puede hacer.
String mensajeDelFallo(
  MotivoDelFallo m, {
  Duration? reintentarEn,
}) => switch (m) {
  MotivoDelFallo.sinRed =>
    'No hay conexión. Lo que escribiste queda guardado; probá de nuevo cuando tengas señal.',
  MotivoDelFallo.sesionVencida =>
    'Tu sesión venció. Volvé a entrar para seguir conversando.',
  MotivoDelFallo.noEncontrada =>
    'Esta conversación ya no está disponible. Volvé a la lista de mensajes.',
  MotivoDelFallo.bloqueada =>
    'La conversación está bloqueada y no se pueden mandar mensajes. Revisá sus ajustes.',
  MotivoDelFallo.adjuntoNoDisponible =>
    'El archivo ya no está disponible. Volvé a adjuntarlo.',
  MotivoDelFallo.contenidoIncoherente =>
    'No pudimos mandar ese mensaje así. Revisalo y volvé a intentar.',
  MotivoDelFallo.adjuntoNoAdmitido =>
    'Ese archivo no se puede mandar: fotos JPG, PNG o WebP de hasta 10 MB y audios de hasta 5 minutos.',
  MotivoDelFallo.limiteDeEnvio =>
    'Mandaste muchos mensajes seguidos. Esperá ${reintentarEn?.inSeconds ?? 60} s y probá de nuevo.',
  MotivoDelFallo.fueraDeLaVentana =>
    'Ya pasó la hora para borrarlo para todos. Podés borrarlo solo para vos.',
  MotivoDelFallo.enRevision =>
    'Ese mensaje está en revisión y no se puede borrar por ahora.',
  MotivoDelFallo.soloElAutor =>
    'Solo quien lo mandó puede borrarlo para todos.',
  MotivoDelFallo.yaDenunciado => 'Ya denunciaste este mensaje.',
  MotivoDelFallo.noSeDenunciaElPropio => 'No podés denunciar un mensaje tuyo.',
  MotivoDelFallo.noReaccionable => 'A este mensaje no se le puede reaccionar.',
  MotivoDelFallo.bloqueoDelOtroLado =>
    'El socio bloqueó esta conversación; solo él puede desbloquearla.',
  MotivoDelFallo.versionFueraDelFeed =>
    'Hubo muchos cambios. Recargá la conversación para verlos.',
  MotivoDelFallo.socioNoVerificable =>
    'No pudimos confirmar al socio ahora. Probá de nuevo en un momento.',
  MotivoDelFallo.esTuPropioNegocio =>
    'Este negocio es tuyo: no podés escribirle como cliente. Los mensajes de tus clientes los ves en el portal del socio.',
  MotivoDelFallo.productoNoDisponible =>
    'Ese producto ya no está publicado en este negocio. Volvé a la tienda y elegí otro para consultar.',
  MotivoDelFallo.servicioNoDisponible =>
    'El chat no responde ahora. Probá de nuevo en un momento.',
  MotivoDelFallo.desconocido =>
    'Algo salió mal. Probá de nuevo; si sigue, contactá a soporte con la referencia.',
};
