import 'package:aportaya_movil/pantallas/identidad/dominio/vigencia_del_contacto.dart';
import 'package:flutter_test/flutter_test.dart';

/// CU-01 · si el alta llega con la confirmación vencida, el servidor lo dice con estos
/// códigos y la app vuelve al paso del código.
void main() {
  test('correcto y límite: solo los dos códigos de contacto sin confirmar', () {
    expect(faltaConfirmarElContacto('AP-CU01-28'), isTrue);
    expect(faltaConfirmarElContacto('AP-CU01-11'), isTrue);
    for (final otro in ['AP-CU01-27', 'AP-CU01-10', 'AP-CU01-03', '', null]) {
      expect(faltaConfirmarElContacto(otro), isFalse, reason: '$otro');
    }
  });
}
