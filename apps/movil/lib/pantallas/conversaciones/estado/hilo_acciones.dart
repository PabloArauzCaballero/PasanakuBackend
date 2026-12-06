part of 'hilo.dart';

/// Las acciones del hilo que piden algo al servidor y, si sale bien, cambian el
/// estado. Devuelven el fallo, si hubo, para que la pantalla lo diga.
mixin _AccionesDelHilo on AsyncNotifier<EstadoDelHilo> {
  String get id;
  Future<FalloDelChat?>? _anteriores;
  void _con(EstadoDelHilo Function(EstadoDelHilo) cambio);

  /// Reaccionar (o quitar si es la misma que ya puse). Devuelve el fallo, si hubo,
  /// para que la pantalla lo diga; el estado no cambia hasta que responde el servidor.
  Future<FalloDelChat?> reaccionar(Mensaje m, Reaccion r) async {
    final api = ref.read(apiDeConversacionesProvider);
    final mia = m.reacciones.where((x) => x.mia).firstOrNull?.reaccion;
    try {
      if (mia == r) {
        await api.quitarReaccion(id, m.mensajeId);
        _con((s) => s.con(mensajes: conMensaje(s.mensajes, sinMiReaccion(m))));
      } else {
        final nuevo = await api.reaccionar(id, m.mensajeId, r);
        _con((s) => s.con(mensajes: conMensaje(s.mensajes, nuevo)));
      }
      return null;
    } on FalloDelChat catch (f) {
      return f;
    }
  }

  Future<FalloDelChat?> borrar(Mensaje m, AlcanceDeBorrado alcance) async {
    try {
      await ref
          .read(apiDeConversacionesProvider)
          .borrarMensaje(id, m.mensajeId, alcance);
      _con(
        (s) => s.con(
          mensajes: alcance == AlcanceDeBorrado.paraMi
              ? [
                  for (final x in s.mensajes)
                    if (x.mensajeId != m.mensajeId) x,
                ]
              : conMensaje(
                  s.mensajes,
                  m.con(estado: EstadoMensaje.borradoParaTodos),
                ),
        ),
      );
      return null;
    } on FalloDelChat catch (f) {
      return f;
    }
  }

  /// La página anterior (`antesDeSecuencia` = la secuencia más vieja cargada).
  /// Un solo pedido a la vez; si no hay anteriores, no pide nada.
  Future<FalloDelChat?> cargarAnteriores() =>
      _anteriores ??= _pedirAnteriores().whenComplete(() => _anteriores = null);

  Future<FalloDelChat?> _pedirAnteriores() async {
    final s = state.value;
    if (s == null || !s.hayAnteriores || s.mensajes.isEmpty) return null;
    try {
      final p = await ref
          .read(apiDeConversacionesProvider)
          .listarMensajes(id, antesDeSecuencia: s.mensajes.first.secuencia);
      final antes = s.mensajes.first.secuencia;
      _con((e) {
        final ms = conMensajes(e.mensajes, p.elementos);
        // Una página que no trae nada más viejo corta el pedido (sin esto, un
        // servidor que repite la página deja el indicador girando para siempre).
        final avanzo = ms.first.secuencia < antes;
        return e.con(mensajes: ms, hayAnteriores: p.hayAnteriores && avanzo);
      });
      return null;
    } on FalloDelChat catch (f) {
      return f;
    }
  }
}
