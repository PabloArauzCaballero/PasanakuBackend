import 'package:aportaya_movil/pantallas/conversaciones/dominio/lectura_json.dart';

import 'ejemplos.dart';

/// Datos **sintéticos** (regla 97.6) armados sobre la forma de los ejemplos del
/// simulado: misma estructura del contrato 0.1.0, identificadores controlados.
const conversacionSintetica = 'c1';

Mensaje mensajeSintetico(
  int secuencia, {
  bool esMio = false,
  String? id,
  String texto = 'hola',
  String tipo = 'TEXTO',
  Map<String, Object?> extra = const {},
}) => mensajeDesde(
  mensajeSinteticoJson(
    secuencia,
    esMio: esMio,
    id: id,
    texto: texto,
    tipo: tipo,
    extra: extra,
  ),
);

/// El JSON del contrato para un mensaje sintético (para marcos del socket).
Map<String, Object?> mensajeSinteticoJson(
  int secuencia, {
  bool esMio = false,
  String? id,
  String texto = 'hola',
  String tipo = 'TEXTO',
  Map<String, Object?> extra = const {},
}) {
  final base = Map<String, Object?>.of(
    (cuerpo('listarMensajes')['elementos']! as List<Object?>).first!
        as Map<String, Object?>,
  );
  base
    ..['mensajeId'] = id ?? 'm$secuencia'
    ..['conversacionId'] = conversacionSintetica
    ..['secuencia'] = secuencia
    ..['version'] = secuencia
    ..['esMio'] = esMio
    ..['lado'] = esMio ? 'CLIENTE' : 'SOCIO'
    ..['tipo'] = tipo
    ..['texto'] = texto
    ..['estado'] = 'VISIBLE'
    ..['entregado'] = false
    ..['visto'] = false
    ..['reacciones'] = <Object?>[]
    ..['enviadoEn'] = DateTime.utc(2026, 12, 5, 10, secuencia).toIso8601String()
    ..remove('adjunto')
    ..remove('ubicacion')
    ..addAll(extra);
  return base;
}

Conversacion conversacionCon({
  int ultimaVersion = 3,
  bool bloqueada = false,
  bool bloqueadaPorElSocio = false,
  String nombre = 'Ferretería Sintética',
  int noLeidos = 0,
  String id = conversacionSintetica,
  String? socioId,
}) {
  final j = Map<String, Object?>.of(cuerpo('verConversacion'))
    ..['conversacionId'] = id
    ..['nombreSocio'] = nombre
    ..['ultimaVersion'] = ultimaVersion
    ..['bloqueadaPorMi'] = bloqueada
    ..['bloqueadaPorElOtroLado'] = bloqueadaPorElSocio
    ..['noLeidos'] = noLeidos;
  if (socioId != null) j['socioId'] = socioId;
  return conversacionDesde(j);
}

EventoDeConversacion evento(
  int version,
  TipoEvento tipo, {
  Mensaje? mensaje,
  Map<String, Object?> datos = const {},
}) => EventoDeConversacion(
  conversacionId: conversacionSintetica,
  version: version,
  tipo: tipo,
  mensajeId: mensaje?.mensajeId,
  mensaje: mensaje,
  datos: datos,
  ocurridoEn: DateTime.utc(2026, 12, 5, 11, version),
);
