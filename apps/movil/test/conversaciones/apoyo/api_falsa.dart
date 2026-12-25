import 'dart:collection';
import 'dart:typed_data';

import 'package:aportaya_movil/pantallas/conversaciones/dominio/api_de_conversaciones.dart';
import 'package:aportaya_movil/pantallas/conversaciones/dominio/lectura_json.dart';

import 'ejemplos.dart';

/// Doble declarado del puerto REST (regla 65). Por omisión responde con los
/// ejemplos del simulado (`conversaciones.yaml` 0.1.0); cada prueba encola
/// fallos o respuestas propias. Registra cada llamada para poder afirmar sobre
/// ella (por ejemplo, que el reintento usó el mismo `idCliente`).
class ApiFalsa implements ApiDeConversaciones {
  final llamadas = <String>[];
  final enviados = <EntradaMensaje>[];

  /// Resultados de `enviarMensaje` en orden: un `FalloDelChat` se lanza; `null`
  /// responde el mensaje del ejemplo con el `idCliente` recibido.
  final respuestasDeEnvio = Queue<FalloDelChat?>();

  /// Si no es `null`, toda operación lanza este fallo.
  FalloDelChat? falloGeneral;

  PaginaDeConversaciones? lista;
  Conversacion? conversacion;
  ({List<EventoDeConversacion> eventos, int ultimaVersion})? feed;

  /// Fallos de `subirAdjunto` en orden (se consumen); vacío → responde el ejemplo.
  final fallosDeSubida = Queue<FalloDelChat>();
  final subidas = <({String nombre, int bytes, int? duracionMs})>[];

  /// Si no es `null`, `listarEventos` lanza este fallo (una sola vez).
  FalloDelChat? falloDeEventos;
  PaginaDeMensajes? mensajes;

  /// Si no es `null`, toda operación espera esto antes de responder (cargando).
  Future<void>? antesDeResponder;

  /// Fallos de una llamada concreta (por su nombre en [llamadas]); se consumen.
  final fallosPorLlamada = <String, FalloDelChat>{};

  Future<T> _r<T>(String nombre, T Function() valor) async {
    llamadas.add(nombre);
    await antesDeResponder;
    final unaVez = fallosPorLlamada.remove(nombre);
    if (unaVez != null) throw unaVez;
    final f = falloGeneral;
    if (f != null) throw f;
    return valor();
  }

  Conversacion get _conversacion =>
      conversacion ?? conversacionDesde(cuerpo('verConversacion'));

  Mensaje _mensajeCon(EntradaMensaje e) {
    final j = Map<String, Object?>.of(cuerpo('enviarMensaje'))
      ..['idCliente'] = e.idCliente
      ..['mensajeId'] = 'srv-${e.idCliente}'
      ..['secuencia'] = 1000 + enviados.length
      ..['tipo'] = e.tipo.codigo
      ..['texto'] = e.texto;
    return mensajeDesde(j);
  }

  /// Si no es `null`, `enviarMensaje` espera esto antes de responder.
  Future<void>? antesDeEnviar;

  @override
  Future<Mensaje> enviarMensaje(String c, EntradaMensaje e) async {
    llamadas.add('enviarMensaje');
    enviados.add(e);
    await antesDeEnviar;
    final f = respuestasDeEnvio.isEmpty
        ? null
        : respuestasDeEnvio.removeFirst();
    if (f != null) throw f;
    return _mensajeCon(e);
  }

  @override
  Future<Conversacion> iniciarConversacion(String s, {String? publicacionId}) {
    publicacionesDeInicio.add(publicacionId);
    return _r('iniciarConversacion', () => _conversacion);
  }

  /// La publicación con la que se inició cada conversación.
  final publicacionesDeInicio = <String?>[];

  /// Páginas de la lista por `cursor` (`null` = la primera). Si está vacío se
  /// usa [lista] o el ejemplo del simulado.
  final paginasDeLista = <String?, PaginaDeConversaciones>{};

  /// Páginas del hilo por `antesDeSecuencia` (`null` = la más nueva).
  final paginasDeMensajes = <int?, PaginaDeMensajes>{};

