// SONDA de REV-3 (no se commitea en la rama de EJEC-3). Doble declarado: proveedores
// sobreescritos con datos SINTÉTICOS. Pregunta: con `aportes` caído al abrir «mi estado»,
// ¿el reintento de la pantalla (botón «Volver a intentar» y deslizar para recargar)
// vuelve a pedir las cuotas abiertas que habilitan «Pagar mi cuota»?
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

void main() {
  testWidgets('sonda: reintento tras caída de aportes', (tester) async {
    var lecturasEstado = 0;
    var lecturasCuotas = 0;
    await tester.pumpWidget(ProviderScope(
      overrides: [
        estadoDelParticipanteProvider(_p).overrideWith((ref) {
          lecturasEstado++;
          if (lecturasEstado == 1) return Future.error(StateError('caida sintetica'));
          return Future.value(aportes.EstadoDelParticipante(
            alDia: false, totalAportado: '0.00', deudaVigente: '4.44',
            porAportar: '4.44', obligacionesAbiertas: 1,
            moneda: aportes.EstadoDelParticipanteMonedaEnum.BOB));
        }),
        obligacionesAbiertasProvider(_p).overrideWith((ref) {
          lecturasCuotas++;
          if (lecturasCuotas == 1) return cuotasDeGolden(CuotasDeGolden.error);
          return cuotasDeGolden(CuotasDeGolden.enMora);
        }),
        restriccionVigenteProvider(_u).overrideWith((ref) => Future.value(
            garantia.RestriccionVigente(vigente: false, montoQueLaLevanta: '0.00'))),
      ],
      child: MaterialApp(
        theme: temaDesde(Tokens.claro, Brightness.light),
        home: const PantallaMiEstado(participanteId: _p, usuarioId: _u, grupoId: 'g'),
      ),
    ));
    await tester.pumpAndSettle();
    final antes = find.textContaining('No pudimos leer tu cuota').evaluate().length;
    await tester.tap(find.text('Volver a intentar'));
    await tester.pumpAndSettle();
    final trasBoton = lecturasCuotas;
    final apagadoTrasBoton = find.textContaining('No pudimos leer tu cuota').evaluate().length;
    await tester.fling(find.byType(SingleChildScrollView), const Offset(0, 400), 1000);
    await tester.pumpAndSettle();
    // ignore: avoid_print
    print('SONDA estado=$lecturasEstado cuotas: inicial=1 trasBoton=$trasBoton '
        'trasDeslizar=$lecturasCuotas · aviso «No pudimos leer tu cuota»: '
        'antes=$antes trasBoton=$apagadoTrasBoton '
        'final=${find.textContaining('No pudimos leer tu cuota').evaluate().length} '
        '· boton Aportar visible=${find.byKey(const ValueKey('aportar-cuota')).evaluate().length}');
  });
}
