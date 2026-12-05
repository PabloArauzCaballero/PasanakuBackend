import 'dart:async';

import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../dominio/bufer_de_carga.dart';
import '../dominio/marcos.dart';
import '../dominio/ordenador_de_eventos.dart';
import '../dominio/reductor_del_hilo.dart';
import 'canal.dart';
import 'envios.dart';
import 'proveedores.dart';

export '../dominio/reductor_del_hilo.dart';

/// Los marcos del canal en vivo, de todas las conversaciones. En la app los da el
/// `ConductorDelCanal` (`canal.dart`); en las pruebas, un `StreamController` o vacío.
final marcosEnVivoProvider = Provider.autoDispose<Stream<MarcoDelServidor>>(
  (ref) => ref.watch(marcosDelCanalProvider),
);

/// El hilo de una conversación: REST para el estado inicial y los huecos, el
/// socket para lo nuevo (con dedupe y orden por versión) y la cola de envío para
/// lo propio. Lo escrito y no confirmado vive en `pendientes`.
class Hilo extends AsyncNotifier<EstadoDelHilo> {
  Hilo(this.id);
  final String id;

  OrdenadorDeEventos get _ordenador => ref.read(ordenadorDeEventosProvider);
  late ColaDeEnvio cola;
  final _bufer = BuferDeCarga();

  @override
  Future<EstadoDelHilo> build() async {
    ref.watch(apiDeConversacionesProvider);
    cola = ref.watch(colaDeEnvioProvider(id));
    final subs = [
      cola.cambios.listen((p) => _con((e) => e.con(pendientes: p))),
      cola.confirmados.listen(
        (m) => _con((e) => e.con(mensajes: conMensaje(e.mensajes, m))),
      ),
      ref.watch(marcosEnVivoProvider).listen(_alMarco),
    ];
    ref.onDispose(() {
      for (final s in subs) {
        unawaited(s.cancel());
      }
    });
    return _cargar();
  }

  Future<EstadoDelHilo> _cargar() async {
    final api = ref.read(apiDeConversacionesProvider);
    _bufer.abrir();
    final ({Conversacion c, PaginaDeMensajes p}) r;
    try {
      r = (c: await api.verConversacion(id), p: await api.listarMensajes(id));
    } catch (_) {
      _bufer.descartar();
      rethrow;
    }
    final (:c, :p) = r;
    _ordenador.fijar(id, c.ultimaVersion);
    // Lo que llegó por el socket durante la carga y es posterior a ella.
    final llegada = _bufer.cerrar(_ordenador);
    var mensajes = p.elementos;
    for (final e in llegada.aplicables) {
      if (e.tipo == TipoEvento.mensajeNuevo) _confirmarEco(e.mensaje);
      mensajes = aplicarEvento(mensajes, e);
    }
    final hueco = llegada.huecoDesde;
    if (hueco != null) unawaited(Future(() => _pedirHueco(hueco)));
    mensajes.forEach(_confirmarEco);
    _marcarLeido(c, mensajes);
    return EstadoDelHilo(
      conversacion: c,
      mensajes: mensajes,
      pendientes: cola.pendientes,
      hayAnteriores: p.hayAnteriores,
    );
  }

  /// Un mensaje mío con `idCliente` ya está en el servidor: deja de ser pendiente.
  void _confirmarEco(Mensaje? m) {
    final idCliente = m?.idCliente;
    if (m != null && m.esMio && idCliente != null) {
      cola.confirmadoPorEco(idCliente);
    }
  }

  void _marcarLeido(Conversacion c, List<Mensaje> ms) {
    final ultimoAjeno = ms.where((m) => !m.esMio).lastOrNull;
    if (ultimoAjeno == null) return;
    unawaited(
      ref
          .read(apiDeConversacionesProvider)
          .marcarLectura(id, ultimoAjeno.secuencia)
          .catchError((Object _) {}),
    );
  }

  void _con(EstadoDelHilo Function(EstadoDelHilo) cambio) {
    final actual = state.value;
    if (actual != null) state = AsyncData(cambio(actual));
  }

  void _alMarco(MarcoDelServidor marco) {
    switch (marco) {
      case MarcoEvento(:final evento) when evento.conversacionId == id:
        if (!_bufer.guardar(evento)) _recibir(evento);
      case MarcoResincronizar(:final conversacionId) when conversacionId == id:
        unawaited(recargar());
      default:
    }
  }

  void _recibir(EventoDeConversacion evento) {
    final llegada = _ordenador.recibir(evento);
    for (final e in llegada.aplicables) {
      if (e.tipo == TipoEvento.mensajeNuevo) _confirmarEco(e.mensaje);
      _con((s) => s.con(mensajes: aplicarEvento(s.mensajes, e)));
      if (e.tipo == TipoEvento.mensajeNuevo && e.mensaje?.esMio == false) {
        _marcarLeido(state.value!.conversacion, [e.mensaje!]);
      }
    }
    final desde = llegada.huecoDesde;
    if (desde != null) unawaited(_pedirHueco(desde));
  }

  /// Pide por REST lo que falta entre la versión local y la que llegó.
  Future<void> _pedirHueco(int desde) async {
    try {
      final p = await ref
          .read(apiDeConversacionesProvider)
          .listarEventos(id, desde);
      for (final e in p.eventos) {
        _recibir(e);
      }
    } on FalloDelChat catch (f) {
      _ordenador.huecoFallido(id);
      if (f.motivo == MotivoDelFallo.versionFueraDelFeed) await recargar();
    }
  }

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

  /// El encabezado que devolvió el servidor (bloqueo, preferencias).
  void conConversacion(Conversacion c) => _con((s) => s.con(conversacion: c));

  Future<void> recargar() async {
    state = await AsyncValue.guard(_cargar);
  }
}

final hiloProvider = AsyncNotifierProvider.autoDispose
    .family<Hilo, EstadoDelHilo, String>(Hilo.new);
