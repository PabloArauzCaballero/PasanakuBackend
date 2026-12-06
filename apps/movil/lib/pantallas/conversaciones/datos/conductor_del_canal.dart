import 'dart:async';

import '../../../dominio/puertos/canal_en_vivo.dart';
import '../dominio/automata_de_conexion.dart';
import '../dominio/fallos.dart';
import '../dominio/marcos.dart';

typedef ObtenerBoleto = Future<String> Function();
typedef Reanudar = List<({String conversacionId, int version})> Function();
typedef EsperarDuracion = Future<void> Function(Duration);

/// Ejecuta los efectos del [AutomataDeConexion] contra el [CanalEnVivo]: pide un
/// boleto nuevo por intento, lo manda en el **primer marco** con `reanudar`,
/// contesta `pong` y publica el resto de los marcos. El boleto nunca se guarda ni se
/// loguea (regla 90.2).
///
/// Vigila el silencio: el servidor manda `ping` de forma periódica, así que un
/// socket que no entrega ningún marco en [silencioMaximo] está medio muerto (red que
/// cambió sin avisar). Se cierra con 4000 y el autómata reconecta con boleto nuevo.
class ConductorDelCanal {
  ConductorDelCanal({
    required this._canal,
    required this._pedirBoleto,
    required this._reanudar,
    AutomataDeConexion? automata,
    EsperarDuracion? esperar,
    this.silencioMaximo = const Duration(seconds: 60),
  }) : _automata = automata ?? AutomataDeConexion(),
       _esperar = esperar ?? Future<void>.delayed;

  /// Sin ningún marco durante este tiempo, el socket se da por caído.
  final Duration silencioMaximo;

  final CanalEnVivo _canal;
  final ObtenerBoleto _pedirBoleto;
  final Reanudar _reanudar;
  final AutomataDeConexion _automata;
  final EsperarDuracion _esperar;
  final _marcos = StreamController<MarcoDelServidor>.broadcast();
  final _estados = StreamController<EstadoDeConexion>.broadcast();
  ConexionEnVivo? _conexion;

  /// Sube con cada `iniciar`/`detener`: un efecto de una vuelta vieja se descarta.
  int _vuelta = 0;

  Stream<MarcoDelServidor> get marcos => _marcos.stream;
  Stream<EstadoDeConexion> get estados => _estados.stream;
  EstadoDeConexion get estado => _automata.estado;

  void iniciar() {
    _vuelta++;
    _ejecutar(_automata.iniciar(), _vuelta);
  }

  /// Manda un marco si el canal está `listo`. Si no, devuelve `false` y quien envía
  /// usa el REST (el `idCliente` hace que no se duplique).
  bool enviar(String marco) {
    final c = _conexion;
    if (c == null || _automata.estado != EstadoDeConexion.listo) return false;
    c.enviar(marco);
    return true;
  }

  Future<void> detener() async {
    _vuelta++;
    _automata.detener();
    if (!_estados.isClosed) _estados.add(_automata.estado);
    await _conexion?.cerrar();
    _conexion = null;
  }

  Future<void> cerrarDelTodo() async {
    if (_marcos.isClosed) return;
    await detener();
    await _marcos.close();
    await _estados.close();
  }

  void _ejecutar(Efecto efecto, int vuelta) {
    if (vuelta != _vuelta) return;
    if (!_estados.isClosed) _estados.add(_automata.estado);
    switch (efecto) {
      case PedirBoleto():
        unawaited(_pedir(vuelta));
      case AbrirSocket(:final boleto):
        unawaited(_abrir(boleto, vuelta));
      case Esperar(:final duracion):
        unawaited(
          _esperar(
            duracion,
          ).then((_) => _ejecutar(_automata.esperaCumplida(), vuelta)),
        );
      case Nada():
        break;
    }
  }

  Future<void> _pedir(int vuelta) async {
    final Efecto siguiente;
    try {
      final boleto = await _pedirBoleto();
      if (vuelta != _vuelta) return;
      siguiente = _automata.boletoObtenido(boleto);
    } on Object catch (e) {
      if (vuelta != _vuelta) return;
      _ejecutar(
        _automata.boletoFallido(e is ConEstadoHttp ? e.estadoHttp : null),
        vuelta,
      );
      return;
    }
    _ejecutar(siguiente, vuelta);
  }

  Future<void> _abrir(String boleto, int vuelta) async {
    final ConexionEnVivo conexion;
    try {
      conexion = await _canal.conectar();
    } on Object {
      if (vuelta == _vuelta) _ejecutar(_automata.cerrado(null), vuelta);
      return;
    }
    if (vuelta != _vuelta) {
      await conexion.cerrar();
      return;
    }
    _conexion = conexion;
    _ejecutar(_automata.abierto(), vuelta);
    conexion.enviar(MarcosDelCliente.autenticar(boleto, _reanudar()));
    Timer? vigia;
    void vigilar() {
      vigia?.cancel();
      vigia = Timer(silencioMaximo, () {
        if (vuelta == _vuelta) unawaited(conexion.cerrar(4000));
      });
    }

    vigilar();
    final escucha = conexion.marcos.listen((t) {
      vigilar();
      _alRecibir(t, vuelta);
    });
    final cierre = await conexion.cerrada;
    vigia?.cancel();
    await escucha.cancel();
    if (vuelta != _vuelta) return;
    _conexion = null;
    _ejecutar(
      _automata.cerrado(cierre.codigo, esperaIndicada: _esperaIndicada(cierre)),
      vuelta,
    );
  }

  void _alRecibir(String texto, int vuelta) {
    if (vuelta != _vuelta) return;
    final MarcoDelServidor marco;
    try {
      marco = decodificarMarco(texto);
    } on FormatException {
      return; // marco ilegible: se ignora, el socket sigue
    }
    switch (marco) {
      case MarcoPing(:final n):
        _conexion?.enviar(MarcosDelCliente.pong(n));
      case MarcoListo():
        _ejecutar(_automata.listoRecibido(), vuelta);
        _marcos.add(marco);
      case MarcoDesconocido():
        break;
      default:
        _marcos.add(marco);
    }
  }

  /// 4429: el motivo del cierre trae los segundos a esperar (brecha B6 del PLAN).
  static Duration? _esperaIndicada(CierreDelCanal c) {
    if (c.codigo != 4429) return null;
    final s = int.tryParse(c.motivo ?? '');
    return s == null || s <= 0 ? null : Duration(seconds: s);
  }
}
