import 'package:aportaya_diseno/atomos/chip_estado.dart';
import 'package:aportaya_diseno/atomos/cuenta_enmascarada.dart';
import 'package:aportaya_diseno/atomos/texto_grande.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/moleculas/reloj_de_plazo.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import '../../dominio/cu11_cuenta_de_retiro.dart';
import 'textos.dart';
import 'textos_de_retiro.dart';

/// H6.S1.M3 · adónde va el retiro: la cuenta enmascarada en una tarjeta, su estado dicho con
/// palabras y, si la cuenta está en enfriamiento, el aviso con cuánto falta (regla 91.3.3).
/// El aviso informa; quien rechaza un retiro en enfriamiento es el servidor.
class TarjetaDeCuentaDestino extends StatelessWidget {
  const TarjetaDeCuentaDestino({
    super.key,
    required this.cuenta,
    required this.ahora,
    this.accion,
  });
  final CuentaDeRetiro cuenta;
  final DateTime ahora;

  /// «Cambiar cuenta» o «Ver mi cuenta», en el mismo renglón que el estado.
  final Widget? accion;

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
      EstadoDeInstrumento.enRevision => (TextosDeRetiro.enRevision, Tono.aviso),
    };
    final grande = esTextoGrande(context);
    final datos = Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      mainAxisSize: MainAxisSize.min,
      children: [
        Text(
          TextosBilletera.cuentaDestino,
          style: Tipo.etiqueta.copyWith(color: t.text3),
        ),
        CuentaEnmascarada(
          numero: cuenta.enmascarado,
          banco: cuenta.entidadFinanciera,
        ),
        // Verificada es lo normal: el sello aparece cuando hay algo que resolver.
        if (cuenta.estado != EstadoDeInstrumento.verificado) ...[
          const SizedBox(height: Espacio.s2),
          ChipEstado(texto: texto, tono: tono),
        ],
      ],
    );
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        // Un renglón con la acción al lado: en un teléfono chico, cada fila de más empuja la tecla
        // «0» del importe debajo del botón. Con letra grande todo se desplaza y va apilado.
        Tarjeta(
          child: Flex(
            direction: grande ? Axis.vertical : Axis.horizontal,
            crossAxisAlignment: grande
                ? CrossAxisAlignment.start
                : CrossAxisAlignment.center,
            children: [
              if (grande) datos else Expanded(child: datos),
              ?accion,
            ],
          ),
        ),
        if (cuenta.enEnfriamiento(ahora)) ...[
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
