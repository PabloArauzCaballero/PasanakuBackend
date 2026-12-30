import 'package:aportaya_cliente_grupos/aportaya_cliente_grupos.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/errores.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/moleculas/opcion_seleccionable.dart';
import 'package:aportaya_diseno/moviles/hoja_de_confirmacion.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'dominio/votacion_del_traspaso.dart';
import 'dominio/votar.dart';
import 'textos_del_voto.dart';

/// Abre la hoja para votar. Devuelve `true` solo si el servidor guardó el voto.
Future<bool> abrirHojaDeVoto(
  BuildContext context,
  VotacionAbierta votacion,
) async =>
    await HojaDeConfirmacion.mostrar<bool>(
      context,
      hoja: HojaDeVoto(votacion: votacion),
    ) ??
    false;

/// CU-63 · elegir y confirmar el voto. A quien pidió la votación le dice, **antes** de confirmar,
/// que con un voto ya no la va a poder cancelar (condición 195). Ante un error queda abierta con
/// lo elegido.
class HojaDeVoto extends ConsumerStatefulWidget {
  const HojaDeVoto({super.key, required this.votacion});
  final VotacionAbierta votacion;

  @override
  ConsumerState<HojaDeVoto> createState() => _HojaDeVotoState();
}

class _HojaDeVotoState extends ConsumerState<HojaDeVoto> {
  EntradaVotoVotoEnum? _voto;

  Future<void> _confirmar() async {
    final voto = _voto;
    if (voto == null) return;
    final guardado = await ref
        .read(votarProvider.notifier)
        .votar(widget.votacion.acuerdoId, voto);
    if (guardado && mounted) Navigator.of(context).pop(true);
  }

  @override
  Widget build(BuildContext context) {
    final envio = ref.watch(votarProvider);
    return HojaDeConfirmacion(
      titulo: TextosDelVoto.titulo,
      textoConfirmar: TextosDelVoto.confirmar,
      cargando: envio.isLoading,
      onConfirmar: _voto == null || envio.isLoading ? null : _confirmar,
      detalle: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          if (widget.votacion.votarImpideCancelar) ...[
            const Alerta(
              tono: Tono.aviso,
              titulo: TextosDelVoto.despuesNoSeCancela,
              detalle: TextosDelVoto.despuesNoSeCancelaDetalle,
            ),
            const SizedBox(height: Espacio.s4),
          ],
          for (final MapEntry(key: voto, value: (titulo, detalle))
              in TextosDelVoto.opciones.entries) ...[
            OpcionSeleccionable(
              titulo: titulo,
              detalle: detalle,
              elegida: _voto == voto,
              onTap: () {
                if (!envio.isLoading) setState(() => _voto = voto);
              },
            ),
            const SizedBox(height: Espacio.s2),
          ],
          if (envio.error case ErrorPresentable(:final mensaje))
            Alerta(tono: Tono.error, titulo: mensaje),
        ],
      ),
    );
  }
}
