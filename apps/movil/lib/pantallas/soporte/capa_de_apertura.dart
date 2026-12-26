import 'dart:async';

import 'package:aportaya_diseno/moviles/apertura_de_marca.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../dominio/cliente.dart';
import '../../dominio/toques_de_campana.dart';
import '../../navegacion/abridor_de_avisos.dart';
import '../../navegacion/abrir_destino.dart';
import '../../proveedores/avisos_push.dart';
import '../../proveedores/sesion.dart';
import '../notificaciones/proveedor_bandeja.dart';

/// Apertura de marca y listener de avisos push por encima del router.
///
/// Al pasar la sesión a activa pide el token de avisos (permiso + registro en el
/// backend, `AvisosPushFirebase`). Sin sesión no se pide permiso: no hay a quién
/// asociar el dispositivo. Si falla, la app sigue igual: la bandeja es la verdad.
class CapaDeApertura extends ConsumerStatefulWidget {
  const CapaDeApertura({
    super.key,
    required this.child,
    required this.enrutador,
  });

  final Widget child;
  final GoRouter enrutador;

  @override
  ConsumerState<CapaDeApertura> createState() => _CapaDeAperturaState();
}

class _CapaDeAperturaState extends ConsumerState<CapaDeApertura> {
  bool _mostrando = true;
  Timer? _respaldo;
  AbridorDeAvisos? _avisos;
  ToquesDeCampana? _campanas;
  AppLifecycleListener? _alVolver;
  Sesion? _sesion;
  bool _tokenPedido = false;

  @override
  void initState() {
    super.initState();
    _avisos = AbridorDeAvisos(
      toques: ref.read(avisosPushProvider).toques,
      abrir: (ruta) => abrirDestino(widget.enrutador, ruta),
    )..iniciar();
    _campanas = ToquesDeCampana(
      toques: ref.read(avisosPushProvider).campanasTocadas,
      dio: () => ref.read(dioProvider),
    )..iniciar();
    // La campana se pone al día al volver a la app: el aviso pudo llegar sin que suene nada.
    _alVolver = AppLifecycleListener(
      onResume: () => ref.invalidate(bandejaProvider),
    );
    final sesion = ref.read(sesionProvider)..addListener(_alCambiarLaSesion);
    _sesion = sesion;
    _alCambiarLaSesion();
    _respaldo = Timer(const Duration(seconds: 2), _ocultar);
  }

  /// Una vez por sesión activa: al salir se rearma para la próxima.
  void _alCambiarLaSesion() {
    final activa = _sesion?.activa ?? false;
    _campanas?.conSesion(activa: activa);
    if (!activa) {
      _tokenPedido = false;
      return;
    }
    if (_tokenPedido) return;
    _tokenPedido = true;
    unawaited(ref.read(avisosPushProvider).token());
  }

  void _ocultar() {
    _respaldo?.cancel();
    if (!mounted || !_mostrando) return;
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (!mounted || !_mostrando) return;
      setState(() => _mostrando = false);
    });
  }

  @override
  void dispose() {
    _respaldo?.cancel();
    _avisos?.detener();
    _campanas?.detener();
    _alVolver?.dispose();
    _sesion?.removeListener(_alCambiarLaSesion);
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => Stack(
    children: [
      widget.child,
      if (_mostrando)
        Positioned.fill(child: AperturaDeMarca(alTerminar: _ocultar)),
    ],
  );
}
