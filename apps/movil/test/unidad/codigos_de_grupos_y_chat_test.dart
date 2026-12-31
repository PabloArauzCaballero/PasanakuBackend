import 'dart:io';

import 'package:aportaya_movil/dominio/errores.dart';
import 'package:aportaya_movil/pantallas/alianzas/dominio/errores_de_la_tienda.dart';
import 'package:aportaya_movil/pantallas/conversaciones/dominio/fallos.dart';
import 'package:aportaya_movil/pantallas/pasanaku/errores_de_etapa_e_inicio.dart';
import 'package:aportaya_movil/pantallas/pasanaku/errores_de_firma.dart';
import 'package:aportaya_movil/pantallas/pasanaku/errores_del_traspaso.dart';
import 'package:aportaya_movil/pantallas/soporte/tickets/fallo_de_soporte.dart';
import 'package:dio/dio.dart';
import 'package:flutter_test/flutter_test.dart';

/// Condición 208 · ningún rechazo de grupos, chat o tienda termina en «Algo salió mal». Recorre
/// los contratos: un código nuevo sin texto, y sin decir acá por qué no llega a la app, falla.
/// Mismo patrón que la prueba de los servicios de dinero.
String _contrato(String servicio) => File(
  '../../servicios/$servicio/src/main/resources/openapi/$servicio.yaml',
).readAsStringSync();

Set<String> _codigos(String servicio) => {
  for (final m in RegExp(r'AP-CU\d+-\d+').allMatches(_contrato(servicio)))
    m[0]!,
};

ErrorDeApi _rechazo(String codigo) =>
    ErrorDeApi(codigo: codigo, trazaId: 't', estado: 422);

String _deSoporte(String codigo, {int estado = 422}) {
  final pedido = RequestOptions(path: '/soporte/tickets');
  return FalloDeSoporte.desde(
    DioException(
      requestOptions: pedido,
      response: Response(requestOptions: pedido, statusCode: estado),
      error: ErrorDeApi(codigo: codigo, trazaId: 't', estado: estado),
    ),
  ).mensaje;
}

/// El texto que muestra la app ante [codigo]: el del catálogo general o el de su pantalla.
String _textoDe(String servicio, String codigo) {
  // Los de CU-162 que publica la tienda son de quien compra; el resto son del hilo de soporte.
  if (servicio != 'publicidad' &&
      (codigo.startsWith('AP-CU160-') || codigo.startsWith('AP-CU162-'))) {
    return _deSoporte(codigo);
  }
  if (servicio == 'conversaciones') {
    return FalloDelChat.desde(estado: 422, codigo: codigo).mensaje;
  }
  final error = _rechazo(codigo);
  if (servicio == 'publicidad') return errorDeLaTienda(error).mensaje;
  final general = error.mensaje;
  if (tieneMensajePropio(codigo)) return general;
  if (codigo.startsWith('AP-CU64-')) return rechazoDelTraspaso(error).mensaje;
  return mensajeDeEtapaOInicio(error) ?? mensajeDeFirma(error);
}

const _cambioDeAdministrador =
    'aprobar o rechazar un cambio de administrador: el equipo, en el backoffice';
const _plazos = 'cálculo de plazos y feriados: lo usan operadores y servicios';
const _delOperador = 'atender un ticket: lo hace un operador en el backoffice';
const _delNegocio = 'lo hace el negocio en su portal';
const _respuestasGuardadas =
    'respuestas guardadas: el equipo, en el backoffice';
const _reclamoDeEntrega = 'decidir un reclamo de entrega: un operador';
const _denunciaDeResena = 'la app todavía no permite denunciar una reseña';

/// Los que están en el contrato y no llegan a la app, con el porqué.
const _noLlegan = <String, String>{
  'AP-CU12-20': 'lo recibe la billetera de grupos, no la app',
  'AP-CU21-08': 'calendario de aportes: la app no lo consulta',
  'AP-CU13-11': 'lo recibe la tienda al pagarle al negocio, no quien compra',
  'AP-CU59-01': _plazos,
  'AP-CU59-02': _plazos,
  'AP-CU59-03': _plazos,
  'AP-CU59-04': _plazos,
  'AP-CU59-05': _plazos,
  'AP-CU59-06': _plazos,
  'AP-CU63-05': 'reservado: el servidor no lo emite',
  'AP-CU63-07': 'la app todavía no permite disolver un grupo',
  'AP-CU63-08': 'la app todavía no permite cancelar una votación',
  'AP-CU63-10': 'la app todavía no permite cancelar una votación',
  'AP-CU63-11': 'detener una votación lo hace un operador',
  'AP-CU65-03': 'reservado: el servidor no lo emite',
  'AP-CU68-13': _cambioDeAdministrador,
  'AP-CU68-18': _cambioDeAdministrador,
  'AP-CU68-19': _cambioDeAdministrador,
  'AP-CU69-02':
      'se contesta como enviada, para no revelar un dato del invitado',
  'AP-CU153-01': 'cierra el canal en vivo, que se reconecta solo',
  'AP-CU153-03': 'marcar como leído es automático y no muestra errores',
  'AP-CU153-04': 'del canal en vivo: no es una acción de la persona',
  'AP-CU155-01': _delNegocio,
  'AP-CU155-02': _delNegocio,
  'AP-CU155-03': _delNegocio,
  'AP-CU161-01': _delOperador,
  'AP-CU161-02': _delOperador,
  'AP-CU161-03': _delOperador,
  'AP-CU161-04': _delOperador,
  'AP-CU161-05': _respuestasGuardadas,
  'AP-CU161-06': _respuestasGuardadas,
  'AP-CU161-07': _respuestasGuardadas,
  'AP-CU162-01': _reclamoDeEntrega,
  'AP-CU162-02': _reclamoDeEntrega,
  'AP-CU162-03': _reclamoDeEntrega,
  'AP-CU162-05': _reclamoDeEntrega,
  'AP-CU162-06': _reclamoDeEntrega,
  'AP-CU162-07': _reclamoDeEntrega,
  'AP-CU162-10': _reclamoDeEntrega,
  'AP-CU162-08': _delNegocio,
  'AP-CU162-09': _delNegocio,
  'AP-CU156-02': 'la app solo ofrece las duraciones admitidas',
  'AP-CU158-03': 'lo hace un operador',
  'AP-CU141-04': _delNegocio,
  'AP-CU141-05': _denunciaDeResena,
  'AP-CU141-07': _denunciaDeResena,
  'AP-CU141-08': _denunciaDeResena,
  'AP-CU150-01': _delNegocio,
  'AP-CU150-02': _delNegocio,
  'AP-CU167-02': _delNegocio,
  'AP-CU167-03': _delNegocio,
  'AP-CU167-04': _delNegocio,
  'AP-CU167-06': _delNegocio,
};

