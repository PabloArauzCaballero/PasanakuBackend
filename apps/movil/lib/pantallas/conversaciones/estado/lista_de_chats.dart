import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../proveedores/sesion.dart';
import '../dominio/api_de_conversaciones.dart';
import 'proveedores.dart';

/// La lista «Mensajes», página a página por `cursor`. Se rehace al cambiar de
/// sesión: otra persona no ve los chats de la anterior.
class ListaDeChats extends AsyncNotifier<PaginaDeConversaciones> {
  Future<FalloDelChat?>? _mas;

  @override
  Future<PaginaDeConversaciones> build() {
    ref.watch(generacionDeSesionProvider);
    return ref.watch(apiDeConversacionesProvider).listarMisConversaciones();
  }

  /// La página siguiente. Un solo pedido a la vez; sin cursor no pide nada. Si
  /// falla, lo ya cargado queda y se devuelve el fallo para decirlo.
  Future<FalloDelChat?> cargarMas() =>
      _mas ??= _pedir().whenComplete(() => _mas = null);

  Future<FalloDelChat?> _pedir() async {
    final actual = state.value;
    final cursor = actual?.proximoCursor;
    if (actual == null || cursor == null) return null;
    try {
      final p = await ref
          .read(apiDeConversacionesProvider)
          .listarMisConversaciones(cursor: cursor);
      final vistos = {for (final c in actual.elementos) c.conversacionId};
      state = AsyncData(
        PaginaDeConversaciones([
          ...actual.elementos,
          for (final c in p.elementos)
            if (!vistos.contains(c.conversacionId)) c,
          // Un cursor que se repite cortaría en un bucle: se deja de pedir.
        ], proximoCursor: p.proximoCursor == cursor ? null : p.proximoCursor),
      );
      return null;
    } on FalloDelChat catch (f) {
      return f;
    }
  }
}

final listaDeChatsProvider =
    AsyncNotifierProvider.autoDispose<ListaDeChats, PaginaDeConversaciones>(
      ListaDeChats.new,
    );

/// Cuántos mensajes sin leer hay entre los chats ya traídos (la primera página trae los más
/// recientes). `0` mientras carga o si falló: nunca un número inventado.
final noLeidosDelChatProvider = Provider.autoDispose<int>(
  (ref) => (ref.watch(listaDeChatsProvider).value?.elementos ?? const []).fold(
    0,
    (n, c) => n + c.noLeidos,
  ),
);
