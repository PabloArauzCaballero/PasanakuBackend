// SONDA de REV-3 vuelta 3 (no se commitea en la rama de EJEC-3). Doble declarado:
// proveedores sobreescritos con datos SINTÉTICOS. Tres escenarios:
// A) estado y cuotas caen juntos; SOLO deslizar (sin botón) debe volver a pedir la cuota.
// B) estado bien, cuotas caídas: aparece el reintento propio del acceso y recarga.
// C) mientras se pide (Completer sin resolver) el botón dice «Buscando tu cuota».
// D) estado caído: un solo «Volver a intentar» (no duplicado).
import 'dart:async';

import 'package:aportaya_cliente_aportes/aportaya_cliente_aportes.dart' as aportes;
import 'package:aportaya_cliente_garantia/aportaya_cliente_garantia.dart' as garantia;
import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/pantallas/pasanaku/aporte/dominio/proveedores_de_obligaciones.dart';
import 'package:aportaya_movil/pantallas/pasanaku/dominio/estado_de_mora.dart';
import 'package:aportaya_movil/pantallas/pasanaku/pantalla_mi_estado.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

import '../goldens/cuotas_de_golden.dart';

const _p = 'pppppppp-0000-4000-8000-000000000001';
const _u = 'uuuuuuuu-0000-4000-8000-000000000001';

aportes.EstadoDelParticipante _estado() => aportes.EstadoDelParticipante(
    alDia: false, totalAportado: '0.00', deudaVigente: '4.44',
    porAportar: '4.44', obligacionesAbiertas: 1,
    moneda: aportes.EstadoDelParticipanteMonedaEnum.BOB);

Widget _app(List overrides) => ProviderScope(
      overrides: [
        ...overrides.cast(),
        restriccionVigenteProvider(_u).overrideWith((ref) => Future.value(
            garantia.RestriccionVigente(vigente: false, montoQueLaLevanta: '0.00'))),
      ],
      child: MaterialApp(
        theme: temaDesde(Tokens.claro, Brightness.light),
        home: const PantallaMiEstado(participanteId: _p, usuarioId: _u, grupoId: 'g'),
      ),
    );

int _n(Finder f) => f.evaluate().length;
final _aportar = find.byKey(const ValueKey('aportar-cuota'));
final _noLeyo = find.textContaining('No pudimos leer tu cuota');
final _reint = find.text('Volver a intentar');

void main() {
  testWidgets('A: solo deslizar', (tester) async {
    var e = 0, c = 0;
    await tester.pumpWidget(_app([
      estadoDelParticipanteProvider(_p).overrideWith((ref) {
        e++;
        return e == 1 ? Future.error(StateError('caida')) : Future.value(_estado());
      }),
      obligacionesAbiertasProvider(_p).overrideWith((ref) {
        c++;
        return cuotasDeGolden(c == 1 ? CuotasDeGolden.error : CuotasDeGolden.enMora);
      }),
    ]));
    await tester.pumpAndSettle();
    final reintAntes = _n(_reint);
    await tester.fling(find.byType(SingleChildScrollView), const Offset(0, 400), 1000);
    await tester.pumpAndSettle();
    // ignore: avoid_print
    print('SONDA-A estado=$e cuotas=$c reintentarVisiblesAntes=$reintAntes '
        'noLeyo=${_n(_noLeyo)} aportar=${_n(_aportar)}');
  });

  testWidgets('B: estado bien, cuotas caidas, reintento propio', (tester) async {
    var e = 0, c = 0;
    await tester.pumpWidget(_app([
      estadoDelParticipanteProvider(_p).overrideWith((ref) {
        e++;
        return Future.value(_estado());
      }),
      obligacionesAbiertasProvider(_p).overrideWith((ref) {
        c++;
        return cuotasDeGolden(c == 1 ? CuotasDeGolden.error : CuotasDeGolden.enMora);
      }),
    ]));
    await tester.pumpAndSettle();
    final reintAntes = _n(_reint);
    final keyAntes = _n(find.byKey(const ValueKey('reintentar-cuota')));
    await tester.tap(find.byKey(const ValueKey('reintentar-cuota')));
    await tester.pumpAndSettle();
    // ignore: avoid_print
    print('SONDA-B estado=$e cuotas=$c reintentarAntes=$reintAntes keyAntes=$keyAntes '
        'noLeyo=${_n(_noLeyo)} aportar=${_n(_aportar)}');
  });

  testWidgets('C: cargando y D: un solo reintento', (tester) async {
    var c = 0;
    final pendiente = Completer<void>();
    await tester.pumpWidget(_app([
      estadoDelParticipanteProvider(_p).overrideWith((ref) => Future.error(StateError('caida'))),
      obligacionesAbiertasProvider(_p).overrideWith((ref) {
        c++;
        if (c == 1) return cuotasDeGolden(CuotasDeGolden.error);
        return pendiente.future.then((_) => cuotasDeGolden(CuotasDeGolden.enMora));
      }),
    ]));
    await tester.pumpAndSettle();
    final reintD = _n(_reint);
    await tester.tap(_reint.first);
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 50));
    final buscando = _n(find.textContaining('Buscando tu cuota'));
    final noLeyoDurante = _n(_noLeyo);
    // ignore: avoid_print
    print('SONDA-C/D reintentarVisiblesConEstadoCaido=$reintD cuotas=$c '
        'buscandoDurante=$buscando noLeyoDurante=$noLeyoDurante');
    pendiente.complete();
    await tester.pumpAndSettle();
  });
}
