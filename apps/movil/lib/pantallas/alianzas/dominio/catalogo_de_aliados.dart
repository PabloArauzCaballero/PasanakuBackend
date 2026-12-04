import 'package:aportaya_cliente_publicidad/aportaya_cliente_publicidad.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../dominio/cliente.dart';
import '../../../dominio/errores.dart';
import '../../../proveedores/sesion.dart';

/// Lo que la tienda tiene cargado: las publicaciones y, si hay más, desde dónde seguir.
typedef EstadoDelCatalogo = ({
  List<PublicacionDelCatalogo> items,
  DateTime? proximoFecha,
  String? proximoId,
});

/// La tienda de aliados (CORR-C H4) contra `GET /publicidad/catalogo`: solo lectura.
///
/// Pagina con el cursor del servidor (`proximoFecha` + `proximoId`, siempre juntos). Todavía
/// no hay compra: el precio se muestra y nada de acá mueve saldo.
class CatalogoDeAliados extends AsyncNotifier<EstadoDelCatalogo> {
  static const tamanoDePagina = 20;

  @override
  Future<EstadoDelCatalogo> build() async {
    ref.watch(generacionDeSesionProvider);
    return _pedir(const (items: [], proximoFecha: null, proximoId: null));
  }

  /// La página siguiente, si la hay. Un fallo NO borra lo ya cargado: vuelve a lo que había
  /// y devuelve `false` para que la pantalla lo diga al pie de la lista.
  Future<bool> cargarMas() async {
    final actual = state.value;
    if (actual == null || actual.proximoId == null || _pidiendo) return true;
    // El pie muestra su «cargando»; esto evita el doble pedido.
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

  bool _pidiendo = false;

  Future<EstadoDelCatalogo> _pedir(EstadoDelCatalogo previo) async {
    try {
      final r = await DefaultApi(ref.read(dioProvider)).listarCatalogoDeAliados(
        limite: tamanoDePagina,
        despuesDeFecha: previo.proximoFecha,
        despuesDeId: previo.proximoId,
      );
      final pagina = r.data!;
      pagina.items.forEach(validarPrecio);
      return (
        items: [...previo.items, ...pagina.items],
        proximoFecha: pagina.proximoFecha,
        proximoId: pagina.proximoId,
      );
    } catch (e) {
      throw errorDeDominio(e);
    }
  }
}

/// Un precio fuera del contrato (`Dinero.monto` = `^\d+\.\d{2}$`, nunca negativo en el
/// catálogo) no se dibuja: la pantalla muestra el error con reintento en vez de romperse o
/// mostrar una cifra que el servidor no prometió (regla 91.1).
final _formaDelPrecio = RegExp(r'^\d+\.\d{2}$');

void validarPrecio(PublicacionDelCatalogo p) {
  if (!_formaDelPrecio.hasMatch(p.precio.monto)) {
    throw const FormatException('Precio del catálogo fuera del contrato');
  }
}

final catalogoDeAliadosProvider =
    AsyncNotifierProvider.autoDispose<CatalogoDeAliados, EstadoDelCatalogo>(
      CatalogoDeAliados.new,
    );

/// El detalle de una publicación. `null` = ya no está a la venta (el servidor responde 404
/// igual para lo que no existe, venció o se retiró, y la pantalla lo dice así).
final publicacionDeAliadoProvider = FutureProvider.autoDispose
    .family<PublicacionDelCatalogo?, String>((ref, publicacionId) async {
      ref.watch(generacionDeSesionProvider);
      try {
        final r = await DefaultApi(
          ref.read(dioProvider),
        ).verPublicacionDeAliado(publicacionId: publicacionId);
        final p = r.data;
        if (p != null) validarPrecio(p);
        return p;
      } catch (e) {
        final error = errorDeDominio(e);
        if (error is ErrorDeApi && error.estado == 404) return null;
        throw error;
      }
    });
