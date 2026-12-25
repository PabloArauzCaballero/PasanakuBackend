import 'dart:async';
import 'dart:convert';

import '../../../dominio/puertos/canal_en_vivo.dart';
import '../../conversaciones/dominio/automata_de_conexion.dart';
import '../../conversaciones/dominio/fallos.dart' show ConEstadoHttp;

/// `ticketId: null` = se recuperó la conexión: puede haber cambiado cualquiera, y lo
/// que pasó durante el corte no se repite.
typedef Novedad = ({String? ticketId, int secuencia});

/// Los avisos de soporte (ADR-075 §3) sobre el mismo socket y el mismo autómata del
/// chat, con boleto de ámbito soporte. **Solo avisa**: el contenido se pide por REST.
/// Va aparte de `ConductorDelCanal` porque ese descarta los marcos que no son del chat.
class AvisosDeSoporte {
  AvisosDeSoporte({
    required this._canal,
    required this._pedirBoleto,
    AutomataDeConexion? automata,
    Future<void> Function(Duration)? esperar,
    this.silencioMaximo = const Duration(seconds: 60),
  }) : _automata = automata ?? AutomataDeConexion(),
       _esperar = esperar ?? Future<void>.delayed;

  final CanalEnVivo _canal;
  final Future<String> Function() _pedirBoleto;
  final AutomataDeConexion _automata;
  final Future<void> Function(Duration) _esperar;

  /// El servidor late cada 25 s: sin ningún marco en este tiempo, el socket murió.
  final Duration silencioMaximo;

  final _novedades = StreamController<Novedad>.broadcast();
  ConexionEnVivo? _conexion;
  bool _yaConecto = false;
  bool _cerrado = false;

  Stream<Novedad> get novedades => _novedades.stream;
  EstadoDeConexion get estado => _automata.estado;

  void iniciar() => _ejecutar(_automata.iniciar());

  Future<void> cerrar() async {
    if (_cerrado) return;
    _cerrado = true;
    _automata.detener();
    await _conexion?.cerrar();
    await _novedades.close();
  }

  void _ejecutar(Efecto efecto) {
    if (_cerrado) return;
    switch (efecto) {
      case PedirBoleto():
        unawaited(_pedir());
      case AbrirSocket(:final boleto):
        unawaited(_abrir(boleto));
      case Esperar(:final duracion):
        unawaited(
          _esperar(duracion).then((_) => _ejecutar(_automata.esperaCumplida())),
        );
      case Nada():
        break;
    }
  }

  Future<void> _pedir() async {
    Efecto siguiente;
    try {
      siguiente = _automata.boletoObtenido(await _pedirBoleto());
    } on Object catch (e) {
      siguiente = _automata.boletoFallido(
        e is ConEstadoHttp ? e.estadoHttp : null,
      );
    }
    _ejecutar(siguiente);
  }

  Future<void> _abrir(String boleto) async {
    final ConexionEnVivo conexion;
    try {
      conexion = await _canal.conectar();
    } on Object {
      return _ejecutar(_automata.cerrado(null));
    }
    if (_cerrado) return conexion.cerrar();
    _conexion = conexion;
    _ejecutar(_automata.abierto());
    // El boleto viaja en el primer marco, nunca en la URL (ADR-071).
    conexion.enviar(jsonEncode({'tipo': 'autenticar', 'boleto': boleto}));
    Timer? vigia;
    void vigilar() {
      vigia?.cancel();
      vigia = Timer(silencioMaximo, () => unawaited(conexion.cerrar(4000)));
    }

    vigilar();
    final escucha = conexion.marcos.listen((t) {
      vigilar();
      _alRecibir(t, conexion);
    });
    final cierre = await conexion.cerrada;
    vigia?.cancel();
    await escucha.cancel();
    _conexion = null;
    final segundos = int.tryParse(cierre.motivo ?? '');
    _ejecutar(
      _automata.cerrado(
        cierre.codigo,
        esperaIndicada: segundos == null || segundos <= 0
            ? null
            : Duration(seconds: segundos),
      ),
    );
  }

  void _alRecibir(String texto, ConexionEnVivo conexion) {
    if (_cerrado) return;
    final Object? marco;
    try {
      marco = jsonDecode(texto);
    } on FormatException {
      return; // marco ilegible: se ignora, el socket sigue
    }
    switch (marco) {
      case {'tipo': 'ping', 'n': final int n}:
        conexion.enviar(jsonEncode({'tipo': 'pong', 'n': n}));
      case {'tipo': 'listo'}:
        _ejecutar(_automata.listoRecibido());
        if (_yaConecto) _novedades.add((ticketId: null, secuencia: 0));
        _yaConecto = true;
      case {
        'tipo': 'novedad_soporte',
        'ticketId': final String id,
        'secuencia': final int s,
      }:
        _novedades.add((ticketId: id, secuencia: s));
    }
  }
}