  @override
  Future<PaginaDeConversaciones> listarMisConversaciones({String? cursor}) =>
      _r(
        cursor == null
            ? 'listarMisConversaciones'
            : 'listarMisConversaciones:$cursor',
        () =>
            paginasDeLista[cursor] ??
            lista ??
            PaginaDeConversaciones([
              for (final c
                  in (cuerpo('listarMisConversaciones')['elementos']!
                          as List<Object?>)
                      .cast<Json>())
                conversacionDesde(c),
            ]),
      );

  @override
  Future<Conversacion> verConversacion(String c) =>
      _r('verConversacion', () => _conversacion);

  @override
  Future<PaginaDeMensajes> listarMensajes(
    String c, {
    int? antesDeSecuencia,
    int? despuesDeSecuencia,
  }) => _r(
    antesDeSecuencia == null
        ? 'listarMensajes'
        : 'listarMensajes:antes=$antesDeSecuencia',
    () =>
        paginasDeMensajes[antesDeSecuencia] ??
        mensajes ??
        paginaDeMensajesDesde(cuerpo('listarMensajes')),
  );

  @override
  Future<Adjunto> subirAdjunto(
    String c, {
    required List<int> bytes,
    required String nombre,
    int? duracionMs,
  }) => _r('subirAdjunto', () {
    subidas.add((nombre: nombre, bytes: bytes.length, duracionMs: duracionMs));
    if (fallosDeSubida.isNotEmpty) throw fallosDeSubida.removeFirst();
    return adjuntoDesde(cuerpo('subirAdjunto'));
  });

  @override
  Future<Uri> verAdjunto(String c, String a) =>
      _r('verAdjunto', () => Uri.parse('https://adjuntos.invalid/temporal'));

  @override
  Future<Uint8List> verContenidoDeAdjunto(String c, String a) =>
      _r('verContenidoDeAdjunto', () => Uint8List.fromList([0, 1, 2]));

  @override
  Future<Mensaje> reaccionar(String c, String m, Reaccion r) =>
      _r('reaccionar', () => mensajeDesde(cuerpo('reaccionarAMensaje')));

  @override
  Future<void> quitarReaccion(String c, String m) =>
      _r('quitarReaccion', () {});

  @override
  Future<void> borrarMensaje(String c, String m, AlcanceDeBorrado a) =>
      _r('borrarMensaje:${a.codigo}', () {});

  @override
  Future<void> denunciarMensaje(
    String c,
    String m,
    MotivoDenuncia motivo, {
    String? detalle,
  }) => _r('denunciarMensaje:${motivo.codigo}', () {});

  @override
  Future<void> marcarLectura(String c, int hasta) =>
      _r('marcarLectura:$hasta', () {});

  @override
  Future<({List<EventoDeConversacion> eventos, int ultimaVersion})>
  listarEventos(String c, int desde) => _r('listarEventos:$desde', () {
    final f = falloDeEventos;
    falloDeEventos = null;
    if (f != null) throw f;
    return feed ?? paginaDeEventosDesde(cuerpo('listarEventosDeConversacion'));
  });

  @override
  Future<Conversacion> bloquear(String c) =>
      _r('bloquear', () => conversacionDesde(cuerpo('bloquearConversacion')));

  @override
  Future<Conversacion> desbloquear(String c) => _r(
    'desbloquear',
    () => conversacionDesde(cuerpo('desbloquearConversacion')),
  );

  @override
  Future<PreferenciasDeConversacion> cambiarPreferencias(
    String c, {
    Silencio? silencio,
    bool? vistoDesactivado,
  }) => _r(
    'cambiarPreferencias',
    () => PreferenciasDeConversacion(
      silencio: silencio ?? Silencio.ninguno,
      vistoDesactivado: vistoDesactivado ?? false,
    ),
  );

  bool vistoGlobal = false;

  @override
  Future<bool> verVistoGlobalDesactivado() =>
      _r('verVistoGlobal', () => vistoGlobal);

  @override
  Future<bool> cambiarVistoGlobal({required bool desactivado}) =>
      _r('cambiarVistoGlobal', () => vistoGlobal = desactivado);

  @override
  Future<String> emitirBoleto() => _r('emitirBoleto', () => 'b' * 43);
}
