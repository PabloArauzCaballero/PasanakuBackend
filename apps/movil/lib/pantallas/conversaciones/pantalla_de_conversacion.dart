import 'package:aportaya_diseno/moleculas/cabecera.dart';
import 'package:aportaya_diseno/organismos/estado_de_pantalla.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'dominio/api_de_conversaciones.dart';
import 'estado/proveedores.dart';
import 'textos.dart';

/// El hilo de una conversación. En S2.M3 solo resuelve el encabezado con sus
/// cuatro estados; las burbujas, la composición y el tiempo real llegan en S3–S5.
class PantallaDeConversacion extends ConsumerWidget {
  const PantallaDeConversacion({super.key, required this.conversacionId});
  final String conversacionId;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final c = ref.watch(conversacionProvider(conversacionId));
    return Scaffold(
      body: SafeArea(
        child: EstadoDePantalla<Conversacion>(
          valor: c,
          etiquetaDeCarga: TextosDelChat.abriendo,
          mensajeVacio: '',
          reintentar: () =>
              ref.invalidate(conversacionProvider(conversacionId)),
          exito: (c) => Padding(
            padding: const EdgeInsets.symmetric(horizontal: Espacio.s4),
            child: CabeceraDeSeccion(titulo: c.nombreSocio),
          ),
        ),
      ),
    );
  }
}
