import 'package:flutter/material.dart';

import 'refresco_de_marca.dart';

/// Una lista de pantalla que se refresca **tirando hacia abajo con la marca** (H5.S2.M6):
/// el reemplazo de `RefreshIndicator` + `ListView` en las pantallas que no son un
/// `Column` fijo. Pone el [RefrescoDeMarca] como primer sliver y el resto de los
/// [children] debajo, con el [padding] que tendría el `ListView`.
///
/// Siempre se puede arrastrar —aunque el contenido no llene la pantalla— y la física
/// rebota, que es lo que hace visible el tirón antes de que se dispare el refresco.
class ListaConRefrescoDeMarca extends StatelessWidget {
  const ListaConRefrescoDeMarca({
    super.key,
    required this.alRefrescar,
    required this.children,
    this.padding = EdgeInsets.zero,
  });

  final Future<void> Function() alRefrescar;
  final List<Widget> children;
  final EdgeInsetsGeometry padding;

  @override
  Widget build(BuildContext context) => CustomScrollView(
    physics: const AlwaysScrollableScrollPhysics(
      parent: BouncingScrollPhysics(),
    ),
    slivers: [
      RefrescoDeMarca(alRefrescar: alRefrescar),
      SliverPadding(
        padding: padding,
        sliver: SliverList(delegate: SliverChildListDelegate(children)),
      ),
    ],
  );
}
