import 'package:aportaya_diseno/atomos/avatar.dart';
import 'package:aportaya_diseno/atomos/chip_estado.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/texto_grande.dart';
import 'package:aportaya_diseno/atomos/tinte.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import '../pasanaku/abrir_mi_grupo.dart';
import '../pasanaku/dominio/mis_grupos.dart';
import '../pasanaku/textos.dart';

/// Un grupo que pide algo, en Inicio: quién es, qué falta y la flecha para entrar.
class AvisoDeUnGrupo extends ConsumerWidget {
  const AvisoDeUnGrupo({
    super.key,
    required this.grupo,
    required this.aviso,
    required this.tono,
    this.enCarrusel = false,
  });

  final GrupoMio grupo;
  final String aviso;
  final Tono tono;

  /// En el carrusel la celda tiene alto fijo: el estado va en una línea (el texto completo
  /// ya viaja en la etiqueta de la tarjeta). A lo ancho envuelve.
  final bool enCarrusel;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final t = Tokens.of(context);
    final nombre = grupo.nombre ?? TextosPasanaku.grupoSinNombre;
    return Tarjeta(
      etiqueta: '$nombre, $aviso',
      onTap: () => abrirMiGrupo(context, ref, grupo, nombre: nombre),
      child: Row(
        children: [
          // Con letra grande, el ancho es para el nombre y el aviso.
          if (!esTextoGrande(context)) ...[
            Avatar(nombre: nombre, tinte: tinteDe(grupo.grupoId)),
            const SizedBox(width: Espacio.s3),
          ],
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  nombre,
                  style: Tipo.titulo3.copyWith(color: t.text),
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                ),
                const SizedBox(height: Espacio.s1),
                ChipEstado(texto: aviso, tono: tono, unaLinea: enCarrusel),
              ],
            ),
          ),
          Icon(IconosDeMarca.seguir, color: t.text3),
        ],
      ),
    );
  }
}
