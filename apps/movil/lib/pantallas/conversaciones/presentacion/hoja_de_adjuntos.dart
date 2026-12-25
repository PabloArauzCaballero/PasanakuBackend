import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:flutter/material.dart';

import '../textos.dart';

enum OrigenDeAdjunto { galeria, camara, ubicacion }

/// Hoja modal para elegir qué adjuntar. Escape la cierra y el foco vuelve a la
/// barra (ruta modal de Flutter).
Future<OrigenDeAdjunto?> elegirAdjunto(BuildContext context) =>
    showModalBottomSheet<OrigenDeAdjunto>(
      context: context,
      showDragHandle: true,
      builder: (context) => SafeArea(
        child: Padding(
          padding: const EdgeInsets.only(bottom: Espacio.s4),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              for (final (o, icono, texto) in [
                (
                  OrigenDeAdjunto.galeria,
                  IconosDeMarca.galeria,
                  TextosDelChat.galeria,
                ),
                (
                  OrigenDeAdjunto.camara,
                  IconosDeMarca.camara,
                  TextosDelChat.camara,
                ),
                (
                  OrigenDeAdjunto.ubicacion,
                  IconosDeMarca.ubicacion,
                  TextosDelChat.ubicacion,
                ),
              ])
                ListTile(
                  leading: Icon(icono),
                  title: Text(texto),
                  onTap: () => Navigator.pop(context, o),
                ),
            ],
          ),
        ),
      ),
    );
