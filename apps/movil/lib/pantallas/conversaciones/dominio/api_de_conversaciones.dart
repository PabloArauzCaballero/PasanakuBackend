import 'dart:typed_data';

import 'entrada_mensaje.dart';
import 'lectura_json.dart';

export 'entrada_mensaje.dart';
export 'fallos.dart';
export 'lectura_json.dart' show Json;
export 'modelo.dart';

/// Una página de la lista de chats (`PaginaDeConversaciones`).
class PaginaDeConversaciones {
  const PaginaDeConversaciones(this.elementos, {this.proximoCursor});
  final List<Conversacion> elementos;
  final String? proximoCursor;
}

/// El puerto REST del chat del cliente (`conversaciones.yaml` 0.1.0). Toda
/// operación falla solo con `FalloDelChat`; quien la usa nunca ve Dio ni JSON.
abstract interface class ApiDeConversaciones {
  Future<Conversacion> iniciarConversacion(
    String socioId, {
    String? publicacionId,
  });
  Future<PaginaDeConversaciones> listarMisConversaciones({String? cursor});
  Future<Conversacion> verConversacion(String conversacionId);
  Future<PaginaDeMensajes> listarMensajes(
    String conversacionId, {
    int? antesDeSecuencia,
    int? despuesDeSecuencia,
  });
  Future<Mensaje> enviarMensaje(String conversacionId, EntradaMensaje entrada);
  Future<Adjunto> subirAdjunto(
    String conversacionId, {
    required List<int> bytes,
    required String nombre,
    int? duracionMs,
  });
  Future<Uri> verAdjunto(String conversacionId, String adjuntoId);

  /// Los bytes de una foto o un audio, servidos con la sesión (ADR-034).
  Future<Uint8List> verContenidoDeAdjunto(
    String conversacionId,
    String adjuntoId,
  );
  Future<Mensaje> reaccionar(
    String conversacionId,
    String mensajeId,
    Reaccion r,
  );
  Future<void> quitarReaccion(String conversacionId, String mensajeId);
  Future<void> borrarMensaje(
    String conversacionId,
    String mensajeId,
    AlcanceDeBorrado alcance,
  );
  Future<void> denunciarMensaje(
    String conversacionId,
    String mensajeId,
    MotivoDenuncia motivo, {
    String? detalle,
  });
  Future<void> marcarLectura(String conversacionId, int hastaSecuencia);
  Future<({List<EventoDeConversacion> eventos, int ultimaVersion})>
  listarEventos(String conversacionId, int desdeVersion);
  Future<Conversacion> bloquear(String conversacionId);
  Future<Conversacion> desbloquear(String conversacionId);
  Future<PreferenciasDeConversacion> cambiarPreferencias(
    String conversacionId, {
    Silencio? silencio,
    bool? vistoDesactivado,
  });
  Future<bool> verVistoGlobalDesactivado();
  Future<bool> cambiarVistoGlobal({required bool desactivado});

  /// Boleto de un uso para el primer marco del socket. Nunca se guarda.
  Future<String> emitirBoleto();
}
