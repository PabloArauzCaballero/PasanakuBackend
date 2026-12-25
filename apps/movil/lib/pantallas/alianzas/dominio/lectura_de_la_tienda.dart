import '../../conversaciones/dominio/coordenada.dart';
import 'sucursal.dart';

typedef Json = Map<String, dynamic>;

/// Lectura de lo que publicidad 3.0.0 suma al contrato (E3). El cliente generado de `dev` es
/// 2.0.0 y descarta estos campos: se leen a mano hasta que se regenere. Una sola regla: **lo que
/// falta o no cumple la forma se descarta**, no se completa.
String? textoOpcional(Object? v) {
  if (v is! String) return null;
  final limpio = v.trim();
  return limpio.isEmpty ? null : limpio;
}

/// Una imagen es una ruta del gateway (`/api/v1/publicidad/imagenes/…`) o una dirección `https`.
/// Cualquier otra cosa (`http`, `//otro-sitio`, `file:`) no se pide.
String? direccionDeImagen(Object? v) {
  final texto = textoOpcional(v);
  final u = texto == null ? null : Uri.tryParse(texto);
  if (u == null) return null;
  final propia = !u.hasScheme && !u.hasAuthority && u.path.startsWith('/');
  return propia || (u.scheme == 'https' && u.host.isNotEmpty) ? texto : null;
}

/// Las fotos de una publicación, la portada primera y sin repetir. En los listados viene solo
/// `imagenUrl`; en la ficha, `fotos`.
List<String> fotosDesde(Json j) => {
  if (j['fotos'] case final List<Object?> fotos)
    for (final f in fotos)
      if (f is Map) ?direccionDeImagen(f['url']),
  ?direccionDeImagen(j['imagenUrl']),
}.toList();

/// La sucursal más cercana al punto pedido (`CercaniaDeLaOferta`).
typedef Cercania = ({String sucursalId, String ciudad, int km});

Cercania? cercaniaDesde(Object? v) {
  if (v is! Map) return null;
  final id = textoOpcional(v['sucursalId']);
  final ciudad = textoOpcional(v['ciudad']);
  final km = v['distanciaKm'];
  if (id == null || ciudad == null || km is! int || km < 1) return null;
  return (sucursalId: id, ciudad: ciudad, km: km);
}

final _abre = RegExp(r'^([01]\d|2[0-3]):[0-5]\d$');
final _cierra = RegExp(r'^(([01]\d|2[0-3]):[0-5]\d|24:00)$');

TramoDeHorario? _tramo(Object? v) {
  if (v is! Map) return null;
  final (dia, abre, cierra) = (v['dia'], v['abre'], v['cierra']);
  if (dia is! int || dia < 1 || dia > 7) return null;
  if (abre is! String || cierra is! String) return null;
  if (!_abre.hasMatch(abre) || !_cierra.hasMatch(cierra)) return null;
  return (dia: dia, abre: abre, cierra: cierra);
}

/// El contrato manda 6 decimales (~10 cm); [Coordenada] guarda 5 (~1 m). Se recorta el texto:
/// un metro no cambia dónde queda un negocio y así no pasa por `double`.
String _cincoDecimales(String grados) {
  final punto = grados.indexOf('.');
  return punto < 0 || grados.length <= punto + 6
      ? grados
      : grados.substring(0, punto + 6);
}

SucursalDeRetiro? sucursalDesde(Object? v) {
  if (v is! Map) return null;
  final id = textoOpcional(v['sucursalId']);
  final nombre = textoOpcional(v['nombre']);
  final direccion = textoOpcional(v['direccion']);
  final ciudad = textoOpcional(v['ciudad']);
  if (id == null || nombre == null || direccion == null || ciudad == null) {
    return null;
  }
  final (lat, lon, horario) = (v['latitud'], v['longitud'], v['horario']);
  return SucursalDeRetiro(
    id: id,
    nombre: nombre,
    direccion: direccion,
    ciudad: ciudad,
    referencia: textoOpcional(v['referencia']),
    punto: lat is String && lon is String
        ? Coordenada.desdeTexto(_cincoDecimales(lat), _cincoDecimales(lon))
        : null,
    horario: [
      if (horario is List)
        for (final h in horario) ?_tramo(h),
    ],
  );
}

List<SucursalDeRetiro> sucursalesDesde(Object? v) => [
  if (v is List)
    for (final s in v) ?sucursalDesde(s),
];
