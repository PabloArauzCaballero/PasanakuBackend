import 'package:aportaya_movil/pantallas/pasanaku/textos_de_etapa_e_inicio.dart';
import 'package:flutter_test/flutter_test.dart';

/// EJEC-3x2 H1.S2.M9: el recorrido real con 3 de 4 cupos mostró «Los 1 cupos libres se
/// cierran». La confirmación de inicio concuerda en número con los cupos que se cierran.
void main() {
  test('con 1 cupo libre: singular', () {
    final t = TextosDeEtapaEInicio.confirmarDetalle(3, 4);
    expect(t, contains('El cupo libre se cierra'));
    expect(t, isNot(contains('Los 1')));
    expect(t, contains('va a tener 3 turnos en vez de 4'));
  });

  test('con 2 o más cupos libres: plural con el número', () {
    expect(
      TextosDeEtapaEInicio.confirmarDetalle(8, 10),
      contains('Los 2 cupos libres se cierran'),
    );
  });

  test('sin cupos libres: no habla de cupos que se cierran', () {
    final t = TextosDeEtapaEInicio.confirmarDetalle(4, 4);
    expect(t, isNot(contains('libre')));
    expect(t, contains('No se puede deshacer.'));
  });
}
