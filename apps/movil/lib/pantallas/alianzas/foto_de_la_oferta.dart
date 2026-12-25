import 'package:aportaya_diseno/atomos/esqueleto.dart';
import 'package:aportaya_diseno/atomos/icono_de_categoria.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/movimiento.dart';
import 'package:aportaya_diseno/atomos/respaldo_de_foto.dart';
import 'package:aportaya_diseno/atomos/tinte.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../dominio/cliente.dart';
import 'textos_de_la_tienda.dart';

/// De dónde sale la foto de una dirección. En la app, de la red; las capturas y las pruebas
/// ponen una imagen propia para no depender de ella.
///
/// Una dirección que empieza con `/` es del gateway y se resuelve contra su origen (contrato
/// 3.0.0, «IMAGENES»); no exige sesión, así que el visor no manda el token.
final imagenDeLaTiendaProvider = Provider<ImageProvider Function(String url)>((
  ref,
) {
  final gateway = Uri.parse(ref.watch(dioProvider).options.baseUrl);
  return (url) => NetworkImage(gateway.resolve(url).toString());
});

/// Una foto de la tienda, **cuadrada**: ocupa su lugar desde el principio (no empuja nada al
/// llegar), se decodifica al ancho que tiene en pantalla (una foto de 3000 px en una tarjeta de
/// 160 no gasta 3000 px de memoria) y entra con un fundido. Sin foto, o si no se puede bajar, se
/// ve el respaldo del mismo tamaño (regla 95.4.5).
class FotoDeLaOferta extends ConsumerWidget {
  const FotoDeLaOferta({
    super.key,
    required this.url,
    this.etiqueta = TextosDeLaTienda.imagenDe,
    this.radio = Radios.md,
    this.categoria,
    this.tinteSinCategoria = Tinte.marca,
  });

  final String? url;

  /// Lo que dice el lector; `null` si quien la usa ya lo dice (la tarjeta).
  final String? etiqueta;
  final double radio;

  /// El código de la categoría: sin foto, se ve su ícono. `null` donde el contrato no lo da
  /// (una compra, el producto de un chat): se ve un paquete.
  final String? categoria;

  /// El tono del respaldo cuando no se sabe la categoría: el del negocio, si se conoce.
  final Tinte tinteSinCategoria;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final direccion = url;
    final codigo = categoria;
    final respaldo = RespaldoDeFoto(
      icono: codigo == null
          ? IconosDeMarca.inventario
          : iconoDeCategoria(codigo),
      radio: radio,
      tinte: codigo == null ? tinteSinCategoria : tinteDeCategoria(codigo),
    );
    final foto = ClipRRect(
      borderRadius: BorderRadius.circular(radio),
      child: AspectRatio(
        aspectRatio: 1,
        child: direccion == null || direccion.isEmpty
            ? respaldo
            : LayoutBuilder(
                builder: (context, limites) => Image(
                  image: ResizeImage.resizeIfNeeded(
                    (limites.maxWidth * MediaQuery.devicePixelRatioOf(context))
                        .ceil(),
                    null,
                    ref.watch(imagenDeLaTiendaProvider)(direccion),
                  ),
                  fit: BoxFit.cover,
                  excludeFromSemantics: true,
                  frameBuilder: (context, imagen, cuadro, yaEstaba) =>
                      _AlLlegar(
                        llego: yaEstaba || cuadro != null,
                        imagen: imagen,
                      ),
                  errorBuilder: (_, _, _) => respaldo,
                ),
              ),
      ),
    );
    final dice = etiqueta;
    if (dice == null) return ExcludeSemantics(child: foto);
    return Semantics(container: true, image: true, label: dice, child: foto);
  }
}

class _AlLlegar extends StatelessWidget {
  const _AlLlegar({required this.llego, required this.imagen});
  final bool llego;
  final Widget imagen;

  @override
  Widget build(BuildContext context) => ColoredBox(
    // Al llegar queda la superficie: una foto con fondo transparente se ve igual en la grilla,
    // en la ficha y en una compra.
    color: llego ? Tokens.of(context).surface2 : colorDeEsqueleto(context),
    child: AnimatedOpacity(
      opacity: llego ? 1 : 0,
      duration: duracion(context, Movimiento.entrada),
      curve: Movimiento.llega,
      child: SizedBox.expand(child: imagen),
    ),
  );
}
