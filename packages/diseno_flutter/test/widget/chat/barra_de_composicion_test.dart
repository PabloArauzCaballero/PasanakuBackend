import 'package:aportaya_diseno/organismos/chat/barra_de_composicion.dart';
import 'package:aportaya_diseno/organismos/chat/boton_de_microfono.dart';
import 'package:flutter/gestures.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../../comun.dart';

/// Un padre mínimo que hace lo que hará la pantalla: prender `grabando` al empezar.
class _Banco extends StatefulWidget {
  const _Banco(this.eventos, {this.habilitada = true});
  final List<String> eventos;
  final bool habilitada;
  @override
  State<_Banco> createState() => _BancoEstado();
}

class _BancoEstado extends State<_Banco> {
  final _texto = TextEditingController();
  bool _grabando = false;

  void _anotar(String e, {bool? grabando}) => setState(() {
    widget.eventos.add(e);
    if (grabando != null) _grabando = grabando;
  });

  @override
  void dispose() {
    _texto.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => BarraDeComposicion(
    controlador: _texto,
    habilitada: widget.habilitada,
    grabando: _grabando,
    duracion: '0:03 de 5:00',
    onEnviar: () => _anotar('enviar:${_texto.text}'),
    onAdjuntar: () => _anotar('adjuntar'),
    onEmpezarGrabacion: () => _anotar('empezar', grabando: true),
    onTerminarGrabacion: () => _anotar('terminar', grabando: false),
    onCancelarGrabacion: () => _anotar('cancelar', grabando: false),
  );
}

void main() {
  late List<String> eventos;
  setUp(() => eventos = []);

  Future<void> montar(WidgetTester t, {bool habilitada = true}) =>
      t.pumpWidget(conTema(_Banco(eventos, habilitada: habilitada)));

  Finder micro() => find.byType(BotonDeMicrofono);

  testWidgets('sin texto hay micrófono; con texto, enviar', (t) async {
    final s = t.ensureSemantics();
    await montar(t);
    expect(
      find.bySemanticsLabel(
        'Grabar audio: mantené apretado, o tocá para empezar',
      ),
      findsOneWidget,
    );
    s.dispose();
    await t.enterText(find.byType(TextField), 'hola');
    await t.pump();
    await t.tap(find.byTooltip('Enviar mensaje'));
    expect(eventos, ['enviar:hola']);
    expect(find.bySemanticsLabel(RegExp('Mensaje')), findsWidgets);
  });

  testWidgets('mantener graba y soltar envía', (t) async {
    await montar(t);
    final g = await t.startGesture(t.getCenter(micro()));
    await t.pump(kLongPressTimeout + const Duration(milliseconds: 50));
    expect(eventos, ['empezar']);
    expect(find.text('0:03 de 5:00'), findsOneWidget);
    await g.up();
    await t.pump();
    expect(eventos, ['empezar', 'terminar']);
  });

  testWidgets('deslizar a la izquierda cancela', (t) async {
    await montar(t);
    final g = await t.startGesture(t.getCenter(micro()));
    await t.pump(kLongPressTimeout + const Duration(milliseconds: 50));
    await g.moveBy(const Offset(-200, 0));
    await t.pump();
    expect(find.text('Soltá para cancelar'), findsOneWidget);
    await g.up();
    await t.pump();
    expect(eventos, ['empezar', 'cancelar']);
  });

  testWidgets(
    'sin mantener: tocar empieza, y hay cancelar y enviar con nombre',
    (t) async {
      await montar(t);
      await t.tap(micro());
      await t.pump();
      expect(find.byTooltip('Cancelar grabación'), findsOneWidget);
      final s = t.ensureSemantics();
      expect(find.bySemanticsLabel('Enviar audio'), findsOneWidget);
      s.dispose();
      await t.tap(micro());
      expect(eventos, ['empezar', 'terminar']);
      for (final b in find.byType(IconButton).evaluate()) {
        expect(
          (b.renderObject! as RenderBox).size.height,
          greaterThanOrEqualTo(48),
        );
      }
    },
  );

  testWidgets('deshabilitada (bloqueada): no envía ni graba', (t) async {
    await montar(t, habilitada: false);
    await t.tap(micro(), warnIfMissed: false);
    await t.tap(
      find.byTooltip('Adjuntar foto, cámara o ubicación'),
      warnIfMissed: false,
    );
    expect(eventos, isEmpty);
  });
}
