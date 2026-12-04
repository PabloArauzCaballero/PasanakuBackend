import 'package:aportaya_diseno/organismos/estado_de_pantalla.dart';
import 'package:aportaya_diseno/organismos/pantalla_con_cabecera.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'dominio/mi_cobro.dart';
import 'dominio/proveedores_del_cobro.dart';
import 'seccion_de_cuenta.dart';
import 'textos_del_cobro.dart';

/// Ruta de «Mi cuenta de cobro» (CORR-A H2). Vive bajo `/pasanaku` porque es la misma cuenta
/// de «Cobrar mi turno»; el perfil solo la abre.
const rutaMiCuentaDeCobro = '/pasanaku/mi-cuenta-de-cobro';

/// CORR-A H2 (D3 de Pablo: «una cuenta de cobro, cambio con espera») · la cuenta donde la
/// persona cobra, fijada en el perfil: alta, validación (simulada en TEST), vista siempre
/// enmascarada (`•••• NNNN`) y cambio con la espera de seguridad. Es la MISMA que usa
/// «Cobrar mi turno» (la principal), así que allá no se vuelve a pedir.
class PantallaMiCuentaDeCobro extends ConsumerWidget {
  const PantallaMiCuentaDeCobro({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final lectura = ref.watch(miCuentaDeCobroProvider);
    return Scaffold(
      body: PantallaConCabecera(
        titulo: TextosDelCobro.tituloMiCuenta,
        cuerpo: SafeArea(
          top: false,
          child: ListView(
            padding: const EdgeInsets.all(Espacio.s4),
            children: [
              Text(
                TextosDelCobro.miCuentaExplicacion,
                style: Tipo.cuerpo.copyWith(color: Tokens.of(context).text2),
              ),
              const SizedBox(height: Espacio.s5),
              EstadoDePantalla<({CuentaDestino? cuenta})>(
                valor: lectura,
                etiquetaDeCarga: TextosDelCobro.cargandoMiCuenta,
                mensajeVacio: TextosDelCobro.sinCuenta,
                reintentar: () => ref.invalidate(miCuentaDeCobroProvider),
                exito: (l) =>
                    SeccionDeCuenta(cuenta: l.cuenta, permitirCambio: true),
              ),
            ],
          ),
        ),
      ),
    );
  }
}
