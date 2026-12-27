import 'package:aportaya_diseno/moviles/mostrar_snackbar.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../navegacion/acceso_a_rutas.dart';
import '../../proveedores/sesion.dart';
import '../pasanaku/expediente/dominio/responder_el_caso.dart';
import '../pasanaku/expediente/formulario_del_escrito.dart';
import '../pasanaku/expediente/tarjeta_del_expediente.dart';
import '../pasanaku/expediente/textos_del_expediente.dart';
import 'dominio/mi_medida.dart';
import 'dominio/responder_la_medida.dart';
import 'textos_de_cuenta_suspendida.dart';

/// Responder a la suspensión, o pedir que la revise otra persona. Lo escrito queda si falla el envío.
class PantallaEscritoDeLaMedida extends ConsumerStatefulWidget {
  const PantallaEscritoDeLaMedida({super.key, required this.pedido});
  final EscritoPedido pedido;

  @override
  ConsumerState<PantallaEscritoDeLaMedida> createState() => _Estado();
}

class _Estado extends ConsumerState<PantallaEscritoDeLaMedida> {
  late final _texto = TextEditingController(
    text: ref.read(borradorProvider(widget.pedido)).texto,
  );
  bool _corto = false;

  @override
  void dispose() {
    _texto.dispose();
    super.dispose();
  }

  void _enviar() {
    setState(() => _corto = _texto.text.trim().length < minimoDelEscrito);
    if (_corto) return;
    ref.read(responderLaMedidaProvider(widget.pedido).notifier).enviar();
  }

  @override
  Widget build(BuildContext context) {
    final tipo = widget.pedido.tipo;
    final proveedor = responderLaMedidaProvider(widget.pedido);
    final envio = ref.watch(proveedor);
    final limite = ref
        .watch(miMedidaProvider)
        .value
        ?.limite(ref.watch(relojDeSesionProvider)());
    ref.listen(proveedor, (_, ahora) {
      if (ahora.asData?.value != true) return;
      mostrarSnackbar(context, TextosDeCuentaSuspendida.enviado);
      context.canPop() ? context.pop() : context.go(rutaDeCuentaSuspendida);
    });
    return Scaffold(
      body: FormularioDelEscrito(
        titulo: TextosDeCuentaSuspendida.tituloDelEscrito(tipo),
        plazo: limite == null
            ? null
            : TextosDelExpediente.respondeHasta(fechaDelCaso(limite)),
        campo: TextosDeCuentaSuspendida.campo(tipo),
        ayuda: TextosDeCuentaSuspendida.ayuda(tipo),
        nota: TextosDeCuentaSuspendida.nota(tipo),
        texto: _texto,
        alEscribir: (v) => ref
            .read(borradorProvider(widget.pedido).notifier)
            .escribir(texto: v),
        falta: _corto ? TextosDeCuentaSuspendida.corto : null,
        enviando: envio.isLoading,
        fallo: envio.hasError
            ? TextosDeCuentaSuspendida.fallo(envio.error!)
            : null,
        alEnviar: _enviar,
      ),
    );
  }
}
