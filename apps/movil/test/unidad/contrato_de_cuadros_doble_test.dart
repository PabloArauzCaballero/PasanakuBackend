import 'package:flutter_test/flutter_test.dart';

/// DOBLE de la medición de cuadros de H6.S3.M8 (regla 65). El contrato real es el
/// de `FrameTiming` en un Android de gama media con `flutter run --profile`; aquí la
/// fuente de duraciones es una lista sintética. Verifica cómo se LEE una medición
/// (cuadros lentos y peor caso), no el rendimiento real: eso sigue abierto.
({int total, int lentos, double peorMs}) leerCuadros(
  List<double> ms, {
  double presupuestoMs = 16,
}) {
  if (ms.isEmpty) throw ArgumentError('sin cuadros: no hay medición');
  if (ms.any((d) => d.isNaN || d < 0)) {
    throw ArgumentError('duración inválida');
  }
  return (
    total: ms.length,
    lentos: ms.where((d) => d > presupuestoMs).length,
    peorMs: ms.reduce((a, b) => a > b ? a : b),
  );
}

void main() {
  test('correcto: 100 cuadros a 8 ms no tienen lentos', () {
    final r = leerCuadros(List.filled(100, 8));
    expect((r.total, r.lentos, r.peorMs), (100, 0, 8.0));
  });

  test('límite: exactamente el presupuesto no cuenta; 1 ms más sí', () {
    expect(leerCuadros([16.0, 16.0]).lentos, 0);
    expect(leerCuadros([16.0, 17.0]).lentos, 1);
  });

  test('inválido: sin cuadros, negativo o NaN se rechazan', () {
    expect(() => leerCuadros([]), throwsArgumentError);
    expect(() => leerCuadros([-1]), throwsArgumentError);
    expect(() => leerCuadros([double.nan]), throwsArgumentError);
  });
}
