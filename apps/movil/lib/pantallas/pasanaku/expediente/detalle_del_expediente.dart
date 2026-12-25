import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/monto.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/moleculas/seccion.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../proveedores/sesion.dart';
import 'dominio/mi_expediente.dart';
import 'dominio/responder_el_caso.dart';
import 'escrito_enviado.dart';
import 'plazo_del_caso.dart';
import 'rutas_del_expediente.dart';
import 'tarjeta_del_expediente.dart';
import 'textos_del_expediente.dart';

/// El caso entero. Arriba, lo que hay que saber ya: en qué está, hasta cuándo y qué hacer.
class DetalleDelExpediente extends ConsumerWidget {
  const DetalleDelExpediente({super.key, required this.expediente});
  final MiExpediente expediente;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final t = Tokens.of(context);
    final e = expediente;
    final s = e.situacion;
    final limite = e.limite;
    final apela = s == SituacionDelCaso.puedeApelar;
    final cuota = e.obligacionId;
    final descargo = e.descargo;
    final apelacion = e.apelacion;
    const aire = SizedBox(height: Espacio.s4);
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Semantics(
          header: true,
          child: Text(
            TextosDelExpediente.motivo(e.tipo),
            style: Tipo.titulo2.copyWith(color: t.text),
          ),
        ),
        Monto(
          monto: e.monto,
          moneda: e.moneda,
          etiqueta: TextosDelExpediente.montoDelCaso,
          estilo: Tipo.cifra.copyWith(color: t.text),
        ),
        aire,
        if (limite != null) ...[
          PlazoDelCaso(
            etiqueta: apela
                ? TextosDelExpediente.limiteApelacion
                : TextosDelExpediente.limiteDescargo,
            vence: limite,
            ahora: ref.watch(relojDeSesionProvider)(),
          ),
          const SizedBox(height: Espacio.s3),
        ] else if (s.esperaALaPersona) ...[
          Text(
            TextosDelExpediente.sinFechaTodavia,
            key: const ValueKey('caso-sin-fecha'),
            style: Tipo.cuerpo.copyWith(color: t.text),
          ),
          const SizedBox(height: Espacio.s3),
        ],
        Alerta(
          key: const ValueKey('caso-estado'),
          titulo: TextosDelExpediente.estadoDe(e),
          detalle: TextosDelExpediente.explicacionDe(e),
          tono: tonoDelCaso(s),
        ),
        aire,
        if (s.esperaALaPersona) ...[
          Boton(
            key: const ValueKey('caso-responder'),
            texto: apela
                ? TextosDelExpediente.apelar
                : TextosDelExpediente.responder,
            variante: BotonVariante.primario,
            expandido: true,
            onPressed: () => context.push(
              rutaDelEscrito(
                e.id,
                apela ? TipoDeEscrito.apelacion : TipoDeEscrito.descargo,
              ),
            ),
          ),
          const SizedBox(height: Espacio.s2),
        ],
        if (cuota != null && s != SituacionDelCaso.cerrado) ...[
          Boton(
            key: const ValueKey('caso-pagar'),
            texto: TextosDelExpediente.pagar,
            variante: BotonVariante.secundario,
            expandido: true,
            onPressed: () =>
                context.push('/pasanaku/obligaciones/$cuota/aportar'),
          ),
          const SizedBox(height: Espacio.s2),
        ],
        if (s == SituacionDelCaso.firme) ...[
          Boton(
            key: const ValueKey('caso-soporte'),
            texto: TextosDelExpediente.ayuda,
            variante: BotonVariante.secundario,
            expandido: true,
            onPressed: () => context.go('/soporte/ayuda'),
          ),
          const SizedBox(height: Espacio.s2),
        ],
        aire,
        if (apelacion != null) ...[
          EscritoEnviado(
            titulo: TextosDelExpediente.loQuePediste,
            escrito: apelacion,
          ),
          aire,
        ],
        if (descargo != null) ...[
          EscritoEnviado(
            titulo: TextosDelExpediente.loQueContaste,
            escrito: descargo,
          ),
          aire,
        ],
        if (e.motivos.isNotEmpty) ...[
          const TituloDeSeccion(titulo: TextosDelExpediente.enQueSeBasa),
          for (final m in e.motivos)
            Padding(
              padding: const EdgeInsets.only(bottom: Espacio.s2),
              child: Text(m, style: Tipo.cuerpo.copyWith(color: t.text)),
            ),
        ],
        // Para dárselo a soporte: se puede copiar.
        SelectableText(
          TextosDelExpediente.numero(e.codigo),
          style: Tipo.cuerpoChico.copyWith(color: t.text2),
        ),
      ],
    );
  }
}
