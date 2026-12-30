import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import 'dominio/cu02_nivel_completo.dart';
import 'textos_de_nivel_completo.dart';

/// La puerta al nivel más alto desde la tarjeta de identidad. Aparece solo cuando hay algo
/// que hacer o que seguir: con el pedido apagado, o si no se pudo consultar, no se ofrece.
class EntradaDeNivelCompleto extends ConsumerWidget {
  const EntradaDeNivelCompleto({super.key});

  static const _conPuerta = {
    SituacionDelNivel.disponible,
    SituacionDelNivel.enRevision,
    SituacionDelNivel.rechazada,
  };

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final situacion = ref.watch(nivelCompletoProvider).value?.situacion;
    if (!_conPuerta.contains(situacion)) return const SizedBox.shrink();
    return Padding(
      padding: const EdgeInsets.only(top: Espacio.s3),
      child: Boton(
        texto: TextosDeNivelCompleto.entrada,
        variante: BotonVariante.secundario,
        expandido: true,
        onPressed: () => context.push('/identidad/perfil/nivel-completo'),
      ),
    );
  }
}
