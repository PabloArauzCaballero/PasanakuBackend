import 'package:aportaya_diseno/moviles/mostrar_snackbar.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import 'dominio/mis_expedientes.dart';
import 'dominio/responder_el_caso.dart';
import 'formulario_del_escrito.dart';
import 'rutas_del_expediente.dart';
import 'tarjeta_del_expediente.dart';
import 'textos_del_expediente.dart';

/// Contar qué pasó, o pedir otra revisión. Lo escrito queda al fallar el envío y también al salir y
/// volver; no se manda dos veces.
class PantallaEscritoDelCaso extends ConsumerStatefulWidget {
  const PantallaEscritoDelCaso({super.key, required this.pedido});
  final EscritoPedido pedido;

  @override
  ConsumerState<PantallaEscritoDelCaso> createState() =>
      _PantallaEscritoDelCasoState();
}

class _PantallaEscritoDelCasoState
    extends ConsumerState<PantallaEscritoDelCaso> {
  late final TextEditingController _texto;
  late final TextEditingController _comprobante;
  bool _falta = false;

  @override
  void initState() {
    super.initState();
    final b = ref.read(borradorProvider(widget.pedido));
    _texto = TextEditingController(text: b.texto);
    _comprobante = TextEditingController(text: b.comprobante);
  }

  @override
  void dispose() {
    _texto.dispose();
    _comprobante.dispose();
    super.dispose();
  }

  void _enviar() {
    setState(() => _falta = _texto.text.trim().isEmpty);
    if (_falta) return;
    ref.read(responderElCasoProvider(widget.pedido).notifier).enviar();
  }

  void _volver() => context.canPop()
      ? context.pop()
      : context.go(rutaDelExpediente(widget.pedido.expedienteId));

  @override
  Widget build(BuildContext context) {
    final tipo = widget.pedido.tipo;
    final proveedor = responderElCasoProvider(widget.pedido);
    final borrador = ref.read(borradorProvider(widget.pedido).notifier);
    final envio = ref.watch(proveedor);
    final limite = ref
        .watch(miExpedienteProvider(widget.pedido.expedienteId))
        .value
        ?.limite;
    ref.listen(proveedor, (_, ahora) {
      if (ahora.asData?.value != Envio.recibido) return;
      mostrarSnackbar(context, TextosDelExpediente.enviado);
      _volver();
    });
    return Scaffold(
      body: FormularioDelEscrito(
        titulo: TextosDelExpediente.tituloDelEscrito(tipo),
        plazo: limite == null
            ? null
            : TextosDelExpediente.respondeHasta(fechaDelCaso(limite)),
        campo: TextosDelExpediente.campo(tipo),
        ayuda: TextosDelExpediente.ayudaDelCampo(tipo),
        texto: _texto,
        alEscribir: (v) => borrador.escribir(texto: v),
        falta: _falta ? TextosDelExpediente.vacioElCampo : null,
        comprobante: tipo == TipoDeEscrito.descargo ? _comprobante : null,
        alEscribirComprobante: (v) => borrador.escribir(comprobante: v),
        nota: TextosDelExpediente.unaVez,
        enviando: envio.isLoading,
        fallo: envio.hasError ? TextosDelExpediente.fallo(envio.error!) : null,
        alEnviar: _enviar,
        alVerLoRecibido: envio.value == Envio.valeElAnterior ? _volver : null,
      ),
    );
  }
}
