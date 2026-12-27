import 'package:flutter/material.dart';

import '../../atomos/iconos_de_marca.dart';

import '../../tokens/tokens.dart';

/// Una ubicación dentro de la burbuja: vista previa (el mapa lo inyecta quien la
/// usa, con su atribución), etiqueta opcional, coordenadas en texto y las salidas
/// a las apps de mapas. Alto estable: la vista previa no empuja el hilo al cargar.
class TarjetaDeUbicacion extends StatelessWidget {
  const TarjetaDeUbicacion({
    super.key,
    required this.coordenadas,
    required this.vistaPrevia,
    this.etiqueta,
    this.onAbrirGoogleMaps,
    this.onAbrirAppleMaps,
    this.altoDeVista = Espacio.s7 * 3,
  });

  /// «-16.50000, -68.15000».
  final String coordenadas;
  final Widget vistaPrevia;
  final String? etiqueta;
  final VoidCallback? onAbrirGoogleMaps;
  final VoidCallback? onAbrirAppleMaps;
  final double altoDeVista;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final texto = Theme.of(context).textTheme;
    final e = etiqueta;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      mainAxisSize: MainAxisSize.min,
      children: [
        ClipRRect(
          borderRadius: BorderRadius.circular(Radios.md),
          child: SizedBox(
            height: altoDeVista,
            child: Semantics(
              label: 'Mapa de ${e ?? 'la ubicación'}',
              image: true,
              child: vistaPrevia,
            ),
          ),
        ),
        const SizedBox(height: Espacio.s2),
        if (e != null && e.isNotEmpty)
          Text(e, style: texto.titleSmall?.copyWith(color: t.text)),
        Row(
          children: [
            Icon(IconosDeMarca.ubicacion, size: Espacio.s4, color: t.text2),
            const SizedBox(width: Espacio.s1),
            Flexible(
              child: SelectableText(
                coordenadas,
                style: texto.bodySmall?.copyWith(color: t.text2),
              ),
            ),
          ],
        ),
        Wrap(
          spacing: Espacio.s2,
          children: [
            if (onAbrirGoogleMaps != null)
              _Salida(texto: 'Abrir en Google Maps', onTap: onAbrirGoogleMaps!),
            if (onAbrirAppleMaps != null)
              _Salida(texto: 'Abrir en Apple Maps', onTap: onAbrirAppleMaps!),
          ],
        ),
      ],
    );
  }
}

class _Salida extends StatelessWidget {
  const _Salida({required this.texto, required this.onTap});
  final String texto;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) => TextButton.icon(
    onPressed: onTap,
    icon: const Icon(IconosDeMarca.abrirAfuera, size: Espacio.s4),
    label: Text(texto),
    style: TextButton.styleFrom(
      minimumSize: const Size(Tactil.minimo, Tactil.minimo),
    ),
  );
}
