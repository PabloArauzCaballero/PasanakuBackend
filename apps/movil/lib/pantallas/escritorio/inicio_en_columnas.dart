import 'package:aportaya_diseno/moleculas/seccion.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../billetera/textos.dart';

/// La billetera en la web de escritorio (H7): a la izquierda el saldo, sus acciones y los
/// pasanakus; a la derecha los movimientos como tabla. Cada columna se desplaza por su
/// cuenta: la cifra y las acciones no se van de la vista al recorrer los movimientos.
///
/// No dibuja nada propio: recibe la columna del celular sin movimientos ([resumen]) y la
/// lista de movimientos, que en escritorio ya se dibuja como tabla.
class InicioEnColumnas extends StatelessWidget {
  const InicioEnColumnas({
    super.key,
    required this.resumen,
    required this.movimientos,
    required this.cuentaId,
  });

  final Widget resumen;
  final Widget movimientos;
  final String cuentaId;

  @override
  Widget build(BuildContext context) => Row(
    crossAxisAlignment: CrossAxisAlignment.start,
    children: [
      Expanded(flex: 5, child: resumen),
      const SizedBox(width: Espacio.s6),
      Expanded(
        flex: 6,
        child: ListView(
          physics: const AlwaysScrollableScrollPhysics(),
          padding: const EdgeInsets.only(top: Espacio.s4, bottom: Espacio.s6),
          children: [
            TituloDeSeccion(
              titulo: TextosBilletera.movimientos,
              accion: TextosBilletera.todos,
              alTocarAccion: () => context.pushNamed(
                'billetera.extracto',
                queryParameters: {'cuenta': cuentaId},
              ),
            ),
            movimientos,
          ],
        ),
      ),
    ],
  );
}
