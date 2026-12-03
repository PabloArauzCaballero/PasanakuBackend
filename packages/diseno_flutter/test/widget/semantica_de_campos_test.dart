import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/campo.dart';
import 'package:aportaya_diseno/atomos/campo_de_seleccion.dart';
import 'package:aportaya_diseno/moleculas/campo_de_fecha.dart';
import 'package:aportaya_diseno/moleculas/reloj_de_plazo.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'dart:ui' show Tristate;

import 'package:flutter/material.dart';
import 'package:flutter/semantics.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

/// Los nodos del árbol semántico que cumplen [cumple], recorriendo todo.
List<SemanticsNode> _nodos(
  WidgetTester t,
  bool Function(SemanticsData d) cumple,
) {
  var raiz = t.getSemantics(find.byType(Scaffold));
  while (raiz.parent != null) {
    raiz = raiz.parent!;
  }
  final salida = <SemanticsNode>[];
  void visitar(SemanticsNode n) {
    if (cumple(n.getSemanticsData())) salida.add(n);
    n.visitChildren((hijo) {
      visitar(hijo);
      return true;
    });
  }

  visitar(raiz);
  return salida;
}

bool _esCampo(SemanticsData d) => d.flagsCollection.isTextField;
bool _esBoton(SemanticsData d) => d.flagsCollection.isButton;

const _opciones = [
  (valor: 1, texto: '1 persona', detalle: null),
  (valor: 10, texto: '10 personas', detalle: null),
];

