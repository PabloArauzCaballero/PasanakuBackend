import '../pantallas/pasanaku/dominio/enlace_para_compartir.dart';
import 'enlaces_profundos.dart';

/// Los enlaces cortos (CU-188): `/e/<codigo>` es el que se comparte y `/q/<codigo>` el
/// que va dentro del QR. El código no dice a dónde lleva: se le pregunta al servidor.
final _formaDelCodigo = RegExp(r'^[2-9A-HJ-NP-Za-km-z]{10}$');

/// La ruta interna que resuelve un enlace corto, o `null` si [uri] no lo es.
String? rutaDeEnlaceCorto(Uri uri) {
  final partes = uri.pathSegments;
  if (partes.length != 2 || (partes[0] != 'e' && partes[0] != 'q')) return null;
  if (!_formaDelCodigo.hasMatch(partes[1])) return null;
  return '/enlace/${partes[0]}/${partes[1]}';
}

/// La pantalla de la app que corresponde a [destino], o `null` si hay que abrirlo
/// afuera. Solo es propio el esquema `aportaya` o la app web de [hostDeLaWeb].
String? rutaPropiaDe(Uri destino, {required String? hostDeLaWeb}) {
  if (destino.scheme == 'aportaya') return rutaInternaDesde(destino);
  if (destino.scheme != 'https' || hostDeLaWeb == null) return null;
  if (destino.host != hostDeLaWeb) return null;
  final delGrupo = codigoDeEnlaceDelGrupo(destino);
  if (delGrupo != null) return '/g/$delGrupo';
  // La app web usa rutas con `#`: `…/#/pasanaku/unirse/<codigo>`.
  final fragmento = destino.fragment;
  if (!fragmento.startsWith('/') || fragmento.startsWith('//')) return null;
  final ruta = Uri.tryParse(fragmento);
  if (ruta == null || ruta.pathSegments.contains('..')) return null;
  final conocida = rutasBaseDeEnlaces.any(
    (base) => ruta.path == base || ruta.path.startsWith('$base/'),
  );
  return conocida ? fragmento : null;
}
