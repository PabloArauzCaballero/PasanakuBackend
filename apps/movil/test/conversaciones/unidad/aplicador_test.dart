import 'package:aportaya_movil/pantallas/conversaciones/dominio/ordenador_de_eventos.dart';
import 'package:flutter_test/flutter_test.dart';

EventoDeConversacion ev(int version, {String c = 'c1'}) => EventoDeConversacion(
  conversacionId: c,
  version: version,
  tipo: TipoEvento.entregado,
  ocurridoEn: DateTime.utc(2026, 12, 5),
  datos: const {'lado': 'SOCIO', 'hastaSecuencia': 1},
);

List<int> versiones(LlegadaDeEvento l) => [
  for (final e in l.aplicables) e.version,
];

/// L3.S1.M3 — dedupe por (conversación, versión), tres niveles.
void main() {
  group('correcto', () {
    test('la regla del protocolo', () {
      expect(decidirVersion(local: 4, llegada: 5), DecisionDeVersion.aplicar);
      expect(
        decidirVersion(local: 4, llegada: 7),
        DecisionDeVersion.pedirHueco,
      );
      expect(decidirVersion(local: 4, llegada: 4), DecisionDeVersion.descartar);
    });

    test('aplica en orden y avanza la versión local', () {
      final o = OrdenadorDeEventos();
      expect(versiones(o.recibir(ev(1))), [1]);
      expect(versiones(o.recibir(ev(2))), [2]);
      expect(o.versionDe('c1'), 2);
    });

    test('conversaciones independientes', () {
      final o = OrdenadorDeEventos()..fijar('c2', 10);
      expect(versiones(o.recibir(ev(1))), [1]);
      expect(versiones(o.recibir(ev(11, c: 'c2'))), [11]);
      expect(o.paraReanudar(), hasLength(2));
    });
  });

  group('límite', () {
    test('kill-test: la 3 antes que la 2 pide el hueco y no se muestra', () {
      final o = OrdenadorDeEventos()..fijar('c1', 1);
      final llegada = o.recibir(ev(3));
      expect(llegada.aplicables, isEmpty);
      expect(llegada.huecoDesde, 1);
      // El mismo hueco no se pide dos veces.
      expect(o.recibir(ev(4)).huecoDesde, isNull);
      // Llega la 2 (del REST): se aplican 2, 3 y 4 de una, en orden.
      expect(versiones(o.recibir(ev(2))), [2, 3, 4]);
      expect(o.versionDe('c1'), 4);
    });

    test('fijar tras recargar descarta lo adelantado ya cubierto', () {
      final o = OrdenadorDeEventos();
      o.recibir(ev(5));
      o.fijar('c1', 6);
      expect(versiones(o.recibir(ev(7))), [7]);
    });

    test('reanudar se acota a 200 conversaciones', () {
      final o = OrdenadorDeEventos();
      for (var i = 0; i < 250; i++) {
        o.fijar('c$i', i);
      }
      expect(o.paraReanudar(), hasLength(200));
    });

    test('cola de adelantados acotada', () {
      final o = OrdenadorDeEventos(maximoAdelantados: 2)..fijar('c1', 0);
      o.recibir(ev(3));
      o.recibir(ev(4));
      o.recibir(ev(5)); // no entra: la cola está llena
      expect(versiones(o.recibir(ev(1))), [1]);
      expect(versiones(o.recibir(ev(2))), [2, 3, 4]);
    });
  });

  group('inválido', () {
    test('repetido o viejo se descarta sin efecto', () {
      final o = OrdenadorDeEventos()..fijar('c1', 3);
      expect(o.recibir(ev(3)).aplicables, isEmpty);
      expect(o.recibir(ev(1)).aplicables, isEmpty);
      expect(o.versionDe('c1'), 3);
    });

    test('hueco fallido se puede volver a pedir', () {
      final o = OrdenadorDeEventos()..fijar('c1', 1);
      expect(o.recibir(ev(4)).huecoDesde, 1);
      o.huecoFallido('c1');
      expect(o.recibir(ev(5)).huecoDesde, 1);
    });
  });
}
