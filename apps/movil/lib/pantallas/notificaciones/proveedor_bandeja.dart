import 'dart:async';
import 'dart:math';

import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../dominio/cliente.dart';
import '../../proveedores/sesion.dart';
import 'dominio.dart';
import 'dominio/mis_avisos.dart';

const PaginaDeAvisos bandejaVacia = (
  avisos: [],
  sinLeerDeCuenta: 0,
  sinLeerDePublicidad: 0,
  siguiente: null,
);

/// CU-184 · un grupo de la bandeja, como la tiene el servidor (ADR-035: es la fuente de
/// verdad; el push solo avisa que hay algo nuevo acá). Un fallo de «ver más» no borra lo
/// cargado.
class BandejaNotificaciones extends AsyncNotifier<PaginaDeAvisos> {
  BandejaNotificaciones(this.grupo);
  final GrupoDeAvisos grupo;

  bool _pidiendo = false;

  MisAvisos get _servidor => MisAvisos(ref.read(dioProvider));

  @override
  Future<PaginaDeAvisos> build() async {
    ref.watch(generacionDeSesionProvider);
    _pidiendo = false;
    // Sin sesión no hay de quién leer avisos.
    if (!ref.read(sesionProvider).activa) return bandejaVacia;
    return _servidor.pedir(grupo);
  }

  Future<bool> cargarMas() async {
    final actual = state.value;
    final desde = actual?.siguiente;
    if (actual == null || desde == null || _pidiendo) return true;
    _pidiendo = true;
    try {
      final mas = await _servidor.pedir(grupo, desde: desde);
      // Cambió la sesión o se refrescó mientras tanto: esa página ya no sigue a esta lista.
      if (!ref.mounted || state.value?.siguiente != desde) return true;
      final vistos = {for (final a in state.value!.avisos) a.id};
      state = AsyncData((
        avisos: [
          ...state.value!.avisos,
          for (final a in mas.avisos)
            if (!vistos.contains(a.id)) a,
        ],
        sinLeerDeCuenta: mas.sinLeerDeCuenta,
        sinLeerDePublicidad: mas.sinLeerDePublicidad,
        siguiente: mas.siguiente,
      ));
      return true;
    } catch (_) {
      return false;
    } finally {
      _pidiendo = false;
    }
  }

  /// Se ve leído enseguida. Si el servidor no se entera, la próxima lectura lo devuelve sin
  /// leer: no se pierde nada, y no se corta a la persona que ya está yendo a otra pantalla.
  Future<void> marcarLeida(String id) async {
    final actual = state.value;
    if (actual == null || !actual.avisos.any((a) => a.id == id && !a.leida)) {
      return;
    }
    state = AsyncData((
      avisos: [
        for (final a in actual.avisos) a.id == id ? a.leidaComo(true) : a,
      ],
      sinLeerDeCuenta: actual.sinLeerDeCuenta,
      sinLeerDePublicidad: actual.sinLeerDePublicidad,
      siguiente: actual.siguiente,
    ));
    // Los dos contadores viven en el grupo de la cuenta, que es el que mira la campana.
    final contador = grupo == GrupoDeAvisos.cuenta
        ? this
        : ref.read(bandejaProvider(GrupoDeAvisos.cuenta).notifier);
    contador.descontar(grupo);
    try {
      await _servidor.marcarLeido(id);
    } catch (_) {
      // Ver arriba.
    }
  }

  void descontar(GrupoDeAvisos leido) {
    final actual = state.value;
    if (actual == null) return;
    final deCuenta = leido == GrupoDeAvisos.cuenta ? 1 : 0;
    state = AsyncData((
      avisos: actual.avisos,
      sinLeerDeCuenta: max(0, actual.sinLeerDeCuenta - deCuenta),
      sinLeerDePublicidad: max(0, actual.sinLeerDePublicidad - (1 - deCuenta)),
      siguiente: actual.siguiente,
    ));
  }

  /// `false` si no se pudo: nada cambia en la lista. Si se pudo, la pantalla la vuelve a leer.
  Future<bool> marcarTodas() async {
    final avisos = state.value?.avisos ?? const [];
    if (avisos.isEmpty) return true;
    try {
      await _servidor.marcarLeidos(grupo, avisos.first.cuando);
    } catch (_) {
      return false;
    }
    return true;
  }
}

final bandejaProvider =
    AsyncNotifierProvider.family<
      BandejaNotificaciones,
      PaginaDeAvisos,
      GrupoDeAvisos
    >(BandejaNotificaciones.new);

/// Cuántos faltan leer de un grupo. Mientras no se sepa, o si no se pudo leer, cero: la
/// campana no afirma lo que no sabe.
final sinLeerProvider = Provider.family<int, GrupoDeAvisos>((ref, grupo) {
  final cuenta = ref.watch(bandejaProvider(GrupoDeAvisos.cuenta)).value;
  return switch (grupo) {
        GrupoDeAvisos.cuenta => cuenta?.sinLeerDeCuenta,
        GrupoDeAvisos.publicidad => cuenta?.sinLeerDePublicidad,
      } ??
      0;
});

/// Lo que muestra la campana: solo lo de la cuenta. La publicidad no llama la atención.
final noLeidasProvider = Provider<int>(
  (ref) => ref.watch(sinLeerProvider(GrupoDeAvisos.cuenta)),
);
