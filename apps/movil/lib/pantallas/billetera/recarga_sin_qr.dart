import 'package:aportaya_cliente_nucleofinanciero/aportaya_cliente_nucleofinanciero.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/monto.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/cuenta_regresiva.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/organismos/estado_de_tramite.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import 'textos.dart';
import 'textos_de_recarga.dart';

/// Una recarga sin QR que todavía espera al banco (condición 245). El cierre lo muestra
/// `CobroDeRecarga` con lo que diga el servidor.
///
/// La plata no está en la cuenta hasta que el banco confirma (regla 91.3): el trámite lo dice y
/// no muestra la etapa «Acreditada» como cumplida.
class RecargaSinQr extends StatelessWidget {
  const RecargaSinQr({super.key, required this.orden, required this.alVencer});
  final SalidaRecarga orden;
  final VoidCallback alVencer;

  @override
  Widget build(BuildContext context) => Tarjeta(
    child: Padding(
      padding: const EdgeInsets.symmetric(vertical: Espacio.s4),
      child: Column(
        children: [
          EstadoDeTramite(
            icono: IconosDeMarca.enEspera,
            tono: Tono.info,
            titulo: TextosBilletera.recargaPendiente,
            detalle: TextosBilletera.recargaPendienteDetalle,
            // Lo que el servidor dice que se va a acreditar (puede descontar el costo).
            extra: FittedBox(
              fit: BoxFit.scaleDown,
              child: Monto(
                monto: orden.acreditara.monto,
                moneda: orden.acreditara.moneda.value,
                etiqueta: TextosBilletera.montoAAcreditar,
                estilo: Tipo.cifraGrande.copyWith(
                  color: Tokens.of(context).text,
                ),
              ),
            ),
            pasos: const [
              TextosBilletera.pasoPedida,
              TextosBilletera.pasoConfirmaElBanco,
              TextosBilletera.pasoAcreditada,
            ],
            pasoActual: 1,
          ),
          const SizedBox(height: Espacio.s3),
          CuentaRegresiva(
            vence: orden.expiraEn,
            etiqueta: TextosDeRecarga.laRecargaVenceEn,
            alVencer: alVencer,
          ),
        ],
      ),
    ),
  );
}
