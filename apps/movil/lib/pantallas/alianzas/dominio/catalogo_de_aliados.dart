import 'package:aportaya_cliente_publicidad/aportaya_cliente_publicidad.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../dominio/cliente.dart';
import '../../../dominio/errores.dart';
import '../../../proveedores/sesion.dart';
import 'errores_de_la_tienda.dart';
import 'filtros_de_la_tienda.dart';

/// Lo que una lista de la tienda tiene cargado y desde dónde seguir. `proximoCursor` es el
/// cursor opaco de 1.3.0 (todos los órdenes); `proximoFecha`/`proximoId`, el de 1.1.0, que
/// el servidor todavía puede mandar solo para RECIENTES.
typedef EstadoDelCatalogo = ({
  List<PublicacionDelCatalogo> items,
  DateTime? proximoFecha,
  String? proximoId,
  String? proximoCursor,
});

const EstadoDelCatalogo catalogoVacio = (
  items: [],
  proximoFecha: null,
  proximoId: null,
  proximoCursor: null,
);

bool hayMas(EstadoDelCatalogo e) =>
    e.proximoCursor != null || e.proximoId != null;

/// Suma una página a lo ya cargado, validando cada precio contra el contrato.
EstadoDelCatalogo sumarPagina(
  EstadoDelCatalogo previo,
  PaginaDeCatalogo pagina,
) {
  pagina.items.forEach(validarPrecio);
  return (
    items: [...previo.items, ...pagina.items],
    proximoFecha: pagina.proximoFecha,
    proximoId: pagina.proximoId,
    proximoCursor: pagina.proximoCursor,
  );
}

/// Lo común de las dos listas paginadas de la tienda: «ver más» sin borrar lo cargado.
mixin PaginasDeLaTienda on AsyncNotifier<EstadoDelCatalogo> {
  static const tamanoDePagina = 20;
  bool _pidiendo = false;

  Future<EstadoDelCatalogo> pedir(EstadoDelCatalogo previo);

  /// La página siguiente, si la hay. Un fallo NO borra lo ya cargado: devuelve `false` para
  /// que la pantalla lo diga al pie de la lista. Mientras pide no se manda otra.
  Future<bool> cargarMas() async {
    final actual = state.value;
    if (actual == null || !hayMas(actual) || _pidiendo) return true;
    _pidiendo = true;
    try {
      state = AsyncData(await pedir(actual));
      return true;
    } catch (_) {
      return false;
    } finally {
      _pidiendo = false;
    }
  }
}

/// La tienda (CU-138 + CU-140) contra `GET /publicidad/catalogo`, con los filtros vigentes.
/// Cambiar un filtro vuelve a la primera página.
class CatalogoDeAliados extends AsyncNotifier<EstadoDelCatalogo>
    with PaginasDeLaTienda {
  @override
  Future<EstadoDelCatalogo> build() async {
    ref.watch(generacionDeSesionProvider);
    ref.watch(filtrosDeLaTiendaProvider);
    return pedir(catalogoVacio);
  }

  @override
  Future<EstadoDelCatalogo> pedir(EstadoDelCatalogo previo) async {
    final f = ref.read(filtrosDeLaTiendaProvider);
    final cursor = previo.proximoCursor;
    final viejo = cursor == null && previo.proximoId != null;
    try {
      final r = await DefaultApi(ref.read(dioProvider)).listarCatalogoDeAliados(
        limite: PaginasDeLaTienda.tamanoDePagina,
        despuesDeFecha: viejo ? previo.proximoFecha : null,
        despuesDeId: viejo ? previo.proximoId : null,
        cursor: cursor,
        q: f.qParaEnviar,
        categoria: f.categoria,
        precioMin: f.precioMin,
        precioMax: f.precioMax,
        entregaMaxDias: f.entregaMaxDias,
        calificacionMin: f.calificacionMin,
        // RECIENTES es el orden por omisión del servidor: no se manda (un servidor 1.1.0
        // que todavía no conoce `orden` sigue respondiendo igual).
        orden: f.orden == OrdenDeLaTienda.recientes ? null : f.orden.valor,
      );
      return sumarPagina(previo, r.data!);
    } catch (e) {
      throw errorDeLaTienda(e);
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

/// Las categorías activas, en el orden del carrusel (CU-140, `GET /publicidad/categorias`).
final categoriasDeLaTiendaProvider =
    FutureProvider.autoDispose<List<CategoriaDeLaTienda>>((ref) async {
      ref.watch(generacionDeSesionProvider);
      try {
        final r = await DefaultApi(
          ref.read(dioProvider),
        ).listarCategoriasDeLaTienda();
        return [...r.data!.items]..sort((a, b) => a.orden.compareTo(b.orden));
      } catch (e) {
        throw errorDeLaTienda(e);
      }
    });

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
