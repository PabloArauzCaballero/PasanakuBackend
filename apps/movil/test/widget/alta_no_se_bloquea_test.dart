import 'package:aportaya_movil/app.dart';
import 'package:aportaya_movil/dominio/verificacion_contrato.dart';
import 'package:aportaya_movil/dominio/vigilante_de_sesion.dart'
    show revisionDeInactividad;
import 'package:aportaya_movil/infraestructura/capacidades.dart';
import 'package:aportaya_movil/pantallas/identidad/dominio/estado_alta.dart';
import 'package:aportaya_movil/proveedores/bloqueo.dart';
import 'package:aportaya_movil/proveedores/capacidades.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

/// Pedido de Pablo (2026-12-03): «en ocasiones se buguea y no te deja continuar un
/// proceso de onboarding al salir de la app». Durante el alta no hay sesión: el
/// candado local (vigilante + capa de bloqueo) es para proteger una cuenta abierta,
/// no un formulario anónimo. Que con sesión activa siga bloqueando lo cubre
/// `capa_de_bloqueo_test.dart`. Con sesión anónima, «Ingresar de nuevo» no tiene nada
/// que cerrar y el candado quedaba puesto para siempre.
void main() {
  Future<({ProviderContainer container, void Function(Duration) avanzar})>
  montarAlta(WidgetTester tester, {required Sesion sesion}) async {
    var instante = DateTime.utc(2026, 12, 3, 12);
    DateTime ahora() => instante;
    // `ProviderScope` (no `Uncontrolled…`): el contenedor muere con el árbol, así la
    // pantalla del alta se desmonta antes y puede soltar lo cargado.
    await tester.pumpWidget(
      ProviderScope(
        overrides: [
          sesionProvider.overrideWithValue(sesion),
          relojDeSesionProvider.overrideWithValue(ahora),
          capacidadesProvider.overrideWithValue(
            capacidadesDeLaPlataforma(forzarIOSParaPruebas: true),
          ),
          verificacionContratoProvider.overrideWith(
            (_) async => EstadoContrato.compatible,
          ),
        ],
        child: const AppAportaYa(inicial: '/registro'),
      ),
    );
    addTearDown(sesion.dispose);
    await tester.pump();
    await tester.pumpAndSettle();
    final container = ProviderScope.containerOf(
      tester.element(find.byType(AppAportaYa)),
    );
    return (
      container: container,
      avanzar: (Duration d) => instante = instante.add(d),
    );
  }

  /// Escribir el correo olvida la verificación guardada, con un tope de 3 s sobre
  /// el almacén: se deja correr ese tope para no dejar temporizadores colgados.
  Future<void> cargarAlgo(WidgetTester tester, ProviderContainer c) async {
    c
        .read(altaProvider.notifier)
        .actualizarDatos(
          const DatosPersonales(
            correo: 'persona.sintetica@example.invalid',
            telefono: '+59170000000',
          ),
        );
    await tester.pump(const Duration(seconds: 4));
  }

  testWidgets('sin sesión, volver tras más de 60 s no bloquea el alta ni '
      'pierde lo cargado', (tester) async {
    final app = await montarAlta(tester, sesion: await sesionAnonimaDePrueba());
    await cargarAlgo(tester, app.container);

    tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.hidden);
    tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.paused);
    app.avanzar(const Duration(minutes: 3));
    tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.hidden);
    tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.inactive);
    tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.resumed);
    await tester.pumpAndSettle();

    expect(app.container.read(bloqueoProvider).bloqueada, isFalse);
    final alta = app.container.read(altaProvider);
    expect(alta.paso, PasoAlta.cuenta);
    expect(alta.datos.correo, 'persona.sintetica@example.invalid');
  });

  testWidgets('sin sesión, cinco minutos leyendo el alta no la bloquean', (
    tester,
  ) async {
    final app = await montarAlta(tester, sesion: await sesionAnonimaDePrueba());
    await cargarAlgo(tester, app.container);

    app.avanzar(const Duration(minutes: 6));
    await tester.pump(revisionDeInactividad);
    await tester.pump(revisionDeInactividad);

    expect(app.container.read(bloqueoProvider).bloqueada, isFalse);
  });
}
