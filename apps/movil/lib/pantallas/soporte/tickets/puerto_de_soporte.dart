import 'dart:typed_data';

import 'ticket.dart';

/// El puerto de soporte: las operaciones de CU-160 que usa la app.
abstract interface class ApiDeSoporte {
  Future<AtencionDeSoporte> consultarAtencion();
  Future<Ticket> abrirTicket({
    required String idCliente,
    required CategoriaDeTicket categoria,
    required String asunto,
    required String descripcion,
    ReferenciaDeTicket? referencia,
  });
  Future<PaginaDeTickets> listarMisTickets({String? cursor});
  Future<Ticket> verMiTicket(String id);
  Future<PaginaDelHilo> listarMensajes(String id, {int? antes, int? despues});
  Future<MensajeDeTicket> escribir(
    String id, {
    required String idCliente,
    String? texto,
    String? adjuntoId,
  });
  Future<String> subirFoto(String id, List<int> bytes);
  Future<Uint8List> verFoto(String id, String adjuntoId);
  Future<void> marcarLeido(String id, int hastaSecuencia);
  Future<Ticket> cerrar(String id);
  Future<Ticket> calificar(String id, int puntaje, {String? comentario});
  Future<String> emitirBoleto();
}
