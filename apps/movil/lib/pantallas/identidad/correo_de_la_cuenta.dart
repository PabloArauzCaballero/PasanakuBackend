import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/campo.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import 'dominio/estado_cuenta.dart';
import 'textos_del_correo.dart';
import 'textos_del_perfil.dart';

/// El correo de la cuenta en el perfil: se muestra, y desde acá se agrega o se cambia.
/// A quien no tiene se le ofrece, porque sin correo no puede recuperar la contraseña.
class CorreoDeLaCuenta extends ConsumerStatefulWidget {
  const CorreoDeLaCuenta({super.key});

  @override
  ConsumerState<CorreoDeLaCuenta> createState() => _CorreoDeLaCuentaState();
}

class _CorreoDeLaCuentaState extends ConsumerState<CorreoDeLaCuenta> {
  final _correo = TextEditingController();

  @override
  void dispose() {
    _correo.dispose();
    super.dispose();
  }

  void _abrir() => context.push('/identidad/correo');

  @override
  Widget build(BuildContext context) {
    final cuenta = ref.watch(correoDeLaCuentaProvider);
    final correo = cuenta.asData?.value;
    _correo.text = correo ?? '';
    if (cuenta.hasValue && correo == null) {
      return Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          const Alerta(
            titulo: TextosDelCorreo.ofrecer,
            detalle: TextosDelCorreo.ofrecerDetalle,
            tono: Tono.aviso,
          ),
          const SizedBox(height: Espacio.s3),
          Boton(
            texto: TextosDelCorreo.agregar,
            variante: BotonVariante.secundario,
            expandido: true,
            onPressed: _abrir,
          ),
        ],
      );
    }
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Campo(
          etiqueta: TextosPerfil.correo,
          controlador: _correo,
          habilitado: false,
          ayuda: cuenta.isLoading
              ? TextosDelCorreo.consultando
              : cuenta.hasError
              ? TextosDelCorreo.noSePudoVer
              : TextosDelCorreo.conCorreo,
          // Con letra grande, dos renglones cortan la frase.
          lineasDeAyuda: 4,
        ),
        const SizedBox(height: Espacio.s3),
        if (cuenta.hasError)
          Boton(
            texto: TextosDelCorreo.reintentar,
            variante: BotonVariante.fantasma,
            expandido: true,
            onPressed: () => ref.invalidate(correoDeLaCuentaProvider),
          )
        else if (correo != null)
          Boton(
            texto: TextosDelCorreo.cambiar,
            variante: BotonVariante.fantasma,
            expandido: true,
            onPressed: _abrir,
          ),
      ],
    );
  }
}
