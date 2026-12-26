import 'package:aportaya_diseno/atomos/texto_grande.dart';
import 'package:aportaya_cliente_publicidad/aportaya_cliente_publicidad.dart';
import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'cabecera_del_socio.dart';
import 'dominio/mis_compras.dart';
import '../conversaciones/boton_escribir_al_socio.dart';
import 'hoja_de_sugerir.dart';
import 'textos_del_socio.dart';

/// Lo que se lee del comercio antes de sus ofertas: quién es, cómo le va y escribirle.
class PerfilDelSocio extends ConsumerWidget {
  const PerfilDelSocio({super.key, required this.perfil});
  final PerfilPublicoDeSocio perfil;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final id = perfil.socioId;
    final puedeSugerir = ref.watch(puedeSugerirAProvider(id));
    final escribir = BotonEscribirAlSocio(
      key: const ValueKey('socio-mensaje'),
      socioId: id,
      expandido: true,
    );
    final sugerir = Boton(
      key: const ValueKey('socio-sugerir'),
      texto: TextosDelSocio.sugerir,
      icono: IconosDeMarca.idea,
      variante: BotonVariante.secundario,
      expandido: true,
      onPressed: () => HojaDeSugerir.mostrar(context, perfil),
    );
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Tarjeta(
          nivel: NivelDeTarjeta.plana,
          child: CabeceraDelSocio(perfil: perfil),
        ),
        const SizedBox(height: Espacio.s4),
        if (!puedeSugerir || esTextoGrande(context)) ...[
          escribir,
          if (puedeSugerir) ...[const SizedBox(height: Espacio.s2), sugerir],
        ] else
          Row(
            children: [
              Expanded(child: escribir),
              const SizedBox(width: Espacio.s3),
              Expanded(child: sugerir),
            ],
          ),
      ],
    );
  }
}
