// DOBLE declarado (regla 65) de H6.S3.M8: el informe de tiempos de cuadro de un dispositivo de gama
// media. Lo que se simula es el ANALIZADOR del informe (p95 contra el umbral), no la medición:
// esa exige el dispositivo físico y sigue pendiente. Datos sintéticos.
import 'package:flutter_test/flutter_test.dart';

const umbralDeP95Ms = 16.0;

class InformeDeCuadros {
  const InformeDeCuadros({required this.dispositivo, required this.cuadrosMs});
  final String? dispositivo;
  final List<double> cuadrosMs;
}

enum Veredicto { aceptado, superaElUmbral, informeInvalido }

/// p95 por rango más cercano; un informe sin dispositivo, vacío o con tiempos no positivos se rechaza.
Veredicto analizar(InformeDeCuadros i, {double umbral = umbralDeP95Ms}) {
  if (i.dispositivo == null ||
      i.dispositivo!.trim().isEmpty ||
      i.cuadrosMs.isEmpty ||
      i.cuadrosMs.any((c) => !c.isFinite || c <= 0)) {
    return Veredicto.informeInvalido;
  }
  final o = [...i.cuadrosMs]..sort();
  final p95 = o[(0.95 * o.length).ceil() - 1];
  return p95 <= umbral ? Veredicto.aceptado : Veredicto.superaElUmbral;
}

void main() {
  const gamaMedia = 'gama-media-sintetico';
  test('correcto (aceptado): p95 bajo el umbral', () {
    final i = InformeDeCuadros(
      dispositivo: gamaMedia,
      cuadrosMs: List.filled(100, 8),
    );
    expect(analizar(i), Veredicto.aceptado);
  });
  test('límite: p95 igual al umbral es aceptado; apenas más, no', () {
    final igual = InformeDeCuadros(
      dispositivo: gamaMedia,
      cuadrosMs: [...List.filled(95, 16), ...List.filled(5, 40)],
    );
    expect(analizar(igual), Veredicto.aceptado);
    final mas = InformeDeCuadros(
      dispositivo: gamaMedia,
      cuadrosMs: [...List.filled(94, 16), ...List.filled(6, 40)],
    );
    expect(analizar(mas), Veredicto.superaElUmbral);
  });
  test('inválido: vacío, sin dispositivo o con tiempos imposibles', () {
    expect(
      analizar(const InformeDeCuadros(dispositivo: gamaMedia, cuadrosMs: [])),
      Veredicto.informeInvalido,
    );
    expect(
      analizar(const InformeDeCuadros(dispositivo: null, cuadrosMs: [8])),
      Veredicto.informeInvalido,
    );
    expect(
      analizar(
        const InformeDeCuadros(dispositivo: gamaMedia, cuadrosMs: [8, -1]),
      ),
      Veredicto.informeInvalido,
    );
    expect(
      analizar(
        const InformeDeCuadros(
          dispositivo: gamaMedia,
          cuadrosMs: [8, double.nan],
        ),
      ),
      Veredicto.informeInvalido,
    );
  });
}
