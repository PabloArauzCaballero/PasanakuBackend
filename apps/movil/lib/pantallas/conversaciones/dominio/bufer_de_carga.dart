import 'ordenador_de_eventos.dart';

/// Los eventos del canal en vivo que llegan mientras el hilo se carga por REST
/// (primera carga o `recargar`). Sin esto se pierden: todavía no hay estado al
/// que aplicarlos, y la carga puede no incluirlos (revisión R0 de #640, #5).
class BuferDeCarga {
  final _eventos = <EventoDeConversacion>[];
  var _abierto = false;

  /// Empieza una carga: desde acá, los eventos se guardan.
  void abrir() {
    _eventos.clear();
    _abierto = true;
  }

  /// `true` si lo guardó (hay una carga en curso); `false` si hay que aplicarlo ya.
  bool guardar(EventoDeConversacion e) {
    if (_abierto) _eventos.add(e);
    return _abierto;
  }

  /// Termina la carga. Devuelve, por el [ordenador] ya fijado en la versión de la
  /// carga, lo guardado que es posterior a ella (lo anterior ya vino por REST).
  LlegadaDeEvento cerrar(OrdenadorDeEventos ordenador) {
    _abierto = false;
    final aplicables = <EventoDeConversacion>[];
    int? hueco;
    for (final e in _eventos) {
      final l = ordenador.recibir(e);
      aplicables.addAll(l.aplicables);
      hueco = l.huecoDesde ?? hueco;
    }
    _eventos.clear();
    return LlegadaDeEvento(aplicables, huecoDesde: hueco);
  }

  /// La carga falló: lo guardado se descarta (el próximo intento recarga todo).
  void descartar() {
    _abierto = false;
    _eventos.clear();
  }
}
