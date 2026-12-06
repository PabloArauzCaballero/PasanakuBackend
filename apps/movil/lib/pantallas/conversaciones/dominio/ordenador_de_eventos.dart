import 'dart:collection';

import 'modelo.dart';

export 'modelo.dart';

/// Qué hacer con un evento que llega del socket (regla del cliente de
/// `tiempo-real-v1.md`).
enum DecisionDeVersion { aplicar, pedirHueco, descartar }

/// `version == local + 1` aplica; `version > local + 1` pide el hueco por REST;
/// `version <= local` es un repetido y se descarta.
DecisionDeVersion decidirVersion({required int local, required int llegada}) {
  if (llegada <= local) return DecisionDeVersion.descartar;
  if (llegada == local + 1) return DecisionDeVersion.aplicar;
  return DecisionDeVersion.pedirHueco;
}

/// Resultado de entregar un evento al ordenador.
class LlegadaDeEvento {
  const LlegadaDeEvento(this.aplicables, {this.huecoDesde});

  /// Eventos listos para aplicar, en orden de versión y sin repetidos.
  final List<EventoDeConversacion> aplicables;

  /// Si no es `null`, hay que pedir `listarEventosDeConversacion(desdeVersion:)`
  /// con este valor. Se informa **una vez** por hueco: el mismo hueco no se pide dos
  /// veces mientras siga abierto.
  final int? huecoDesde;
}

/// **Dedupe por (conversación, versión)** y orden estricto, para todas las
/// conversaciones del dispositivo. Lo que llega adelantado se guarda (máximo
/// [maximoAdelantados] por conversación) hasta que el hueco se llene; nunca se
/// muestra una versión antes que la anterior.
class OrdenadorDeEventos {
  OrdenadorDeEventos({this.maximoAdelantados = 500});

  final int maximoAdelantados;
  final _versiones = <String, int>{};
  final _adelantados = <String, SplayTreeMap<int, EventoDeConversacion>>{};
  final _huecoPedido = <String, int>{};

  /// La última versión aplicada en el dispositivo (0 si no hay nada).
  int versionDe(String conversacionId) => _versiones[conversacionId] ?? 0;

  /// Lo que `autenticar.reanudar` necesita: hasta 200 conversaciones.
  List<({String conversacionId, int version})> paraReanudar({
    int maximo = 200,
  }) => [
    for (final e in _versiones.entries)
      (conversacionId: e.key, version: e.value),
  ].take(maximo).toList();

  /// Tras una carga por REST (`verConversacion.ultimaVersion`) o un
  /// `resincronizar`: el punto de partida pasa a ser [version] y se olvida lo
  /// adelantado que ya quedó cubierto.
  void fijar(String conversacionId, int version) {
    _versiones[conversacionId] = version;
    _huecoPedido.remove(conversacionId);
    _adelantados[conversacionId]?.removeWhere((v, _) => v <= version);
  }

  LlegadaDeEvento recibir(EventoDeConversacion evento) {
    final id = evento.conversacionId;
    final local = versionDe(id);
    switch (decidirVersion(local: local, llegada: evento.version)) {
      case DecisionDeVersion.descartar:
        return const LlegadaDeEvento([]);
      case DecisionDeVersion.pedirHueco:
        final cola = _adelantados.putIfAbsent(id, SplayTreeMap.new);
        if (cola.length < maximoAdelantados) cola[evento.version] = evento;
        if (_huecoPedido[id] == local) return const LlegadaDeEvento([]);
        _huecoPedido[id] = local;
        return LlegadaDeEvento(const [], huecoDesde: local);
      case DecisionDeVersion.aplicar:
        final listos = <EventoDeConversacion>[evento];
        var version = evento.version;
        final cola = _adelantados[id];
        while (cola != null && cola.containsKey(version + 1)) {
          listos.add(cola.remove(version + 1)!);
          version++;
        }
        cola?.removeWhere((v, _) => v <= version);
        _versiones[id] = version;
        if (cola == null || cola.isEmpty) _huecoPedido.remove(id);
        return LlegadaDeEvento(listos);
    }
  }

  /// El hueco no se pudo llenar (red, `VERSION_FUERA_DEL_FEED`): se permite volver
  /// a pedirlo en el próximo evento.
  void huecoFallido(String conversacionId) =>
      _huecoPedido.remove(conversacionId);
}
