import 'package:aportaya_cliente_grupos/aportaya_cliente_grupos.dart';
import 'package:aportaya_diseno/atomos/fecha.dart';
import 'package:aportaya_diseno/dinero/formatear.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import 'textos_enlace_del_grupo.dart';

/// Lo que la persona compromete al pedir unirse, con lo que el contrato
/// `DetalleEnlaceDelGrupo` trae: aporte, cada cuánto, cupos libres y hasta cuándo sirve
/// la invitación (UX-M-13). El contrato no trae cupos totales, inicio, día de cobro ni
/// organizador: sin cupos totales no hay total del compromiso, y no se inventa. Se dice
/// en una línea qué falta para que la persona lo pregunte.
class ResumenDelEnlace extends StatelessWidget {
  const ResumenDelEnlace({super.key, required this.detalle});
  final DetalleEnlaceDelGrupo detalle;

  /// Un importe fuera del contrato se muestra tal cual en vez de romper la invitación.
  String _monto() {
    try {
      return formatearMonto(monto: detalle.montoAporte, moneda: detalle.moneda);
    } on FormatException {
      return '${detalle.montoAporte} ${detalle.moneda}';
    }
  }

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final chico = Tipo.cuerpoChico.copyWith(color: t.text3);
    return Tarjeta(
      etiqueta: 'Grupo ${detalle.nombre}',
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(detalle.nombre, style: Tipo.titulo2.copyWith(color: t.text)),
          const SizedBox(height: Espacio.s2),
          Text(
            TextosEnlaceDelGrupo.aporte(_monto(), detalle.periodicidad),
            style: Tipo.cuerpo.copyWith(color: t.text2),
          ),
          const SizedBox(height: Espacio.s1),
          Text(
            TextosEnlaceDelGrupo.cuposLibres(detalle.cuposLibres),
            style: chico,
          ),
          const SizedBox(height: Espacio.s1),
          Text(
            TextosEnlaceDelGrupo.invitacionSirveHasta(
              Fecha.formatear(
                detalle.expiraEn.toUtc().toIso8601String(),
                conHora: false,
              ),
            ),
            style: chico,
          ),
          const SizedBox(height: Espacio.s3),
          Text(TextosEnlaceDelGrupo.loQueFaltaSaber, style: chico),
        ],
      ),
    );
  }
}
