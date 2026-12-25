import 'package:aportaya_cliente_publicidad/aportaya_cliente_publicidad.dart';
import 'package:aportaya_diseno/atomos/avatar.dart';
import 'package:aportaya_diseno/atomos/chip_estado.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

/// La cabecera de la página del socio: logo (o sus iniciales si no hay o no carga), nombre
/// verificado, categoría principal y descripción. Solo lo que el contrato da (respuesta mínima:
/// nunca documento ni contacto).
class CabeceraDelSocio extends StatelessWidget {
  const CabeceraDelSocio({super.key, required this.perfil});
  final PerfilPublicoDeSocio perfil;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final p = perfil;
    final logo = p.logoUrl;
    final categoria = p.categoriaPrincipal;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Row(
          children: [
            Avatar(
              nombre: p.nombre,
              tamano: Espacio.s7 + Espacio.s4,
              imagen: logo == null ? null : NetworkImage(logo),
            ),
            const SizedBox(width: Espacio.s3),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Semantics(
                    header: true,
                    child: Text(
                      p.nombre,
                      style: Tipo.titulo2.copyWith(color: t.text),
                    ),
                  ),
                  if (categoria != null) ...[
                    const SizedBox(height: Espacio.s1),
                    ChipEstado(texto: categoria.nombre),
                  ],
                ],
              ),
            ),
          ],
        ),
        if (p.descripcion case final texto? when texto.trim().isNotEmpty) ...[
          const SizedBox(height: Espacio.s3),
          Text(texto, style: Tipo.cuerpo.copyWith(color: t.text2)),
        ],
      ],
    );
  }
}
