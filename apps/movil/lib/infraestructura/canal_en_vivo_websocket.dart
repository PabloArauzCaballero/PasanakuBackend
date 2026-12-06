import 'dart:async';

import 'package:web_socket_channel/web_socket_channel.dart';

import '../dominio/puertos/canal_en_vivo.dart';

/// Adaptador de [CanalEnVivo] con `web_socket_channel` (Android, iOS y web).
class CanalEnVivoWebSocket implements CanalEnVivo {
  CanalEnVivoWebSocket(this.url, {this.tiempoDeApertura = _apertura});

  static const subprotocolo = 'aportaya.chat.v1';
  static const _apertura = Duration(seconds: 10);

  /// `wss://<host>/api/v1/conversaciones/tiempo-real`, sin datos en la query.
  final Uri url;
  final Duration tiempoDeApertura;

  @override
  Future<ConexionEnVivo> conectar() async {
    final canal = WebSocketChannel.connect(
      url,
      protocols: const [subprotocolo],
    );
    try {
      await canal.ready.timeout(tiempoDeApertura);
    } on Object {
      unawaited(canal.sink.close().catchError((Object _) {}));
      throw const CanalNoDisponible();
    }
    if (canal.protocol != subprotocolo) {
      // El cliente solo puede cerrar con 1000 o 3000–4999: 1002 lo manda el servidor.
      await canal.sink.close();
      throw const CanalNoDisponible();
    }
    return _Conexion(canal);
  }
}

class _Conexion implements ConexionEnVivo {
  _Conexion(this._canal) {
    _canal.stream.listen(
      (dato) {
        if (dato is String) _marcos.add(dato);
      },
      onError: (Object _) {},
      onDone: () {
        if (!_cierre.isCompleted) {
          _cierre.complete(
            CierreDelCanal(_canal.closeCode, _canal.closeReason),
          );
        }
        unawaited(_marcos.close());
      },
      cancelOnError: false,
    );
  }

  final WebSocketChannel _canal;
  final _marcos = StreamController<String>();
  final _cierre = Completer<CierreDelCanal>();

  @override
  Stream<String> get marcos => _marcos.stream;

  @override
  Future<CierreDelCanal> get cerrada => _cierre.future;

  @override
  void enviar(String marco) => _canal.sink.add(marco);

  @override
  Future<void> cerrar([int codigo = 1000]) => _canal.sink.close(codigo);
}
