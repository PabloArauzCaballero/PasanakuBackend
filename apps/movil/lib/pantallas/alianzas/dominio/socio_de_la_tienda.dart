import 'package:aportaya_cliente_publicidad/aportaya_cliente_publicidad.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../dominio/cliente.dart';
import '../../../dominio/errores.dart';
import '../../../proveedores/sesion.dart';
import 'catalogo_de_aliados.dart';
import 'errores_de_la_tienda.dart';
import 'lectura_de_la_tienda.dart';

/// El perfil público de un socio (CU-140, `GET /publicidad/socios/{id}`). `null` = el
/// servidor respondió 404: no existe, no está activo o no tiene nada a la venta; la pantalla
/// lo dice igual en todos los casos (no se cuenta por qué).
final perfilDeSocioProvider = FutureProvider.autoDispose
    .family<PerfilPublicoDeSocio?, String>((ref, socioId) async {
      ref.watch(generacionDeSesionProvider);
      try {
        final r = await DefaultApi(
          ref.read(dioProvider),
        ).verPerfilDeSocio(socioId: socioId);
        return r.data;
      } catch (e) {
        final error = errorDeDominio(e);
        if (error is ErrorDeApi && error.estado == 404) return null;
        throw errorDeLaTienda(e);
      }
    });

/// Las publicaciones de un socio (`GET /publicidad/socios/{id}/catalogo`), sin filtros (la
/// página del socio no los ofrece), paginadas con el cursor opaco.
class CatalogoDelSocio extends AsyncNotifier<EstadoDelCatalogo>
    with PaginasDeLaTienda {
  CatalogoDelSocio(this.socioId);
  final String socioId;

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
            '/publicidad/socios/${Uri.encodeComponent(socioId)}/catalogo',
            queryParameters: {
              'limite': PaginasDeLaTienda.tamanoDePagina,
              'cursor': ?previo.proximoCursor,
            },
          );
      return sumarPagina(previo, r.data!);
    } catch (e) {
      throw errorDeLaTienda(e);
    }
  }
}

final catalogoDelSocioProvider = AsyncNotifierProvider.autoDispose
    .family<CatalogoDelSocio, EstadoDelCatalogo, String>(CatalogoDelSocio.new);
