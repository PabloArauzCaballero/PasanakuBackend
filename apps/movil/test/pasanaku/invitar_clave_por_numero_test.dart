import 'package:flutter/widgets.dart';
import 'package:flutter_test/flutter_test.dart';

import 'servidor_de_invitaciones.dart';

/// 311 · cada número es un pedido de invitación nuevo; la clave se repite solo al reintentar el
/// mismo. El servidor es el doble de `servidor_de_invitaciones.dart`.
const _a = '70000002';
const _b = '70000003';
const _sinRespuesta = (0, '');

void main() {
  testWidgets('correcto: sin respuesta y otro número → otra clave', (t) async {
    final s = ServidorDeInvitaciones(alInvitar: [_sinRespuesta, null]);
    await montarInvitar(t, s);
    await invitarA(t, _a);
    await invitarA(t, _b);

    expect(s.telefonos, ['+591$_a', '+591$_b']);
    expect(s.claves[1], isNot(s.claves[0]));
    expect(find.textContaining('+591$_b'), findsOneWidget);
  });

  testWidgets('correcto: «Volver a intentar» con el número cambiado también es '
      'otro pedido', (t) async {
    final s = ServidorDeInvitaciones(alInvitar: [(503, 'AP-CU69-20'), null]);
    await montarInvitar(t, s);
    await invitarA(t, _a);
    await t.enterText(find.byType(EditableText).first, _b);
    await t.pumpAndSettle();
    await tocar(t, 'Volver a intentar');

    expect(s.telefonos, ['+591$_a', '+591$_b']);
    expect(s.claves[1], isNot(s.claves[0]));
  });

  testWidgets('límite: el mismo pedido repite la clave, aunque en el medio se '
      'haya probado con otro número', (t) async {
    final s = ServidorDeInvitaciones(
      alInvitar: [_sinRespuesta, _sinRespuesta, _sinRespuesta, null],
    );
    await montarInvitar(t, s);
    await invitarA(t, _a);
    await invitarA(t, _a);
    await invitarA(t, _b);
    await invitarA(t, _a);

    expect(s.claves[1], s.claves[0]);
    expect(s.claves[2], isNot(s.claves[0]));
    expect(s.claves[3], s.claves[0]);
  });

  testWidgets('límite: cambiar cómo la conocés es otro pedido, y volver al '
      'original usa la primera clave', (t) async {
    final s = ServidorDeInvitaciones(
      alInvitar: [_sinRespuesta, _sinRespuesta, _sinRespuesta, null],
    );
    await montarInvitar(t, s);
    await invitarA(t, _a);
    await t.enterText(find.byType(EditableText).at(1), 'Del trabajo');
    await invitarA(t, _a);
    await t.enterText(find.byType(EditableText).at(1), '');
    await tocar(t, 'SMS');
    await invitarA(t, _a);
    await tocar(t, 'Enlace');
    await invitarA(t, _a);
    expect(s.claves.take(3).toSet(), hasLength(3));
    expect(s.claves[3], s.claves[0]);
  });

  testWidgets('inválido: un rechazo que dice «no se hizo» suelta la clave', (
    t,
  ) async {
    // Con ese rechazo el servidor anula el enlace emitido: la misma clave ya no sirve.
    final s = ServidorDeInvitaciones(alInvitar: [(422, 'AP-CU69-01'), null]);
    await montarInvitar(t, s);
    await invitarA(t, _a);
    await invitarA(t, _a);
    expect(s.claves[1], isNot(s.claves[0]));
  });
}
