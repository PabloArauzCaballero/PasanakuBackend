import 'dart:convert';

import 'package:aportaya_diseno/atomos/campo_o_t_p.dart';
import 'package:aportaya_movil/dominio/errores.dart' show tieneMensajePropio;
import 'package:aportaya_movil/pantallas/pasanaku/cobro/pantalla_mi_cuenta_de_cobro.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';
import '../comun_retiro.dart';

/// Condiciones 65 y 208 (y 284 para la cuenta): registrar o cambiar la cuenta donde se cobra pide el
/// código. El servidor es un DOBLE declarado (regla 65) con las reglas de `entregas` 6.x: sin
/// evidencia no cambia nada, la misma cuenta es una sola y la que ya está no pide código. El
/// adaptador es el REAL. Datos SINTÉTICOS.
const _persona = 'b8000000-0000-4000-8000-0000000000a1';
const _destino = 'd0000000-0000-8000-8000-0000000000d1';
const _vieja = 'c0000000-0000-4000-8000-000000000001';
const _nueva = 'c0000000-0000-4000-8000-000000000002';

typedef _Pedido = ({String ruta, Map<String, dynamic> cuerpo});

class _Entregas {
  _Entregas({this.cuentas = const {}, this.principal});

  /// Número → (id, estado).
  Map<String, ({String id, String estado})> cuentas;

  /// El banco con que quedó cada cuenta: el que devuelve el servidor (6.3.0).
  static const banco = 'Banco registrado';
  String? principal;
  final pedidos = <_Pedido>[];
  String? rechazoAlPreparar;
  String? rechazoAlRegistrar;

  /// Registra pero la respuesta no llega.
  bool perderLaRespuesta = false;

  List<_Pedido> a(String ruta) => pedidos.where((p) => p.ruta == ruta).toList();

  void responder(RequestOptions o, RequestInterceptorHandler h) {
    if (!o.path.startsWith('/cuentas-bancarias')) return h.next(o);
    final crudo = o.data is String ? jsonDecode(o.data as String) : o.data;
    final cuerpo = Map<String, dynamic>.from((crudo ?? const {}) as Map);
    pedidos.add((ruta: o.path, cuerpo: cuerpo));
    void ok(Object datos, [int estado = 200]) =>
        h.resolve(Response(requestOptions: o, statusCode: estado, data: datos));
    void no(String codigo) => h.reject(
      DioException.badResponse(
        statusCode: 422,
        requestOptions: o,
        response: Response(
          requestOptions: o,
          statusCode: 422,
          data: {
            'codigo': codigo,
            'mensaje': 'texto crudo del servidor',
            'trazaId': 'traza-18',
          },
        ),
      ),
      true,
    );
    final numero = '${cuerpo['numeroCuenta']}';
    final previa = cuentas[numero];
    // Una rechazada se vuelve a registrar, igual o corregida: pide código y va a revisión (6.4.0).
    final corrige = previa?.estado == 'RECHAZADA';
    switch (o.path) {
      case '/cuentas-bancarias/mia':
        final mia = cuentas.entries
            .where((c) => c.value.id == principal)
            .firstOrNull;
        return ok({'cuenta': mia == null ? null : _json(mia)});
      case '/cuentas-bancarias/confirmacion':
        if (rechazoAlPreparar case final c?) return no(c);
        return ok(
          _porConfirmar(
            '****${numero.substring(numero.length - 4)}',
            _destino,
            hay: previa == null || corrige,
            banco: previa == null || corrige
                ? '${cuerpo['entidadFinanciera']}'
                : banco,
          ),
        );
      case '/cuentas-bancarias':
        if (rechazoAlRegistrar case final c?) return no(c);
        if ((previa == null || corrige) && cuerpo['evidenciaMfa'] == null) {
          return no('AP-CU18-17');
        }
        final esNueva = previa == null;
        final cuenta = corrige
            ? (id: previa!.id, estado: 'EN_REVISION')
            : previa ?? (id: _nueva, estado: 'PENDIENTE');
        cuentas = {...cuentas, numero: cuenta};
        principal ??= cuenta.id;
        if (perderLaRespuesta) {
          return h.reject(
            DioException.connectionError(requestOptions: o, reason: 'corte'),
            true,
          );
        }
        return ok({
          'cuentaId': cuenta.id,
          'numeroEnmascarado': '****${numero.substring(numero.length - 4)}',
          'entidadFinanciera': esNueva || corrige
              ? cuerpo['entidadFinanciera']
              : banco,
          'estado': cuenta.estado,
          'esNueva': esNueva,
        }, esNueva ? 201 : 200);
    }
    final id = o.path.split('/')[2];
    if (o.path.endsWith('/principal/confirmacion')) {
      return ok(_porConfirmar('****1111', id, hay: principal != id));
    }
    if (o.path.endsWith('/principal')) {
      if (principal != id && cuerpo['evidenciaMfa'] == null) {
        return no('AP-CU18-17');
      }
      principal = id;
      return ok({'designada': true});
    }
    if (o.path.endsWith('/disponibilidad')) {
      return ok({
        'disponible': true,
        'restanteSegundos': 0,
        'motivo': 'Disponible',
      });
    }
    return no('AP-CU18-04');
  }

