import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/moleculas/seccion.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import 'dominio/mi_expediente.dart';
import 'tarjeta_del_expediente.dart';
import 'textos_del_expediente.dart';

/// Lo que la persona mandó, tal cual, y la respuesta si ya la hay.
class EscritoEnviado extends StatelessWidget {
  const EscritoEnviado({
    super.key,
    required this.titulo,
    required this.escrito,
  });
  final String titulo;
  final EscritoDelCaso escrito;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final chico = Tipo.cuerpoChico.copyWith(color: t.text2);
    final e = escrito;
    final aceptado = e.aceptado;
    final antesDe = e.responderAntesDe;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        TituloDeSeccion(titulo: titulo),
        Panel(
          hijo: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              Text(e.argumento, style: Tipo.cuerpo.copyWith(color: t.text)),
              const SizedBox(height: Espacio.s2),
              Text(
                TextosDelExpediente.enviadoEl(fechaDelCaso(e.enviadoEn)),
                style: chico,
              ),
              if (aceptado == null && antesDe != null)
                Text(
                  '${TextosDelExpediente.responderAntes} ${fechaDelCaso(antesDe)}.',
                  style: chico,
                ),
            ],
          ),
        ),
        if (aceptado != null) ...[
          const SizedBox(height: Espacio.s2),
          Alerta(
            titulo: aceptado
                ? TextosDelExpediente.aceptado
                : TextosDelExpediente.rechazado,
            detalle: e.respuesta ?? TextosDelExpediente.sinDetalle,
            tono: aceptado ? Tono.ok : Tono.info,
          ),
        ],
      ],
    );
  }
}
