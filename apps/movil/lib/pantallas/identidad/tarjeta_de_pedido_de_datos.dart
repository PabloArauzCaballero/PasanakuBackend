import 'package:aportaya_diseno/atomos/chip_estado.dart';
import 'package:aportaya_diseno/atomos/fecha.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import '../../dominio/cu07_mis_derechos.dart';
import 'textos_de_derechos.dart';

/// Un pedido sobre mis datos: qué pedí, en qué está, hasta cuándo responden y qué respondieron.
class TarjetaDePedidoDeDatos extends StatelessWidget {
  const TarjetaDePedidoDeDatos({super.key, required this.pedido});
  final PedidoSobreMisDatos pedido;

  static Tono _tono(EstadoDelPedido e) => switch (e) {
    EstadoDelPedido.recibido || EstadoDelPedido.enProceso => Tono.info,
    EstadoDelPedido.atendido || EstadoDelPedido.parcial => Tono.ok,
    EstadoDelPedido.rechazado => Tono.neutro,
  };

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final chico = Tipo.cuerpoChico.copyWith(color: t.text2);
    final respuesta = pedido.respuesta;
    return Tarjeta(
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            TextosDeDerechos.nombre(pedido.derecho),
            style: Tipo.cuerpoFuerte.copyWith(color: t.text),
          ),
          const SizedBox(height: Espacio.s2),
          ChipEstado(
            texto: TextosDeDerechos.estado(pedido),
            tono: _tono(pedido.estado),
          ),
          const SizedBox(height: Espacio.s2),
          Text(pedido.descripcion, style: Tipo.cuerpo.copyWith(color: t.text)),
          const SizedBox(height: Espacio.s2),
          Text(
            '${TextosDeDerechos.recibidoEl} ${Fecha.formatear(pedido.recibidoEn.toIso8601String(), conHora: false)}',
            style: chico,
          ),
          if (pedido.estado.abierto)
            Text(
              '${TextosDeDerechos.respondemosHasta} ${Fecha.formatear(pedido.respondemosHasta.toIso8601String(), conHora: false)}',
              style: chico,
            ),
          if (pedido.estado.abierto && pedido.borradoAprobado) ...[
            const SizedBox(height: Espacio.s2),
            Text(
              TextosDeDerechos.borradoAprobado,
              style: Tipo.cuerpo.copyWith(color: t.text),
            ),
          ],
          if (respuesta != null) ...[
            const SizedBox(height: Espacio.s3),
            Text(
              TextosDeDerechos.nuestraRespuesta,
              style: Tipo.cuerpoFuerte.copyWith(color: t.text),
            ),
            Text(respuesta, style: Tipo.cuerpo.copyWith(color: t.text)),
          ],
        ],
      ),
    );
  }
}
