import 'package:aportaya_cliente_grupos/aportaya_cliente_grupos.dart';
import 'package:aportaya_cliente_nucleofinanciero/aportaya_cliente_nucleofinanciero.dart';
import 'package:aportaya_diseno/moleculas/fila_de_movimiento.dart' as diseno;
import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/navegacion/escritorio/corte.dart';
import 'package:aportaya_movil/pantallas/billetera/cuerpo_de_saldo.dart';
import 'package:aportaya_movil/pantallas/billetera/lista_de_movimientos.dart';
import 'package:aportaya_movil/pantallas/escritorio/columnas_del_grupo.dart';
import 'package:aportaya_movil/pantallas/escritorio/grilla_de_tarjetas.dart';
import 'package:aportaya_movil/pantallas/escritorio/inicio_en_columnas.dart';
import 'package:aportaya_movil/pantallas/escritorio/tabla_de_movimientos.dart';
import 'package:aportaya_movil/pantallas/pasanaku/dominio/detalle_del_grupo.dart';
import 'package:aportaya_movil/pantallas/pasanaku/integrantes_del_grupo.dart';
import 'package:aportaya_movil/pantallas/pasanaku/seccion_del_grupo.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

/// H7 (CORR-D): las pantallas del ciclo central cambian de composición en escritorio y
/// quedan idénticas en el celular. Datos SINTÉTICOS.
MovimientoBilletera _mov(String id, {bool credito = true}) =>
    MovimientoBilletera(
      id: id,
      sentido: credito
          ? MovimientoBilleteraSentidoEnum.CREDITO
          : MovimientoBilleteraSentidoEnum.DEBITO,
      monto: Dinero(monto: '150.00', moneda: DineroMonedaEnum.BOB),
      saldoDisponiblePosterior: Dinero(
        monto: '0.00',
        moneda: DineroMonedaEnum.BOB,
      ),
      saldoRetenidoPosterior: Dinero(
        monto: '0.00',
        moneda: DineroMonedaEnum.BOB,
      ),
      glosa: 'Movimiento $id',
      registradoEn: DateTime.utc(2026, 11, 20, 14),
    );

DetalleDelGrupo _grupo() => DetalleDelGrupo(
  grupoId: 'c6900000-0000-4000-8000-0000000000f2',
  nombre: 'Pasanaku del barrio',
  estado: 'ABIERTO_A_INSCRIPCION',
  montoAporte: '500.00',
  moneda: 'BOB',
  periodicidad: 'MENSUAL',
  cuposTotales: 3,
  cuposOcupados: 2,
  soyOrganizador: false,
  debeFirmar: false,
  integrantes: [
    IntegranteDelGrupo(
      numero: 1,
      cupoId: 'cupo-1',
      nombre: 'Persona 1',
      estado: IntegranteDelGrupoEstadoEnum.FIRMADO,
      esOrganizador: true,
      soyYo: true,
    ),
  ],
);

Future<void> _montar(WidgetTester t, Size ventana, Widget hijo) async {
  t.view.physicalSize = ventana;
  t.view.devicePixelRatio = 1;
  addTearDown(t.view.reset);
  await t.pumpWidget(
    ProviderScope(
      child: EscritorioHabilitado(
        habilitado: true,
        child: MaterialApp(
          theme: temaDesde(Tokens.claro, Brightness.light),
          home: Scaffold(body: hijo),
        ),
      ),
    ),
  );
  await t.pump();
}

const _escritorio = Size(1280, 900);
const _celular = Size(412, 2400);

void main() {
  group('movimientos', () {
    final lista = AsyncData(
      ListaMovimientosBilletera(
        cuentaId: 'cuenta-1',
        movimientos: [_mov('a'), _mov('b', credito: false)],
      ),
    );
    Widget movimientos() => SingleChildScrollView(
      child: ListaDeMovimientos(valor: lista, reintentar: () {}),
    );

    testWidgets('escritorio: tabla con encabezados y el sentido en palabras', (
      t,
    ) async {
      await _montar(t, _escritorio, movimientos());
      expect(find.byType(TablaDeMovimientos), findsOneWidget);
      for (final e in ['Fecha', 'Concepto', 'Sentido', 'Importe']) {
        expect(find.text(e), findsOneWidget);
      }
      expect(find.text('Entrada'), findsOneWidget);
      expect(find.text('Salida'), findsOneWidget);
      expect(find.byType(diseno.FilaDeMovimiento), findsNothing);
    });

    testWidgets('celular: las filas de siempre, sin tabla', (t) async {
      await _montar(t, _celular, movimientos());
      expect(find.byType(TablaDeMovimientos), findsNothing);
      expect(find.byType(diseno.FilaDeMovimiento), findsNWidgets(2));
    });
  });

  group('billetera', () {
    Widget cuerpo() => CuerpoDeSaldo(
      saldo: SaldoBilletera(
        cuentaId: 'cuenta-1',
        disponible: Dinero(monto: '1200.00', moneda: DineroMonedaEnum.BOB),
        retenido: Dinero(monto: '0.00', moneda: DineroMonedaEnum.BOB),
        alCorteDe: DateTime.utc(2026, 11, 20),
      ),
      movimientos: AsyncData(ListaMovimientosBilletera(cuentaId: 'cuenta-1', movimientos: [_mov('a')])),
      reintentarMovimientos: () {},
    );

    testWidgets('escritorio: dos columnas, movimientos a la derecha', (t) async {
      await _montar(t, _escritorio, cuerpo());
      expect(find.byType(InicioEnColumnas), findsOneWidget);
      final tabla = t.getTopLeft(find.byType(TablaDeMovimientos));
      final saldo = t.getTopLeft(find.text('Tus pasanakus'));
      expect(tabla.dx, greaterThan(saldo.dx + 300));
    });

    testWidgets('celular: una sola columna', (t) async {
      await _montar(t, _celular, cuerpo());
      expect(find.byType(InicioEnColumnas), findsNothing);
      expect(find.byType(TablaDeMovimientos), findsNothing);
    });
  });

  group('grupos y un grupo', () {
    testWidgets('grilla: a 1200 entran tres tarjetas en una fila', (t) async {
      await _montar(
        t,
        const Size(1200, 900),
        GrillaDeTarjetas(
          hijos: [
            for (final k in ['a', 'b', 'c', 'd'])
              SizedBox(key: ValueKey(k), height: 80),
          ],
        ),
      );
      double y(String k) => t.getTopLeft(find.byKey(ValueKey(k))).dy;
      double x(String k) => t.getTopLeft(find.byKey(ValueKey(k))).dx;
      expect(y('a'), y('b'));
      expect(y('b'), y('c'));
      expect(y('d'), greaterThan(y('a')));
      expect(x('b'), greaterThan(x('a')));
    });

    testWidgets('un grupo en escritorio: integrantes en la columna derecha', (
      t,
    ) async {
      await _montar(
        t,
        _escritorio,
        SingleChildScrollView(child: VistaDelGrupo(detalle: _grupo())),
      );
      expect(find.byType(ColumnasDelGrupo), findsOneWidget);
      expect(
        t.getTopLeft(find.byType(IntegrantesDelGrupo)).dx,
        greaterThan(_escritorio.width / 2),
      );
    });

    testWidgets('un grupo en el celular: una columna como siempre', (t) async {
      await _montar(
        t,
        _celular,
        SingleChildScrollView(child: VistaDelGrupo(detalle: _grupo())),
      );
      expect(find.byType(ColumnasDelGrupo), findsNothing);
      expect(find.byType(IntegrantesDelGrupo), findsOneWidget);
    });
  });
}
