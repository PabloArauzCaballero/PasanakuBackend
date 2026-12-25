import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../pasanaku/expediente/dominio/responder_el_caso.dart';
import '../pasanaku/expediente/plazo_del_caso.dart';
import '../pasanaku/expediente/tarjeta_del_expediente.dart';
import 'dominio/mi_medida.dart';
import 'rutas_de_cuenta_suspendida.dart';
import 'textos_de_cuenta_suspendida.dart';

/// Qué pasa, hasta cuándo y qué hacer. Sin [medida], el texto neutro.
class DetalleDeLaMedida extends StatelessWidget {
  const DetalleDeLaMedida({
    super.key,
    required this.medida,
    required this.ahora,
  });
  final MiMedida? medida;
  final DateTime ahora;

  @override
  Widget build(BuildContext context) {
    final m = medida;
    if (m == null) {
      return const Alerta(
        key: ValueKey('cuenta-neutra'),
        titulo: TextosDeCuentaSuspendida.neutroTitulo,
        detalle: TextosDeCuentaSuspendida.neutro,
      );
    }
    final t = Tokens.of(context);
    final momento = m.momento(ahora);
    final limite = m.limite(ahora);
    final apela = momento == MomentoDeLaMedida.puedeApelar;
    final responde = momento == MomentoDeLaMedida.puedeResponder;
    final motivo = TextosDeCuentaSuspendida.motivo(m.causal);
    final vigente = m.vigenteHasta;
    const aire = SizedBox(height: Espacio.s3);
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        if (motivo != null && momento != MomentoDeLaMedida.terminada) ...[
          Text(motivo, style: Tipo.titulo3.copyWith(color: t.text)),
          aire,
        ],
        if (limite != null) ...[
          PlazoDelCaso(
            etiqueta: apela
                ? TextosDeCuentaSuspendida.limiteApelacion
                : TextosDeCuentaSuspendida.limiteRespuesta,
            vence: limite,
            ahora: ahora,
          ),
          aire,
        ] else if (responde) ...[
          Text(
            TextosDeCuentaSuspendida.sinFecha,
            style: Tipo.cuerpo.copyWith(color: t.text),
          ),
          aire,
        ],
        Alerta(
          key: const ValueKey('cuenta-estado'),
          titulo: TextosDeCuentaSuspendida.estado(momento),
          detalle: [
            TextosDeCuentaSuspendida.explicacion(
              momento,
              yaRespondio: m.yaRespondio,
            ),
            if (momento == MomentoDeLaMedida.firme && vigente != null)
              TextosDeCuentaSuspendida.vigenteHasta(fechaDelCaso(vigente)),
          ].join(' '),
          tono: switch (momento) {
            MomentoDeLaMedida.terminada => Tono.ok,
            _ when apela || responde => Tono.aviso,
            _ => Tono.info,
          },
        ),
        if (apela || responde) ...[
          const SizedBox(height: Espacio.s4),
          Boton(
            key: const ValueKey('cuenta-responder'),
            texto: apela
                ? TextosDeCuentaSuspendida.apelar
                : m.yaRespondio
                ? TextosDeCuentaSuspendida.agregar
                : TextosDeCuentaSuspendida.responder,
            variante: BotonVariante.primario,
            expandido: true,
            onPressed: () => context.push(
              rutaDelEscritoDeLaMedida(
                m.id,
                apela ? TipoDeEscrito.apelacion : TipoDeEscrito.descargo,
              ),
            ),
          ),
        ],
      ],
    );
  }
}
