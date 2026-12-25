import 'package:aportaya_cliente_publicidad/aportaya_cliente_publicidad.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../dominio/cliente.dart';
import '../../../dominio/errores.dart';
import '../../../proveedores/sesion.dart';
import 'errores_de_la_tienda.dart';
import 'filtros_de_la_tienda.dart';
import 'lectura_de_la_tienda.dart';
import 'oferta.dart';

/// Lo que una lista de la tienda tiene cargado y desde dónde seguir. `proximoCursor` es el
/// cursor opaco de 1.3.0 (todos los órdenes); `proximoFecha`/`proximoId`, el de 1.1.0, que
/// el servidor todavía puede mandar solo para RECIENTES.
typedef EstadoDelCatalogo = ({
  List<Oferta> items,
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

/// El cursor de la página siguiente. Uno que se repite se toma como el final: seguirlo sería
/// pedir la misma página para siempre.
String? siguiente(String? previo, Object? nuevo) =>
    nuevo is String && nuevo != previo ? nuevo : null;

bool hayMas(EstadoDelCatalogo e) =>
    e.proximoCursor != null || e.proximoId != null;

/// Suma una página (`PaginaDeCatalogo`) a lo ya cargado, sin repetir: si algo se publicó
/// mientras la persona miraba, una oferta puede volver en la página siguiente.
EstadoDelCatalogo sumarPagina(EstadoDelCatalogo previo, Json pagina) =>
    sumarOfertas(previo, pagina, Oferta.desde);

/// Como [sumarPagina], para una lista cuyos renglones envuelven la publicación.
EstadoDelCatalogo sumarOfertas(
  EstadoDelCatalogo previo,
  Json pagina,
  Oferta Function(Json renglon) leer,
) {
  final vistas = {for (final o in previo.items) o.id};
  final fecha = pagina['proximoFecha'];
  return (
    items: [
      ...previo.items,
      for (final j in pagina['items'] as List<Object?>)
        if (leer(j! as Json) case final o when vistas.add(o.id)) o,
    ],
    proximoFecha: fecha is String ? DateTime.parse(fecha) : null,
    proximoId: siguiente(previo.proximoId, pagina['proximoId']),
    proximoCursor: siguiente(previo.proximoCursor, pagina['proximoCursor']),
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
      final r = await ref
          .read(dioProvider)
          .get<Json>(
            '/publicidad/catalogo',
            queryParameters: {
              'limite': PaginasDeLaTienda.tamanoDePagina,
              if (viejo) ...{
                'despuesDeFecha': previo.proximoFecha!
                    .toUtc()
                    .toIso8601String(),
                'despuesDeId': previo.proximoId,
              },
              'cursor': ?cursor,
              'q': ?f.qParaEnviar,
              'categoria': ?f.categoria,
              'precioMin': ?f.precioMin,
              'precioMax': ?f.precioMax,
              'entregaMaxDias': ?f.entregaMaxDias,
              'calificacionMin': ?f.calificacionMin,
              // RECIENTES es el orden por omisión del servidor: no se manda.
              if (f.orden != OrdenDeLaTienda.recientes) 'orden': f.orden.valor,
              if (f.zona case final z?) ...{
                'lat': z.latitud,
                'lon': z.longitud,
                'radioKm': z.radioKm,
              },
            },
          );
      if (f.zona != null) _exigirCercania(r.data!);
      return sumarPagina(previo, r.data!);
    } catch (e) {
      throw errorDeLaTienda(e);
    }
  }
}

/// Un servidor anterior a 3.0.0 ignora `lat` y `lon` y devuelve todo. Mostrar eso bajo «Hasta
/// 10 km» sería mentir: si ninguna oferta trae la cercanía, el filtro no está disponible.
void _exigirCercania(Json pagina) {
  final items = pagina['items'] as List<Object?>;
  if (items.isEmpty) return;
  if (items.any((i) => (i! as Json)['cercania'] != null)) return;
  throw const ErrorDeLaTienda(mensaje: mensajeNoDisponible, estado: 501);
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

/// La ficha de una publicación. `null` = ya no está a la venta (el servidor responde 404
/// igual para lo que no existe, venció o se retiró, y la pantalla lo dice así).
final publicacionDeAliadoProvider = FutureProvider.autoDispose
    .family<Oferta?, String>((ref, publicacionId) async {
      ref.watch(generacionDeSesionProvider);
      try {
        final r = await ref
            .read(dioProvider)
            .get<Json>(
              '/publicidad/catalogo/${Uri.encodeComponent(publicacionId)}',
            );
        return Oferta.desde(r.data!);
      } on FormatException {
        rethrow;
      } catch (e) {
        final error = errorDeDominio(e);
        if (error is ErrorDeApi && error.estado == 404) return null;
        throw error;
      }
    });
