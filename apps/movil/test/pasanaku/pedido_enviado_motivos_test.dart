import 'package:aportaya_movil/pantallas/pasanaku/pedido_enviado.dart';
import 'package:aportaya_movil/pantallas/pasanaku/textos.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

/// CU-68 · a quien postula no se le muestran los códigos del motor de admisión.
void main() {
  Future<double> montar(WidgetTester t, List<String> motivos) async {
    await t.pumpWidget(
      conApp(
        Scaffold(body: PedidoEnviado(motivos: motivos)),
        dio: dioSimulado().dio,
        movimientoReducido: true,
      ),
    );
    await asentar(t);
    return t
        .getSize(
          find.descendant(
            of: find.byType(SingleChildScrollView),
            matching: find.byType(Column).first,
          ),
        )
        .height;
  }

  const internos = [
    'SIN_DATOS_REPUTACION: sin historial verificable; requiere valoración '
        'humana del backoffice.',
    'SIN_DATOS_CONCENTRACION: no se pudo medir la mora del grupo.',
    'REVISAR_REPUTACION: requiere valoración humana del backoffice.',
    'REVISAR_CONCENTRACION: requiere valoración humana del backoffice.',
    'CODIGO_NUEVO_QUE_LA_APP_NO_CONOCE: algo',
    'BLOQUEADO',
    'ver REGLA_INTERNA del motor',
  ];

  testWidgets('ningún código interno, conocido o no, llega a la pantalla', (
    t,
  ) async {
    await montar(t, internos);
    for (final m in internos) {
      expect(find.textContaining(m), findsNothing);
    }
    expect(find.textContaining('backoffice'), findsNothing);
  });

  testWidgets('sin nada que mostrar no queda título ni hueco', (t) async {
    final sinMotivos = await montar(t, const []);
    expect(find.text(TextosPasanaku.puntajeTitulo), findsNothing);
    final soloCodigos = await montar(t, internos);
    expect(find.text(TextosPasanaku.puntajeTitulo), findsNothing);
    expect(soloCodigos, sinMotivos);
  });

  testWidgets('un motivo en palabras sí se muestra, sin los códigos', (
    t,
  ) async {
    await montar(t, [...internos, 'Pediste un grupo con este aporte.']);
    expect(find.text(TextosPasanaku.puntajeTitulo), findsOneWidget);
    expect(find.text('• Pediste un grupo con este aporte.'), findsOneWidget);
    expect(find.textContaining('SIN_DATOS'), findsNothing);
  });

  testWidgets('dice lo que ve el organizador y no promete motivos', (t) async {
    await montar(t, const []);
    expect(find.textContaining('motivos generales'), findsNothing);
    expect(find.textContaining('también tu nombre'), findsOneWidget);
    expect(
      find.textContaining('Nunca tu teléfono ni tu correo.'),
      findsOneWidget,
    );
  });
}
