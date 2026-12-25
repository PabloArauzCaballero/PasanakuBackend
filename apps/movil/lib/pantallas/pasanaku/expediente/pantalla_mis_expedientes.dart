import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/moviles/lista_con_refresco_de_marca.dart';
import 'package:aportaya_diseno/organismos/estado_de_pantalla.dart';
import 'package:aportaya_diseno/organismos/pantalla_con_cabecera.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import 'dominio/mi_expediente.dart';
import 'dominio/mis_expedientes.dart';
import 'rutas_del_expediente.dart';
import 'tarjeta_del_expediente.dart';
import 'textos_del_expediente.dart';

/// Los casos por mora de la persona. Es el destino del aviso: un aviso no lleva identificadores, así
/// que abre la lista.
class PantallaMisExpedientes extends ConsumerWidget {
  const PantallaMisExpedientes({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    return Scaffold(
      body: PantallaConCabecera(
        titulo: TextosDelExpediente.titulo,
        cuerpo: SafeArea(
          top: false,
          child: ListaConRefrescoDeMarca(
            // El fallo ya lo muestra la pantalla.
            alRefrescar: () => ref
                .refresh(misExpedientesProvider.future)
                .then((_) {}, onError: (_) {}),
            padding: const EdgeInsets.all(Espacio.s4),
            children: [
              EstadoDePantalla<List<MiExpediente>>(
                valor: ref.watch(misExpedientesProvider),
                etiquetaDeCarga: TextosDelExpediente.cargando,
                vacio: (l) => l.isEmpty,
                iconoVacio: IconosDeMarca.custodia,
                tituloVacio: TextosDelExpediente.vacioTitulo,
                mensajeVacio: TextosDelExpediente.vacio,
                reintentar: () => ref.invalidate(misExpedientesProvider),
                exito: (l) => Column(
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  children: [
                    for (final e in l)
                      Padding(
                        padding: const EdgeInsets.only(bottom: Espacio.s3),
                        child: TarjetaDelExpediente(
                          expediente: e,
                          alTocar: () => context.push(rutaDelExpediente(e.id)),
                        ),
                      ),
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
