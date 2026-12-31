import '../proveedores/sesion.dart';

enum AccesoDeRuta { soloSinSesion, publica, privada }

/// Recuperar la clave sin haber ingresado (CU-09 §4).
const rutaDeClaveOlvidada = '/ingreso/clave-olvidada';

/// La misma salida para quien perdió el teléfono o el correo (CU-09 §4b).
const rutaDeRecuperarConAyuda = '/ingreso/recuperar-con-ayuda';

/// Con sesión: frenar una recuperación de MI cuenta que no pedí.
const rutaDeFrenarRecuperacion = '/identidad/recuperacion';

const _soloSinSesion = <String>{
  '/portada',
  '/tour',
  '/ingreso',
  '/registro',
  rutaDeClaveOlvidada,
  rutaDeRecuperarConAyuda,
};
const rutaDeVerificacionDeSesion = '/sesion/verificacion';

/// Se interpone cuando una cuenta sin identidad verificada intenta mover dinero o
/// participar en un pasanaku. Desde ahí se verifica (o se ve en qué va la revisión).
const rutaDeIdentidadRequerida = '/identidad/requerida';

/// La verificación de identidad desde adentro de la app (carnet, fotos, actividad).
const rutaDeVerificarIdentidad = '/identidad/verificar';

/// Pagar a un negocio (CU-12): el escáner y la confirmación. El contenido del QR no va en
/// ninguna de las dos: viaja en memoria (`qrPorPagarProvider`).
const rutaDePagarConQr = '/billetera/pagar';
const rutaDeConfirmarPago = '/billetera/pagar/confirmar';

/// Lo que mueve dinero o compromete a la persona en un grupo. Ver la billetera, un
/// grupo o una invitación sigue libre: la identidad se pide al operar, no al mirar.
final _exigenIdentidad = <RegExp>[
  RegExp(r'^/billetera/(recargar|retirar|transferir|pagar|pagar/confirmar)$'),
  RegExp(r'^/pasanaku/grupos/nuevo$'),
  RegExp(r'^/pasanaku/grupos/[^/]+/pedir-cupo$'),
  RegExp(r'^/pasanaku/obligaciones/[^/]+/(aportar|pagar-por-qr)$'),
  // UX-A11Y-001: el servidor ya los rechaza sin identidad; sin esto el 403 llegaba al enviar.
  RegExp(r'^/pasanaku/grupos/[^/]+/retiro$'),
  RegExp(r'^/pasanaku/grupos/[^/]+/cupos/[^/]+/traspaso$'),
  // R3-17: registra la cuenta donde se deposita el pozo; el servidor lo valida igual.
  RegExp(r'^/pasanaku/grupos/[^/]+/cobrar$'),
  // CORR-A H2: la misma cuenta, desde el perfil.
  RegExp(r'^/pasanaku/mi-cuenta-de-cobro$'),
];

bool exigeIdentidadVerificada(String ruta) {
  final camino = Uri.parse(ruta).path;
  return _exigenIdentidad.any((r) => r.hasMatch(camino));
}

/// Lo único que ve una cuenta suspendida (CU-134). Lo demás el servidor lo rechaza: en vez de un error
/// suelto, lleva acá.
const rutaDeCuentaSuspendida = '/cuenta/suspendida';

/// Lista cerrada: una ruta nueva queda afuera hasta que alguien la sume.
final _conCuentaSuspendida = <RegExp>[
  RegExp(r'^/cuenta/suspendida(/|$)'),
  RegExp(r'^/pasanaku/expedientes(/|$)'),
  RegExp(r'^/pasanaku/obligaciones/[^/]+/aportar$'),
  // Solo se llega si el servidor lo abre: el botón lo pregunta antes (CU-160).
  RegExp(r'^/soporte/tickets(/|$)'),
];

const _publicas = <String>{
  '/identidad/mfa',
  '/identidad/verificacion-basica',
  '/identidad/contrato',
  '/identidad/bienvenida',
  '/registro/camara',
  '/registro/pautas',
  '/registro/prueba-de-vida',
  '/registro/subida',
  '/registro/estado',
};

/// Unknown routes default private: adding a route can never silently expose it.
AccesoDeRuta accesoDe(String ruta) {
  final camino = Uri.parse(ruta).path;
  if (_soloSinSesion.contains(camino)) return AccesoDeRuta.soloSinSesion;
  if (camino.startsWith('/pasanaku/unirse/')) return AccesoDeRuta.publica;
  // CU-188: quien abre un enlace corto no tiene por qué tener cuenta.
  if (camino.startsWith('/enlace/')) return AccesoDeRuta.publica;
  if (_publicas.contains(camino)) return AccesoDeRuta.publica;
  return AccesoDeRuta.privada;
}

String? decidirRuta({
  required EstadoDeSesion estado,
  required Uri destino,
  bool requiereVerificacion = false,
  bool limitada = false,
}) {
  final acceso = accesoDe(destino.toString());
  switch (estado) {
    // UX-M-26: mientras la sesión se restaura, el destino pedido viaja en `volver`. Sin
    // eso, abrir un enlace a una pantalla de adentro terminaba en el inicio.
    case EstadoDeSesion.desconocida:
    case EstadoDeSesion.anonima:
      if (acceso != AccesoDeRuta.privada) return null;
      return Uri(
        path: '/ingreso',
        queryParameters: {'volver': destino.toString()},
      ).toString();
    case EstadoDeSesion.activa:
      final permitida = _conCuentaSuspendida.any(
        (r) => r.hasMatch(destino.path),
      );
      if (limitada) return permitida ? null : rutaDeCuentaSuspendida;
      // Ya no está suspendida: esa pantalla no tiene nada que decirle.
      if (destino.path.startsWith(rutaDeCuentaSuspendida)) {
        return '/billetera/inicio';
      }
      // Sin la identidad verificada se entra igual a la app: el aviso del shell lo
      // dice. Encerrar a la persona en una pantalla con «Salir» como única salida
      // era lo que la hacía desinstalar la app. La verificación se pide recién al
      // operar con dinero o entrar a un grupo (2026-10-17).
      // Con sesión, una pantalla de ingreso lleva al destino que se había pedido
      // (validado: solo una ruta privada interna) o al inicio.
      if (acceso == AccesoDeRuta.soloSinSesion) {
        return destinoTrasIngresar(destino.queryParameters['volver']);
      }
      if (requiereVerificacion &&
          exigeIdentidadVerificada(destino.toString())) {
        return Uri(
          path: rutaDeIdentidadRequerida,
          queryParameters: {'volver': destino.toString()},
        ).toString();
      }
      return null;
  }
}

/// A caller-controlled return path may only target an internal private screen.
String destinoTrasIngresar(String? volver) {
  if (volver == null || !volver.startsWith('/') || volver.startsWith('//')) {
    return '/billetera/inicio';
  }
  final uri = Uri.tryParse(volver);
  if (uri == null || uri.hasScheme || uri.hasAuthority) {
    return '/billetera/inicio';
  }
  return accesoDe(volver) == AccesoDeRuta.privada
      ? volver
      : '/billetera/inicio';
}
