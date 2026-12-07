import 'dart:convert';

import 'lectura_json.dart';

export 'lectura_json.dart';

/// Los marcos de `aportaya.chat.v1` (`tiempo-real-v1.md`). El servidor manda campos
/// en lista blanca; el cliente **tolera** un `tipo` que no conoce (lo ignora: una
/// versión menor del servidor no puede tumbar la app) pero no un marco ilegible.
sealed class MarcoDelServidor {
  const MarcoDelServidor();
}

class MarcoListo extends MarcoDelServidor {
  const MarcoListo(this.servidor);
  final String servidor;
}

class MarcoAck extends MarcoDelServidor {
  const MarcoAck({
    required this.idCliente,
    required this.mensajeId,
    required this.secuencia,
    required this.version,
    required this.repetido,
  });
  final String idCliente;
  final String mensajeId;
  final int secuencia;
  final int version;
  final bool repetido;
}

class MarcoEvento extends MarcoDelServidor {
  const MarcoEvento(this.evento);
  final EventoDeConversacion evento;
}

class MarcoEscribiendo extends MarcoDelServidor {
  const MarcoEscribiendo(this.conversacionId, this.lado);
  final String conversacionId;
  final Lado lado;
}

class MarcoResincronizar extends MarcoDelServidor {
  const MarcoResincronizar(this.conversacionId, this.motivo);
  final String conversacionId;
  final String motivo;
}

/// `error`: el socket sigue abierto. El `mensaje` del servidor **no** se muestra
/// (regla 95.2.3): la pantalla traduce el [codigo].
class MarcoError extends MarcoDelServidor {
  const MarcoError(this.codigo, {this.idCliente});
  final String codigo;
  final String? idCliente;
}

class MarcoPing extends MarcoDelServidor {
  const MarcoPing(this.n);
  final int n;
}

class MarcoDesconocido extends MarcoDelServidor {
  const MarcoDesconocido(this.tipo);
  final String tipo;
}

T _campo<T>(Json j, String clave) {
  final v = j[clave];
  if (v is T) return v;
  throw FormatException('Marco roto: «$clave» falta o no es $T');
}

/// Lanza `FormatException` si el texto no es un objeto JSON con `tipo`.
MarcoDelServidor decodificarMarco(String texto) {
  final Object? crudo = jsonDecode(texto);
  if (crudo is! Json) throw const FormatException('Marco que no es objeto');
  final tipo = _campo<String>(crudo, 'tipo');
  switch (tipo) {
    case 'listo':
      return MarcoListo(_campo<String>(crudo, 'servidor'));
    case 'ack':
      return MarcoAck(
        idCliente: _campo<String>(crudo, 'idCliente'),
        mensajeId: _campo<String>(crudo, 'mensajeId'),
        secuencia: _campo<int>(crudo, 'secuencia'),
        version: _campo<int>(crudo, 'version'),
        repetido: _campo<bool>(crudo, 'repetido'),
      );
    case 'evento':
      return MarcoEvento(eventoDesde(crudo));
    case 'escribiendo':
      return MarcoEscribiendo(
        _campo<String>(crudo, 'conversacionId'),
        Lado.desde(crudo['lado']),
      );
    case 'resincronizar':
      return MarcoResincronizar(
        _campo<String>(crudo, 'conversacionId'),
        _campo<String>(crudo, 'motivo'),
      );
    case 'error':
      return MarcoError(
        _campo<String>(crudo, 'codigo'),
        idCliente: crudo['idCliente'] as String?,
      );
    case 'ping':
      return MarcoPing(_campo<int>(crudo, 'n'));
    default:
      return MarcoDesconocido(tipo);
  }
}

/// Marcos del cliente: solo los campos del protocolo (el servidor rechaza los demás
/// con `AP-RT-01`).
abstract final class MarcosDelCliente {
  static String autenticar(
    String boleto,
    List<({String conversacionId, int version})> reanudar,
  ) => jsonEncode({
    'tipo': 'autenticar',
    'boleto': boleto,
    'reanudar': [
      for (final r in reanudar.take(200))
        {'conversacionId': r.conversacionId, 'version': r.version},
    ],
  });

  /// [mensaje] es el mismo cuerpo que `EntradaMensaje` del REST.
  static String enviar(String conversacionId, Json mensaje) => jsonEncode({
    'tipo': 'enviar',
    'conversacionId': conversacionId,
    'mensaje': mensaje,
  });

  static String leido(String conversacionId, int hastaSecuencia) => jsonEncode({
    'tipo': 'leido',
    'conversacionId': conversacionId,
    'hastaSecuencia': hastaSecuencia,
  });

  static String escribiendo(String conversacionId) =>
      jsonEncode({'tipo': 'escribiendo', 'conversacionId': conversacionId});

  static String pong(int n) => jsonEncode({'tipo': 'pong', 'n': n});
}
