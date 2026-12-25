import 'package:aportaya_diseno/errores.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../dominio/cliente.dart';
import '../../../proveedores/sesion.dart';
import 'catalogo_de_aliados.dart';
import 'errores_de_la_tienda.dart';
import 'lectura_de_la_tienda.dart';
import 'oferta.dart';

/// Lo que la persona marcó o desmarcó en esta sesión, por oferta. Manda sobre el `guardada` que
/// trajo cada lista: guardar en la ficha se ve en la grilla sin volver a pedirla.
class MarcasDeGuardado extends Notifier<Map<String, bool>> {
  final _enCurso = <String>{};

  @override
  Map<String, bool> build() {
    ref.watch(generacionDeSesionProvider);
    return const {};
  }

  /// Marca o desmarca ya (optimista) y lo confirma con el servidor. Si falla, vuelve a como
  /// estaba y devuelve el error para que la pantalla lo diga. Dos toques seguidos hacen un
  /// solo pedido; las dos operaciones son idempotentes en el servidor.
  Future<ErrorPresentable?> alternar(Oferta o) async {
    if (!_enCurso.add(o.id)) return null;
    final antes = state[o.id] ?? o.guardada ?? false;
    state = {...state, o.id: !antes};
    final dio = ref.read(dioProvider);
    final ruta = '/publicidad/catalogo/${Uri.encodeComponent(o.id)}/guardado';
    try {
      await (antes ? dio.delete<void>(ruta) : dio.put<void>(ruta));
      return null;
    } catch (e) {
      state = {...state, o.id: antes};
      return errorDeLaTienda(e);
    } finally {
      _enCurso.remove(o.id);
    }
  }
}

final marcasDeGuardadoProvider =
    NotifierProvider<MarcasDeGuardado, Map<String, bool>>(MarcasDeGuardado.new);

/// ¿Está guardada? `null` si el servidor no lo dice: ahí no se ofrece guardar.
final estaGuardadaProvider = Provider.autoDispose.family<bool?, Oferta>((
  ref,
  o,
) {
  if (o.guardada == null) return null;
  return ref.watch(marcasDeGuardadoProvider.select((m) => m[o.id])) ??
      o.guardada;
});

/// ¿El servidor ofrece guardar? Lo dice informando si cada oferta está guardada. Uno anterior a
/// eso no tiene la lista: la entrada a «Guardados» no se muestra.
final hayGuardadosProvider = Provider.autoDispose<bool>(
  (ref) =>
      ref
          .watch(catalogoDeAliadosProvider)
          .value
          ?.items
          .any((o) => o.guardada != null) ??
      false,
);

/// Las ofertas guardadas (CU-162), de la última a la primera, paginadas. Las que ya no están a
/// la venta siguen en la lista y lo dicen.
class OfertasGuardadas extends AsyncNotifier<EstadoDelCatalogo>
    with PaginasDeLaTienda {
  @override
  Future<EstadoDelCatalogo> build() async {
    ref.watch(generacionDeSesionProvider);
    return pedir(catalogoVacio);
  }

  @override
  Future<EstadoDelCatalogo> pedir(EstadoDelCatalogo previo) async {
    try {
      final r = await ref
          .read(dioProvider)
          .get<Json>(
            '/publicidad/guardados',
            queryParameters: {
              'limite': PaginasDeLaTienda.tamanoDePagina,
              'cursor': ?previo.proximoCursor,
            },
          );
      return sumarOfertas(
        previo,
        r.data!,
        (g) => Oferta.desde(
          g['publicacion'] as Json,
          guardada: true,
          disponible: g['disponible'] as bool,
        ),
      );
    } catch (e) {
      final error = errorDeLaTienda(e);
      // Quien llega por un enlace a un servidor que no tiene la lista: no es una falla.
      throw error is ErrorDeLaTienda && error.estado == 404
          ? const ErrorDeLaTienda(mensaje: mensajeNoDisponible, estado: 501)
          : error;
    }
  }
}

final ofertasGuardadasProvider =
    AsyncNotifierProvider.autoDispose<OfertasGuardadas, EstadoDelCatalogo>(
      OfertasGuardadas.new,
    );
