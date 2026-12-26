import 'package:flutter/widgets.dart';
import 'package:flutter_test/flutter_test.dart';

import 'servidor_de_invitaciones.dart';

/// 312 · anular la invitación hecha a un número: con confirmación, y solo se le ofrece a quien el
/// servidor dejó invitar. El servidor es el doble de `servidor_de_invitaciones.dart`.
const _tel = '70000002';
const _anular = 'Anular la invitación';

void main() {
  String ruta(int n) =>
      'POST /grupos/${ServidorDeInvitaciones.grupo}/invitaciones/'
      '${ServidorDeInvitaciones.id(n)}/revocacion';

  testWidgets('correcto: pide confirmación, anula esa invitación y se puede '
      'invitar de nuevo con otra clave', (t) async {
    final s = ServidorDeInvitaciones(alInvitar: [null, null]);
    await montarInvitar(t, s);
    await invitarA(t, _tel);
    await tocar(t, _anular);

    expect(find.textContaining('+591$_tel deja de servir'), findsOneWidget);
    expect(s.anuladas, isEmpty, reason: 'todavía no confirmó');

    await tocar(t, 'Sí, anular');
    expect(s.anuladas, [ruta(1)]);
    expect(find.text('Listo, esa invitación ya no sirve.'), findsOneWidget);
    expect(find.text('Invitación creada'), findsNothing);

    await _irseElAviso(t);
    await invitarA(t, _tel);
    expect(s.claves[1], isNot(s.claves[0]));
  });

  testWidgets('límite: cancelar no manda nada', (t) async {
    final s = ServidorDeInvitaciones();
    await montarInvitar(t, s);
    await invitarA(t, _tel);
    await tocar(t, _anular);
    await tocar(t, 'Cancelar');
    expect(s.anuladas, isEmpty);
    expect(find.text('Invitación creada'), findsOneWidget);
  });

  testWidgets('límite: al volver a entrar, si ese número ya tiene una vigente, '
      'se ofrece anularla', (t) async {
    final s = ServidorDeInvitaciones(
      alInvitar: [null, (422, 'AP-CU69-09'), null],
    );
    await montarInvitar(t, s);
    await invitarA(t, _tel);
    t.state<NavigatorState>(find.byType(Navigator)).pop();
    await t.pumpAndSettle();
    await tocar(t, 'ABRIR');
    expect(find.text('Invitación creada'), findsNothing);
    expect(find.text(_anular), findsNothing);

    await invitarA(t, _tel);
    expect(find.textContaining('Vence sola a los 7 días'), findsOneWidget);
    expect(find.textContaining('anulala y mandá otra'), findsOneWidget);
    await tocar(t, _anular);
    await tocar(t, 'Sí, anular');
    expect(s.anuladas, [ruta(1)]);

    await _irseElAviso(t);
    await tocar(t, 'Crear la invitación');
    expect(find.text('Invitación creada'), findsOneWidget);
    expect(s.claves[2], isNot(s.claves[1]));
  });

  testWidgets('límite: si la vigente es de otra sesión, dice que vence sola y '
      'no manda a anularla', (t) async {
    final s = ServidorDeInvitaciones(alInvitar: [(422, 'AP-CU69-09')]);
    await montarInvitar(t, s);
    await invitarA(t, _tel);
    expect(find.textContaining('Vence sola a los 7 días'), findsOneWidget);
    expect(find.textContaining('nulala'), findsNothing);
    expect(find.textContaining('evocala'), findsNothing);
    expect(find.text(_anular), findsNothing);
  });

  testWidgets('inválido: si el servidor no la anula, lo dice y se puede '
      'repetir', (t) async {
    final s = ServidorDeInvitaciones(alAnular: [(422, 'AP-CU69-05'), null]);
    await montarInvitar(t, s);
    await invitarA(t, _tel);
    await tocar(t, _anular);
    await tocar(t, 'Sí, anular');
    expect(find.textContaining('No pudimos anular'), findsOneWidget);
    expect(find.text('Invitación creada'), findsOneWidget);

    await tocar(t, _anular);
    await tocar(t, 'Sí, anular');
    expect(s.anuladas, [ruta(1), ruta(1)]);
    expect(find.text('Listo, esa invitación ya no sirve.'), findsOneWidget);
  });

  testWidgets('inválido: quien no administra no ve la opción', (t) async {
    final s = ServidorDeInvitaciones(alInvitar: [(422, 'AP-CU69-07')]);
    await montarInvitar(t, s);
    await invitarA(t, _tel);
    expect(find.textContaining('solo quien lo organiza'), findsOneWidget);
    expect(find.text(_anular), findsNothing);
  });

  testWidgets('inválido: quien dejó de administrar recibe el motivo', (
    t,
  ) async {
    final s = ServidorDeInvitaciones(alAnular: [(422, 'AP-CU69-07')]);
    await montarInvitar(t, s);
    await invitarA(t, _tel);
    await tocar(t, _anular);
    await tocar(t, 'Sí, anular');
    expect(find.textContaining('Solo quien administra'), findsOneWidget);
  });
}

/// El aviso flotante dura unos segundos y tapa el botón del pie: se avanza el reloj de la prueba.
Future<void> _irseElAviso(WidgetTester t) async {
  await t.pump(const Duration(seconds: 5));
  await t.pumpAndSettle();
  expect(find.text('Listo, esa invitación ya no sirve.'), findsNothing);
}
