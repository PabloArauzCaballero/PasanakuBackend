import 'package:aportaya_diseno/dinero/formatear.dart';
import 'package:aportaya_diseno/moviles/mostrar_hoja_de_marca.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../dominio/cu10_seguimiento_de_recarga.dart' show ahoraProvider;
import '../../dominio/segundo_factor_de_operacion.dart';
import 'panel_del_segundo_factor.dart';
import 'textos_de_pago.dart';
import 'textos_del_segundo_factor_de_retiro.dart';

export '../../dominio/operacion_a_confirmar.dart';
export 'textos_del_segundo_factor_de_retiro.dart' show TextosDeLoQueSeConfirma;

/// La confirmación común de lo que mueve plata: pide el segundo factor de [operacion] mostrando
/// a quién y cuánto, y devuelve la evidencia para mandarla con la operación.
///
/// `null` = la persona no confirmó: no hay que mandar nada. Un código incorrecto, vencido, los
/// demasiados intentos y no tener segundo factor se resuelven acá adentro. **No mueve plata**.
Future<String?> confirmarOperacion(
  BuildContext context, {
  required OperacionAConfirmar operacion,
  required String destinatario,
  required TextosDeLoQueSeConfirma textos,
}) => mostrarHojaDeMarca<String>(
  context,
  useSafeArea: true,
  builder: (_) => _HojaDelCodigo(
    operacion: operacion,
    destinatario: destinatario,
    textos: textos,
  ),
);

class _HojaDelCodigo extends ConsumerStatefulWidget {
  const _HojaDelCodigo({
    required this.operacion,
    required this.destinatario,
    required this.textos,
  });
  final OperacionAConfirmar operacion;
  final String destinatario;
  final TextosDeLoQueSeConfirma textos;

  @override
  ConsumerState<_HojaDelCodigo> createState() => _HojaDelCodigoState();
}

class _HojaDelCodigoState extends ConsumerState<_HojaDelCodigo> {
  late final _factor = segundoFactorDeOperacionProvider(widget.operacion);

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) => _pedirCodigo());
  }

  void _pedirCodigo() {
    if (mounted) ref.read(_factor.notifier).abrirDesafio();
  }

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final estado = ref.watch(_factor);
    final ahora = ref.watch(ahoraProvider);
    ref.listen(_factor, (antes, actual) {
      final evidencia = actual.evidencia;
      if (evidencia != null && antes?.evidencia == null) {
        Navigator.of(context).pop(evidencia);
      }
    });
    final op = widget.operacion;
    return PopScope(
      // Mientras se verifica no se cierra: el código se gasta igual.
      canPop: estado.fase != FaseDelSegundoFactor.verificando,
      child: Material(
        color: t.surface,
        borderRadius: const BorderRadius.vertical(
          top: Radius.circular(Radios.xl),
        ),
        child: SingleChildScrollView(
          padding: EdgeInsets.fromLTRB(
            Espacio.s5,
            Espacio.s5,
            Espacio.s5,
            Espacio.s4 + MediaQuery.viewInsetsOf(context).bottom,
          ),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              Text(
                op.proposito.muevePlata
                    ? '${TextosDePago.para} ${widget.destinatario}'
                    : widget.destinatario,
                textAlign: TextAlign.center,
                style: Tipo.cuerpoFuerte.copyWith(color: t.text),
              ),
              if (op.proposito.muevePlata) ...[
                const SizedBox(height: Espacio.s1),
                Text(
                  formatearMonto(monto: op.monto, moneda: op.moneda),
                  textAlign: TextAlign.center,
                  style: Tipo.cifraGrande.copyWith(color: t.text),
                ),
              ],
              const SizedBox(height: Espacio.s4),
              PanelDelSegundoFactor(
                estado: estado,
                textos: widget.textos,
                ahora: ahora,
                alConfirmar: (codigo) => ref
                    .read(_factor.notifier)
                    .verificar(
                      cuentaId: op.cuentaBilleteraId,
                      codigo: codigo,
                      ahora: ahora(),
                    ),
                alPedirOtroCodigo: _pedirCodigo,
                alCambiarElRetiro: () => Navigator.of(context).pop(),
                alActivarElFactor: () async {
                  await context.push('/identidad/segundo-factor');
                  _pedirCodigo();
                },
              ),
            ],
          ),
        ),
      ),
    );
  }
}
