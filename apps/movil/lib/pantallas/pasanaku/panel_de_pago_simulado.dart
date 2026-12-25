import 'package:aportaya_cliente_aportes/aportaya_cliente_aportes.dart';
import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/esqueleto.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'dominio/pago_simulado.dart';
import 'textos_de_pago_simulado.dart';

/// EJEC-18 · «Simular pago recibido», debajo del aporte registrado. Solo aparece si el
/// SERVIDOR dice que la orden de este pago está en la pasarela simulada (404 = no existe
/// en este entorno = nada que pintar). Cuatro estados: leyendo (esqueleto), sin nada
/// (vacío: no se dibuja), con datos (rótulo + estado + botón) y error accionable.
class PanelDePagoSimulado extends ConsumerWidget {
  const PanelDePagoSimulado({super.key, required this.pagoId});
  final String pagoId;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final lectura = ref.watch(pagoSimuladoProvider(pagoId));
    final aviso = ref.watch(simularAvisoDePagoProvider(pagoId));
    return lectura.when(
      skipLoadingOnRefresh: true,
      loading: () => const Esqueleto(filas: 2),
      error: (_, _) => Alerta(
        tono: Tono.error,
        titulo: TextosDePagoSimulado.rotulo,
        detalle: TextosDePagoSimulado.noSePudoLeer,
        accion: Boton(
          texto: TextosDePagoSimulado.reintentar,
          onPressed: () => ref.invalidate(pagoSimuladoProvider(pagoId)),
        ),
      ),
      data: (pago) => pago == null
          ? const SizedBox.shrink()
          : _Panel(
              pago: pago,
              enviando: aviso.isLoading || lectura.isRefreshing,
              fallo: aviso.hasError,
              simular: () => ref
                  .read(simularAvisoDePagoProvider(pagoId).notifier)
                  .simular(),
            ),
    );
  }
}

class _Panel extends StatelessWidget {
  const _Panel({
    required this.pago,
    required this.enviando,
    required this.fallo,
    required this.simular,
  });
  final PagoSimulado pago;
  final bool enviando;
  final bool fallo;
  final VoidCallback simular;

  @override
  Widget build(BuildContext context) {
    final estado = pago.estadoAviso;
    final confirmado = estado == PagoSimuladoEstadoAvisoEnum.PROCESADO;
    final detalle = switch (estado) {
      PagoSimuladoEstadoAvisoEnum.PROCESADO => TextosDePagoSimulado.confirmado,
      PagoSimuladoEstadoAvisoEnum.DESCARTADO => TextosDePagoSimulado.descartado,
      PagoSimuladoEstadoAvisoEnum.SIN_AVISO =>
        fallo
            ? TextosDePagoSimulado.noSePudoSimular
            : '${TextosDePagoSimulado.explicacion}\n'
                  '${TextosDePagoSimulado.esperandoAviso}',
    };
    return Alerta(
      // El rótulo dice «prueba» siempre; el tono acompaña al texto, nunca lo reemplaza.
      tono: confirmado
          ? Tono.ok
          : (fallo || estado == PagoSimuladoEstadoAvisoEnum.DESCARTADO)
          ? Tono.error
          : Tono.aviso,
      titulo: TextosDePagoSimulado.rotulo,
      detalle: detalle,
      accion: estado == PagoSimuladoEstadoAvisoEnum.SIN_AVISO
          ? Boton(
              texto: TextosDePagoSimulado.boton,
              variante: BotonVariante.secundario,
              expandido: true,
              cargando: enviando,
              onPressed: enviando ? null : simular,
            )
          : null,
    );
  }
}
