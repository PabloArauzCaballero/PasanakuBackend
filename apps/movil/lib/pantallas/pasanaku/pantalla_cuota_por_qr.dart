import 'package:aportaya_cliente_aportes/aportaya_cliente_aportes.dart';
import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/esqueleto.dart';
import 'package:aportaya_diseno/moleculas/cabecera.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../billetera/reanudar_al_volver.dart';
import 'aporte/estados_de_la_cuota_por_qr.dart';
import 'aporte/tarjeta_de_la_cuota_por_qr.dart';
import 'aporte/textos_de_la_cuota_por_qr.dart';
import 'dominio/cu21_pagar_cuota_por_qr.dart';

/// CU-21 · pagar la cuota con QR desde el banco. Contenedor: el estado es del servidor; la app
/// no da por pagada ni por vencida una orden por su cuenta, salvo ocultar el QR cuando la cuenta
/// regresiva llega a cero.
class PantallaCuotaPorQr extends ConsumerStatefulWidget {
  const PantallaCuotaPorQr({super.key, required this.obligacionId});
  final String obligacionId;

  @override
  ConsumerState<PantallaCuotaPorQr> createState() => _PantallaCuotaPorQrState();
}

class _PantallaCuotaPorQrState extends ConsumerState<PantallaCuotaPorQr> {
  String? _vencida;

  @override
  Widget build(BuildContext context) {
    final proveedor = cuotaPorQrProvider(widget.obligacionId);
    final estado = ref.watch(proveedor);
    final qr = ref.read(proveedor.notifier);
    return Scaffold(
      body: SafeArea(
        child: ReanudarAlVolver(
          alVolver: qr.refrescar,
          child: SingleChildScrollView(
            padding: const EdgeInsets.all(Espacio.s4),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                const CabeceraDeSeccion(titulo: TextosDeLaCuotaPorQr.titulo),
                const SizedBox(height: Espacio.s4),
                estado.when(
                  loading: () => Semantics(
                    label: TextosDeLaCuotaPorQr.buscando,
                    liveRegion: true,
                    child: const Esqueleto(filas: 4),
                  ),
                  error: (e, _) => SinCuotaPorQr(
                    error: e,
                    reintentar: qr.refrescar,
                    alPedirOtro: qr.pedirOtro,
                  ),
                  data: (o) => _orden(o, qr, estado.isLoading),
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }

  Widget _orden(OrdenDeCobroDeCuota o, CuotaPorQr qr, bool consultando) {
    if (o.estado == OrdenDeCobroDeCuotaEstadoEnum.PAGADA) {
      return CuotaPagada(
        obligacionId: widget.obligacionId,
        ordenCobroId: o.ordenCobroId,
        alPedirOtro: qr.pedirOtro,
      );
    }
    final vencidaAca = _vencida == o.ordenCobroId;
    if (!sePuedePagar(o) || vencidaAca) {
      return OrdenCerrada(
        estado: vencidaAca ? OrdenDeCobroDeCuotaEstadoEnum.EXPIRADA : o.estado,
        alPedirOtro: qr.pedirOtro,
      );
    }
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        TarjetaDeLaCuotaPorQr(
          orden: o,
          alVencer: () => setState(() => _vencida = o.ordenCobroId),
        ),
        const SizedBox(height: Espacio.s3),
        Text(
          TextosDeLaCuotaPorQr.comoSePaga,
          textAlign: TextAlign.center,
          style: Tipo.cuerpoChico.copyWith(color: Tokens.of(context).text2),
        ),
        const SizedBox(height: Espacio.s4),
        Boton(
          texto: TextosDeLaCuotaPorQr.yaPague,
          variante: BotonVariante.secundario,
          expandido: true,
          cargando: consultando,
          onPressed: qr.refrescar,
        ),
      ],
    );
  }
}
