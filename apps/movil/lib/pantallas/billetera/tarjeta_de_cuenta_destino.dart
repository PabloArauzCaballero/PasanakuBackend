import 'package:aportaya_diseno/atomos/chip_estado.dart';
import 'package:aportaya_diseno/atomos/cuenta_enmascarada.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/moleculas/reloj_de_plazo.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import '../../dominio/cu11_cuenta_de_retiro.dart';
import 'textos.dart';

/// H6.S1.M3 · adónde va el retiro: la cuenta enmascarada en una tarjeta, su estado dicho con
/// palabras y, si la cuenta está en enfriamiento, el aviso con cuánto falta (regla 91.3.3).
/// El aviso informa; quien rechaza un retiro en enfriamiento es el servidor.
class TarjetaDeCuentaDestino extends StatelessWidget {
  const TarjetaDeCuentaDestino({
    super.key,
    required this.cuenta,
    required this.ahora,
  });
  final CuentaDeRetiro cuenta;
  final DateTime ahora;

  bool get _enEnfriamiento =>
      cuenta.bloqueadoHasta != null && cuenta.bloqueadoHasta!.isAfter(ahora);

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final (texto, tono) = switch (cuenta.estado) {
      EstadoDeInstrumento.verificado => (
        TextosBilletera.cuentaVerificada,
        Tono.ok,
      ),
      EstadoDeInstrumento.pendiente => (
        TextosBilletera.cuentaPendiente,
        Tono.aviso,
      ),
      EstadoDeInstrumento.rechazado => (
        TextosBilletera.cuentaRechazada,
        Tono.error,
      ),
      EstadoDeInstrumento.vencido => (
        TextosBilletera.cuentaVencida,
        Tono.aviso,
      ),
    };
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Tarjeta(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                TextosBilletera.cuentaDestino,
                style: Tipo.etiqueta.copyWith(color: t.text3),
              ),
              const SizedBox(height: Espacio.s2),
              CuentaEnmascarada(
                numero: cuenta.enmascarado,
                banco: cuenta.entidadFinanciera,
              ),
              const SizedBox(height: Espacio.s3),
              ChipEstado(texto: texto, tono: tono),
            ],
          ),
        ),
        if (_enEnfriamiento) ...[
          const SizedBox(height: Espacio.s3),
          Alerta(
            titulo: TextosBilletera.cuentaEnEnfriamiento,
            detalle: TextosBilletera.cuentaEnEnfriamientoDetalle,
            tono: Tono.aviso,
            accion: RelojDePlazo(
              etiqueta: TextosBilletera.cuentaDisponibleDesde,
              venceIso: cuenta.bloqueadoHasta!.toIso8601String(),
              ahora: ahora,
            ),
          ),
        ],
      ],
    );
  }
}