/// Casos de uso enteros de `publicidad.yaml` que son del negocio o de un operador.
const _casosAjenos = <String, String>{
  'AP-CU110-': 'anunciantes: operadores',
  'AP-CU111-': 'campañas: operadores',
  'AP-CU112-': 'piezas de campaña: operadores',
  'AP-CU113-':
      'anuncios: operadores; en la app, mostrar o tocar uno falla en silencio',
  'AP-CU114-': 'cobro de campañas: operadores',
  'AP-CU143-': 'expediente del negocio: portal y operadores',
  'AP-CU144-': 'importación del catálogo: $_delNegocio',
  'AP-CU145-': 'usuarios del negocio: $_delNegocio',
  'AP-CU146-': 'perfil del negocio: $_delNegocio',
  'AP-CU147-': 'productos del negocio: $_delNegocio',
  'AP-CU168-': 'sucursales: $_delNegocio',
  'AP-CU175-': 'paquetes del negocio: operadores',
  'AP-CU183-': 'alta de anuncios: operadores, en el backoffice',
  'AP-CU185-': 'enlaces cortos: operadores, en el backoffice',
  'AP-CU186-': 'páginas de enlaces: operadores, en el backoffice',
  'AP-CU187-': 'aperturas de enlaces: operadores, en el backoffice',
};

void main() {
  final genericos = {
    mensajeDe('AP-DESCONOCIDO', estado: 422),
    FalloDelChat.desde(estado: 422, codigo: 'AP-DESCONOCIDO').mensaje,
    _deSoporte('AP-DESCONOCIDO'),
  };
  bool conTexto(String servicio, String codigo) =>
      !genericos.contains(_textoDe(servicio, codigo));

  for (final servicio in ['grupos', 'conversaciones', 'publicidad']) {
    test(
      'correcto: cada código de $servicio tiene texto, o dice por qué no',
      () {
        final codigos = _codigos(servicio);
        expect(
          codigos.length,
          greaterThan(20),
          reason: 'no se leyó el contrato',
        );
        expect([
          for (final c in codigos)
            if (!_noLlegan.containsKey(c) &&
                !_casosAjenos.keys.any(c.startsWith) &&
                !conTexto(servicio, c))
              c,
        ], isEmpty);
      },
    );
  }

  test('límite: lo anotado como «no llega» existe y no tiene texto', () {
    final porServicio = {
      for (final s in ['grupos', 'conversaciones', 'publicidad'])
        s: _codigos(s),
    };
    for (final c in _noLlegan.keys) {
      final s = porServicio.keys.where((s) => porServicio[s]!.contains(c));
      expect(s, isNotEmpty, reason: '$c ya no está en ningún contrato');
      expect(s.any((s) => conTexto(s, c)), isFalse, reason: c);
    }
  });

  test(
    'límite: lo que lee quien organiza no habla de la reputación de otro',
    () {
      for (final c in ['AP-CU68-03', 'AP-CU69-15', 'AP-CU69-18']) {
        final texto = mensajeDe(c, estado: 422).toLowerCase();
        expect(texto, isNot(contains('tu ')), reason: c);
        expect(texto, isNot(contains('esta persona')), reason: c);
        expect(texto, isNot(contains('puntaje')), reason: c);
      }
    },
  );

  test('límite: nadie recomienda pasar el cupo, que está apagado', () {
    expect(
      mensajeDe('AP-CU65-02', estado: 422).toLowerCase(),
      isNot(contains('traspas')),
    );
    expect(tieneMensajePropio('AP-CU64-08'), isTrue);
  });

  test(
    'límite: el tope del día de soporte no se cuenta como el del minuto',
    () {
      final delDia = _deSoporte('AP-CU160-09', estado: 429);
      final delMinuto = _deSoporte('AP-CU160-04', estado: 429);
      expect(delDia, contains('por hoy'));
      expect(delMinuto, isNot(delDia));
      expect(_deSoporte('AP-LIM-01', estado: 429), delMinuto);
    },
  );

  test('inválido: un código que nadie conoce sigue en el genérico', () {
    expect(conTexto('grupos', 'AP-CU65-99'), isFalse);
    expect(conTexto('conversaciones', 'AP-CU151-99'), isFalse);
    expect(conTexto('publicidad', 'AP-CU139-99'), isFalse);
    expect(conTexto('conversaciones', 'AP-CU160-99'), isFalse);
  });
}
