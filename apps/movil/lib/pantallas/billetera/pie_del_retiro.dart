import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

/// El botón principal del pie de la pantalla de retiro (pedir el código, o reintentar con la evidencia ya verificada).
class PieDelRetiro extends StatelessWidget {
  const PieDelRetiro({
    super.key,
    required this.texto,
    required this.cargando,
    required this.motivoDeBloqueo,
    required this.onPressed,
  });

  final String texto;
  final bool cargando;
  final String? motivoDeBloqueo;
  final VoidCallback? onPressed;

  @override
  Widget build(BuildContext context) => Padding(
    padding: const EdgeInsets.only(top: Espacio.s3, bottom: Espacio.s4),
    child: Boton(
      texto: texto,
      variante: BotonVariante.primario,
      expandido: true,
      cargando: cargando,
      motivoDeBloqueo: motivoDeBloqueo,
      onPressed: onPressed,
    ),
  );
}
