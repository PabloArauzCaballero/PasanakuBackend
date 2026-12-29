import 'package:aportaya_cliente_nucleofinanciero/aportaya_cliente_nucleofinanciero.dart';
import 'package:flutter/material.dart' show DateTimeRange;

import '../../dominio/dia_boliviano.dart';

/// Qué movimientos del período se muestran.
enum FiltroDelExtracto { todos, entradas, salidas }

/// Los movimientos de un día (de calendario de Bolivia), del más nuevo al más viejo.
typedef DiaDeMovimientos = ({DateTime dia, List<MovimientoBilletera> filas});

DateTime _soloDia(DateTime d) => DateTime(d.year, d.month, d.day);

/// Recorta los movimientos al período elegido (ambos días incluidos), aplica el filtro y los
/// agrupa por día. Solo ordena y agrupa lo que el servidor mandó: no calcula importes.
List<DiaDeMovimientos> movimientosDelPeriodo(
  Iterable<MovimientoBilletera> movimientos, {
  required DateTime desde,
  required DateTime hasta,
  FiltroDelExtracto filtro = FiltroDelExtracto.todos,
}) {
  // `desde` y `hasta` son días elegidos en un calendario; cada movimiento, su día en Bolivia.
  final inicio = _soloDia(desde);
  final fin = _soloDia(hasta);
  final elegidos = movimientos.where((m) {
    final dia = diaEnBolivia(m.registradoEn);
    if (dia.isBefore(inicio) || dia.isAfter(fin)) return false;
    final credito = m.sentido == MovimientoBilleteraSentidoEnum.CREDITO;
    return switch (filtro) {
      FiltroDelExtracto.todos => true,
      FiltroDelExtracto.entradas => credito,
      FiltroDelExtracto.salidas => !credito,
    };
  }).toList()..sort((a, b) => b.registradoEn.compareTo(a.registradoEn));
  final porDia = <DateTime, List<MovimientoBilletera>>{};
  for (final m in elegidos) {
    porDia.putIfAbsent(diaEnBolivia(m.registradoEn), () => []).add(m);
  }
  return [for (final e in porDia.entries) (dia: e.key, filas: e.value)];
}

/// `true` si la lectura pudo haberse quedado corta: llegó al tope pedido y el más viejo
/// recibido es posterior al inicio del período.
bool lecturaPudoQuedarCorta(
  List<MovimientoBilletera> movimientos, {
  required int limite,
  required DateTime desde,
}) {
  if (movimientos.length < limite) return false;
  final masViejo = movimientos
      .map((m) => m.registradoEn)
      .reduce((a, b) => a.isBefore(b) ? a : b);
  // La medianoche de Bolivia son las 04:00 UTC: si el corte cae dentro del primer día, avisa.
  return masViejo.isAfter(DateTime.utc(desde.year, desde.month, desde.day, 4));
}

/// El extracto cubre como mucho 366 días, contando los dos extremos (lo exige el servidor).
bool periodoAdmitido(DateTimeRange rango) =>
    DateTime.utc(rango.end.year, rango.end.month, rango.end.day)
        .difference(
          DateTime.utc(rango.start.year, rango.start.month, rango.start.day),
        )
        .inDays <
    366;
