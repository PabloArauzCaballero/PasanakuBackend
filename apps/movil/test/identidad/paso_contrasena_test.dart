import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/dominio/errores.dart';
import 'package:aportaya_movil/pantallas/identidad/dominio/estado_alta.dart';
import 'package:aportaya_movil/pantallas/identidad/dominio/validaciones.dart';
import 'package:aportaya_movil/pantallas/identidad/pasos_alta/paso_cuenta.dart';
import 'package:aportaya_movil/pantallas/identidad/pasos_alta/tarjeta_de_confianza.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http_mock_adapter/http_mock_adapter.dart';

import '../comun.dart';

/// Fase 1 del alta — contacto y contraseña antes de confirmar el correo.
///
/// La contraseña comparte el paso `cuenta` con teléfono y correo, antes de confirmar
/// el correo y completar identidad.
void main() {
  Future<ProviderContainer> montar(WidgetTester tester) async {
    final (:dio, :adaptador) = dioSimulado();
    adaptador.onPost(
      '/usuarios/verificaciones/correo',
      (s) => s.reply(202, {
        'verificacionId': 'dddddddd-0000-4000-8000-000000000003',
        'destinoEnmascarado': 'ro***@example.com',
        'expiraEn': '2026-10-07T20:10:00Z',
      }),
      data: Matchers.any,
    );
    final contenedor = ProviderContainer(
      retry: (r, e) => null,
      overrides: [
        dioProvider.overrideWithValue(dio),
        almacenSeguroProvider.overrideWithValue(AlmacenEnMemoria()),
      ],
    );
    addTearDown(contenedor.dispose);
    // Los datos personales ya cargados: la política rechaza claves derivadas de ellos
    // y sin esto no habría contra qué comprobarlo.
    contenedor
        .read(altaProvider.notifier)
        .actualizarDatos(
          const DatosPersonales(
            nombres: 'Rosa',
            apellidos: 'Quispe',
            telefono: '+59178123456',
            numeroDocumento: '1234567',
            correo: 'rosa@example.com',
          ),
        );
    // El estado inicial ya corresponde a la fase de cuenta.
    await tester.pumpWidget(
      UncontrolledProviderScope(
        container: contenedor,
        child: MaterialApp(
          // Con el tema real: el paso lee `Tokens.of(context)`, y sin tema el `of`
          // revienta antes de dibujar nada.
          theme: temaDesde(Tokens.claro, Brightness.light),
          home: const Scaffold(
            body: SingleChildScrollView(child: PasoCuenta()),
          ),
        ),
      ),
    );
    await asentar(tester);
    return contenedor;
  }

  Future<void> escribir(WidgetTester tester, String clave) async {
    final campos = find.byType(TextField);
    await tester.enterText(campos.at(2), clave);
    // H6 (2026-12-04): la clave se repite en el campo de abajo.
    await tester.enterText(campos.at(3), clave);
    await tester.pump();
    await tester.ensureVisible(find.text('Continuar'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Continuar'));
    await asentar(tester);
  }

  testWidgets('una clave de ocho o más avanza de paso', (tester) async {
    final c = await montar(tester);
    // UX-M-23: la regla se dice una vez, en la ayuda; el campo no la repite como ejemplo.
    expect(find.text('Ocho caracteres o más.'), findsOneWidget);
    expect(find.text('Mínimo 8 caracteres'), findsNothing);
    expect(find.text('CÓMO ENTRÁS'), findsOneWidget);
    expect(find.byType(TarjetaDeConfianza), findsOneWidget);

    await escribir(tester, 'una-clave-larga-2026');

    expect(c.read(altaProvider).contrasena, 'una-clave-larga-2026');
    expect(c.read(altaProvider).paso, PasoAlta.correo);
  });

  testWidgets('una clave corta no avanza y dice por qué', (tester) async {
    final c = await montar(tester);

    await escribir(tester, 'corta');

    expect(c.read(altaProvider).paso, PasoAlta.cuenta);
    expect(find.textContaining('ocho'), findsWidgets);
  });

  // 2026-10-19: el alta aceptaba espacios y el login después no; ahora el campo lo
  // dice apenas se escribe el espacio y sugiere una contraseña válida.
  testWidgets(
    'con espacios avisa al instante, sugiere una válida y no avanza',
    (tester) async {
      final c = await montar(tester);
      final campos = find.byType(TextField);
      await tester.enterText(campos.at(2), 'mi clave 2026');
      await tester.pump();
      // Sin tocar «Continuar» ya se ve el aviso.
      final aviso = find.textContaining('no puede llevar espacios');
      expect(aviso, findsOneWidget);
      final texto = tester.widget<Text>(aviso).data!;
      final sugerencia = texto.split('por ejemplo: ').last;
      expect(errorContrasena(sugerencia), isNull, reason: sugerencia);

      await escribir(tester, 'mi clave 2026');
      expect(c.read(altaProvider).paso, PasoAlta.cuenta);

      // Con la sugerida, sí avanza.
      await escribir(tester, sugerencia);
      expect(c.read(altaProvider).paso, PasoAlta.correo);
    },
  );

  // 2026-12-04 (H6, pedido de Pablo): la contraseña se pide DOS veces y cada campo
  // tiene su ojo. Reemplaza la decisión del 2026-10-30 (una sola vez). Lo de «si no
  // coinciden no avanza» está en `repetir_contrasena_test.dart`.
  testWidgets('la contraseña se pide dos veces y cada una se puede ver', (
    tester,
  ) async {
    await montar(tester);
    expect(find.text('Repetí la contraseña'), findsOneWidget);
    expect(find.byTooltip('Mostrar contraseña'), findsOneWidget);
    expect(find.byTooltip('Mostrar la contraseña repetida'), findsOneWidget);

    for (final i in [2, 3]) {
      final campo = find.byType(TextField).at(i);
      await tester.enterText(campo, 'una-clave-larga-2026');
      expect(tester.widget<TextField>(campo).obscureText, isTrue);
    }
    final ojo = find.byTooltip('Mostrar la contraseña repetida');
    await tester.ensureVisible(ojo);
    await tester.pumpAndSettle();
    await tester.tap(ojo);
    await tester.pump();
    expect(
      tester.widget<TextField>(find.byType(TextField).at(3)).obscureText,
      isFalse,
    );
    expect(
      tester.widget<TextField>(find.byType(TextField).at(2)).obscureText,
      isTrue,
    );
  });

  testWidgets('el rechazo del servidor aparece y enfoca el campo de clave', (
    tester,
  ) async {
    final contenedor = ProviderContainer(
      overrides: [altaProvider.overrideWith(_AltaConErrorDeClave.new)],
    );
    addTearDown(contenedor.dispose);
    await tester.pumpWidget(
      UncontrolledProviderScope(
        container: contenedor,
        child: MaterialApp(
          theme: temaDesde(Tokens.claro, Brightness.light),
          home: const Scaffold(
            body: SingleChildScrollView(child: PasoCuenta()),
          ),
        ),
      ),
    );
    await asentar(tester);

    expect(find.textContaining('Esa contraseña no sirve'), findsOneWidget);
    expect(find.text('Referencia: traza-prueba'), findsOneWidget);
    expect(
      tester
          .widgetList<TextField>(find.byType(TextField))
          .elementAt(2)
          .focusNode
          ?.hasFocus,
      isTrue,
    );
  });

  testWidgets(
    'una clave que lleva el celular adentro se rechaza acá, no en el servidor',
    (tester) async {
      final c = await montar(tester);

      // La misma regla que aplica `PoliticaDeClave`. Gastar un viaje al servidor para
      // enterarse al final del alta sería el peor momento para descubrirlo.
      await escribir(tester, 'mi78123456segura');

      expect(c.read(altaProvider).paso, PasoAlta.cuenta);
      expect(find.textContaining('celular'), findsWidgets);
    },
  );
}

class _AltaConErrorDeClave extends AltaNotifier {
  @override
  EstadoAlta build() => const EstadoAlta(
    paso: PasoAlta.cuenta,
    contrasena: 'placeholder-demo',
    error: 'Esa contraseña no sirve: elegí otra.',
    campoError: CampoDeErrorApi.contrasena,
    trazaId: 'traza-prueba',
  );
}
