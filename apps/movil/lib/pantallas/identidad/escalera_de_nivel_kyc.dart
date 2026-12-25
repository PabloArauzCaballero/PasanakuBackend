import 'package:aportaya_cliente_identidad/aportaya_cliente_identidad.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import 'textos_del_perfil.dart';

/// El nivel de verificación como **escalera** (H6.S4.M1): tres peldaños (básico,
/// intermedio y completo), el nivel vigente dicho con palabras («Nivel Básico · 1 de 3») y
/// cuál sigue. Sin nivel todavía, ningún peldaño está lleno y el texto lo dice. El color no es lo
/// único que lo dice: el texto y el lector de pantalla dan el mismo dato.
///
/// Presentacional: recibe el nivel que ya leyó el servidor. No dice qué se puede hacer en
/// cada nivel: eso son límites del catálogo y no se inventan acá.
class EscaleraDeNivelKyc extends StatelessWidget {
  const EscaleraDeNivelKyc({super.key, required this.nivel});

  final NivelKycNivelEnum nivel;

  static const _peldanos = [
    NivelKycNivelEnum.BASICO,
    NivelKycNivelEnum.INTERMEDIO,
    NivelKycNivelEnum.COMPLETO,
  ];

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    // `-1` es «ninguno»: todavía no subió ningún peldaño.
    final indice = _peldanos.indexOf(nivel);
    final sigue = indice + 1 < _peldanos.length ? _peldanos[indice + 1] : null;
    return Semantics(
      container: true,
      label: TextosPerfil.nivelDicho(nivel, indice + 1, _peldanos.length),
      excludeSemantics: true,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            children: [
              for (final (i, _) in _peldanos.indexed) ...[
                if (i > 0) const SizedBox(width: Espacio.s1),
                Expanded(
                  child: SizedBox(
                    height: Espacio.s2,
                    child: DecoratedBox(
                      decoration: BoxDecoration(
                        color: i <= indice ? t.brand : t.border,
                        borderRadius: BorderRadius.circular(Radios.pill),
                      ),
                    ),
                  ),
                ),
              ],
            ],
          ),
          const SizedBox(height: Espacio.s2),
          Text(
            TextosPerfil.nivelDicho(nivel, indice + 1, _peldanos.length),
            style: Tipo.cuerpoFuerte.copyWith(color: t.text),
          ),
          if (sigue != null)
            Text(
              TextosPerfil.nivelSigue(sigue),
              style: Tipo.cuerpoChico.copyWith(color: t.text2),
            ),
        ],
      ),
    );
  }
}
