import 'package:aportaya_movil/dominio/errores.dart';
import 'package:aportaya_movil/pantallas/alianzas/dominio/errores_de_la_tienda.dart';
import 'package:aportaya_movil/pantallas/alianzas/dominio/filtros_de_la_tienda.dart';
import 'package:flutter_test/flutter_test.dart';

/// L3.S2.M1 · el dominio de la tienda nueva: precios como CADENA (nunca double), el rango, la
/// búsqueda mínima y la traducción de los rechazos del contrato 1.3.0.
void main() {
  group('precioDelContrato', () {
    test(
      'correcto: «50», «50,5» y «1.250,00» quedan en la forma del contrato',
      () {
        expect(precioDelContrato('50'), '50.00');
        expect(precioDelContrato('50,5'), '50.50');
        expect(precioDelContrato('1.250,00'), '1250.00');
      },
    );
    test(
      'límite: cero, espacios, ceros a la izquierda y el tope de 12 cifras enteras (DECIMAL(14,2))',
      () {
        expect(precioDelContrato('0'), '0.00');
        expect(precioDelContrato('000'), '0.00');
        expect(precioDelContrato('0050'), '50.00');
        expect(precioDelContrato('  7,25 '), '7.25');
        expect(precioDelContrato('999999999999,99'), '999999999999.99');
        expect(precioDelContrato('999.999.999.999,99'), '999999999999.99');
      },
    );
    test(
      'inválido (R0-618 H1): más de 12 cifras enteras da null y no lanza',
      () {
        for (final enorme in [
          '9999999999999',
          '99999999999999999',
          '99999999999999999999',
          '1234567890123456789012345',
          '1.234.567.890.123',
        ]) {
          expect(() => precioDelContrato(enorme), returnsNormally);
          expect(precioDelContrato(enorme), isNull, reason: enorme);
          expect(precioPasaDelTope(enorme), isTrue, reason: enorme);
        }
        expect(precioPasaDelTope('999999999999'), isFalse);
        expect(precioPasaDelTope('abc'), isFalse);
      },
    );
    test(
      'inválido: vacío, letras, negativo, tres decimales o punto decimal',
      () {
        for (final malo in ['', 'abc', '-5', '5,555', '5.5', '1,2,3', '1.25']) {
          expect(precioDelContrato(malo), isNull, reason: malo);
        }
      },
    );
  });

  test(
    'el rango se compara en centavos: 10,00 > 9,99 es un problema; iguales no',
    () {
      expect(centavosDe('10.00'), BigInt.from(1000));
      expect(problemaDelRango('10.00', '9.99'), isNotNull);
      expect(problemaDelRango('10.00', '10.00'), isNull);
      expect(problemaDelRango(null, '9.99'), isNull);
    },
  );

  test(
    'inválido (R0-618 H2): mínimo de 17 cifras frente a 1,00 es un problema; no desborda',
    () {
      expect(problemaDelRango('99999999999999999.00', '1.00'), isNotNull);
      expect(problemaDelRango('1.00', '99999999999999999.00'), isNull);
      expect(
        centavosDe('99999999999999999999.99'),
        BigInt.parse('9999999999999999999999'),
      );
      expect(problemaDelRango('999999999999.99', '999999999999.98'), isNotNull);
    },
  );

  test('la búsqueda viaja con 2 letras o más; los filtros se cuentan', () {
    expect(const FiltrosDeLaTienda(q: 'c').qParaEnviar, isNull);
    expect(const FiltrosDeLaTienda(q: '  ca ').qParaEnviar, 'ca');
    const f = FiltrosDeLaTienda(
      precioMin: '1.00',
      entregaMaxDias: 3,
      orden: OrdenDeLaTienda.precioAsc,
    );
    expect(f.enLaHoja, 3);
    expect(f.hayAlguno, isTrue);
    expect(const FiltrosDeLaTienda(q: 'c').hayAlguno, isFalse);
    expect(OrdenDeLaTienda.values.map((o) => o.valor), [
      'RECIENTES',
      'PRECIO_ASC',
      'PRECIO_DESC',
      'MEJOR_CALIFICADOS',
      'CERCANIA',
    ]);
  });

  group('errorDeLaTienda', () {
    ErrorDeApi api(String codigo, int estado) =>
        ErrorDeApi(codigo: codigo, trazaId: 't', estado: estado);

    test(
      'correcto: AP-CU140-03 se dice en lenguaje de persona, sin el código',
      () {
        final e = errorDeLaTienda(api('AP-CU140-03', 400)) as ErrorDeLaTienda;
        expect(e.mensaje, contains('categoría'));
        expect(e.mensaje, isNot(contains('AP-')));
        expect(e.trazaId, 't');
      },
    );
    test('límite: 501 es «todavía no disponible», no una falla', () {
      final e = errorDeLaTienda(api('AP-DESCONOCIDO', 501)) as ErrorDeLaTienda;
      expect(e.noDisponible, isTrue);
      expect(e.mensaje, mensajeNoDisponible);
    });
    test(
      'inválido: el rechazo del texto va al campo; un código ajeno usa el catálogo global',
      () {
        expect(
          (errorDeLaTienda(api('AP-CU141-03', 422)) as ErrorDeLaTienda)
              .esDelTexto,
          isTrue,
        );
        expect(
          (errorDeLaTienda(api('AP-CU141-01', 409)) as ErrorDeLaTienda)
              .esDelTexto,
          isFalse,
        );
        final ajeno = errorDeLaTienda(api('AP-NADA-99', 409));
        expect(ajeno.mensaje, isNot(contains('texto crudo')));
        expect(
          errorDeLaTienda(StateError('x')).mensaje,
          contains('Probá de nuevo'),
        );
      },
    );
  });
}
