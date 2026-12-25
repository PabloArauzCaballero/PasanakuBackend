import 'dart:async';
import 'dart:typed_data';

import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:image_picker/image_picker.dart' show XFile;

import '../../../dominio/cliente.dart';
import '../../../proveedores/sesion.dart';
import '../../conversaciones/estado/canal.dart' show canalEnVivoProvider;
import 'api_de_soporte.dart';
import 'avisos_de_soporte.dart';
import 'ticket.dart';

final apiDeSoporteProvider = Provider<ApiDeSoporte>(
  (ref) => ApiDeSoporteDio(ref.watch(dioProvider)),
);

/// El socket vive mientras una pantalla de soporte lo mira; se rehace al cambiar de sesión.
final avisosDeSoporteProvider = Provider.autoDispose<Stream<Novedad>>((ref) {
  ref.watch(generacionDeSesionProvider);
  final avisos = AvisosDeSoporte(
    canal: ref.watch(canalEnVivoProvider),
    pedirBoleto: ref.watch(apiDeSoporteProvider).emitirBoleto,
  )..iniciar();
  ref.onDispose(avisos.cerrar);
  return avisos.novedades;
});

/// Accesorio: si no se puede leer, la pantalla sirve igual y no promete un plazo.
final atencionDeSoporteProvider = FutureProvider.autoDispose<AtencionDeSoporte>(
  (ref) => ref.watch(apiDeSoporteProvider).consultarAtencion(),
);

/// Los bytes de una foto. Se piden al verla, con la sesión, y no se guardan.
final fotoDeSoporteProvider = FutureProvider.autoDispose
    .family<Uint8List, ({String ticketId, String adjuntoId})>(
      (ref, a) =>
          ref.watch(apiDeSoporteProvider).verFoto(a.ticketId, a.adjuntoId),
    );

/// `XFile` y no `File`: en la web la ruta es un `blob:` y `dart:io` no existe.
final leerFotoProvider = Provider<Future<List<int>> Function(String ruta)>(
  (_) =>
      (ruta) => XFile(ruta).readAsBytes(),
);

/// Mis tickets, el último movido primero. Un aviso en vivo pone al día lo de arriba sin
/// perder las páginas que la persona ya abrió.
class MisTickets extends AsyncNotifier<PaginaDeTickets> {
  int _avisos = 0;
  bool _poniendoAlDia = false;

  @override
  Future<PaginaDeTickets> build() async {
    ref.watch(generacionDeSesionProvider);
    final escucha = ref.watch(avisosDeSoporteProvider).listen((_) {
      _avisos++;
      if (state.value != null) unawaited(_ponerAlDia());
    });
    ref.onDispose(escucha.cancel);
    final api = ref.watch(apiDeSoporteProvider);
    PaginaDeTickets pagina;
    int vistos;
    do {
      vistos = _avisos;
      pagina = await api.listarMisTickets();
    } while (vistos != _avisos);
    return pagina;
  }

  /// Uno a la vez; un aviso que llega en el medio da otra vuelta. Si falla, queda lo que
  /// se veía: el próximo aviso o deslizar para actualizar lo reintentan.
  Future<void> _ponerAlDia() async {
    if (_poniendoAlDia) return;
    _poniendoAlDia = true;
    try {
      int vistos;
      do {
        vistos = _avisos;
        final arriba = await ref.read(apiDeSoporteProvider).listarMisTickets();
        final antes = ref.mounted ? state.value : null;
        if (antes == null) return;
        final nuevos = {for (final t in arriba.elementos) t.id};
        final resto = [
          for (final t in antes.elementos)
            if (!nuevos.contains(t.id)) t,
        ];
        state = AsyncData((
          elementos: [...arriba.elementos, ...resto],
          // Si queda algo de más abajo, se sigue desde donde se había llegado.
          proximoCursor: resto.isEmpty
              ? arriba.proximoCursor
              : antes.proximoCursor,
        ));
      } while (vistos != _avisos);
    } on Object {
      return;
    } finally {
      _poniendoAlDia = false;
    }
  }

  /// Agrega la página siguiente sin repetir; lo cargado se conserva si falla.
  Future<void> cargarMas() async {
    final actual = state.value;
    final cursor = actual?.proximoCursor;
    if (actual == null || cursor == null) return;
    final mas = await ref
        .read(apiDeSoporteProvider)
        .listarMisTickets(cursor: cursor);
    if (!ref.mounted) return;
    // Mientras se pedía pudo llegar un aviso: se agrega a lo que se ve ahora.
    final ahora = state.value ?? actual;
    final vistos = {for (final t in ahora.elementos) t.id};
    state = AsyncData((
      elementos: [
        ...ahora.elementos,
        ...mas.elementos.where((t) => !vistos.contains(t.id)),
      ],
      proximoCursor: mas.proximoCursor,
    ));
  }
}

final misTicketsProvider =
    AsyncNotifierProvider.autoDispose<MisTickets, PaginaDeTickets>(
      MisTickets.new,
    );
