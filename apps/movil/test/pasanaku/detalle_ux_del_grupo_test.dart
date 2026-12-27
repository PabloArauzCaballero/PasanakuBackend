import 'dart:math' as math;

import 'package:aportaya_cliente_grupos/aportaya_cliente_grupos.dart';
import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/colores_de_turno.dart';
import 'package:aportaya_diseno/organismos/pantalla_con_cabecera.dart';
import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/pantallas/pasanaku/pantalla_del_grupo.dart';
import 'package:aportaya_movil/pantallas/pasanaku/seccion_del_grupo.dart';
import 'package:aportaya_movil/pantallas/pasanaku/tarjeta_de_integrante.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

/// Auditoría UX del detalle del grupo (UX-M-04/07/08/11/19). Datos SINTÉTICOS; el
/// servidor, cuando hace falta, es un doble.
const _grupo = 'c6900000-0000-4000-8000-0000000000f2';

IntegranteDelGrupo _i(int n, {int? turno, bool yo = false}) =>
    IntegranteDelGrupo(
      numero: n,
      cupoId: 'cupo-$n',
      nombre: 'Persona $n',
      estado: IntegranteDelGrupoEstadoEnum.FIRMADO,
      esOrganizador: n == 1,
      soyYo: yo,
      turno: turno,
    );

DetalleDelGrupo _d({
  String estado = 'ABIERTO_A_INSCRIPCION',
  bool organizador = true,
  bool debeFirmar = false,
  int ocupados = 2,
  int totales = 3,
  String monto = '500.00',
  int? minimo,
  bool? puedoIniciar,
  OrdenDeCobro? ordenDeCobro,
}) => DetalleDelGrupo(
  grupoId: _grupo,
  nombre: 'Pasanaku del barrio',
  estado: estado,
  montoAporte: monto,
  moneda: 'BOB',
  periodicidad: 'MENSUAL',
  cuposTotales: totales,
  cuposOcupados: ocupados,
  soyOrganizador: organizador,
  debeFirmar: debeFirmar,
  minimoParaIniciar: minimo,
  puedoIniciar: puedoIniciar,
  ordenDeCobro: ordenDeCobro,
  integrantes: [_i(1, yo: true), _i(2)],
);

ThemeData _tema(bool oscuro) => oscuro
    ? temaDesde(Tokens.oscuro, Brightness.dark)
    : temaDesde(Tokens.claro, Brightness.light);

Future<void> _vista(WidgetTester t, DetalleDelGrupo d) async {
  t.view.physicalSize = const Size(412, 2400);
  t.view.devicePixelRatio = 1;
  addTearDown(t.view.reset);
  await t.pumpWidget(
    ProviderScope(
      child: MaterialApp(
        theme: _tema(false),
        home: Scaffold(
          body: SingleChildScrollView(child: VistaDelGrupo(detalle: d)),
        ),
      ),
    ),
  );
  await t.pump();
}

List<String> _primarios(WidgetTester t) => t
    .widgetList<Boton>(find.byType(Boton))
    .where((b) => b.variante == BotonVariante.primario)
    .map((b) => b.texto)
    .toList();

/// Luminancia relativa WCAG 2.x de un color sRGB opaco.
double _luminancia(Color c) {
  double canal(double v) =>
      v <= 0.04045 ? v / 12.92 : math.pow((v + 0.055) / 1.055, 2.4).toDouble();
  return 0.2126 * canal(c.r) + 0.7152 * canal(c.g) + 0.0722 * canal(c.b);
}

double _contraste(Color a, Color b) {
  final la = _luminancia(a), lb = _luminancia(b);
  return (math.max(la, lb) + 0.05) / (math.min(la, lb) + 0.05);
}

Future<void> _pantalla(
  WidgetTester t, {
  String? nombre,
  bool oscuro = false,
}) async {
  final (:dio, :adaptador) = dioSimulado();
  adaptador.onGet(
    '/grupos/$_grupo/detalle',
    (s) => s.reply(200, {
      'grupoId': _grupo,
      'nombre': 'Ahorro de la cuadra',
      'estado': 'ABIERTO_A_INSCRIPCION',
      'montoAporte': '500.00',
      'moneda': 'BOB',
      'periodicidad': 'MENSUAL',
      'cuposTotales': 3,
      'cuposOcupados': 1,
      'soyOrganizador': false,
      'debeFirmar': false,
      'puedeSortear': false,
      'integrantes': <Object>[],
    }),
  );
  final sesion = await sesionActivaDePrueba();
  addTearDown(sesion.dispose);
  await t.pumpWidget(
    ProviderScope(
      retry: (_, _) => null,
      overrides: [
        almacenSeguroProvider.overrideWithValue(AlmacenEnMemoria()),
        dioProvider.overrideWithValue(dio),
        sesionProvider.overrideWithValue(sesion),
      ],
      child: MaterialApp(
        theme: _tema(oscuro),
        home: PantallaDelGrupo(grupoId: _grupo, nombre: nombre),
      ),
    ),
  );
  await t.pumpAndSettle();
}

