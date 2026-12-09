import 'package:aportaya_diseno/organismos/encabezado_de_saldo.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import '../billetera/textos.dart';
import 'textos_de_portada.dart';

/// La tarjeta héroe de la billetera como **vista previa** en la portada (H6.S3.M1): quien
/// todavía no tiene cuenta ve qué va a encontrar al entrar, con el mismo componente que usa
/// Inicio (no una imagen aparte que se desactualice).
///
/// No inventa ninguna cifra: una cuenta nueva empieza en cero, y el rótulo dice que es una
/// vista previa. No se toca ni se lee como un saldo: es contexto, no un dato de la persona.
class VistaPreviaDeBilletera extends StatelessWidget {
  const VistaPreviaDeBilletera({super.key});

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    return Semantics(
      container: true,
      label: TextosDePortada.vistaPreviaLectura,
      excludeSemantics: true,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Text(
            TextosDePortada.vistaPrevia,
            textAlign: TextAlign.center,
            style: Tipo.cuerpoChico.copyWith(color: t.text2),
          ),
          const SizedBox(height: Espacio.s2),
          // Sin toque y sin ojo: ocultar el saldo no tiene sentido sobre una muestra.
          const IgnorePointer(
            child: EncabezadoDeSaldo(
              etiqueta: TextosBilletera.disponible,
              monto: '0.00',
              moneda: 'BOB',
              distintivo: TextosBilletera.custodia,
              ocultable: false,
            ),
          ),
        ],
      ),
    );
  }
}
