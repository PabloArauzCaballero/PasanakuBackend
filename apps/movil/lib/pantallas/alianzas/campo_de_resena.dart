import 'package:aportaya_diseno/atomos/campo.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import 'textos_de_mis_compras.dart';

/// El texto de una reseña o sugerencia: varias líneas, tope del contrato (1000), contador
/// visible debajo y el error del servidor (AP-CU141-03 / AP-CU142-03) en el propio campo.
class CampoDeResena extends StatelessWidget {
  const CampoDeResena({
    super.key,
    required this.etiqueta,
    required this.ayuda,
    required this.controlador,
    required this.habilitado,
    this.error,
  });

  static const maximo = 1000;

  final String etiqueta;
  final String ayuda;
  final TextEditingController controlador;
  final bool habilitado;
  final String? error;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Campo(
          etiqueta: etiqueta,
          ayuda: ayuda,
          controlador: controlador,
          habilitado: habilitado,
          error: error,
          lineas: 4,
          accionDeTeclado: TextInputAction.newline,
          tipoDeTeclado: TextInputType.multiline,
          formateadores: [LengthLimitingTextInputFormatter(maximo)],
        ),
        ListenableBuilder(
          listenable: controlador,
          builder: (context, _) => Text(
            TextosDeMisCompras.contador(controlador.text.length, maximo),
            textAlign: TextAlign.end,
            style: Tipo.ayuda.copyWith(color: t.text3),
          ),
        ),
      ],
    );
  }
}
