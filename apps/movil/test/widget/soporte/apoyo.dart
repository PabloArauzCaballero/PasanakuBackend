import 'dart:async';
import 'dart:typed_data';

import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/dominio/error_de_red.dart';
import 'package:aportaya_movil/dominio/puertos/camara.dart';
import 'package:aportaya_movil/pantallas/identidad/dominio/camara_identidad.dart';
import 'package:aportaya_movil/pantallas/pasanaku/pantalla_mis_reclamos.dart';
import 'package:aportaya_movil/pantallas/pasanaku/pantalla_reclamo.dart';
import 'package:aportaya_movil/pantallas/soporte/rutas.dart';
import 'package:aportaya_movil/pantallas/soporte/tickets/api_de_soporte.dart';
import 'package:aportaya_movil/pantallas/soporte/tickets/avisos_de_soporte.dart';
import 'package:aportaya_movil/pantallas/soporte/tickets/fallo_de_soporte.dart';
import 'package:aportaya_movil/pantallas/soporte/tickets/proveedores.dart';
import 'package:aportaya_movil/pantallas/soporte/tickets/reclamo_de_entrega.dart';
import 'package:aportaya_movil/pantallas/soporte/tickets/ticket.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';

import '../../comun.dart';

const idTicket = '00000000-0000-4000-8000-0000000000a1';
const idMovimiento = '00000000-0000-4000-8000-0000000000c1';

/// Lo que la app dice de verdad sin señal: el doble no inventa otro texto.
final sinRed = FalloDeSoporte(ErrorDeRed().mensaje, sinConexion: true);

Ticket ticketDePrueba({
  String id = idTicket,
  EstadoDeTicket estado = EstadoDeTicket.abierto,
  String asunto = 'Pagué mi aporte y no aparece',
  int noLeidos = 0,
  int ultima = 1,
  String? referencia,
  ReclamoDeEntrega? reclamo,
  int? puntaje,
  bool sePuedeCalificar = false,
}) => Ticket(
  id: id,
  codigo: 'SOP-ABCD2345',
  categoria: CategoriaDeTicket.pagos,
  asunto: asunto,
  estado: estado,
  ultimaSecuencia: ultima,
  noLeidos: noLeidos,
  ultimoMovimientoEn: '2026-12-21T13:00:00Z',
  referenciaTipo: referencia,
  reclamo: reclamo,
  puntaje: puntaje,
  sePuedeCalificar: sePuedeCalificar,
);

ReclamoDeEntrega reclamoDeEntrega({
  String estado = 'ESPERANDO_CLIENTE',
  String? resolucion,
}) => ReclamoDeEntrega(
  motivo:
      'Le entregué el pedido en la puerta de su casa y no me mostró el código.',
  monto: '150.00',
  moneda: 'BOB',
  estado: estado,
  // 03:59:59 UTC es el último segundo del día anterior en La Paz.
  venceRespuestaEn: '2026-12-29T03:59:59Z',
  resolucion: resolucion,
);

MensajeDeTicket mensajeDePrueba(
  int n, {
  bool mio = true,
  String? texto = 'Hola',
  String? adjunto,
}) => MensajeDeTicket(
  id: 'm$n',
  secuencia: n,
  esMio: mio,
  enviadoEn: '2026-12-21T13:0${n % 10}:00Z',
  texto: texto,
  adjuntoId: adjunto,
);

/// Doble CON ESTADO del puerto (regla 65), datos sintéticos. `fallas` se consume: la
/// primera llamada falla y el reintento anda.
class ApiFalsa implements ApiDeSoporte {
  Ticket ticket = ticketDePrueba();
  List<Ticket> tickets = [ticketDePrueba()];
  String? cursor;
  List<MensajeDeTicket> mensajes = [mensajeDePrueba(1)];
  int porPagina = 50;
  bool hayAnteriores = false;
  final fallas = <String, Object>{};
  final llamadas = <String>[];
  final idsDeCliente = <String>[];
  int subidas = 0;

  /// Por omisión no es una imagen: se ve el respaldo.
  Uint8List foto = Uint8List.fromList([0, 1, 2]);
  Json? abierto;
  Completer<void>? freno;
  List<Ticket> masTickets = [];

  /// Se llaman con la respuesta ya armada: lo que cambien llega «después».
  void Function()? alListarMensajes;
  void Function()? alListarTickets;

  Future<void> _paso(String que) async {
    llamadas.add(que);
    if (freno != null && que.startsWith('escribir')) await freno!.future;
    final f = fallas.remove(que.split(' ').first);
    if (f != null) throw f;
  }

  @override
  Future<AtencionDeSoporte> consultarAtencion() async {
    await _paso('atencion');
    return const AtencionDeSoporte(
      dias: ['LUNES', 'MARTES', 'MIERCOLES', 'JUEVES', 'VIERNES'],
      desde: '08:00',
      hasta: '18:00',
      abiertoAhora: true,
      primeraRespuestaMinutos: 480,
    );
  }

