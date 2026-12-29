import 'dart:async';

import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'entrega_de_archivo.dart';
import 'sesion.dart';

/// Lo que se dejó para compartir (un extracto) es de la persona: se borra al quedar sin sesión,
/// la cierre ella, venza o la rechace el servidor.
void borrarLoCompartidoAlQuedarSinSesion(Ref ref, Sesion sesion) {
  sesion.addListener(() {
    if (sesion.estado != EstadoDeSesion.anonima) return;
    unawaited(
      Future(
        () => ref.read(entregaDeArchivoProvider).descartar(),
      ).catchError((Object _) {}),
    );
  });
}
