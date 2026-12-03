import 'package:aportaya_movil/pantallas/identidad/textos.dart';
import 'package:aportaya_movil/pantallas/pasanaku/textos_del_orden_de_cobro.dart';
import 'package:flutter_test/flutter_test.dart';

/// P-19 (Pablo, 2026-12-02): entre quienes no tienen historial el orden lo fija un sorteo
/// verificable; ni la fecha de ingreso ni el organizador. La app explica la regla y no le
/// promete a nadie una posición. Los tres niveles contra el doble del detalle están en
/// `detalle_del_grupo_test.dart` (grupo «Orden de cobro»).
void main() {
  test(
    'la regla del grupo nombra el sorteo verificable para quien no tiene historial',
    () {
      const r = TextosDelOrdenDeCobro.porCalificacion;
      expect(r, contains('sorteo verificable'));
      expect(r, isNot(contains('va al final')));
      // La fecha de ingreso solo desempata entre quienes SÍ tienen historial.
      expect(r, contains('Si dos con historial quedan iguales'));
    },
  );

  test('«mi calificación» sin historial no promete posición', () {
    const t = TextosDelOrdenDeCobro.sinHistorial;
    expect(t, contains('sorteo verificable'));
    expect(t, isNot(contains('al final')));
    expect(t, isNot(contains('fecha de ingreso')));
  });

  test(
    'la lámina del tour dice lo mismo y no es más larga que la de la vuelta 3',
    () {
      const t = TextosIdentidad.tour3Texto;
      expect(t, contains('sorteo verificable'));
      expect(t, isNot(contains('al final')));
      // La vuelta 3 desbordó 7 px con un texto más largo; este no lo supera.
      const anterior =
          'No lo elige el organizador: lo fija la calificación de cada integrante. '
          'Sin historial, vas al final.';
      expect(t.length, lessThanOrEqualTo(anterior.length));
    },
  );
}