  static Map<String, dynamic> _json(
    MapEntry<String, ({String id, String estado})> c,
  ) => {
    'cuentaId': c.value.id,
    'numeroEnmascarado': '****${c.key.substring(c.key.length - 4)}',
    'entidadFinanciera': 'Banco de prueba',
    'estado': c.value.estado,
    'moneda': 'BOB',
  };

  static Map<String, dynamic> _porConfirmar(
    String enmascarado,
    String destino, {
    required bool hay,
    String banco = banco,
  }) => {
    'numeroEnmascarado': enmascarado,
    'entidadFinanciera': banco,
    'hayQueConfirmar': hay,
    'proposito': 'CUENTA_DESTINO',
    'ligadura': {
      'cuentaBilleteraId': _persona,
      'instrumentoDestinoId': destino,
      'monto': '0.00',
      'moneda': 'BOB',
      'claveIdempotencia': 'registrar',
    },
  };
}

/// «Guardar» sigue cargando debajo de la hoja del código: no hay un «quieto» que esperar.
Future<void> avanzar(WidgetTester t) async {
  for (var i = 0; i < 12; i++) {
    await t.pump(const Duration(milliseconds: 100));
  }
}

void main() {
  final desafios = <Map<String, dynamic>>[];
  setUp(desafios.clear);

  Future<void> abrir(
    WidgetTester t,
    _Entregas servidor, {
    List<String> rechazosDelCodigo = const [],
  }) async {
    t.view.physicalSize = const Size(412, 1800);
    t.view.devicePixelRatio = 1;
    addTearDown(t.view.reset);
    final (:dio, :adaptador) = dioSimulado();
    conSegundoFactor(adaptador, rechazos: rechazosDelCodigo);
    dio.interceptors.insert(
      0,
      InterceptorsWrapper(
        onRequest: (o, h) {
          if (o.path == '/sesiones/desafios') {
            desafios.add(Map<String, dynamic>.from(o.data as Map));
          }
          servidor.responder(o, h);
        },
      ),
    );
    await t.pumpWidget(
      KeyedSubtree(
        key: UniqueKey(),
        child: conApp(
          const PantallaMiCuentaDeCobro(),
          dio: dio,
          pagosDePrueba: false,
          movimientoReducido: true,
          extra: [relojDeSesionProvider.overrideWithValue(DateTime.now)],
        ),
      ),
    );
    await avanzar(t);
  }

  Future<void> tocarGuardar(WidgetTester t) async {
    await t.ensureVisible(find.text('Guardar cuenta'));
    await t.tap(find.text('Guardar cuenta'));
    await avanzar(t);
  }

  Future<void> escribir(WidgetTester t, String numero) async {
    final campos = find.byType(EditableText);
    await t.enterText(campos.at(0), 'Banco de prueba');
    await t.enterText(campos.at(1), numero);
    await t.enterText(campos.at(2), 'Persona Sintética');
    await t.enterText(campos.at(3), '0000000');
    await tocarGuardar(t);
  }

  Future<void> confirmarElCodigo(WidgetTester t) async {
    await t.enterText(
      find
          .descendant(
            of: find.byType(CampoOTP),
            matching: find.byType(TextField),
          )
          .first,
      '123456',
    );
    await avanzar(t);
  }

  testWidgets(
    'registrar pide el código, muestra la cuenta y manda la evidencia',
    (t) async {
      final servidor = _Entregas();
      await abrir(t, servidor);
      await escribir(t, '1000 0004 821');

      // Todavía no se registró nada, y no se muestra un importe: no se mueve plata.
      expect(find.text('Confirmá dónde vas a cobrar'), findsOneWidget);
      expect(find.text('Banco de prueba · •••• 4821'), findsOneWidget);
      expect(find.textContaining('0,00'), findsNothing);
      expect(servidor.a('/cuentas-bancarias'), isEmpty);
      expect(desafios.single, {
        'proposito': 'CUENTA_DESTINO',
        'ligadura': {
          'cuentaBilleteraId': _persona,
          'instrumentoDestinoId': _destino,
          'monto': '0.00',
          'moneda': 'BOB',
          'claveIdempotencia': 'registrar',
        },
      });

      await confirmarElCodigo(t);
      final registro = servidor.a('/cuentas-bancarias').single.cuerpo;
      expect(registro['evidenciaMfa'], evidenciaDePrueba);
      final preparado = servidor
          .a('/cuentas-bancarias/confirmacion')
          .single
          .cuerpo;
      expect(
        {...registro}..remove('evidenciaMfa'),
        {...preparado}..remove('evidenciaMfa'),
      );
      expect(find.text('Pendiente de verificación'), findsOneWidget);
      expect(find.text('Guardar cuenta'), findsNothing);
    },
  );

  testWidgets('sin confirmar no se registra y no se pierde lo escrito', (
    t,
  ) async {
    final servidor = _Entregas();
    await abrir(t, servidor);
    await escribir(t, '10000004821');
    await t.tap(find.text('Volver sin guardar'));
    await avanzar(t);
    expect(servidor.a('/cuentas-bancarias'), isEmpty);
    expect(find.text('10000004821'), findsOneWidget);
    expect(find.text('Guardar cuenta'), findsOneWidget);
  });

  testWidgets('un código equivocado no registra y deja pedir otro', (t) async {
    final servidor = _Entregas();
    await abrir(t, servidor, rechazosDelCodigo: ['AP-CU04-04']);
    await escribir(t, '10000004821');
    await confirmarElCodigo(t);
    expect(find.text('Ese código no es el correcto'), findsOneWidget);
    expect(find.text('Pedir otro código'), findsOneWidget);
    expect(servidor.a('/cuentas-bancarias'), isEmpty);
  });

  testWidgets('dos toques a la vez son un solo registro', (t) async {
    final servidor = _Entregas();
    await abrir(t, servidor);
    final campos = find.byType(EditableText);
    await t.enterText(campos.at(0), 'Banco de prueba');
    await t.enterText(campos.at(1), '10000004821');
    await t.enterText(campos.at(2), 'Persona Sintética');
    await t.enterText(campos.at(3), '0000000');
    await t.ensureVisible(find.text('Guardar cuenta'));
    await t.tap(find.text('Guardar cuenta'));
    await t.tap(find.text('Guardar cuenta'), warnIfMissed: false);
    await avanzar(t);
    expect(servidor.a('/cuentas-bancarias/confirmacion'), hasLength(1));
    await confirmarElCodigo(t);
    expect(servidor.a('/cuentas-bancarias'), hasLength(1));
  });

  testWidgets(
    'se pierde la respuesta y se cierra la app: guardarla de nuevo es la misma, sin otro código',
    (t) async {
      final servidor = _Entregas()..perderLaRespuesta = true;
      await abrir(t, servidor);
      await escribir(t, '10000004821');
      await confirmarElCodigo(t);
      expect(find.text('Guardar cuenta'), findsOneWidget);
      expect(servidor.cuentas, hasLength(1));
      expect(desafios, hasLength(1));

      servidor.perderLaRespuesta = false;
      await tocarGuardar(t);
      expect(find.byType(CampoOTP), findsNothing);
      expect(desafios, hasLength(1));
      expect(servidor.cuentas, hasLength(1));
      expect(find.text('Pendiente de verificación'), findsOneWidget);

      await abrir(t, servidor);
      expect(find.text('Pendiente de verificación'), findsOneWidget);
    },
  );

  testWidgets(
    'cambiar a una cuenta ya verificada la designa, con su propio código',
    (t) async {
      final servidor = _Entregas(
        cuentas: {
          '20000002222': (id: _vieja, estado: 'VERIFICADA'),
          '10000001111': (id: _nueva, estado: 'VERIFICADA'),
        },
        principal: _vieja,
      );
      await abrir(t, servidor);
      await t.ensureVisible(find.text('Cambiar de cuenta'));
      await t.tap(find.text('Cambiar de cuenta'));
      await avanzar(t);
      await escribir(t, '10000001111');
      expect(servidor.principal, _vieja);
      // El banco del servidor, no el que se acaba de escribir.
      expect(find.text('Banco registrado · •••• 1111'), findsOneWidget);
      expect(find.text('Banco de prueba · •••• 1111'), findsNothing);
      expect(
        (desafios.single['ligadura'] as Map)['instrumentoDestinoId'],
        _nueva,
      );
      await confirmarElCodigo(t);
      expect(servidor.principal, _nueva);
      expect(
        servidor
            .a('/cuentas-bancarias/$_nueva/principal')
            .single
            .cuerpo['evidenciaMfa'],
        evidenciaDePrueba,
      );
      expect(find.textContaining('1111'), findsOneWidget);
      expect(find.textContaining('Banco registrado'), findsOneWidget);
    },
  );

  testWidgets('la que ya era la principal: muestra el banco del servidor', (
    t,
  ) async {
    final servidor = _Entregas(
      cuentas: {'10000001111': (id: _nueva, estado: 'VERIFICADA')},
      principal: _nueva,
    );
    await abrir(t, servidor);
    await t.ensureVisible(find.text('Cambiar de cuenta'));
    await t.tap(find.text('Cambiar de cuenta'));
    await avanzar(t);
    await escribir(t, '10000001111');
    expect(desafios, isEmpty);
    expect(servidor.principal, _nueva);
    expect(find.textContaining('Banco registrado'), findsOneWidget);
    expect(find.textContaining('Banco de prueba'), findsNothing);
  });

  testWidgets('desistir del cambio deja la cuenta anterior', (t) async {
    final servidor = _Entregas(
      cuentas: {
        '20000002222': (id: _vieja, estado: 'VERIFICADA'),
        '10000001111': (id: _nueva, estado: 'VERIFICADA'),
      },
      principal: _vieja,
    );
    await abrir(t, servidor);
    await t.ensureVisible(find.text('Cambiar de cuenta'));
    await t.tap(find.text('Cambiar de cuenta'));
    await avanzar(t);
    await escribir(t, '10000001111');
    await t.tap(find.text('Volver sin guardar'));
    await avanzar(t);
    expect(servidor.principal, _vieja);
    await t.ensureVisible(find.text('Seguir con mi cuenta'));
    await t.tap(find.text('Seguir con mi cuenta'));
    await avanzar(t);
    expect(find.textContaining('2222'), findsOneWidget);
  });

  testWidgets(
    'la rechazada se corrige acá: dice cómo, pide el código y queda en revisión',
    (t) async {
      final servidor = _Entregas(
        cuentas: {'10000004821': (id: _vieja, estado: 'RECHAZADA')},
        principal: _vieja,
      );
      await abrir(t, servidor);
      expect(find.textContaining('corregilo y guardala'), findsOneWidget);
      await escribir(t, '10000004821');
      expect(find.textContaining('Banco de prueba'), findsWidgets);
      expect(servidor.a('/cuentas-bancarias'), isEmpty);
      await confirmarElCodigo(t);
      final registro = servidor.a('/cuentas-bancarias').single.cuerpo;
      expect(registro['entidadFinanciera'], 'Banco de prueba');
      expect(registro['evidenciaMfa'], isNotNull);
      expect(find.text('En revisión'), findsOneWidget);
      expect(find.byType(CampoOTP), findsNothing);
    },
  );

  group('cada rechazo dice su motivo, antes de pedir el código', () {
    for (final (codigo, motivo) in [
      ('AP-CU18-01', 'a tu nombre. Revisá el titular'),
      ('AP-CU18-03', 'Ese número no parece de una cuenta'),
      ('AP-CU18-05', 'La moneda no coincide'),
      ('AP-CU18-06', 'Ya registraste el máximo de cuentas'),
      (
        'AP-CU18-19',
        'Usá esos datos u otra cuenta. Si la rechazamos, la corregís',
      ),
    ]) {
      testWidgets(codigo, (t) async {
        final servidor = _Entregas()..rechazoAlPreparar = codigo;
        await abrir(t, servidor);
        await escribir(t, '10000004821');
        expect(find.textContaining(motivo), findsOneWidget);
        expect(find.textContaining('texto crudo'), findsNothing);
        expect(find.byType(CampoOTP), findsNothing);
        expect(desafios, isEmpty);
        expect(find.text('10000004821'), findsOneWidget);
      });
    }
  });

  for (final (codigo, motivo) in [
    ('AP-CU18-17', 'Falta confirmar la cuenta con tu código'),
    ('AP-CU18-18', 'Esa confirmación ya no sirve'),
  ]) {
    testWidgets('$codigo: no cambió nada y guardar pide otro código', (
      t,
    ) async {
      expect(tieneMensajePropio(codigo), isTrue);
      final servidor = _Entregas()..rechazoAlRegistrar = codigo;
      await abrir(t, servidor);
      await escribir(t, '10000004821');
      await confirmarElCodigo(t);
      expect(find.textContaining(motivo), findsOneWidget);

      servidor.rechazoAlRegistrar = null;
      await tocarGuardar(t);
      expect(desafios, hasLength(2));
      await confirmarElCodigo(t);
      expect(servidor.cuentas, hasLength(1));
      expect(find.text('Pendiente de verificación'), findsOneWidget);
    });
  }
}
