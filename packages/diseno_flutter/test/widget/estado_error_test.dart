import 'package:aportaya_diseno/errores.dart';
import 'package:aportaya_diseno/organismos/estado_error.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

class _Error implements ErrorPresentable {
  const _Error(this.mensaje, {this.trazaId, this.sinConexion = false});
  @override
  final String mensaje;
  @override
  final String? trazaId;
  @override
  final bool sinConexion;
}

Widget _pantalla(Object error, {VoidCallback? reintentar}) => conTema(
  EstadoError(error: error, reintentar: reintentar ?? () {}),
  pantallaEntera: true,
);

/// H7.S1.M2: un error dice qué pasó, qué hacer (reintentar) y una referencia que se pueda citar.
void main() {
  testWidgets('correcto: mensaje, referencia y botón para reintentar', (
    t,
  ) async {
    var intentos = 0;
    await t.pumpWidget(
      _pantalla(
        const _Error(
          'El servicio no está disponible. Probá de nuevo.',
          trazaId: 'traza-1',
        ),
        reintentar: () => intentos++,
      ),
    );
    await t.pumpAndSettle();
    expect(
      find.text('El servicio no está disponible. Probá de nuevo.'),
      findsOneWidget,
    );
    expect(find.text('Referencia: traza-1'), findsOneWidget);
    await t.tap(find.text('Volver a intentar'));
    expect(intentos, 1);
  });

  testWidgets('límite: sin conexión no inventa una referencia', (t) async {
    await t.pumpWidget(
      _pantalla(const _Error('No hay conexión.', sinConexion: true)),
    );
    await t.pumpAndSettle();
    expect(find.textContaining('Referencia'), findsNothing);
    expect(find.byIcon(Icons.wifi_off_outlined), findsOneWidget);
  });

  testWidgets(
    'límite: una referencia vacía no deja un «Referencia:» sin dato',
    (t) async {
      await t.pumpWidget(_pantalla(const _Error('Algo falló.', trazaId: '')));
      await t.pumpAndSettle();
      expect(find.textContaining('Referencia'), findsNothing);
    },
  );

  testWidgets(
    'inválido: un error que no es presentable no muestra su texto crudo',
    (t) async {
      await t.pumpWidget(_pantalla(StateError('SELECT * FROM x -- stack')));
      await t.pumpAndSettle();
      expect(find.textContaining('SELECT'), findsNothing);
      expect(find.textContaining('StateError'), findsNothing);
      expect(
        find.textContaining('Algo salió mal de nuestro lado'),
        findsOneWidget,
      );
    },
  );
}
