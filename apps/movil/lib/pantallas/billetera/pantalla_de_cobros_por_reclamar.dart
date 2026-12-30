import 'package:aportaya_diseno/organismos/estado_de_pantalla.dart';
import 'package:aportaya_diseno/organismos/pantalla_con_cabecera.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../dominio/cu245_cobros_por_reclamar.dart';
import 'tarjeta_del_cobro_por_reclamar.dart';
import 'textos_de_cobros.dart';

/// Lo que se le va a cobrar a la persona por un pago anulado, con su plazo para reclamar.
class PantallaDeCobrosPorReclamar extends ConsumerWidget {
  const PantallaDeCobrosPorReclamar({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final valor = ref.watch(cobrosPorReclamarProvider);
    return Scaffold(
      body: PantallaConCabecera(
        titulo: TextosDeCobros.titulo,
        cuerpo: RefreshIndicator(
          onRefresh: () => ref.refresh(cobrosPorReclamarProvider.future),
          child: ListView(
            physics: const AlwaysScrollableScrollPhysics(),
            padding: const EdgeInsets.all(Espacio.s4),
            children: [
              EstadoDePantalla<List<CobroPorReclamar>>(
                valor: valor,
                vacio: (cobros) => cobros.isEmpty,
                tituloVacio: TextosDeCobros.vacioTitulo,
                mensajeVacio: TextosDeCobros.vacio,
                reintentar: () => ref.invalidate(cobrosPorReclamarProvider),
                exito: (cobros) => Column(
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  children: [
                    Text(
                      TextosDeCobros.intro,
                      style: Tipo.cuerpo.copyWith(
                        color: Tokens.of(context).text2,
                      ),
                    ),
                    for (final c in cobros) ...[
                      const SizedBox(height: Espacio.s3),
                      TarjetaDelCobroPorReclamar(
                        key: ValueKey(c.reversoId),
                        cobro: c,
                      ),
                    ],
                  ],
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}
