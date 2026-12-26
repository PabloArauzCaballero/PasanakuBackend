import 'package:aportaya_diseno/atomos/esqueleto.dart';
import 'package:aportaya_diseno/atomos/texto_grande.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import 'dominio/oferta.dart';
import 'marco_de_publicacion.dart';
import 'pie_del_catalogo.dart';
import 'rutas_de_la_tienda.dart';
import 'tarjeta_de_publicacion.dart';

/// Cuántas columnas entran: 2 en el teléfono, 3 desde 600 y 4 desde 840 dp (las clases de
/// ventana de Android). Con la letra agrandada, la mitad: a 2× un precio no entra en 160 dp y
/// recortarlo sería peor que bajar (WCAG 1.4.10).
int columnasPara(double ancho, {bool textoGrande = false}) {
  final n = ancho >= 840
      ? 4
      : ancho >= 600
      ? 3
      : 2;
  return textoGrande ? (n / 2).floor() : n;
}

/// Las ofertas en columnas, como sliver **perezoso**: arma solo las filas que se ven. Cada fila
/// toma el alto de su contenido, así que ningún texto se corta por el tamaño de letra. Al pie,
/// la página siguiente se pide sola al llegar. La usan la tienda, el comercio y los guardados.
class GrillaDePublicaciones extends StatelessWidget {
  const GrillaDePublicaciones({
    super.key,
    required this.items,
    required this.cargarMas,
    this.siguiente,
    this.conSocio = true,
    this.accionDe,
  });

  final List<Oferta> items;

  /// `null` si no hay más páginas.
  final Future<bool> Function()? cargarMas;

  /// Lo que identifica la página que falta (su cursor).
  final String? siguiente;

  /// `false` en la página del comercio: no se repite su nombre en cada tarjeta.
  final bool conSocio;

  /// La acción de la esquina de cada foto (guardar).
  final Widget Function(Oferta oferta)? accionDe;

  @override
  Widget build(BuildContext context) {
    final cargarMas = this.cargarMas;
    final grande = esTextoGrande(context);
    return SliverLayoutBuilder(
      builder: (context, limites) {
        final columnas = columnasPara(
          limites.crossAxisExtent,
          textoGrande: grande,
        );
        final filas = (items.length / columnas).ceil();
        return SliverList.builder(
          itemCount: filas + (cargarMas == null ? 0 : 1),
          itemBuilder: (context, fila) {
            if (fila == filas) {
              return PieDelCatalogo(
                // Cada página, un pie nuevo: aunque no haya sumado ninguna, sigue pidiendo.
                key: ValueKey(siguiente),
                cargarMas: cargarMas!,
              );
            }
            return FilaDeLaGrilla(
              columnas: columnas,
              celda: (c) {
                final i = fila * columnas + c;
                if (i >= items.length) return null;
                final o = items[i];
                return TarjetaDePublicacion(
                  oferta: o,
                  conSocio: conSocio,
                  accion: accionDe?.call(o),
                  alTocar: () => context.push(rutaDeLaPublicacion(o.id)),
                );
              },
            );
          },
        );
      },
    );
  }
}

/// Una fila de la grilla: celdas del mismo ancho, con su separación. La comparten las tarjetas y
/// el esqueleto, para que al llegar los datos nada se corra.
class FilaDeLaGrilla extends StatelessWidget {
  const FilaDeLaGrilla({
    super.key,
    required this.columnas,
    required this.celda,
  });
  final int columnas;
  final Widget? Function(int columna) celda;

  @override
  Widget build(BuildContext context) => Padding(
    padding: const EdgeInsets.only(bottom: Espacio.s3),
    // Todas las de una fila miden lo que la más alta: los bordes cierran parejos.
    child: IntrinsicHeight(
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          for (var c = 0; c < columnas; c++) ...[
            if (c > 0) const SizedBox(width: Espacio.s3),
            Expanded(child: celda(c) ?? const SizedBox.shrink()),
          ],
        ],
      ),
    ),
  );
}

/// La carga de la grilla, con su misma forma: fotos cuadradas y dos renglones.
class EsqueletoDeGrilla extends StatelessWidget {
  const EsqueletoDeGrilla({super.key, this.filas = 3});
  final int filas;

  @override
  Widget build(BuildContext context) {
    final color = colorDeEsqueleto(context);
    Widget barra(double parte) => Padding(
      padding: const EdgeInsets.only(top: Espacio.s2),
      child: FractionallySizedBox(
        widthFactor: parte,
        alignment: Alignment.centerLeft,
        child: Container(
          height: Espacio.s4,
          decoration: BoxDecoration(
            color: color,
            borderRadius: BorderRadius.circular(Radios.sm),
          ),
        ),
      ),
    );
    return LayoutBuilder(
      builder: (context, limites) {
        final columnas = columnasPara(
          limites.maxWidth,
          textoGrande: esTextoGrande(context),
        );
        return Column(
          children: [
            for (var f = 0; f < filas; f++)
              FilaDeLaGrilla(
                columnas: columnas,
                celda: (_) => MarcoDePublicacion(
                  foto: AspectRatio(
                    aspectRatio: 1,
                    child: DecoratedBox(
                      decoration: BoxDecoration(
                        color: color,
                        borderRadius: BorderRadius.circular(Radios.md),
                      ),
                    ),
                  ),
                  textos: [barra(0.5), barra(0.9)],
                ),
              ),
          ],
        );
      },
    );
  }
}
