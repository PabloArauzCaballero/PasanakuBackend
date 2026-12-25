import 'catalogos.dart';
import 'coordenada.dart';

export 'catalogos.dart';
export 'coordenada.dart';

/// Un adjunto (`Adjunto` del contrato). Nunca trae URL: se pide con `verAdjunto`,
/// que devuelve una temporal de 5 minutos.
class Adjunto {
  const Adjunto({
    required this.adjuntoId,
    required this.tipoDetectado,
    required this.bytes,
    this.duracionMs,
    this.ancho,
    this.alto,
  });

  final String adjuntoId;
  final String tipoDetectado;
  final int bytes;
  final int? duracionMs;
  final int? ancho;
  final int? alto;
}

/// Punto con etiqueta opcional (`Ubicacion`, D10).
class Ubicacion {
  const Ubicacion({required this.punto, this.etiqueta});
  final Coordenada punto;
  final String? etiqueta;
}

class ConteoDeReaccion {
  const ConteoDeReaccion(this.reaccion, this.cantidad, {required this.mia});
  final Reaccion reaccion;
  final int cantidad;
  final bool mia;
}

/// Un mensaje tal como lo devuelve el servidor (`Mensaje`).
class Mensaje {
  const Mensaje({
    required this.mensajeId,
    required this.conversacionId,
    required this.secuencia,
    required this.version,
    required this.lado,
    required this.esMio,
    required this.tipo,
    required this.estado,
    required this.enviadoEn,
    this.idCliente,
    this.texto,
    this.adjunto,
    this.ubicacion,
    this.entregado = false,
    this.visto = false,
    this.reacciones = const [],
  });

  final String mensajeId;
  final String conversacionId;
  final int secuencia;
  final int version;
  final String? idCliente;
  final Lado lado;
  final bool esMio;
  final TipoMensaje tipo;
  final String? texto;
  final Adjunto? adjunto;
  final Ubicacion? ubicacion;
  final EstadoMensaje estado;
  final bool entregado;
  final bool visto;
  final List<ConteoDeReaccion> reacciones;
  final DateTime enviadoEn;

  Mensaje con({
    EstadoMensaje? estado,
    bool? entregado,
    bool? visto,
    List<ConteoDeReaccion>? reacciones,
  }) {
    final nuevoEstado = estado ?? this.estado;
    final conContenido = nuevoEstado.tieneContenido;
    return Mensaje(
      mensajeId: mensajeId,
      conversacionId: conversacionId,
      secuencia: secuencia,
      version: version,
      idCliente: idCliente,
      lado: lado,
      esMio: esMio,
      tipo: tipo,
      // Un borrado o retirado deja de tener contenido también en el dispositivo.
      texto: conContenido ? texto : null,
      adjunto: conContenido ? adjunto : null,
      ubicacion: conContenido ? ubicacion : null,
      estado: nuevoEstado,
      entregado: entregado ?? this.entregado,
      visto: visto ?? this.visto,
      reacciones: conContenido ? (reacciones ?? this.reacciones) : const [],
      enviadoEn: enviadoEn,
    );
  }
}

class PreferenciasDeConversacion {
  const PreferenciasDeConversacion({
    this.silencio = Silencio.ninguno,
    this.silenciadaHasta,
    this.vistoDesactivado = false,
  });

  final Silencio silencio;
  final DateTime? silenciadaHasta;
  final bool vistoDesactivado;
}

/// Una conversación de la lista o del encabezado del hilo (`Conversacion`).
class Conversacion {
  const Conversacion({
    required this.conversacionId,
    required this.socioId,
    required this.nombreSocio,
    required this.nombreCliente,
    required this.miLado,
    required this.activa,
    required this.bloqueadaPorMi,
    required this.bloqueadaPorElOtroLado,
    required this.ultimaSecuencia,
    required this.ultimaVersion,
    required this.noLeidos,
    required this.creadaEn,
    this.logoSocioUrl,
    this.publicacionOrigenId,
    this.preferencias = const PreferenciasDeConversacion(),
    this.ultimoMensaje,
    this.ultimoMensajeEn,
  });

  final String conversacionId;
  final String socioId;
  final String nombreSocio;
  final String? logoSocioUrl;

  /// El producto desde el que se inició, si fue desde uno.
  final String? publicacionOrigenId;
  final String nombreCliente;
  final Lado miLado;
  final bool activa;
  final bool bloqueadaPorMi;
  final bool bloqueadaPorElOtroLado;
  final PreferenciasDeConversacion preferencias;
  final int ultimaSecuencia;
  final int ultimaVersion;
  final int noLeidos;
  final Mensaje? ultimoMensaje;
  final DateTime? ultimoMensajeEn;
  final DateTime creadaEn;

  bool get bloqueada => bloqueadaPorMi || bloqueadaPorElOtroLado;
}

/// Una página de mensajes (`PaginaDeMensajes`): del más viejo al más nuevo.
class PaginaDeMensajes {
  const PaginaDeMensajes(
    this.elementos, {
    required this.hayAnteriores,
    required this.hayPosteriores,
  });
  final List<Mensaje> elementos;
  final bool hayAnteriores;
  final bool hayPosteriores;
}

/// Un evento del feed (`EventoDeConversacion`), del socket o de
/// `listarEventosDeConversacion`.
class EventoDeConversacion {
  const EventoDeConversacion({
    required this.conversacionId,
    required this.version,
    required this.tipo,
    required this.ocurridoEn,
    this.mensajeId,
    this.mensaje,
    this.datos = const {},
  });

  final String conversacionId;
  final int version;
  final TipoEvento tipo;
  final String? mensajeId;
  final Mensaje? mensaje;
  final Map<String, Object?> datos;
  final DateTime ocurridoEn;
}
