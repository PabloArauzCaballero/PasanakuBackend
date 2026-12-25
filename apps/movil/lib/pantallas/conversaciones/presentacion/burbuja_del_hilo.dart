import 'package:aportaya_diseno/organismos/chat/burbuja_de_mensaje.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import '../dominio/cola_de_envio.dart';
import '../textos.dart';
import 'reacciones.dart';
import 'resumen.dart';

/// El contenido de un adjunto o ubicación dentro de la burbuja: lo arman quienes
/// saben verlo (foto, audio, mapa); sin ellos, una línea en palabras.
typedef ContenidoDe = Widget? Function(Mensaje m);

String horaDe(DateTime d) {
  final l = d.toLocal();
  return '${l.hour.toString().padLeft(2, '0')}:'
      '${l.minute.toString().padLeft(2, '0')}';
}

EstadoDeEnvio? _envio(Mensaje m) {
  if (!m.esMio) return null;
  if (m.visto) return EstadoDeEnvio.visto;
  if (m.entregado) return EstadoDeEnvio.entregado;
  return EstadoDeEnvio.enviado;
}

/// Un mensaje confirmado por el servidor como burbuja.
Widget burbujaDeMensaje(
  Mensaje m, {
  required VoidCallback onAcciones,
  ContenidoDe? contenido,
}) {
  if (m.tipo == TipoMensaje.sistema) {
    return _AvisoDelSistema(key: ValueKey(m.mensajeId), texto: m.texto ?? '');
  }
  final retirado = switch (m.estado) {
    EstadoMensaje.retirado => ContenidoRetirado.retirado,
    EstadoMensaje.borradoParaTodos ||
    EstadoMensaje.purgado => ContenidoRetirado.eliminado,
    _ => null,
  };
  final esTexto = m.tipo == TipoMensaje.texto;
  final armado = esTexto ? null : contenido?.call(m);
  return BurbujaDeMensaje(
    key: ValueKey(m.mensajeId),
    esMia: m.esMio,
    hora: horaDe(m.enviadoEn),
    texto: esTexto
        ? m.texto
        : (m.texto ?? (armado == null ? resumenSinVos(m) : null)),
    descripcion: armado == null ? null : resumenSinVos(m),
    contenido: armado,
    retirado: retirado,
    estado: _envio(m),
    reacciones: reaccionesVisibles(m),
    onAcciones: retirado == null ? onAcciones : null,
  );
}

/// Algo que anotó el servidor (desde qué producto se escribió). Al medio y sin burbuja: no lo dijo
/// ninguno de los dos, así que tampoco tiene hora, estado de envío ni acciones.
class _AvisoDelSistema extends StatelessWidget {
  const _AvisoDelSistema({super.key, required this.texto});
  final String texto;

  @override
  Widget build(BuildContext context) => Padding(
    padding: const EdgeInsets.symmetric(
      vertical: Espacio.s2,
      horizontal: Espacio.s4,
    ),
    child: Text(
      texto,
      textAlign: TextAlign.center,
      style: Tipo.cuerpoChico.copyWith(color: Tokens.of(context).text2),
    ),
  );
}

/// Un envío que todavía no confirmó el servidor.
///
/// Si falló, dice **por qué** (nunca el error crudo): «Reintentar» solo cuando repetir
/// lo mismo puede salir bien, y «Editar» siempre, para corregir o descartar sin
/// perder lo escrito (regla 95.3).
Widget burbujaPendiente(
  EnvioPendiente p, {
  required VoidCallback onReintentar,
  required VoidCallback onEditar,
}) {
  final fallo = p.fallo;
  return BurbujaDeMensaje(
    key: ValueKey(p.idCliente),
    esMia: true,
    hora: '',
    texto: p.entrada.texto ?? TextosDelChat.adjuntoEnCamino,
    estado: fallo != null ? EstadoDeEnvio.noSeEnvio : EstadoDeEnvio.enviando,
    motivoDelFallo: fallo?.mensaje,
    onReintentar: fallo != null && fallo.motivo.reintentable
        ? onReintentar
        : null,
    onEditar: fallo != null ? onEditar : null,
    etiquetaDeEditar: p.entrada.texto != null
        ? TextosDelChat.editar
        : TextosDelChat.descartar,
  );
}
