import 'package:aportaya_movil/navegacion/acceso_a_rutas.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  const privadas = <String>[
    '/pasanaku',
    '/identidad',
    '/notificaciones/bandeja',
    '/billetera/inicio',
    '/billetera/recargar',
    '/billetera/retirar',
    '/billetera/transferir',
    '/billetera/pagar',
    '/billetera/pagar/confirmar',
    '/billetera/extracto',
    '/pasanaku/grupos/nuevo',
    '/pasanaku/grupos/demo/pedir-cupo',
    '/pasanaku/grupos/demo/invitar',
    '/pasanaku/grupos/demo/retiro',
    '/pasanaku/sorteos/demo/verificar',
    '/pasanaku/sorteos/demo/turno',
    '/pasanaku/grupos/demo/transparencia',
    '/pasanaku/mi-estado',
    '/pasanaku/repartos',
    '/pasanaku/mi-puntaje',
    '/pasanaku/obligaciones/demo/aportar',
    '/pasanaku/reclamos',
    '/pasanaku/reclamos/nuevo',
    '/pasanaku/escanear',
    '/identidad/dispositivos',
    '/identidad/verificacion-profunda',
    '/identidad/perfil',
    '/identidad/contrasena',
    '/identidad/avisos',
    '/identidad/baja',
    '/identidad/recuperacion',
    '/soporte/ayuda',
    '/soporte/tickets',
    '/soporte/tickets/nuevo',
    '/soporte/tickets/nuevo/seguridad',
    '/soporte/tickets/demo',
    '/sesion/verificacion',
  ];
  const soloSinSesion = [
    '/portada',
    '/tour',
    '/ingreso',
    '/ingreso/clave-olvidada',
    '/ingreso/recuperar-con-ayuda',
    '/registro',
  ];
  const publicas = [
    '/identidad/mfa',
    '/identidad/verificacion-basica',
    '/identidad/contrato',
    '/identidad/bienvenida',
    '/registro/camara',
    '/registro/pautas',
    '/registro/prueba-de-vida',
    '/registro/subida',
    '/registro/estado',
    '/pasanaku/unirse/codigo',
  ];
  final rutas = [...privadas, ...soloSinSesion, ...publicas];

  test(
    'todas las rutas inventariadas tienen acceso predeterminado explícito',
    () {
<<<<<<< HEAD
      expect(rutas, hasLength(52));
=======
      expect(rutas, hasLength(51));
>>>>>>> 848a266b212ef0d0c09383442a73b350f20f6c20
      for (final ruta in privadas) {
        expect(accesoDe(ruta), AccesoDeRuta.privada, reason: ruta);
      }
      for (final ruta in soloSinSesion) {
        expect(accesoDe(ruta), AccesoDeRuta.soloSinSesion, reason: ruta);
      }
      for (final ruta in publicas) {
        expect(accesoDe(ruta), AccesoDeRuta.publica, reason: ruta);
      }
      expect(accesoDe('/ruta/nueva'), AccesoDeRuta.privada);
    },
  );

  test('cada ruta conserva el acceso previsto con sesión anónima y activa', () {
    for (final ruta in rutas) {
      final tipo = accesoDe(ruta);
      final anonima = decidirRuta(
        estado: EstadoDeSesion.anonima,
        destino: Uri.parse(ruta),
      );
      final activa = decidirRuta(
        estado: EstadoDeSesion.activa,
        destino: Uri.parse(ruta),
      );
      expect(
        anonima,
        tipo == AccesoDeRuta.privada ? startsWith('/ingreso?volver=') : isNull,
        reason: '$ruta con sesión anónima',
      );
      expect(
        activa,
        tipo == AccesoDeRuta.soloSinSesion ? '/billetera/inicio' : isNull,
        reason: '$ruta con sesión activa',
      );
    }
  });

  test('estado desconocido no deja pasar rutas privadas', () {
    // UX-M-26: va al ingreso, pero recordando adónde se quería ir.
    expect(
      decidirRuta(
        estado: EstadoDeSesion.desconocida,
        destino: Uri.parse('/billetera/inicio'),
      ),
      startsWith('/ingreso?volver='),
    );
    expect(
      decidirRuta(
        estado: EstadoDeSesion.desconocida,
        destino: Uri.parse('/identidad/mfa'),
      ),
      isNull,
    );
  });

  test('UX-M-26: un enlace directo sobrevive a restaurar la sesión', () {
    const pedido = '/pasanaku/mi-estado';
    final alIngreso = decidirRuta(
      estado: EstadoDeSesion.desconocida,
      destino: Uri.parse(pedido),
    );
    expect(alIngreso, isNotNull);
    expect(Uri.parse(alIngreso!).queryParameters['volver'], pedido);
    // La sesión se restauró: el ingreso lleva al pedido, no al inicio.
    expect(
      decidirRuta(estado: EstadoDeSesion.activa, destino: Uri.parse(alIngreso)),
      pedido,
    );
  });

  test('UX-M-26: `volver` no abre rutas externas ni públicas', () {
    const ajenos = ['//malo.example', 'https://malo.example', '/portada'];
    for (final volver in ajenos) {
      expect(
        decidirRuta(
          estado: EstadoDeSesion.activa,
          destino: Uri(path: '/ingreso', queryParameters: {'volver': volver}),
        ),
        '/billetera/inicio',
        reason: volver,
      );
    }
  });

  test(
    'sesión con la identidad en revisión entra a la app y puede abrir el estado de su verificación',
    () {
      expect(
        decidirRuta(
          estado: EstadoDeSesion.activa,
          destino: Uri.parse('/billetera/inicio'),
          requiereVerificacion: true,
        ),
        isNull,
        reason:
            'con la identidad en revisión se entra a la app; el aviso del shell lo dice',
      );
      expect(
        decidirRuta(
          estado: EstadoDeSesion.activa,
          destino: Uri.parse('/sesion/verificacion'),
          requiereVerificacion: true,
        ),
        isNull,
      );
      expect(
        decidirRuta(
          estado: EstadoDeSesion.activa,
          destino: Uri.parse('/billetera/inicio'),
          requiereVerificacion: false,
        ),
        isNull,
      );
      expect(
        decidirRuta(
          estado: EstadoDeSesion.anonima,
          destino: Uri.parse('/sesion/verificacion'),
          requiereVerificacion: true,
        ),
        startsWith('/ingreso?volver='),
      );
    },
  );

  group('sin la identidad verificada, mover dinero o entrar a un grupo pide la '
      'verificación', () {
    const operaciones = [
      '/billetera/recargar',
      '/billetera/retirar',
      '/billetera/transferir',
      '/billetera/pagar',
      '/billetera/pagar/confirmar',
      '/pasanaku/grupos/nuevo',
      '/pasanaku/grupos/c6900000-0000-4000-8000-000000000001/pedir-cupo',
      '/pasanaku/obligaciones/c6900000-0000-4000-8000-000000000009/aportar',
      // R3-17: cobrar registra la cuenta destino del pozo (con y sin el nombre del grupo).
      '/pasanaku/grupos/c6900000-0000-4000-8000-000000000001/cobrar',
      '/pasanaku/grupos/c6900000-0000-4000-8000-000000000001/cobrar?nombre=Pasanaku%20del%20barrio',
    ];

    test('correcto: cada operación lleva a «Verificá tu identidad» y recuerda '
        'adónde iba', () {
      for (final ruta in operaciones) {
        final r = decidirRuta(
          estado: EstadoDeSesion.activa,
          destino: Uri.parse(ruta),
          requiereVerificacion: true,
        );
        expect(
          r,
          startsWith('$rutaDeIdentidadRequerida?volver='),
          reason: ruta,
        );
        expect(Uri.parse(r!).queryParameters['volver'], ruta);
      }
    });

    test('límite: mirar no exige identidad (inicio, extracto, mis grupos, una '
        'invitación, el estado de la verificación)', () {
      for (final ruta in [
        '/billetera/inicio',
        '/billetera/extracto',
        '/pasanaku/mi-estado',
        '/pasanaku/unirse/ABC123',
        '/sesion/verificacion',
        rutaDeVerificarIdentidad,
        '/billetera/recargar-algo',
        // Ver el grupo sigue libre; solo su pantalla de cobro exige identidad.
        '/pasanaku/grupos/c6900000-0000-4000-8000-000000000001',
        '/pasanaku/grupos/c6900000-0000-4000-8000-000000000001/cobrar/otra',
      ]) {
        expect(
          decidirRuta(
            estado: EstadoDeSesion.activa,
            destino: Uri.parse(ruta),
            requiereVerificacion: true,
          ),
          isNull,
          reason: ruta,
        );
      }
    });

    test('inválido para la regla: con la identidad verificada las operaciones '
        'abren directo', () {
      for (final ruta in operaciones) {
        expect(
          decidirRuta(estado: EstadoDeSesion.activa, destino: Uri.parse(ruta)),
          isNull,
          reason: ruta,
        );
      }
    });
  });

  test(
    'volver rechaza redirecciones externas y conserva destinos privados',
    () {
      expect(destinoTrasIngresar('https://malo.com'), '/billetera/inicio');
      expect(destinoTrasIngresar('//malo'), '/billetera/inicio');
      expect(destinoTrasIngresar('/pasanaku/mi-estado'), '/pasanaku/mi-estado');
      expect(destinoTrasIngresar('/identidad/mfa'), '/billetera/inicio');
    },
  );
}
