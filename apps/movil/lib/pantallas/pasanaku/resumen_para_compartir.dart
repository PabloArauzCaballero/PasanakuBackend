import 'package:aportaya_cliente_grupos/aportaya_cliente_grupos.dart';
import 'package:aportaya_diseno/dinero/formatear.dart';

import 'textos_enlace_del_grupo.dart';

/// Aporte, cada cuánto y cupos libres, tal como los dice el servidor, para la tarjeta que se
/// comparte (H7.S2.M2). Sin detalle todavía (cargando o con error) devuelve `null`: la tarjeta
/// sale sin resumen, no se inventa ni se bloquea por eso.
String? resumenParaCompartir(DetalleDelGrupo? d) {
  if (d == null) return null;
  String monto;
  try {
    monto = formatearMonto(monto: d.montoAporte, moneda: d.moneda);
  } on FormatException {
    monto = '${d.montoAporte} ${d.moneda}';
  }
  final libres = TextosEnlaceDelGrupo.cuposLibres(
    d.cuposTotales - d.cuposOcupados,
  );
  return '${TextosEnlaceDelGrupo.aporte(monto, d.periodicidad)} · ${libres.toLowerCase()}';
}
