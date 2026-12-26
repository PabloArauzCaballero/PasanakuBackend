import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import 'dominio/anuncio.dart';
import 'textos.dart';

/// Lo que se ve de un anuncio: la marca «Publicidad», la imagen, el texto y a dónde lleva.
class TarjetaDeAnuncio extends StatelessWidget {
  const TarjetaDeAnuncio({
    super.key,
    required this.anuncio,
    required this.alTocar,
  });

  final Anuncio anuncio;
  final VoidCallback? alTocar;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final d = anuncio.datos;
    final imagen = anuncio.imagen;
    final texto = d.texto;
    return Semantics(
      container: true,
      button: alTocar != null,
      label: TextosDeAnuncios.etiqueta(d.anunciante, d.titulo, texto),
      hint: alTocar == null ? null : TextosDeAnuncios.verTienda,
      onTap: alTocar,
      excludeSemantics: true,
      child: Tarjeta(
        nivel: NivelDeTarjeta.plana,
        onTap: alTocar,
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            _Marca(anunciante: d.anunciante),
            const SizedBox(height: Espacio.s3),
            if (imagen != null) ...[
              ClipRRect(
                borderRadius: BorderRadius.circular(Radios.md),
                child: AspectRatio(
                  // La misma proporción que la vista previa del backoffice.
                  aspectRatio: 2,
                  child: ColoredBox(
                    color: t.surface2,
                    child: LayoutBuilder(
                      builder: (context, l) => Image(
                        image: ResizeImage.resizeIfNeeded(
                          (l.maxWidth * MediaQuery.devicePixelRatioOf(context))
                              .ceil(),
                          null,
                          MemoryImage(imagen),
                        ),
                        fit: BoxFit.cover,
                        width: double.infinity,
                        height: double.infinity,
                        errorBuilder: (_, _, _) => const SizedBox.shrink(),
                      ),
                    ),
                  ),
                ),
              ),
              const SizedBox(height: Espacio.s3),
            ],
            Text(d.titulo, style: Theme.of(context).textTheme.titleMedium),
            if (texto != null && texto.isNotEmpty) ...[
              const SizedBox(height: Espacio.s1),
              Text(texto, style: Tipo.cuerpo.copyWith(color: t.text2)),
            ],
            if (alTocar != null) ...[
              const SizedBox(height: Espacio.s3),
              Row(
                children: [
                  Flexible(
                    child: Text(
                      TextosDeAnuncios.verTienda,
                      style: Theme.of(
                        context,
                      ).textTheme.labelLarge?.copyWith(color: t.brandTexto),
                    ),
                  ),
                  const SizedBox(width: Espacio.s1),
                  Icon(
                    IconosDeMarca.siguiente,
                    size: Espacio.s4,
                    color: t.brandTexto,
                  ),
                ],
              ),
            ],
          ],
        ),
      ),
    );
  }
}

/// «Publicidad» primero, con su borde: no se confunde con una tarjeta de la casa.
class _Marca extends StatelessWidget {
  const _Marca({required this.anunciante});
  final String anunciante;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final letra = Theme.of(context).textTheme.labelMedium;
    return Wrap(
      spacing: Espacio.s2,
      runSpacing: Espacio.s1,
      crossAxisAlignment: WrapCrossAlignment.center,
      children: [
        DecoratedBox(
          decoration: BoxDecoration(
            border: Border.all(color: t.text2, width: Borde.fino),
            borderRadius: BorderRadius.circular(Radios.sm),
          ),
          child: Padding(
            padding: const EdgeInsets.symmetric(
              horizontal: Espacio.s2,
              vertical: Espacio.s1,
            ),
            child: Text(
              TextosDeAnuncios.marca,
              style: letra?.copyWith(color: t.text),
            ),
          ),
        ),
        Text(
          TextosDeAnuncios.de(anunciante),
          style: letra?.copyWith(color: t.text2),
        ),
      ],
    );
  }
}
