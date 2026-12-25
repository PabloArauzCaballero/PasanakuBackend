import 'package:aportaya_movil/pantallas/conversaciones/dominio/coordenada.dart';
import 'package:flutter_test/flutter_test.dart';

/// L3.S1.M2 — la coordenada viaja como texto de 5 decimales (C10).
void main() {
  test('correcto: desde grados redondea una vez a 5 decimales', () {
    final c = Coordenada.desdeGrados(-16.5, -68.15)!;
    expect(c.latitud, '-16.50000');
    expect(c.longitud, '-68.15000');
    expect(
      Coordenada.desdeGrados(-16.4999949, -68.1234567)!.toString(),
      '-16.49999,-68.12346',
    );
  });

  test('correcto: desde texto normaliza y vuelve a grados', () {
    final c = Coordenada.desdeTexto('-16.5', '-68.15')!;
    expect(c.latitud, '-16.50000');
    expect(c.latitudEnGrados, closeTo(-16.5, 1e-9));
    expect(c, Coordenada.desdeGrados(-16.5, -68.15));
  });

  test('límite: polos, antimeridiano y cero', () {
    expect(
      Coordenada.desdeTexto('90', '180')!.toString(),
      '90.00000,180.00000',
    );
    expect(Coordenada.desdeTexto('-90.00000', '-180.00000'), isNotNull);
    expect(Coordenada.desdeTexto('0', '0')!.toString(), '0.00000,0.00000');
    expect(Coordenada.desdeTexto('-0.00001', '0')!.latitud, '-0.00001');
  });

  test('inválido: fuera de rango, 6 decimales, texto basura, NaN', () {
    expect(Coordenada.desdeTexto('90.00001', '0'), isNull);
    expect(Coordenada.desdeTexto('0', '180.5'), isNull);
    expect(Coordenada.desdeTexto('1.123456', '0'), isNull);
    expect(Coordenada.desdeTexto('abc', '0'), isNull);
    expect(Coordenada.desdeGrados(double.nan, 0), isNull);
    expect(Coordenada.desdeGrados(91, 0), isNull);
  });
}
