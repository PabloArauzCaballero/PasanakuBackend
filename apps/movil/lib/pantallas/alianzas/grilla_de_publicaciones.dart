import 'package:aportaya_cliente_publicidad/aportaya_cliente_publicidad.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import 'pie_del_catalogo.dart';
import 'rutas_de_la_tienda.dart';
import 'tarjeta_de_publicacion.dart';

/// Las tarjetas en columnas según el ancho (1 en el teléfono, 2 en tableta, 3 en escritorio)
/// y el «ver más» al pie. La usan la tienda y la página del socio.
class GrillaDePublicaciones extends StatelessWidget {
  const GrillaDePublicaciones({
    super.key,
    required this.items,
    required this.cargarMas,
    this.conSocio = true,
  });

  final List<PublicacionDelCatalogo> items;

  /// `null` si no hay más páginas.
  final Future<bool> Function()? cargarMas;

  /// `false` en la página del socio: el comercio no se vuelve a ofrecer como enlace.
  final bool conSocio;

  static int columnasPara(double ancho) => ancho >= 1000
      ? 3
      : ancho >= 600
      ? 2
      : 1;

  @override
  Widget build(BuildContext context) {
    final cargarMas = this.cargarMas;
    Widget tarjeta(PublicacionDelCatalogo p) => TarjetaDePublicacion(
      publicacion: p,
      alTocar: () => context.push(rutaDeLaPublicacion(p.publicacionId)),
      alTocarSocio: conSocio
          ? () => context.push(rutaDelSocio(p.aliado.socioId))
          : null,
    );
    return LayoutBuilder(
      builder: (context, limites) {
        final columnas = columnasPara(limites.maxWidth);
        return Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            // Por filas de igual alto: en una fila, todas las tarjetas terminan juntas.
            for (var i = 0; i < items.length; i += columnas)
              IntrinsicHeight(
                child: Row(
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  children: [
                    for (var c = 0; c < columnas; c++) ...[
                      if (c > 0) const SizedBox(width: Espacio.s3),
                      Expanded(
                        child: i + c < items.length
                            ? tarjeta(items[i + c])
                            : const SizedBox.shrink(),
                      ),
                    ],
                  ],
                ),
              ),
            if (cargarMas != null) PieDelCatalogo(cargarMas: cargarMas),
          ],
        );
      },
    );
  }
}
