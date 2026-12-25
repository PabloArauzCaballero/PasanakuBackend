import 'package:aportaya_diseno/atomos/avatar.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/tinte.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'dominio/lectura_de_la_tienda.dart';
import 'foto_de_la_oferta.dart';
import 'textos_de_la_tienda.dart';

/// Quién vende, con la puerta a su página. Solo venden negocios verificados (decisión del
/// usuario): se dice con palabras y con el escudo.
class TarjetaDelVendedor extends ConsumerWidget {
  const TarjetaDelVendedor({
    super.key,
    required this.nombre,
    required this.socioId,
    required this.logoUrl,
    required this.alTocar,
  });
  final String nombre;
  final String? logoUrl;

  /// De acá sale el tono de sus iniciales: el mismo en la ficha, su página y el chat.
  final String socioId;
  final VoidCallback alTocar;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final t = Tokens.of(context);
    final logo = direccionDeImagen(logoUrl);
    return Semantics(
      container: true,
      button: true,
      label: TextosDeLaTienda.verVendedor(nombre),
      onTap: alTocar,
      excludeSemantics: true,
      child: Tarjeta(
        key: const ValueKey('ficha-vendedor'),
        nivel: NivelDeTarjeta.plana,
        onTap: alTocar,
        child: Row(
          children: [
            Avatar(
              nombre: nombre,
              tinte: tinteDe(socioId),
              tamano: Espacio.s7,
              imagen: logo == null
                  ? null
                  : ref.watch(imagenDeLaTiendaProvider)(logo),
            ),
            const SizedBox(width: Espacio.s3),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    nombre,
                    maxLines: 2,
                    overflow: TextOverflow.ellipsis,
                    style: Tipo.cuerpoFuerte.copyWith(color: t.text),
                  ),
                  const SizedBox(height: Espacio.s1),
                  Row(
                    children: [
                      Icon(
                        IconosDeMarca.custodia,
                        size: Espacio.s4,
                        color: t.brandTexto,
                      ),
                      const SizedBox(width: Espacio.s1),
                      Flexible(
                        child: Text(
                          TextosDeLaTienda.verificado,
                          style: Tipo.cuerpoChico.copyWith(color: t.text2),
                        ),
                      ),
                    ],
                  ),
                ],
              ),
            ),
            Icon(IconosDeMarca.seguir, size: Espacio.s5, color: t.text2),
          ],
        ),
      ),
    );
  }
}
