import 'package:flutter/material.dart';

import '../../atomos/iconos_de_marca.dart';

import '../../atomos/avatar.dart';
import '../../atomos/hundido_al_tocar.dart';
import '../../atomos/tinte.dart';
import '../../tokens/tokens.dart';

/// Una conversación en la lista «Mensajes»: avatar, nombre, último mensaje, hora y
/// cuántos sin leer. Tonta: el texto del último mensaje ya viene resumido («Foto»,
/// «Audio de 0:42») por quien la usa. Los no leídos se dicen con número y con texto
/// («3 sin leer»), nunca solo con color (regla 95.4.6).
class FilaDeChat extends StatelessWidget {
  const FilaDeChat({
    super.key,
    required this.nombre,
    required this.ultimoMensaje,
    required this.hora,
    this.noLeidos = 0,
    this.silenciada = false,
    this.bloqueada = false,
    this.imagen,
    this.onTap,
    this.tinte,
  });

  final String nombre;
  final String ultimoMensaje;
  final String hora;
  final int noLeidos;
  final bool silenciada;
  final bool bloqueada;
  final ImageProvider? imagen;
  final VoidCallback? onTap;

  /// El tono del negocio (`tinteDe` de su id).
  final Tinte? tinte;

  String get _sinLeer => switch (noLeidos) {
    0 => '',
    1 => '1 sin leer',
    _ => '$noLeidos sin leer',
  };

  String get _etiqueta => [
    nombre,
    if (noLeidos > 0) _sinLeer,
    if (silenciada) 'silenciada',
    if (bloqueada) 'bloqueada',
    ultimoMensaje,
    hora,
  ].join('. ');

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final texto = Theme.of(context).textTheme;
    final fuerte = noLeidos > 0;
    return Semantics(
      button: onTap != null,
      label: _etiqueta,
      onTap: onTap,
      excludeSemantics: true,
      child: HundidoAlTocar(
        activo: onTap != null,
        child: InkWell(
          onTap: onTap,
          child: ConstrainedBox(
            constraints: const BoxConstraints(minHeight: Espacio.s7),
            child: Padding(
              padding: const EdgeInsets.symmetric(
                horizontal: Espacio.s4,
                vertical: Espacio.s3,
              ),
              child: Row(
                children: [
                  Avatar(nombre: nombre, imagen: imagen, tinte: tinte),
                  const SizedBox(width: Espacio.s3),
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          nombre,
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis,
                          style: texto.titleSmall?.copyWith(
                            color: t.text,
                            fontWeight: fuerte
                                ? FontWeight.w700
                                : FontWeight.w500,
                          ),
                        ),
                        Text(
                          ultimoMensaje,
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis,
                          style: texto.bodyMedium?.copyWith(
                            color: fuerte ? t.text : t.text2,
                          ),
                        ),
                      ],
                    ),
                  ),
                  const SizedBox(width: Espacio.s2),
                  _Lateral(
                    hora: hora,
                    noLeidos: noLeidos,
                    silenciada: silenciada,
                    bloqueada: bloqueada,
                  ),
                ],
              ),
            ),
          ),
        ),
      ),
    );
  }
}

class _Lateral extends StatelessWidget {
  const _Lateral({
    required this.hora,
    required this.noLeidos,
    required this.silenciada,
    required this.bloqueada,
  });

  final String hora;
  final int noLeidos;
  final bool silenciada;
  final bool bloqueada;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final texto = Theme.of(context).textTheme;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.end,
      children: [
        Text(hora, style: texto.bodySmall?.copyWith(color: t.text3)),
        const SizedBox(height: Espacio.s1),
        Row(
          mainAxisSize: MainAxisSize.min,
          children: [
            if (bloqueada)
              Icon(IconosDeMarca.rechazado, size: Espacio.s4, color: t.text3),
            if (silenciada)
              Icon(IconosDeMarca.silenciado, size: Espacio.s4, color: t.text3),
            if (noLeidos > 0) ...[
              const SizedBox(width: Espacio.s1),
              DecoratedBox(
                decoration: BoxDecoration(
                  color: t.verdeSolido,
                  borderRadius: BorderRadius.circular(Radios.pill),
                ),
                child: Padding(
                  padding: const EdgeInsets.symmetric(
                    horizontal: Espacio.s2,
                    vertical: Espacio.s1 / 2,
                  ),
                  child: Text(
                    noLeidos > 99 ? '99+' : '$noLeidos',
                    style: texto.labelSmall?.copyWith(
                      color: t.sobreVerdeSolido,
                      fontWeight: FontWeight.w700,
                    ),
                  ),
                ),
              ),
            ],
          ],
        ),
      ],
    );
  }
}
