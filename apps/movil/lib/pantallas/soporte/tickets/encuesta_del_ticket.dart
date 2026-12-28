import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/campo.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/moleculas/estrellas.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import 'fallo_de_soporte.dart';
import 'textos_de_tickets.dart';
import 'ticket.dart';

/// CU-160 · La encuesta corta de un ticket cerrado: estrellas y, si quiere, un comentario.
/// Es opcional y no tapa nada. Ya respondida, lo agradece; si no corresponde, no aparece.
class EncuestaDelTicket extends StatefulWidget {
  const EncuestaDelTicket({
    super.key,
    required this.ticket,
    required this.enviar,
  });
  final Ticket ticket;
  final Future<void> Function(int puntaje, String comentario) enviar;

  @override
  State<EncuestaDelTicket> createState() => _Estado();
}

class _Estado extends State<EncuestaDelTicket>
    with AutomaticKeepAliveClientMixin {
  final _comentario = TextEditingController();
  int _puntaje = 0;
  bool _intento = false;
  bool _enviando = false;
  String? _error;

  /// Subir a leer la conversación no borra lo que se estaba escribiendo.
  @override
  bool get wantKeepAlive => _puntaje > 0 || _comentario.text.isNotEmpty;

  @override
  void dispose() {
    _comentario.dispose();
    super.dispose();
  }

  Future<void> _enviar() async {
    if (_enviando) return;
    setState(() {
      _intento = true;
      _error = null;
      _enviando = _puntaje > 0;
    });
    if (_puntaje == 0) return;
    try {
      await widget.enviar(_puntaje, _comentario.text);
    } on Object catch (e) {
      _error = FalloDeSoporte.de(e).mensaje;
    } finally {
      if (mounted) setState(() => _enviando = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    super.build(context);
    if (widget.ticket.puntaje case final p?) {
      return Semantics(
        liveRegion: true,
        child: Alerta(
          titulo: TextosDeTickets.encuestaGracias,
          detalle: TextosDeTickets.encuestaDiste(p),
          tono: Tono.ok,
        ),
      );
    }
    if (!widget.ticket.sePuedeCalificar) return const SizedBox.shrink();
    return Tarjeta(
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          ElegirEstrellas(
            etiqueta: TextosDeTickets.encuesta,
            valor: _puntaje,
            onChanged: _enviando
                ? null
                : (v) => setState(() {
                    _puntaje = v;
                    updateKeepAlive();
                  }),
            error: _intento && _puntaje == 0
                ? TextosDeTickets.encuestaFalta
                : null,
          ),
          const SizedBox(height: Espacio.s3),
          Campo(
            etiqueta: TextosDeTickets.encuestaComentario,
            ayuda: TextosDeTickets.encuestaAyuda,
            lineas: 3,
            controlador: _comentario,
            habilitado: !_enviando,
            tipoDeTeclado: TextInputType.multiline,
            accionDeTeclado: TextInputAction.newline,
            formateadores: [LengthLimitingTextInputFormatter(500)],
            onChanged: (_) => updateKeepAlive(),
          ),
          if (_error case final e?) ...[
            const SizedBox(height: Espacio.s3),
            Semantics(
              liveRegion: true,
              child: Alerta(titulo: e, tono: Tono.error),
            ),
          ],
          const SizedBox(height: Espacio.s3),
          Boton(
            texto: TextosDeTickets.encuestaEnviar,
            expandido: true,
            cargando: _enviando,
            onPressed: _enviar,
          ),
        ],
      ),
    );
  }
}
