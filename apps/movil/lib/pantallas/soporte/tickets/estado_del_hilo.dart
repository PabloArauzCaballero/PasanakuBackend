import 'ticket.dart';

/// Un ticket y lo que se cargó de su conversación.
class EstadoDelHiloDeSoporte {
  const EstadoDelHiloDeSoporte(
    this.ticket,
    this.mensajes, {
    this.hayAnteriores = false,
  });
  final Ticket ticket;

  /// En orden de secuencia, sin repetidos.
  final List<MensajeDeTicket> mensajes;
  final bool hayAnteriores;

  /// La última **sin huecos**: desde ahí se pide lo nuevo. Si se agregó el mensaje
  /// propio y soporte había escrito en el medio, el hueco se vuelve a pedir.
  int get ultima {
    if (mensajes.isEmpty) return 0;
    var s = mensajes.first.secuencia;
    for (final m in mensajes.skip(1)) {
      if (m.secuencia != s + 1) break;
      s++;
    }
    return s;
  }

  EstadoDelHiloDeSoporte con(
    Iterable<MensajeDeTicket> nuevos, {
    Ticket? ticket,
    bool? hayAnteriores,
  }) {
    final porSecuencia = {
      for (final m in [...mensajes, ...nuevos]) m.secuencia: m,
    };
    return EstadoDelHiloDeSoporte(ticket ?? this.ticket, [
      for (final s in porSecuencia.keys.toList()..sort()) porSecuencia[s]!,
    ], hayAnteriores: hayAnteriores ?? this.hayAnteriores);
  }
}
