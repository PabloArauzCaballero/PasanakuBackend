import 'package:aportaya_diseno/atomos/boton_icono.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import 'estado/proveedores.dart';
import 'textos.dart';

/// La puerta a la bandeja de mensajes, con cuántos hay sin leer. Si la lista no se pudo traer,
/// el botón funciona igual y no muestra un número: la bandeja es la que explica el fallo.
class BotonDeMensajes extends ConsumerWidget {
  const BotonDeMensajes({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final t = Tokens.of(context);
    final n = ref.watch(noLeidosDelChatProvider);
    return Stack(
      clipBehavior: Clip.none,
      children: [
        BotonIcono(
          key: const ValueKey('abrir-mensajes'),
          icono: IconosDeMarca.chat,
          etiqueta: TextosDelChat.abrirMensajes(n),
          onPressed: () async {
            await context.push('/conversaciones');
            // Lo leído en la bandeja baja el número al volver.
            if (context.mounted) ref.invalidate(listaDeChatsProvider);
          },
        ),
        if (n > 0)
          Positioned(
            top: 0,
            right: 0,
            child: IgnorePointer(
              child: ExcludeSemantics(
                child: Container(
                  constraints: const BoxConstraints(minWidth: Espacio.s5),
                  padding: const EdgeInsets.symmetric(horizontal: Espacio.s1),
                  decoration: BoxDecoration(
                    color: t.rojoSolido,
                    borderRadius: BorderRadius.circular(Radios.pill),
                    border: Border.all(color: t.bg, width: Borde.desfase),
                  ),
                  child: Text(
                    n > 9 ? '9+' : '$n',
                    textAlign: TextAlign.center,
                    textScaler: TextScaler.noScaling,
                    style: Tipo.etiqueta.copyWith(color: t.sobreRojoSolido),
                  ),
                ),
              ),
            ),
          ),
      ],
    );
  }
}
