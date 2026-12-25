import 'package:flutter/material.dart';

import '../atomos/iconos_de_marca.dart';
import '../atomos/heroe_de_texto.dart';
import '../moleculas/cabecera.dart';
import '../tokens/tokens.dart';

part 'pantalla_con_cabecera_delegado.dart';

/// Pantalla interior con cabecera grande que se compacta al desplazar (ADR-053,
/// H4.S2.M6), en lugar del `AppBar`. El título sigue al dedo, sin tiempo propio: nada
/// que apagar con movimiento reducido. El [cuerpo] trae su propio desplazamiento.
class PantallaConCabecera extends StatelessWidget {
  const PantallaConCabecera({
    super.key,
    required this.titulo,
    required this.cuerpo,
    this.accion,
    this.alVolver,
    this.heroe,
    this.conVolver = true,
  });

  final String titulo;

  /// Etiqueta de [HeroeDeTexto] del título grande: si la pantalla de origen tiene un
  /// [HeroeDeTexto] con la misma etiqueta, el título viaja desde ahí (H5.S2.M3).
  final Object? heroe;
  final Widget cuerpo;
  final Widget? accion;
  final VoidCallback? alVolver;

  /// `false` donde volver no corresponde (una subida en curso): no hay flecha, ni
  /// aunque haya pantalla anterior.
  final bool conVolver;

  @override
  Widget build(BuildContext context) {
    final arriba = MediaQuery.paddingOf(context).top;
    final escala = MediaQuery.textScalerOf(context);
    final t = Tokens.of(context);
    return LayoutBuilder(
      builder: (context, limites) {
        // El alto del título grande depende del ancho y del tamaño de letra del
        // sistema: se mide para que un título largo baje de renglón sin recortarse.
        final medida = TextPainter(
          text: TextSpan(text: titulo, style: Tipo.tituloPantalla),
          textScaler: escala,
          textDirection: Directionality.of(context),
          maxLines: 3,
        )..layout(maxWidth: limites.maxWidth - Espacio.s4 * 2);
        final altoDelTitulo = medida.height + Espacio.s3;
        medida.dispose();
        return NestedScrollView(
          headerSliverBuilder: (context, _) => [
            SliverPersistentHeader(
              pinned: true,
              delegate: _Cabecera(
                t: t,
                titulo: titulo,
                accion: accion,
                alVolver: alVolver,
                conVolver: conVolver,
                heroe: heroe,
                arriba: arriba,
                altoDelTitulo: altoDelTitulo,
              ),
            ),
          ],
          body: MediaQuery.removePadding(
            context: context,
            removeTop: true,
            child: cuerpo,
          ),
        );
      },
    );
  }
}
