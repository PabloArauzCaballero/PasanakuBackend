import 'dart:async';

import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'modelo_alta.dart';

/// R-B-01 (REV-B del #590): si la sesión se cae en medio de la verificación desde
/// adentro de la app (carnet, fotos, prueba de vida), el alta se reiniciaba al
/// cambiar de generación de sesión y la persona perdía lo cargado: volvía a entrar
/// y empezaba de cero.
///
/// Se guarda en memoria lo hecho de la verificación (`ModoDelAlta.soloVerificacion`)
/// **de quien la estaba haciendo**, y se devuelve solo cuando vuelve a entrar **la
/// misma persona** (mismo `usuarioId`). Si entra otra, se descarta. No se escribe en
/// disco: matar la app lo borra, como antes.
class ResguardoDeVerificacion {
  String? _duenio;
  EstadoAlta? _guardado;

  /// Lo último del alta de [usuarioId]. Solo se guarda la verificación con avance.
  void recordar(String? usuarioId, EstadoAlta estado) {
    if (usuarioId == null || estado.modo != ModoDelAlta.soloVerificacion) {
      return;
    }
    _duenio = usuarioId;
    _guardado = estado.copiarCon(enviando: false, enviandoCodigo: false);
  }

  /// Al reconstruir el alta con la sesión nueva: lo guardado si es de [usuarioId];
  /// si no, el alta vacía (y lo de otra persona se descarta).
  EstadoAlta inicial(String? usuarioId) {
    final guardado = _guardado;
    if (usuarioId == null) return const EstadoAlta();
    if (guardado != null && _duenio == usuarioId) return guardado;
    // Entró otra persona: lo de la anterior no se muestra ni queda en el teléfono.
    if (guardado != null) {
      unawaited(guardado.capturas.eliminarArchivosLocales());
    }
    olvidar();
    return const EstadoAlta();
  }

  /// Al terminar la verificación (o abandonarla a propósito) no queda nada.
  void olvidar() {
    _duenio = null;
    _guardado = null;
  }
}

/// No mira la generación de sesión a propósito: tiene que sobrevivir al cierre.
final resguardoDeVerificacionProvider = Provider<ResguardoDeVerificacion>(
  (_) => ResguardoDeVerificacion(),
);
