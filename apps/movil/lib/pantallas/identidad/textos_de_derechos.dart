import '../../dominio/cu07_mis_derechos.dart';

/// CU-07 · los textos de «Mis datos». No prometen un borrado que todavía no ocurrió.
abstract final class TextosDeDerechos {
  static const titulo = 'Mis datos';
  static const pista = 'Pedí ver, corregir o borrar tus datos personales.';
  static const introTitulo = 'Tus datos son tuyos';
  static const introExplicacion =
      'Podés pedir verlos, corregirlos, llevártelos, oponerte a un uso o borrarlos. '
      'Una persona de AportaYa revisa cada pedido y te responde acá.';
  static const pedir = 'Hacer un pedido';
  static const tusPedidos = 'Tus pedidos';
  static const vacioTitulo = 'Todavía no hiciste ningún pedido';
  static const vacio =
      'Cuando hagas uno, vas a ver acá cómo va y qué te respondimos.';
  static const cargando = 'Cargando tus pedidos';

  static String nombre(DerechoSobreDatos? d) => switch (d) {
    DerechoSobreDatos.ver => 'Ver mis datos',
    DerechoSobreDatos.corregir => 'Corregir un dato',
    DerechoSobreDatos.llevar => 'Llevarme mis datos',
    DerechoSobreDatos.oponerse => 'Que no usen mis datos para algo',
    DerechoSobreDatos.borrar => 'Borrar mis datos',
    null => 'Pedido sobre mis datos',
  };

  static String estado(PedidoSobreMisDatos p) => switch (p.estado) {
    EstadoDelPedido.recibido => 'Recibido',
    EstadoDelPedido.enProceso =>
      p.borradoAprobado ? 'Aprobado, en proceso' : 'En proceso',
    EstadoDelPedido.atendido => 'Respondido',
    EstadoDelPedido.parcial => 'Respondido en parte',
    EstadoDelPedido.rechazado => 'No corresponde',
  };

  static const recibidoEl = 'Lo pediste el';
  static const respondemosHasta = 'Te respondemos hasta el';
  static const nuestraRespuesta = 'Nuestra respuesta';
  static const borradoAprobado =
      'Aprobamos tu pedido de borrar tus datos. Todavía no terminamos: te avisamos acá cuando esté hecho.';

  // El formulario.
  static const tituloPedir = 'Hacer un pedido';
  static const quePedis = '¿Qué querés pedir?';
  static const contanos = 'Contanos qué necesitás';
  static const contanosAyuda =
      'Entre 10 y 400 caracteres. No pongas claves ni números de tarjeta.';
  static const enviar = 'Enviar pedido';
  static String plazo(int dias) =>
      'Nos comprometemos a responderte en $dias días hábiles.';
  static const enviadoTitulo = 'Recibimos tu pedido';
  static const enviado = 'Lo vas a ver en «Mis datos», con nuestra respuesta.';
  static const eligeUno = 'Elegí qué querés pedir.';
  static const cortoOLargo = 'Contanos un poco más: entre 10 y 400 caracteres.';
  static const yaAbierto =
      'Ya tenés un pedido abierto de este tipo. Cuando te respondamos podés hacer otro.';
  static const falloTitulo = 'No pudimos enviar tu pedido';

  // Lo que se conserva aunque pida borrar.
  static const conservaTitulo = 'Hay datos que no podemos borrar todavía';
  static const conservaExplicacion =
      'La ley nos obliga a guardarlos un tiempo, aunque los pidas borrar:';
  static String conserva(DatoQueSeConserva c) {
    final anios = c.anios == 1 ? '1 año' : '${c.anios} años';
    final base = c.bases.isEmpty ? '' : ' (${c.bases.join('; ')})';
    return '${c.que}: hasta $anios$base.';
  }

  static const borrarNoEsBaja =
      'Pedir borrar tus datos no da de baja tu cuenta. Si tenés saldo, deudas o grupos activos, primero hay que resolverlos.';
}
