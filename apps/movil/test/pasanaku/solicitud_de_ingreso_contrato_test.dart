import 'package:aportaya_cliente_grupos/aportaya_cliente_grupos.dart';
import 'package:flutter_test/flutter_test.dart';

Map<String, dynamic> _cuerpo([Map<String, dynamic> mas = const {}]) => {
  'solicitudId': 's',
  'usuarioId': 'u',
  'cuposSolicitados': 1,
  'estado': 'PENDIENTE',
  'fechaSolicitud': '2026-10-03T12:00:00Z',
  ...mas,
};

/// Lo que `grupos` manda en la cola del organizador, leído con el cliente generado.
void main() {
  test('con los campos de la admisión humana', () {
    final s = SolicitudDeIngreso.fromJson(
      _cuerpo({
        'loResuelveElEquipo': true,
        'propuestaDelOrganizador': 'RECHAZAR',
        'propuestaEsTuya': false,
      }),
    );
    expect(s.loResuelveElEquipo, isTrue);
    expect(s.propuestaDelOrganizador, 'RECHAZAR');
    expect(s.propuestaEsTuya, isFalse);
  });

  test('sin los campos, como responde un servidor anterior', () {
    final s = SolicitudDeIngreso.fromJson(_cuerpo());
    expect(s.loResuelveElEquipo, isNull);
    expect(s.propuestaDelOrganizador, isNull);
    expect(s.propuestaEsTuya, isNull);
  });
}
