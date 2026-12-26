import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:flutter/material.dart';

import 'dominio/compra.dart';
import 'hoja_de_calificar.dart';
import 'hoja_del_codigo.dart';
import 'textos_de_mis_compras.dart';

/// La acción principal de una compra según en qué está: mostrar el código o calificarla. Va fija
/// al pie: en el mostrador, el código no se busca desplazando.
class AccionDeMiCompra extends StatelessWidget {
  const AccionDeMiCompra({super.key, required this.compra});
  final Compra compra;

  static bool _muestraCodigo(Compra c) => c.puedeRetirar && c.cancelable;

  /// Si [compra] tiene algo principal para hacer ahora.
  static bool hay(Compra? compra) =>
      compra != null && (_muestraCodigo(compra) || compra.calificable);

  @override
  Widget build(BuildContext context) => _muestraCodigo(compra)
      ? Boton(
          key: const ValueKey('compra-codigo'),
          texto: TextosDeMisCompras.mostrarCodigo,
          icono: IconosDeMarca.qr,
          variante: BotonVariante.primario,
          expandido: true,
          onPressed: () => HojaDelCodigo.mostrar(context, compra),
        )
      : Boton(
          key: ValueKey('compra-calificar-${compra.id}'),
          texto: TextosDeMisCompras.calificar,
          icono: IconosDeMarca.estrella,
          variante: BotonVariante.primario,
          expandido: true,
          onPressed: () => HojaDeCalificar.mostrar(context, compra.base),
        );
}