void main() {
  group('UX-M-07: el chip del turno se lee en los diez colores', () {
    for (final oscuro in [false, true]) {
      testWidgets('≥4,5:1 en tema ${oscuro ? 'oscuro' : 'claro'}', (t) async {
        for (var n = 1; n <= ColoresDeTurno.cuantos; n++) {
          await t.pumpWidget(
            MaterialApp(
              theme: _tema(oscuro),
              home: Scaffold(
                body: TarjetaDeIntegrante(integrante: _i(n, turno: n)),
              ),
            ),
          );
          final chip = find.byKey(ValueKey('turno-$n'));
          final fondo =
              ((t.widget<Container>(chip).decoration! as BoxDecoration).color)!;
          final texto = t.widget<Text>(
            find.descendant(of: chip, matching: find.text('Turno $n')),
          );
          expect(fondo.a, 1.0, reason: 'el fondo del chip es opaco');
          final ratio = _contraste(texto.style!.color!, fondo);
          expect(ratio, greaterThanOrEqualTo(4.5), reason: 'turno $n: $ratio');
          // El color de la rueda sigue presente como acento, no como fondo.
          final acento = t
              .widgetList<Container>(
                find.descendant(of: chip, matching: find.byType(Container)),
              )
              .map((c) => (c.decoration as BoxDecoration?)?.color)
              .toList();
          expect(acento, contains(ColoresDeTurno.de(n - 1)));
        }
      });
    }
  });

  group('UX-M-11: un solo primario, el del siguiente paso', () {
    testWidgets(
      'correcto: el organizador sin completar ve invitar como primario',
      (t) async {
        await _vista(t, _d());
        expect(_primarios(t), ['Invitar a alguien a mi grupo']);
      },
    );

    testWidgets('límite: si debe firmar, firmar manda e invitar baja', (
      t,
    ) async {
      await _vista(t, _d(debeFirmar: true));
      expect(_primarios(t), ['Leer y firmar el reglamento']);
    });

    testWidgets(
      'límite: con iniciar habilitado, iniciar es el único primario',
      (t) async {
        await _vista(t, _d(minimo: 2, puedoIniciar: true));
        expect(_primarios(t), hasLength(1));
        expect(
          t.widget<Boton>(find.byKey(const ValueKey('iniciar-grupo'))).variante,
          BotonVariante.primario,
        );
      },
    );

    testWidgets('el orden de cobro se muestra, no es una acción que compita', (
      t,
    ) async {
      await _vista(
        t,
        _d(
          estado: 'CONFORMADO',
          ocupados: 3,
          ordenDeCobro: OrdenDeCobro(
            criterio: OrdenDeCobroCriterioEnum.CALIFICACION,
          ),
        ),
      );
      expect(find.byKey(const ValueKey('orden-de-cobro')), findsOneWidget);
      expect(_primarios(t), isEmpty);
      expect(find.text('En curso'), findsOneWidget);
      expect(find.textContaining('listo para empezar'), findsNothing);
    });
  });

  group('UX-M-04: lo que el contrato ya da, sin inventar fechas', () {
    testWidgets('correcto: pozo por periodo exacto y aviso de fechas', (
      t,
    ) async {
      await _vista(t, _d(monto: '333.33', totales: 3));
      // 333.33 × 3 se calcula en centavos enteros (multiplicarMonto), sin double.
      expect(
        find.text('Pozo por periodo: Bs 999,99 entre 3 cupos'),
        findsOneWidget,
      );
      expect(
        find.text(
          'Las fechas de cobro y de tu turno todavía no están disponibles en la app.',
        ),
        findsOneWidget,
      );
    });

    testWidgets('límite: sin cupos no hay pozo que mostrar', (t) async {
      await _vista(t, _d(totales: 0, ocupados: 0));
      expect(find.textContaining('Pozo por periodo'), findsNothing);
    });
  });

  group('UX-M-19 y UX-M-08: el título y su franja', () {
    testWidgets('correcto: sin ?nombre= el título es el nombre del servidor', (
      t,
    ) async {
      await _pantalla(t);
      expect(encabezadoDePantalla('Ahorro de la cuadra'), findsOneWidget);
      expect(find.text('Grupo'), findsNothing);
    });

    testWidgets('límite: un ?nombre= viejo cede ante el del servidor', (
      t,
    ) async {
      await _pantalla(t, nombre: 'Nombre viejo');
      expect(encabezadoDePantalla('Ahorro de la cuadra'), findsOneWidget);
    });

    testWidgets('en oscuro la franja del título usa el fondo oscuro', (
      t,
    ) async {
      await _pantalla(t, oscuro: true);
      final franja = t.widget<DecoratedBox>(
        find
            .descendant(
              of: find.byType(PantallaConCabecera),
              matching: find.byType(DecoratedBox),
            )
            .first,
      );
      expect((franja.decoration as BoxDecoration).color, Tokens.oscuro.bg);
    });
  });
}
