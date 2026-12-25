import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../dominio/cliente.dart';
import '../../../proveedores/sesion.dart';
import 'catalogo_de_aliados.dart' show siguiente;
import 'compra.dart';
import 'errores_de_la_tienda.dart';
import 'lectura_de_la_tienda.dart';

/// Lo que «Mis compras» tiene cargado y el cursor de la siguiente página.
typedef EstadoDeMisCompras = ({List<Compra> items, String? proximoCursor});

/// «Mis compras» (`GET /publicidad/compras/mias`): solo las de quien tiene la sesión, de la
/// más nueva a la más vieja. Un fallo de «ver más» no borra lo cargado.
class MisCompras extends AsyncNotifier<EstadoDeMisCompras> {
  static const tamanoDePagina = 20;
  bool _pidiendo = false;

  @override
  Future<EstadoDeMisCompras> build() async {
    ref.watch(generacionDeSesionProvider);
    return _pedir(const (items: [], proximoCursor: null));
  }

  Future<bool> cargarMas() async {
    final actual = state.value;
    if (actual == null || actual.proximoCursor == null || _pidiendo) {
      return true;
    }
    _pidiendo = true;
    try {
      state = AsyncData(await _pedir(actual));
      return true;
    } catch (_) {
      return false;
    } finally {
      _pidiendo = false;
    }
  }

  /// Trae la primera página y actualiza las que ya están, sin pasar por «cargando» y sin tocar
  /// nada si falla: es la consulta que se repite sola mientras se muestra el código, y un corte
  /// de un segundo no puede tapar la pantalla con un error.
  Future<void> mirar() async {
    if (_pidiendo || state.value == null) return;
    _pidiendo = true;
    try {
      final nuevas = await _pedir(const (items: [], proximoCursor: null));
      final actual = state.value;
      if (actual == null) return;
      final porId = {for (final c in nuevas.items) c.id: c};
      state = AsyncData((
        items: [for (final c in actual.items) porId[c.id] ?? c],
        proximoCursor: actual.proximoCursor,
      ));
    } catch (_) {
      // La próxima vuelta lo intenta de nuevo.
    } finally {
      _pidiendo = false;
    }
  }

  Future<EstadoDeMisCompras> _pedir(EstadoDeMisCompras previo) async {
    try {
      final r = await ref
          .read(dioProvider)
          .get<Json>(
            '/publicidad/compras/mias',
            queryParameters: {
              'limite': tamanoDePagina,
              'cursor': ?previo.proximoCursor,
            },
          );
      final pagina = r.data!;
      final vistas = {for (final c in previo.items) c.id};
      return (
        items: [
          ...previo.items,
          for (final j in pagina['items'] as List<Object?>)
            if (Compra.desde(j! as Json) case final c when vistas.add(c.id)) c,
        ],
        proximoCursor: siguiente(previo.proximoCursor, pagina['proximoCursor']),
      );
    } catch (e) {
      throw errorDeLaTienda(e);
    }
  }
}

final misComprasProvider =
    AsyncNotifierProvider.autoDispose<MisCompras, EstadoDeMisCompras>(
      MisCompras.new,
    );

/// ¿La persona tiene una compra entregada de este socio entre las que ya cargó «Mis
/// compras»? Decide si se ofrece «Sugerir» (CU-142 §Interfaz). Mira solo lo cargado
/// (ambigüedad A-L3-2): si falla o no hay, no ofrece; el servidor es quien decide igual.
final puedeSugerirAProvider = Provider.autoDispose.family<bool, String>((
  ref,
  socioId,
) {
  final compras = ref.watch(misComprasProvider).value?.items ?? const [];
  return compras.any((c) => c.base.socio.socioId == socioId && c.entregada);
});

/// Una compra propia por su id, para su seguimiento. El contrato no tiene «ver una compra»: se
/// busca en «Mis compras», página por página, hasta encontrarla. `null` = no es de la persona o
/// no existe.
final miCompraProvider = FutureProvider.autoDispose.family<Compra?, String>((
  ref,
  compraId,
) async {
  while (true) {
    final e = await ref.watch(misComprasProvider.future);
    final compra = e.items.where((c) => c.id == compraId).firstOrNull;
    if (compra != null || e.proximoCursor == null) return compra;
    if (!await ref.read(misComprasProvider.notifier).cargarMas()) {
      throw const ErrorDeLaTienda(
        mensaje: 'No pudimos traer tu compra. Probá de nuevo en un momento.',
      );
    }
  }
});
