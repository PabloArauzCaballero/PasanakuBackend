import 'package:aportaya_diseno/atomos/fecha.dart';
import 'package:aportaya_diseno/dinero/formatear.dart';

/// Cómo se nombra un periodo según la periodicidad del contrato.
const _periodos = {
  'SEMANAL': (uno: 'semana', varios: 'semanas'),
  'QUINCENAL': (uno: 'quincena', varios: 'quincenas'),
  'MENSUAL': (uno: 'mes', varios: 'meses'),
  'BIMENSUAL': (uno: 'bimestre', varios: 'bimestres'),
};

/// «10 personas · Bs 100,00 por mes · 10 meses · empieza el 9 dic 2026 · el pozo de
/// cada turno es Bs 1.000,00, antes de descuentos». Lo que se va a enviar, dicho antes de
/// confirmar. Es el bruto: la entrega descuenta fondo de garantía y deudas, así que no se
/// promete como lo que cobra cada uno (R3-10, regla 91.3.4).
///
/// El total sale de [multiplicarMonto] (centavos enteros), nunca de un `double`.
/// `null` mientras falte el monto o la fecha: no hay nada cierto que resumir.
String? resumenDelGrupo({
  required int cupos,
  required String? monto,
  required String periodicidad,
  required DateTime? inicio,
}) {
  final periodo = _periodos[periodicidad];
  if (monto == null || inicio == null || periodo == null) return null;
  try {
    final aporte = formatearMonto(monto: monto, moneda: 'BOB');
    final bolsa = formatearMonto(
      monto: multiplicarMonto(monto: monto, veces: cupos),
      moneda: 'BOB',
    );
    return '$cupos personas · $aporte por ${periodo.uno} · '
        '$cupos ${periodo.varios} · empieza el ${Fecha.formatearDia(inicio)} · '
        'el pozo de cada turno es $bolsa, antes de descuentos';
  } on FormatException {
    return null;
  }
}

/// La ayuda del monto calcula la consecuencia en vez de repetir el formato: es lo que
/// la persona está tratando de averiguar cuando escribe.
String? ayudaDelFondo(String? monto, int cupos) {
  if (monto == null || monto.isEmpty) return null;
  try {
    final fondo = formatearMonto(
      monto: multiplicarMonto(monto: monto, veces: cupos),
      moneda: 'BOB',
    );
    return 'Con $cupos personas, cada turno junta $fondo';
  } on FormatException {
    // Todavía está escribiendo: no hay consecuencia que adelantar.
    return null;
  }
}
