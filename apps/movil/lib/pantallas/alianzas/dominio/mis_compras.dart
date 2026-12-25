import 'package:aportaya_cliente_publicidad/aportaya_cliente_publicidad.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../dominio/cliente.dart';
import '../../../proveedores/sesion.dart';
import 'errores_de_la_tienda.dart';

/// Lo que «Mis compras» tiene cargado y el cursor de la siguiente página.
typedef EstadoDeMisCompras = ({List<MiCompra> items, String? proximoCursor});

/// Las entregadas: lo único que habilita calificar (CU-141) y sugerir (CU-142). El servidor
/// lo vuelve a exigir (R-PUB-10/11); esto solo decide qué botón se dibuja.
bool estaEntregada(MiCompra c) =>
    c.estado == MiCompraEstadoEnum.ENTREGA_CONFIRMADA ||
    c.estado == MiCompraEstadoEnum.PAGADA;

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

  Future<EstadoDeMisCompras> _pedir(EstadoDeMisCompras previo) async {
    try {
      final r = await DefaultApi(
        ref.read(dioProvider),
      ).listarMisCompras(limite: tamanoDePagina, cursor: previo.proximoCursor);
      final pagina = r.data!;
      return (
        items: [...previo.items, ...pagina.items],
        proximoCursor: pagina.proximoCursor,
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
  return compras.any((c) => c.socio.socioId == socioId && estaEntregada(c));
});
