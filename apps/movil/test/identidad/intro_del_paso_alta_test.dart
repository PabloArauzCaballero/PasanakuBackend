import 'package:aportaya_movil/pantallas/identidad/dominio/estado_alta.dart';
import 'package:aportaya_movil/pantallas/identidad/pantalla_registro.dart';
import 'package:aportaya_movil/pantallas/identidad/textos.dart';
import 'package:aportaya_movil/pantallas/identidad/textos_del_alta.dart';
import 'package:flutter_test/flutter_test.dart';

/// H6.S3.M4 — la línea de contexto de cada paso del alta.
void main() {
  test(
    'correcto: los tres pasos que no se explicaban solos ahora tienen su línea',
    () {
      expect(introDelPaso(PasoAlta.documento), TextosDelAlta.introDocumento);
      expect(introDelPaso(PasoAlta.datos), TextosDelAlta.introDatos);
      expect(introDelPaso(PasoAlta.actividad), TextosDelAlta.introActividad);
    },
  );

  test('límite: el primer paso trae la advertencia, salvo al retomar', () {
    expect(introDelPaso(PasoAlta.cuenta), TextosIdentidad.registroIntro);
    expect(introDelPaso(PasoAlta.cuenta, retomando: true), isNull);
  });

  test('límite: código y contrato ya se explican solos, sin duplicar', () {
    expect(introDelPaso(PasoAlta.correo), isNull);
    expect(introDelPaso(PasoAlta.contrato), isNull);
  });

  test('cubre los seis pasos del alta (si se agrega uno, esto avisa)', () {
    expect(PasoAlta.values, hasLength(6));
  });

  test('ninguna línea promete lo que el paso no hace', () {
    for (final texto in [
      TextosDelAlta.introDocumento,
      TextosDelAlta.introDatos,
      TextosDelAlta.introActividad,
    ]) {
      expect(texto.toLowerCase(), isNot(contains('obligatori')));
      expect(texto, isNot(contains('minutos')));
    }
  });
}
