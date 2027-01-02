import 'enlaces_profundos.dart';
import 'retorno_de_invitacion.dart';

const int _largoMaximo = 300;
const String _prefijoDeInvitacion = '/pasanaku/unirse';

/// El único destino que nombra algo: la orden de recarga de la que habla el aviso. El
/// servidor de la app vuelve a comprobar que sea de quien la abre.
final _recarga = RegExp(
  r'^/billetera/recargas/[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}$',
);

/// Los destinos de los avisos push que no son también un enlace externo. Es la misma lista
/// que cierra el servidor (`AvisoEnPantallaBloqueada.DESTINOS`): uno nuevo va en los dos
/// lados. Solo pantallas para mirar; ninguna mueve dinero (pagar, retirar o transferir).
/// Coinciden **exactos**: nada que cuelgue de ellos se acepta.
const Set<String> destinosDeAvisos = {
  '/conversaciones',
  '/billetera/extracto',
  '/billetera/cobros-por-reclamar',
  '/pasanaku',
  '/pasanaku/expedientes',
  '/pasanaku/mi-cuenta-de-cobro',
  '/pasanaku/mi-puntaje',
  '/identidad/perfil',
  '/identidad/dispositivos',
  '/identidad/contrasena',
  '/identidad/recuperacion',
  '/soporte/ayuda',
  '/alianzas/tienda/mis-compras',
};

/// **De lo que trae un aviso push a una ruta interna, o a nada.**
///
/// El contenido de un push lo controla quien tenga el token del dispositivo, así que se
/// trata como no confiable: un aviso nunca puede abrir un sitio externo ni una pantalla
/// que la app no publicó. Se acepta solo:
/// - un enlace del esquema propio (`aportaya://billetera`), traducido por la misma tabla
///   que los enlaces externos (`rutaInternaDesde`), o
/// - una ruta interna absoluta, sin consulta ni fragmento, que caiga en uno de esos
///   mismos destinos o sea exactamente uno de [destinosDeAvisos].
/// Una invitación pasa además por el validador estricto del retorno del ingreso.
///
/// Un aviso solo **lleva** a una pantalla: nada se da por pagado ni por hecho porque
/// alguien tocó un push (regla 91.3).
String? rutaDelAviso(String? valor) {
  if (valor == null) return null;
  final texto = valor.trim();
  if (texto.isEmpty || texto.length > _largoMaximo) return null;

  final String? ruta;
  if (texto.startsWith('aportaya://')) {
    final uri = Uri.tryParse(texto);
    ruta = uri == null ? null : rutaInternaDesde(uri);
  } else if (texto.startsWith('/') && !texto.startsWith('//')) {
    final uri = Uri.tryParse(texto);
    ruta =
        (uri == null ||
            uri.hasScheme ||
            uri.hasAuthority ||
            uri.hasQuery ||
            uri.hasFragment)
        ? null
        : uri.path;
  } else {
    ruta = null;
  }
  if (ruta == null) return null;
  final destino = ruta;
  if (destino.split('/').contains('..')) return null;

  final permitida =
      destinosDeAvisos.contains(destino) ||
      _recarga.hasMatch(destino) ||
      rutasBaseDeEnlaces.any(
        (base) => destino == base || destino.startsWith('$base/'),
      );
  if (!permitida) return null;
  if (destino == _prefijoDeInvitacion ||
      destino.startsWith('$_prefijoDeInvitacion/')) {
    return retornoDeInvitacion(destino);
  }
  return destino;
}
