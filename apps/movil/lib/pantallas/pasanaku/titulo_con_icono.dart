import 'package:aportaya_diseno/atomos/icono_en_disco.dart';
import 'package:aportaya_diseno/atomos/tinte.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

/// El encabezado de una tarjeta del grupo: un ícono en disco que dice de qué se trata y el
/// título al lado. El ícono es adorno; el lector de pantalla lee solo el título, como encabezado.
class TituloConIcono extends StatelessWidget {
  const TituloConIcono({
    super.key,
    required this.titulo,
    required this.icono,
    this.tinte = Tinte.marca,
  });

  final String titulo;
  final IconData icono;
  final Tinte tinte;

  @override
  Widget build(BuildContext context) => Row(
    children: [
      IconoEnDisco(icono: icono, tinte: tinte),
      const SizedBox(width: Espacio.s3),
      Expanded(
        child: Semantics(
          header: true,
          child: Text(
            titulo,
            style: Tipo.titulo3.copyWith(color: Tokens.of(context).text),
          ),
        ),
      ),
    ],
  );
}
