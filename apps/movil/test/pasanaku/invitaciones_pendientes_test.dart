import 'package:flutter_test/flutter_test.dart';

import 'servidor_de_invitaciones.dart';

/// 312 · anular una invitación de otra sesión u otro teléfono, desde la lista del servidor. El
/// servidor es el doble de `servidor_de_invitaciones.dart`.
const _anular = 'Anular la invitación';
const _vacio = 'No tenés invitaciones sin usar.';

Map<String, Object?> _viva(int n, {String? nombre}) => {
  'invitacionId': ServidorDeInvitaciones.id(n),
  'telefonoEnmascarado': '********000$n',
  'nombreSugerido': nombre,
  'canal': 'ENLACE',
  'enviadaEn': '2026-10-06T15:30:00Z',
  'expiraEn': '2026-10-13T15:30:00Z',
};

void main() {
  testWidgets('correcto: sin haber invitado en esta sesión, anula una de la '
      'lista y deja de figurar', (t) async {
    final s = ServidorDeInvitaciones(
      vivas: [
        _viva(1, nombre: 'Prima'),
        _viva(2),
      ],
    );
    await montarInvitar(t, s);
    expect(find.text('Prima · ********0001'), findsOneWidget);
    expect(find.text('********0002'), findsOneWidget);
    expect(find.text(_anular), findsNWidgets(2));

    await tocar(t, _anular);
    expect(find.textContaining('********0002 deja de servir'), findsOneWidget);
    await tocar(t, 'Sí, anular');
    expect(
      s.anuladas.single,
      endsWith('${ServidorDeInvitaciones.id(2)}/revocacion'),
    );
    expect(find.text('********0002'), findsNothing);
    expect(find.text('Prima · ********0001'), findsOneWidget);
  });

  testWidgets('límite: sin ninguna, dice por qué está vacío', (t) async {
    await montarInvitar(t, ServidorDeInvitaciones());
    expect(find.textContaining(_vacio), findsOneWidget);
    expect(find.text(_anular), findsNothing);
  });

  testWidgets('inválido: quien no administra no ve la sección', (t) async {
    await montarInvitar(
      t,
      ServidorDeInvitaciones(alListar: [(422, 'AP-CU69-07')]),
    );
    expect(find.text('Invitaciones sin usar'), findsNothing);
    expect(find.text(_anular), findsNothing);
  });

  testWidgets('inválido: si la lista falla, se puede reintentar', (t) async {
    final s = ServidorDeInvitaciones(
      vivas: [_viva(1)],
      alListar: [(503, ''), null],
    );
    await montarInvitar(t, s);
    expect(find.text('********0001'), findsNothing);
    await tocar(t, 'Volver a intentar');
    expect(find.text('********0001'), findsOneWidget);
  });
}
