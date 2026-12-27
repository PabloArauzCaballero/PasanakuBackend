import 'dart:async';

import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../proveedores/idempotencia.dart';
import '../../../proveedores/sesion.dart';
import 'api_de_soporte.dart';
import 'fallo_de_soporte.dart';
import 'proveedores.dart';
import 'ticket.dart';

class EstadoDelHiloDeSoporte {
  const EstadoDelHiloDeSoporte(
    this.ticket,
    this.mensajes, {
    this.hayAnteriores = false,
  });
  final Ticket ticket;

  /// En orden de secuencia, sin repetidos.
  final List<MensajeDeTicket> mensajes;
  final bool hayAnteriores;

  /// La última **sin huecos**: desde ahí se pide lo nuevo. Si se agregó el mensaje
  /// propio y soporte había escrito en el medio, el hueco se vuelve a pedir.
  int get ultima {
    if (mensajes.isEmpty) return 0;
    var s = mensajes.first.secuencia;
    for (final m in mensajes.skip(1)) {
      if (m.secuencia != s + 1) break;
      s++;
    }
    return s;
  }

  EstadoDelHiloDeSoporte con(
    Iterable<MensajeDeTicket> nuevos, {
    Ticket? ticket,
    bool? hayAnteriores,
  }) {
    final porSecuencia = {
      for (final m in [...mensajes, ...nuevos]) m.secuencia: m,
    };
    return EstadoDelHiloDeSoporte(ticket ?? this.ticket, [
      for (final s in porSecuencia.keys.toList()..sort()) porSecuencia[s]!,
    ], hayAnteriores: hayAnteriores ?? this.hayAnteriores);
  }
}

/// CU-160 · El hilo de un ticket propio. El aviso en vivo solo dice que hay algo nuevo:
/// se pide desde la última secuencia conocida, así un corte no deja huecos.
class HiloDelTicket extends AsyncNotifier<EstadoDelHiloDeSoporte> {
  HiloDelTicket(this.id);
  final String id;

  ApiDeSoporte get _api => ref.read(apiDeSoporteProvider);
  Future<void>? _refrescando;
  bool _otraVuelta = false;

  /// Avisos recibidos durante la primera carga: lo leído pudo quedar viejo.
  int _avisosAlCargar = 0;

  /// La foto ya subida: si después falla el mensaje, el reintento no la sube de nuevo.
  ({String ruta, String adjuntoId})? _subida;

  @override
  Future<EstadoDelHiloDeSoporte> build() async {
    ref.watch(generacionDeSesionProvider);
    final escucha = ref.watch(avisosDeSoporteProvider).listen((n) {
      if (n.ticketId != null && n.ticketId != id) return;
      if (state.value == null) {
        _avisosAlCargar++;
      } else {
        unawaited(refrescar().catchError((Object _) {}));
      }
    });
    ref.onDispose(escucha.cancel);
    final api = ref.watch(apiDeSoporteProvider);
    Ticket ticket;
    PaginaDelHilo pagina;
    int vistos;
    do {
      vistos = _avisosAlCargar;
      ticket = await api.verMiTicket(id);
      pagina = await api.listarMensajes(id);
    } while (vistos != _avisosAlCargar);
    final s = EstadoDelHiloDeSoporte(
      ticket,
      const [],
    ).con(pagina.elementos, hayAnteriores: pagina.hayAnteriores);
    _marcarLeido(s);
    return s;
  }

  /// Uno a la vez; si llega otro aviso mientras tanto, da una vuelta más.
  Future<void> refrescar() {
    if (_refrescando != null) {
      _otraVuelta = true;
      return _refrescando!;
    }
    return _refrescando = _refrescar().whenComplete(() => _refrescando = null);
  }

  Future<void> _refrescar() async {
    do {
      _otraVuelta = false;
      var actual = state.value;
      if (actual == null) return;
      for (var hayMas = true; hayMas;) {
        final desde = actual!.ultima;
        final p = await _api.listarMensajes(id, despues: desde);
        actual = actual.con(p.elementos);
        // Sin avance no hay otra página que pedir, diga lo que diga la bandera.
        hayMas = p.hayPosteriores && actual.ultima > desde;
      }
      final ticket = await _api.verMiTicket(id);
      if (!ref.mounted) return;
      final s = (state.value ?? actual!).con(actual!.mensajes, ticket: ticket);
      state = AsyncData(s);
      _marcarLeido(s);
    } while (_otraVuelta);
  }

  Future<void> cargarAnteriores() async {
    final s = state.value;
    if (s == null || !s.hayAnteriores) return;
    final p = await _api.listarMensajes(id, antes: s.mensajes.first.secuencia);
    if (!ref.mounted) return;
    state = AsyncData(
      state.value!.con(p.elementos, hayAnteriores: p.hayAnteriores),
    );
  }

  /// El mismo contenido reusa su `idCliente`: reintentar no manda dos mensajes.
  Future<void> enviar({String? texto, String? rutaDeFoto}) async {
    final claves = ref.read(idempotenciaProvider.notifier);
    final formulario = 'cu160-mensaje-$id';
    final clave = claves.claveDe(
      formulario,
      contenido: huellaDe([texto, rutaDeFoto]),
    );
    try {
      final m = await _api.escribir(
        id,
        idCliente: clave,
        texto: texto,
        adjuntoId: rutaDeFoto == null ? null : await _subir(rutaDeFoto),
      );
      claves.cerrar(formulario);
      _subida = null;
      if (!ref.mounted) return;
      state = AsyncData(state.value!.con([m]));
      // El estado del ticket pudo cambiar (se reabre) y soporte pudo escribir antes.
      unawaited(refrescar().catchError((Object _) {}));
    } on FalloDeSoporte catch (f) {
      if (f.definitivo) {
        claves.cerrar(formulario);
        _subida = null;
      }
      rethrow;
    }
  }

  Future<String> _subir(String ruta) async {
    final ya = _subida;
    if (ya != null && ya.ruta == ruta) return ya.adjuntoId;
    final bytes = await ref.read(leerFotoProvider)(ruta);
    if (bytes.length > topeDeFotoEnBytes) {
      throw const FalloDeSoporte(
        'La foto pesa más de 10 MB. Elegí una más liviana.',
        definitivo: true,
      );
    }
    // Nunca la ruta ni el nombre del teléfono: el servidor mira los primeros bytes.
    final adjuntoId = await _api.subirFoto(id, bytes);
    _subida = (ruta: ruta, adjuntoId: adjuntoId);
    return adjuntoId;
  }

  Future<void> cerrar() async {
    final t = await _api.cerrar(id);
    if (ref.mounted) state = AsyncData(state.value!.con(const [], ticket: t));
  }

  /// Accesorio: si falla, el contador queda en la lista y se marca la próxima vez.
  void _marcarLeido(EstadoDelHiloDeSoporte s) {
    if (s.ultima == 0) return;
    unawaited(_api.marcarLeido(id, s.ultima).catchError((Object _) {}));
  }
}

/// Tope de una foto (multipart de `subirAdjuntoAMiTicket`): 10 MB.
const topeDeFotoEnBytes = 10 * 1024 * 1024;

final hiloDelTicketProvider = AsyncNotifierProvider.autoDispose
    .family<HiloDelTicket, EstadoDelHiloDeSoporte, String>(HiloDelTicket.new);
