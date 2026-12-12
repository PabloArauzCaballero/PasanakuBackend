import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../navegacion/invitacion_pendiente.dart';
import 'pantalla_unirse.dart';

/// Destino de `volver` tras ingresar con una invitación (SEG-005): recupera el código
/// del almacén seguro y muestra la invitación. Sin código guardado, va al inicio.
class PantallaUnirsePendiente extends ConsumerStatefulWidget {
  const PantallaUnirsePendiente({super.key});

  @override
  ConsumerState<PantallaUnirsePendiente> createState() => _Estado();
}

class _Estado extends ConsumerState<PantallaUnirsePendiente> {
  String? _codigo;
  bool _leido = false;

  @override
  void initState() {
    super.initState();
    _leer();
  }

  Future<void> _leer() async {
    final almacen = ref.read(invitacionPendienteProvider);
    final codigo = await almacen.leer();
    if (codigo != null) await almacen.olvidar();
    if (!mounted) return;
    if (codigo == null) {
      context.go('/billetera/inicio');
      return;
    }
    setState(() {
      _codigo = codigo;
      _leido = true;
    });
  }

  @override
  Widget build(BuildContext context) {
    final codigo = _codigo;
    if (!_leido || codigo == null) {
      return const Scaffold(body: Center(child: CircularProgressIndicator()));
    }
    return PantallaUnirse(key: ValueKey(codigo), codigo: codigo);
  }
}