  @override
  Future<Ticket> abrirTicket({
    required String idCliente,
    required CategoriaDeTicket categoria,
    required String asunto,
    required String descripcion,
    ReferenciaDeTicket? referencia,
  }) async {
    idsDeCliente.add(idCliente);
    await _paso('abrir');
    abierto = {
      'categoria': categoria.codigo,
      'asunto': asunto,
      'descripcion': descripcion,
      'referencia': referencia?.id,
    };
    return ticket;
  }

  @override
  Future<PaginaDeTickets> listarMisTickets({String? cursor}) async {
    await _paso('listar');
    final pagina = (
      elementos: cursor == null ? tickets : masTickets,
      proximoCursor: cursor == null ? this.cursor : null,
    );
    alListarTickets?.call();
    return pagina;
  }

  @override
  Future<Ticket> verMiTicket(String id) async {
    await _paso('ver');
    return ticket;
  }

  @override
  Future<PaginaDelHilo> listarMensajes(
    String id, {
    int? antes,
    int? despues,
  }) async {
    await _paso('mensajes despues=$despues');
    final todos = mensajes
        .where(
          (m) =>
              m.secuencia > (despues ?? 0) && m.secuencia < (antes ?? 1 << 30),
        )
        .toList();
    final pagina = (
      elementos: todos.take(porPagina).toList(),
      hayAnteriores: antes == null && hayAnteriores,
      hayPosteriores: todos.length > porPagina,
    );
    alListarMensajes?.call();
    return pagina;
  }

  @override
  Future<MensajeDeTicket> escribir(
    String id, {
    required String idCliente,
    String? texto,
    String? adjuntoId,
  }) async {
    idsDeCliente.add(idCliente);
    await _paso('escribir');
    final m = mensajeDePrueba(
      mensajes.last.secuencia + 1,
      texto: texto,
      adjunto: adjuntoId,
    );
    mensajes = [...mensajes, m];
    return m;
  }

  @override
  Future<String> subirFoto(String id, List<int> bytes) async {
    await _paso('subir');
    return 'adj-${++subidas}';
  }

  @override
  Future<Uint8List> verFoto(String id, String adjuntoId) async {
    await _paso('verFoto');
    return foto;
  }

  @override
  Future<void> marcarLeido(String id, int hasta) => _paso('leido $hasta');

  @override
  Future<Ticket> cerrar(String id) async {
    await _paso('cerrar');
    return ticket = ticketDePrueba(estado: EstadoDeTicket.cerrado);
  }

  @override
  Future<Ticket> calificar(String id, int puntaje, {String? comentario}) async {
    await _paso('calificar $puntaje ${comentario ?? '-'}');
    return ticket = ticketDePrueba(
      estado: EstadoDeTicket.cerrado,
      puntaje: puntaje,
    );
  }

  @override
  Future<String> emitirBoleto() async => 'boleto';
}

class CamaraDePrueba implements Camara {
  CamaraDePrueba({this.falla});
  final Object? falla;
  String? ruta = '/tmp/sintetica/foto.jpg';
  @override
  Future<String?> capturar({required bool esDocumento}) async => ruta;
  @override
  Future<String?> elegirDeLasFotos() async {
    if (falla case final f?) throw f;
    return ruta;
  }
}

/// Las rutas reales de soporte y el reclamo, con el tema real. Sin socket: los avisos los
/// manda la prueba por [avisos].
Widget montarSoporte(
  String inicio, {
  required ApiFalsa api,
  Stream<Novedad> avisos = const Stream.empty(),
  Brightness brillo = Brightness.light,
  double escala = 1,
  List<int> bytes = const [1, 2, 3],
  Object? fallaDeCamara,
  Dio? dio,
}) => ProviderScope(
  retry: (_, _) => null,
  overrides: [
    almacenSeguroProvider.overrideWithValue(AlmacenEnMemoria()),
    apiDeSoporteProvider.overrideWithValue(api),
    avisosDeSoporteProvider.overrideWithValue(avisos),
    camaraProvider.overrideWithValue(CamaraDePrueba(falla: fallaDeCamara)),
    leerFotoProvider.overrideWithValue((_) async => bytes),
    if (dio != null) dioProvider.overrideWithValue(dio),
  ],
  child: MaterialApp.router(
    routerConfig: GoRouter(
      initialLocation: inicio,
      routes: [
        ...rutasSoporte,
        GoRoute(
          path: '/pasanaku/reclamos/nuevo',
          builder: (_, _) => const PantallaReclamo(),
        ),
        GoRoute(
          path: '/pasanaku/reclamos',
          builder: (_, _) => const PantallaMisReclamos(),
        ),
      ],
    ),
    theme: temaDesde(Tokens.claro, Brightness.light),
    darkTheme: temaDesde(Tokens.oscuro, Brightness.dark),
    themeMode: brillo == Brightness.dark ? ThemeMode.dark : ThemeMode.light,
    debugShowCheckedModeBanner: false,
    builder: (context, child) => MediaQuery(
      data: MediaQuery.of(context).copyWith(
        disableAnimations: true,
        textScaler: TextScaler.linear(escala),
      ),
      child: child!,
    ),
  ),
);

void tamano(WidgetTester t, Size s) {
  t.view.physicalSize = s;
  t.view.devicePixelRatio = 1;
  addTearDown(t.view.reset);
}
