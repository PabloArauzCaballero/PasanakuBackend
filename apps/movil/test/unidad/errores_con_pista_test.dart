import 'package:aportaya_movil/dominio/errores.dart';
import 'package:flutter_test/flutter_test.dart';

/// H7.S1.M1 · errores accionables: qué pasó y qué puede hacer la persona (regla 95.2.3).
/// Los tres rechazos de abajo decían solo qué pasó. La pista de cada uno sale de algo que la
/// app ya dice o ya tiene: la billetera se activa al confirmar la identidad (pantalla de
/// verificación), las cuotas abiertas se ven en el estado del grupo, y volver a intentar más tarde.
void main() {
  final generico = mensajeDe('AP-DESCONOCIDO', estado: 422);

  const pistas = {
    'AP-CU13-01': 'confirmamos tu identidad',
    'AP-CU21-04': 'estado del grupo',
    'AP-CU69-04': 'más tarde',
  };

  for (final MapEntry(key: codigo, value: pista) in pistas.entries) {
    test('correcto: $codigo dice qué pasó y qué hacer', () {
      final m = mensajeDe(codigo, estado: 422);
      expect(m, contains(pista));
      expect(m, isNot(generico));
    });
  }

  test(
    'límite: el texto sigue empezando por lo que pasó (los demás tests lo buscan)',
    () {
      expect(
        mensajeDe('AP-CU13-01', estado: 422),
        startsWith('Tu billetera todavía no está activa'),
      );
      expect(
        mensajeDe('AP-CU21-04', estado: 422),
        startsWith('El período de esta cuota ya cerró'),
      );
      expect(
        mensajeDe('AP-CU69-04', estado: 422),
        startsWith('Ya reenviaste esta invitación'),
      );
    },
  );

  test('inválido: un código sin texto propio no inventa una pista', () {
    expect(mensajeDe('AP-CU99-99', estado: 422), generico);
    expect(generico, isNot(contains('estado del grupo')));
  });
}
