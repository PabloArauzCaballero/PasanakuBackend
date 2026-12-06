import 'dart:async';
import 'dart:io';

/// Servidor WebSocket local de prueba (doble declarado del canal en vivo, regla 65):
/// habla `aportaya.chat.v1` y deja que la prueba guíe cada conexión.
class ServidorWsDePrueba {
  ServidorWsDePrueba._(this._http, this.aceptaSubprotocolo);

  final HttpServer _http;
  final bool aceptaSubprotocolo;
  final _conexiones = StreamController<SocketDePrueba>();
  late final StreamIterator<SocketDePrueba> _siguientes = StreamIterator(
    _conexiones.stream,
  );

  static Future<ServidorWsDePrueba> levantar({
    bool aceptaSubprotocolo = true,
  }) async {
    final http = await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
    final s = ServidorWsDePrueba._(http, aceptaSubprotocolo);
    http.listen((pedido) async {
      // Sin `protocolSelector` el servidor no confirma ningún subprotocolo: así se
      // simula uno que no habla `aportaya.chat.v1`.
      final ws = await WebSocketTransformer.upgrade(
        pedido,
        protocolSelector: s.aceptaSubprotocolo
            ? (pedidos) => pedidos.firstWhere((p) => p == 'aportaya.chat.v1')
            : null,
      );
      s._conexiones.add(SocketDePrueba(ws, pedido.uri));
    });
    return s;
  }

  Uri get url => Uri.parse(
    'ws://127.0.0.1:${_http.port}/api/v1/conversaciones/tiempo-real',
  );

  Future<SocketDePrueba> siguiente() async {
    if (!await _siguientes.moveNext()) throw StateError('servidor cerrado');
    return _siguientes.current;
  }

  Future<void> apagar() => _http.close(force: true);
}

class SocketDePrueba {
  SocketDePrueba(this._ws, this.uri) {
    _ws.listen(
      (d) => _recibidos.add(d as String),
      onDone: () {
        if (!_cerrado.isCompleted) _cerrado.complete(_ws.closeCode ?? 0);
        unawaited(_recibidos.close());
      },
    );
  }

  final WebSocket _ws;
  final Uri uri;
  final _recibidos = StreamController<String>();
  late final StreamIterator<String> _it = StreamIterator(_recibidos.stream);

  Future<String> recibir() async {
    if (!await _it.moveNext()) throw StateError('socket cerrado');
    return _it.current;
  }

  void mandar(String marco) => _ws.add(marco);

  /// El código con que el cliente cerró (`null` si todavía está abierto).
  int? get codigoDeCierre => _ws.closeCode;

  Future<int> get cerradoPorElCliente => _cerrado.future;
  final _cerrado = Completer<int>();

  Future<void> cerrar(int codigo, [String? motivo]) =>
      _ws.close(codigo, motivo);
}
