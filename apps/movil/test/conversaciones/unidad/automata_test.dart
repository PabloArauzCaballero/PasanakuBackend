import 'dart:math';

import 'package:aportaya_movil/pantallas/conversaciones/dominio/automata_de_conexion.dart';
import 'package:flutter_test/flutter_test.dart';

/// Azar fijo: siempre el máximo del rango pedido.
class _AzarAlTope implements Random {
  @override
  int nextInt(int max) => max - 1;
  @override
  bool nextBool() => true;
  @override
  double nextDouble() => 0.999;
}

class _AzarAlPiso implements Random {
  @override
  int nextInt(int max) => 0;
  @override
  bool nextBool() => false;
  @override
  double nextDouble() => 0;
}

AutomataDeConexion listo([Random? azar]) {
  final a = AutomataDeConexion(azar: azar ?? _AzarAlTope());
  a.iniciar();
  a.boletoObtenido('b' * 43);
  a.abierto();
  a.listoRecibido();
  return a;
}

/// L3.S1.M4 — el autómata de conexión, tres niveles.
void main() {
  group('correcto', () {
    test('iniciar → boleto → socket → autenticando → listo', () {
      final a = AutomataDeConexion();
      expect(a.iniciar(), isA<PedirBoleto>());
      final abrir = a.boletoObtenido('q' * 43);
      expect((abrir as AbrirSocket).boleto, 'q' * 43);
      expect(a.estado, EstadoDeConexion.conectando);
      a.abierto();
      expect(a.estado, EstadoDeConexion.autenticando);
      a.listoRecibido();
      expect(a.estado, EstadoDeConexion.listo);
    });

    test('1001 reconecta ya, con boleto nuevo', () {
      final a = listo();
      expect(a.cerrado(1001), isA<PedirBoleto>());
    });

    test('1000 no reconecta', () {
      final a = listo();
      expect(a.cerrado(1000), isA<Nada>());
      expect(a.estado, EstadoDeConexion.cerrado);
    });
  });

  group('límite', () {
    test('backoff crece y se acota a 30 s, con jitter dentro del rango', () {
      final tope = AutomataDeConexion(azar: _AzarAlTope());
      final piso = AutomataDeConexion(azar: _AzarAlPiso());
      expect(tope.esperaPara(0), const Duration(milliseconds: 500));
      expect(tope.esperaPara(1), const Duration(milliseconds: 1000));
      expect(tope.esperaPara(3), const Duration(milliseconds: 4000));
      expect(tope.esperaPara(20), const Duration(seconds: 30));
      expect(piso.esperaPara(20), const Duration(seconds: 15));
      expect(piso.esperaPara(0), const Duration(milliseconds: 500));
    });

    test('red caída repetida: cada intento espera más y pide boleto nuevo', () {
      final a = listo();
      final e1 = a.cerrado(null) as Esperar;
      expect(a.esperaCumplida(), isA<PedirBoleto>());
      expect(a.boletoFallido(null), isA<Esperar>());
      final e3 = (a.esperaCumplida(), a.boletoFallido(null)).$2 as Esperar;
      expect(e3.duracion, greaterThan(e1.duracion));
      expect(a.intentos, 3);
    });

    test('listo reinicia el contador de intentos', () {
      final a = listo();
      a.cerrado(1011);
      a.esperaCumplida();
      a.boletoObtenido('b' * 43);
      a.abierto();
      a.listoRecibido();
      expect(a.intentos, 0);
    });

    test('4429 espera lo indicado', () {
      final a = listo();
      final e = a.cerrado(4429, esperaIndicada: const Duration(seconds: 12));
      expect((e as Esperar).duracion, const Duration(seconds: 12));
    });
  });

  group('inválido', () {
    test('4401: un boleto nuevo al toque; si se repite, backoff', () {
      final a = listo();
      expect(a.cerrado(4401), isA<PedirBoleto>());
      a.boletoObtenido('b' * 43);
      expect(a.cerrado(4401), isA<Esperar>());
    });

    test('401 al pedir boleto → requiere sesión y no reconecta', () {
      final a = AutomataDeConexion();
      a.iniciar();
      expect(a.boletoFallido(401), isA<Nada>());
      expect(a.estado, EstadoDeConexion.requiereSesion);
      expect(a.cerrado(1011), isA<Nada>());
    });

    test('1002 → actualizar la app', () {
      final a = listo();
      a.cerrado(1002);
      expect(a.estado, EstadoDeConexion.requiereActualizar);
      expect(a.esperaCumplida(), isA<Nada>());
    });

    test(
      '4403 → sin acceso: no reconecta sola; iniciar() vuelve a intentar',
      () {
        final a = listo();
        expect(a.cerrado(4403), isA<Nada>());
        expect(a.estado, EstadoDeConexion.sinAcceso);
        expect(a.esperaCumplida(), isA<Nada>());
        expect(a.iniciar(), isA<PedirBoleto>());
      },
    );

    for (final codigo in [1008, 1009, 1011, 4408]) {
      test('$codigo reconecta con backoff', () {
        expect(listo().cerrado(codigo), isA<Esperar>());
      });
    }

    test('transiciones fuera de orden se ignoran', () {
      final a = AutomataDeConexion();
      expect(a.boletoObtenido('x'), isA<Nada>());
      expect(a.abierto(), isA<Nada>());
      a.iniciar();
      expect(a.iniciar(), isA<Nada>());
    });
  });
}
