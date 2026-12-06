import 'dart:async';
import 'dart:math';

import 'api_de_conversaciones.dart';

export 'api_de_conversaciones.dart';

typedef GenerarId = String Function();
typedef Esperar = Future<void> Function(Duration);

/// Un envío que todavía no confirmó el servidor. Lleva la [entrada] completa: si
/// falla, lo escrito sigue acá (regla 95.3.3) y se puede reintentar o recuperar.
class EnvioPendiente {
  const EnvioPendiente(this.entrada, {this.fallo, this.intentos = 0});
  final EntradaMensaje entrada;
  final FalloDelChat? fallo;
  final int intentos;

  String get idCliente => entrada.idCliente;
  bool get fallido => fallo != null;
}

/// La cola de envío de **una** conversación. El `idCliente` se genera **antes** del
/// primer intento y es el mismo en cada reintento (automático o manual), así el
/// servidor devuelve el mismo mensaje con 200 en vez de duplicarlo (CU-152).
///
/// Reintenta sola solo lo reintentable (sin red, 429 con `Retry-After`, 503) hasta
/// [maxAutomaticos]; lo demás (409 bloqueada, 422) queda `fallido` sin perder nada.
class ColaDeEnvio {
  ColaDeEnvio({
    required this.conversacionId,
    required this._api,
    GenerarId? generarId,
    Esperar? esperar,
    this.maxAutomaticos = 3,
  }) : _generarId = generarId ?? uuidV4,
       _esperar = esperar ?? Future<void>.delayed;

  final String conversacionId;
  final ApiDeConversaciones _api;
  final GenerarId _generarId;
  final Esperar _esperar;
  final int maxAutomaticos;

  final _pendientes = <String, EnvioPendiente>{};
  final _cambios = StreamController<List<EnvioPendiente>>.broadcast();
  final _confirmados = StreamController<Mensaje>.broadcast();

  /// Los envíos en curso o fallidos, en el orden en que se escribieron.
  List<EnvioPendiente> get pendientes => List.unmodifiable(_pendientes.values);
  Stream<List<EnvioPendiente>> get cambios => _cambios.stream;

  /// Los mensajes que el servidor confirmó (el hilo los aplica por versión).
  Stream<Mensaje> get confirmados => _confirmados.stream;

  /// Arma la entrada con un `idCliente` nuevo y la manda.
  Future<void> enviar({
    required TipoMensaje tipo,
    String? texto,
    String? adjuntoId,
    Ubicacion? ubicacion,
  }) {
    final entrada = EntradaMensaje(
      idCliente: _generarId(),
      tipo: tipo,
      texto: texto,
      adjuntoId: adjuntoId,
      ubicacion: ubicacion,
    );
    _poner(EnvioPendiente(entrada));
    return _intentar(entrada.idCliente);
  }

  /// Reintento manual: la **misma** entrada, el **mismo** `idCliente`.
  Future<void> reintentar(String idCliente) {
    final p = _pendientes[idCliente];
    if (p == null || !p.fallido) return Future.value();
    _poner(EnvioPendiente(p.entrada, intentos: 0));
    return _intentar(idCliente);
  }

  /// Saca un envío fallido y devuelve lo escrito para volver a editarlo.
  EntradaMensaje? recuperar(String idCliente) {
    final p = _pendientes.remove(idCliente);
    if (p != null) _publicar();
    return p?.entrada;
  }

  /// El servidor ya tiene este envío: llegó su eco (por el canal en vivo o por
  /// REST) con el mismo `idCliente`. Sale de la cola y su reintento se corta,
  /// aunque el POST todavía no haya respondido o haya respondido con un fallo.
  void confirmadoPorEco(String idCliente) {
    if (_pendientes.remove(idCliente) != null) _publicar();
  }

  Future<void> _intentar(String idCliente) async {
    while (true) {
      final p = _pendientes[idCliente];
      if (p == null) return;
      try {
        final m = await _api.enviarMensaje(conversacionId, p.entrada);
        _pendientes.remove(idCliente);
        _publicar();
        if (!_confirmados.isClosed) _confirmados.add(m);
        return;
      } on FalloDelChat catch (f) {
        // Ya confirmado por eco (o recuperado para editar): nada que reintentar.
        if (!_pendientes.containsKey(idCliente)) return;
        final intentos = p.intentos + 1;
        if (!f.motivo.reintentable || intentos >= maxAutomaticos) {
          _poner(EnvioPendiente(p.entrada, fallo: f, intentos: intentos));
          return;
        }
        _poner(EnvioPendiente(p.entrada, intentos: intentos));
        await _esperar(f.reintentarEn ?? Duration(seconds: 1 << intentos));
      }
    }
  }

  void _poner(EnvioPendiente p) {
    _pendientes[p.idCliente] = p;
    _publicar();
  }

  void _publicar() {
    if (!_cambios.isClosed) _cambios.add(pendientes);
  }

  Future<void> cerrar() async {
    await _cambios.close();
    await _confirmados.close();
  }
}

/// UUID v4 con azar seguro (el `idCliente` del contrato es `format: uuid`).
String uuidV4([Random? azar]) {
  final r = azar ?? Random.secure();
  final b = List<int>.generate(16, (_) => r.nextInt(256));
  b[6] = (b[6] & 0x0f) | 0x40;
  b[8] = (b[8] & 0x3f) | 0x80;
  final h = b.map((x) => x.toRadixString(16).padLeft(2, '0')).join();
  return '${h.substring(0, 8)}-${h.substring(8, 12)}-${h.substring(12, 16)}-'
      '${h.substring(16, 20)}-${h.substring(20)}';
}
