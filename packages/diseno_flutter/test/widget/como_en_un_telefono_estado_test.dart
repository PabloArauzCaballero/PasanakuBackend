import 'package:aportaya_diseno/moviles/como_en_un_telefono.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

/// UX-M-17: cambiar el ancho de la ventana no recrea la app de adentro (ni la apertura
/// de marca ni lo escrito). En la VM de pruebas `kIsWeb` es false y el marco no se
/// dibuja; el caso que de verdad cruza el marco corre con `--platform chrome`.
class _Contador extends StatefulWidget {
  const _Contador();
  @override
  State<_Contador> createState() => _ContadorState();
}

class _ContadorState extends State<_Contador> {
  static int creados = 0;
  @override
  void initState() {
    super.initState();
    creados++;
  }

  @override
  Widget build(BuildContext context) => Text('creado $creados');
}

void main() {
  testWidgets('pasar de 390 a 800 de ancho conserva el estado de la app', (
    t,
  ) async {
    _ContadorState.creados = 0;
    t.view.devicePixelRatio = 1;
    t.view.physicalSize = const Size(390, 800);
    addTearDown(t.view.reset);
    await t.pumpWidget(
      conTema(
        const ComoEnUnTelefono(child: _Contador()),
        pantallaEntera: true,
      ),
    );
    expect(find.text('creado 1'), findsOneWidget);

    t.view.physicalSize = const Size(800, 900);
    await t.pump();
    t.view.physicalSize = const Size(390, 800);
    await t.pump();

    expect(_ContadorState.creados, 1);
    expect(t.takeException(), isNull);
  });
}
