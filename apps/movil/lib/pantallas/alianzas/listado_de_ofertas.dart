import 'package:aportaya_diseno/organismos/estado_de_pantalla.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'boton_de_guardar.dart';
import 'dominio/catalogo_de_aliados.dart';
import 'grilla_de_publicaciones.dart';
import 'textos_de_la_tienda.dart';

/// Una lista de ofertas con sus cuatro estados, como sliver: con datos es la grilla perezosa;
/// lo demás (cargando, vacío, error) ocupa un solo bloque. La comparten la tienda, el comercio y
/// los guardados.
class ListadoDeOfertas extends StatelessWidget {
  const ListadoDeOfertas({
    super.key,
    required this.valor,
    required this.vacio,
    required this.reintentar,
    required this.cargarMas,
    this.error,
    this.conSocio = true,
  });

  final AsyncValue<EstadoDelCatalogo> valor;
  final Widget vacio;
  final VoidCallback reintentar;
  final Future<bool> Function() cargarMas;

  /// Reemplaza al error genérico cuando la pantalla sabe decir algo mejor.
  final Widget? error;
  final bool conSocio;

  @override
  Widget build(BuildContext context) {
    Widget bloque() => SliverToBoxAdapter(
      child: EstadoDePantalla<EstadoDelCatalogo>(
        valor: valor,
        etiquetaDeCarga: TextosDeLaTienda.cargando,
        esqueleto: const EsqueletoDeGrilla(),
        reintentar: reintentar,
        mensajeVacio: '',
        exito: (_) => const SizedBox.shrink(),
      ),
    );
    return valor.when(
      skipLoadingOnRefresh: true,
      loading: bloque,
      error: (_, _) =>
          error == null ? bloque() : SliverToBoxAdapter(child: error),
      data: (d) => d.items.isEmpty
          ? SliverToBoxAdapter(child: vacio)
          : GrillaDePublicaciones(
              items: d.items,
              conSocio: conSocio,
              cargarMas: hayMas(d) ? cargarMas : null,
              siguiente: d.proximoCursor ?? d.proximoId,
              accionDe: (o) => BotonDeGuardar(oferta: o),
            ),
    );
  }
}
