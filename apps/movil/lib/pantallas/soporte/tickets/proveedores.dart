import 'package:flutter/painting.dart';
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

/// URL temporal de una foto. Se pide al verla, nunca se guarda.
final urlDeFotoProvider = FutureProvider.autoDispose
    .family<Uri, ({String ticketId, String adjuntoId})>(
      (ref, a) =>
          ref.watch(apiDeSoporteProvider).verFoto(a.ticketId, a.adjuntoId),
    );

/// `XFile` y no `File`: en la web la ruta es un `blob:` y `dart:io` no existe.
final leerFotoProvider = Provider<Future<List<int>> Function(String ruta)>(
  (_) =>
      (ruta) => XFile(ruta).readAsBytes(),
);

/// Las capturas inyectan una imagen local para no depender de la red.
final imagenDeFotoProvider = Provider<ImageProvider Function(Uri)>(
  (_) =>
      (u) => NetworkImage(u.toString()),
);

/// Mis tickets, el último movido primero. Un aviso en vivo la vuelve a pedir.
class MisTickets extends AsyncNotifier<PaginaDeTickets> {
  @override
  Future<PaginaDeTickets> build() {
    ref.watch(generacionDeSesionProvider);
    final escucha = ref
        .watch(avisosDeSoporteProvider)
        .listen((_) => ref.invalidateSelf());
    ref.onDispose(escucha.cancel);
    return ref.watch(apiDeSoporteProvider).listarMisTickets();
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
    final vistos = {for (final t in actual.elementos) t.id};
    state = AsyncData((
      elementos: [
        ...actual.elementos,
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
