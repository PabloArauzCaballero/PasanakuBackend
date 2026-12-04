import 'dart:async';

import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../proveedores/sesion.dart';
import 'fotos_de_identidad.dart';
import 'modelo_alta.dart';

/// R-B-01 (REV-B del #590): si la sesión se cae en medio de la verificación desde
/// adentro de la app (carnet, fotos, prueba de vida), el alta se reiniciaba al
/// cambiar de generación de sesión y la persona perdía lo cargado: volvía a entrar
/// y empezaba de cero.
///
/// Se guarda en memoria lo hecho de la verificación (`ModoDelAlta.soloVerificacion`)
/// **de quien la estaba haciendo**, y se devuelve solo cuando vuelve a entrar **la
/// misma persona** (mismo `usuarioId`). Si entra otra, se descarta. No se escribe en
/// disco. **Las fotos no se guardan** (R-B-10): todo cierre de sesión las borra
/// ([FotosDeIdentidad]); al retomar se conservan los datos y se repiten las fotos.
class ResguardoDeVerificacion {
  String? _duenio;
  EstadoAlta? _guardado;

  /// Lo último del alta de [usuarioId]. Solo se guarda la verificación con avance.
  void recordar(String? usuarioId, EstadoAlta estado) {
    if (usuarioId == null || estado.modo != ModoDelAlta.soloVerificacion) {
      return;
    }
    _duenio = usuarioId;
    _guardado = estado.copiarCon(
      enviando: false,
      enviandoCodigo: false,
      capturas: const CapturasDelExpediente(),
    );
  }

  /// Al reconstruir el alta con la sesión nueva: lo guardado si es de [usuarioId];
  /// si no, el alta vacía (y lo de otra persona se descarta).
  EstadoAlta inicial(String? usuarioId) {
    final guardado = _guardado;
    if (usuarioId == null) return const EstadoAlta();
    if (guardado != null && _duenio == usuarioId) return guardado;
    olvidar(); // entró otra persona: lo de la anterior no se muestra
    return const EstadoAlta();
  }

  /// Al terminar la verificación (o abandonarla a propósito) no queda nada.
  void olvidar() {
    _duenio = null;
    _guardado = null;
  }
}

/// El arranque de `AltaNotifier.build` (R-B-01, R-B-10): sin sesión, borra las
/// fotos de identidad que hayan quedado; anota cada foto nueva y recuerda la
/// verificación de quien la hace; devuelve lo que corresponde retomar.
EstadoAlta inicioDelAlta(
  Ref ref,
  void Function(void Function(EstadoAlta?, EstadoAlta) oyente) escucharme,
) {
  final sesion = ref.read(sesionProvider);
  final usuario = sesion.usuarioIdActual;
  final resguardo = ref.read(resguardoDeVerificacionProvider);
  final fotos = ref.read(fotosDeIdentidadProvider);
  if (!sesion.activa) unawaited(fotos.borrarTodas());
  escucharme((_, estado) {
    resguardo.recordar(usuario, estado);
    unawaited(fotos.anotar(estado.capturas.porCara.values.map((c) => c.ruta)));
  });
  return resguardo.inicial(usuario);
}

/// No mira la generación de sesión a propósito: tiene que sobrevivir al cierre.
final resguardoDeVerificacionProvider = Provider<ResguardoDeVerificacion>(
  (_) => ResguardoDeVerificacion(),
);