void main() {
  group('Campo (UX-M-06 / R3-19, R3-11)', () {
    testWidgets('el nombre es la etiqueta, no el ejemplo, y hay un solo nodo', (
      t,
    ) async {
      final s = t.ensureSemantics();
      await t.pumpWidget(
        conTema(const Campo(etiqueta: 'Celular', ejemplo: '71234567')),
      );
      final campos = _nodos(t, _esCampo);
      expect(campos, hasLength(1));
      final datos = campos.single.getSemanticsData();
      expect(datos.label, 'Celular');
      expect(datos.hint, '71234567');
      // El ejemplo se sigue viendo.
      expect(find.text('71234567'), findsOneWidget);
      // La etiqueta visible no se lee aparte.
      expect(find.bySemanticsLabel('Celular'), findsOneWidget);
      s.dispose();
    });

    testWidgets('etiquetaSemantica manda sobre la etiqueta visible', (t) async {
      final s = t.ensureSemantics();
      await t.pumpWidget(
        conTema(
          const Campo(
            etiqueta: '',
            etiquetaSemantica: 'Contraseña',
            ejemplo: 'Mínimo 8 caracteres',
          ),
        ),
      );
      final datos = _nodos(t, _esCampo).single.getSemanticsData();
      expect(datos.label, 'Contraseña');
      s.dispose();
    });

    testWidgets('el nombre se mantiene con el campo lleno', (t) async {
      final s = t.ensureSemantics();
      final c = TextEditingController(text: '70000000');
      addTearDown(c.dispose);
      await t.pumpWidget(
        conTema(
          Campo(etiqueta: 'Celular', ejemplo: '71234567', controlador: c),
        ),
      );
      final datos = _nodos(t, _esCampo).single.getSemanticsData();
      expect(datos.label, 'Celular');
      expect(datos.value, '70000000');
      s.dispose();
    });

    testWidgets('el error se anuncia con el campo', (t) async {
      final s = t.ensureSemantics();
      await t.pumpWidget(
        conTema(
          const Campo(
            etiqueta: 'Monto de cada aporte',
            ejemplo: 'Ej.: 300,00',
            error: 'Tu etapa permite hasta Bs 300,00',
          ),
        ),
      );
      final datos = _nodos(t, _esCampo).single.getSemanticsData();
      expect(datos.label, 'Monto de cada aporte');
      expect(datos.hint, 'Tu etapa permite hasta Bs 300,00');
      s.dispose();
    });
  });

  group('CampoDeSeleccion (R3-11)', () {
    testWidgets(
      'el error va en la pista del botón y la etiqueta no se repite',
      (t) async {
        final s = t.ensureSemantics();
        await t.pumpWidget(
          conTema(
            CampoDeSeleccion<int>(
              etiqueta: 'Cuántas personas',
              opciones: _opciones,
              valor: 10,
              error: 'Con 10 personas el turno supera tu tope',
              onElegida: (_) {},
            ),
          ),
        );
        final botones = _nodos(t, _esBoton);
        expect(botones, hasLength(1));
        final datos = botones.single.getSemanticsData();
        expect(datos.label, 'Cuántas personas');
        expect(datos.value, '10 personas');
        expect(
          datos.hint,
          'Con 10 personas el turno supera tu tope. Tocá para cambiar',
        );
        expect(find.bySemanticsLabel('Cuántas personas'), findsOneWidget);
        s.dispose();
      },
    );

    testWidgets('sin error, la pista es sólo la instrucción', (t) async {
      final s = t.ensureSemantics();
      await t.pumpWidget(
        conTema(
          CampoDeSeleccion<int>(
            etiqueta: 'Cuántas personas',
            opciones: _opciones,
            onElegida: (_) {},
          ),
        ),
      );
      expect(
        _nodos(t, _esBoton).single.getSemanticsData().hint,
        'Tocá para elegir',
      );
      s.dispose();
    });
  });

  group('Boton (botones anidados, R3-19)', () {
    for (final variante in [BotonVariante.primario, BotonVariante.secundario]) {
      testWidgets('un solo nodo de botón, con nombre ($variante)', (t) async {
        final s = t.ensureSemantics();
        await t.pumpWidget(
          conTema(
            Boton(texto: 'Ingresar', variante: variante, onPressed: () {}),
          ),
        );
        final botones = _nodos(t, _esBoton);
        expect(botones, hasLength(1));
        final datos = botones.single.getSemanticsData();
        expect(datos.label, 'Ingresar');
        expect(datos.flagsCollection.isEnabled, Tristate.isTrue);
        s.dispose();
      });
    }

    testWidgets('cargando: un solo botón, deshabilitado, que dice «enviando»', (
      t,
    ) async {
      final s = t.ensureSemantics();
      await t.pumpWidget(
        conTema(
          Boton(
            texto: 'Ingresar',
            variante: BotonVariante.primario,
            cargando: true,
            onPressed: () {},
          ),
        ),
      );
      final botones = _nodos(t, _esBoton);
      expect(botones, hasLength(1));
      final datos = botones.single.getSemanticsData();
      expect(datos.label, 'Ingresar, enviando');
      expect(datos.flagsCollection.isEnabled, Tristate.isFalse);
      s.dispose();
    });
  });

  group('CampoDeFecha (R3-20)', () {
    testWidgets('las tres partes se llaman Día, Mes y Año', (t) async {
      final s = t.ensureSemantics();
      await t.pumpWidget(
        conTema(
          CampoDeFecha(
            etiqueta: 'Fecha de inicio',
            valor: DateTime(2026, 12, 9),
            primera: DateTime(2026),
            ultima: DateTime(2027, 12, 31),
            onElegida: (_) {},
          ),
        ),
      );
      final partes = {
        for (final n in _nodos(t, _esBoton))
          n.getSemanticsData().label: n.getSemanticsData().value,
      };
      expect(partes['Día'], '9');
      expect(partes['Mes'], 'Diciembre');
      expect(partes['Año'], '2026');
      s.dispose();
    });

    testWidgets('el botón de calendario mide al menos 48×48', (t) async {
      await t.pumpWidget(
        conTema(
          CampoDeFecha(etiqueta: 'Fecha', valor: null, onElegida: (_) {}),
        ),
      );
      final tamano = t.getSize(find.byType(IconButton));
      expect(tamano.width, greaterThanOrEqualTo(Tactil.minimo));
      expect(tamano.height, greaterThanOrEqualTo(Tactil.minimo));
      expect(find.byTooltip('Elegir en el calendario'), findsOneWidget);
    });
  });

  group('RelojDePlazo (R3-22)', () {
    testWidgets('lo que falta se dice una sola vez y concordado', (t) async {
      await t.pumpWidget(
        conTema(
          RelojDePlazo(
            etiqueta: 'Va a poder recibir desde',
            venceIso: '2026-09-10T12:00:00',
            ahora: DateTime(2026, 9, 9, 10),
          ),
        ),
      );
      expect(find.text('Falta 1 día'), findsOneWidget);
      expect(find.textContaining('Faltan'), findsNothing);
    });
  });
}
