import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../dominio/cu11_segundo_factor_de_retiro.dart';
import '../../proveedores/sesion.dart';
import 'panel_del_segundo_factor.dart';

/// Conecta el panel del código (presentacional) con el notificador del segundo factor del retiro.
class PanelDelRetiroConectado extends ConsumerWidget {
  const PanelDelRetiroConectado({
    super.key,
    required this.cuentaId,
    required this.estado,
    required this.alPedirOtroCodigo,
  });

  final String cuentaId;
  final EstadoDelSegundoFactor estado;
  final VoidCallback alPedirOtroCodigo;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final ahora = ref.watch(relojDeSesionProvider);
    final factor = ref.read(segundoFactorDeRetiroProvider.notifier);
    return PanelDelSegundoFactor(
      estado: estado,
      ahora: ahora,
      alConfirmar: (codigo) =>
          factor.verificar(cuentaId: cuentaId, codigo: codigo, ahora: ahora()),
      alPedirOtroCodigo: alPedirOtroCodigo,
      alCambiarElRetiro: factor.reiniciar,
      alActivarElFactor: () => context.push('/identidad/segundo-factor'),
    );
  }
}

/// Lleva el panel del código a la vista (queda debajo del teclado de importe). Con movimiento reducido no se anima.
void llevarAlaVista(GlobalKey clave, bool Function() sigueMontado) {
  WidgetsBinding.instance.addPostFrameCallback((_) {
    final contexto = clave.currentContext;
    if (!sigueMontado() || contexto == null) return;
    final reducido = MediaQuery.of(contexto).disableAnimations;
    Scrollable.ensureVisible(
      contexto,
      duration: reducido ? Duration.zero : const Duration(milliseconds: 200),
      curve: Curves.easeOut,
    );
  });
}
