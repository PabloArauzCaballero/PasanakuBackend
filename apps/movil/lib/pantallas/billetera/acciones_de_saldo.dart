import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/moleculas/acciones_rapidas.dart';
import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../../navegacion/acceso_a_rutas.dart' show rutaDePagarConQr;
import 'textos.dart';
import 'textos_de_pago.dart';

/// Las cuatro acciones del saldo, iguales entre sí: **Cargar**, **Pagar**, **Retirar** y
/// **Transferir** (pedido del 2026-12-25). Aportar vive en su tarjeta, «Tu próximo aporte», que
/// ya dice cuánto y cuándo.
///
/// Sin [cuentaId] —la billetera todavía no está activa— se dibujan igual: tocarlas lleva a la
/// verificación, que dice qué falta (`decidirRuta`). Esconderlas dejaba a la persona sin saber
/// que la app hace esto.
class AccionesDeSaldo extends StatelessWidget {
  const AccionesDeSaldo({super.key, this.cuentaId});

  final String? cuentaId;

  @override
  Widget build(BuildContext context) {
    void abrir(String nombre) =>
        context.pushNamed(nombre, queryParameters: {'cuenta': ?cuentaId});
    return AccionesRapidas(
      entradaEscalonada: true,
      acciones: [
        (
          texto: TextosBilletera.cargar,
          icono: IconosDeMarca.recargar,
          onTap: () => abrir('billetera.recargar'),
        ),
        (
          texto: TextosDePago.pagar,
          icono: IconosDeMarca.escanearQr,
          onTap: () => context.push(rutaDePagarConQr),
        ),
        (
          texto: TextosBilletera.retirar,
          icono: IconosDeMarca.retirar,
          onTap: () => abrir('billetera.retirar'),
        ),
        (
          texto: TextosBilletera.transferir,
          icono: IconosDeMarca.enviar,
          onTap: () => abrir('billetera.transferir'),
        ),
      ],
    );
  }
}
