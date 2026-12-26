import 'package:aportaya_diseno/atomos/campo.dart';
import 'package:aportaya_diseno/atomos/grupo_radio.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import 'dominio/cu03_declarar_cargo_publico.dart' show largoDelCargoPublico;
import 'textos.dart';
import 'textos_de_tramites.dart';

/// La pregunta y, si la respuesta es que sí, el cargo y la institución.
class FormularioDeCargoPublico extends StatelessWidget {
  const FormularioDeCargoPublico({
    super.key,
    required this.esPep,
    required this.cargo,
    required this.institucion,
    required this.habilitado,
    required this.onRespuesta,
    required this.onChanged,
  });

  final bool? esPep;
  final TextEditingController cargo;
  final TextEditingController institucion;
  final bool habilitado;
  final ValueChanged<bool?> onRespuesta;
  final VoidCallback onChanged;

  @override
  Widget build(BuildContext context) => Tarjeta(
    child: Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Text(
          TextosIdentidad.preguntaPep,
          style: Tipo.cuerpoFuerte.copyWith(color: Tokens.of(context).text),
        ),
        const SizedBox(height: Espacio.s2),
        // Sin opción marcada de antemano: en una declaración de cumplimiento la
        // respuesta la elige la persona.
        AbsorbPointer(
          absorbing: !habilitado,
          child: GrupoRadio<bool>(
            opciones: const {
              false: TextosDeTramites.pepNo,
              true: TextosDeTramites.pepSi,
            },
            valor: esPep,
            onChanged: (v) {
              if (!habilitado) return;
              onRespuesta(v);
              onChanged();
            },
          ),
        ),
        if (esPep == true) ...[
          const SizedBox(height: Espacio.s3),
          _campo(TextosDeTramites.pepCargo, cargo),
          const SizedBox(height: Espacio.s3),
          _campo(TextosDeTramites.pepInstitucion, institucion),
        ],
      ],
    ),
  );

  Widget _campo(String etiqueta, TextEditingController controlador) => Campo(
    etiqueta: etiqueta,
    ayuda: TextosDeTramites.pepDeQuien,
    controlador: controlador,
    habilitado: habilitado,
    formateadores: [LengthLimitingTextInputFormatter(largoDelCargoPublico)],
    onChanged: (_) => onChanged(),
  );
}
