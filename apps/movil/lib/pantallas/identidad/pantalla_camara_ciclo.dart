part of 'pantalla_camara.dart';

/// Tomar la foto e ir y volver de segundo plano con la cámara abierta. El plugin no
/// suelta ni reabre el sensor solo: sin esto, al volver el visor quedaba congelado,
/// y si la foto fallaba el botón quedaba cargando para siempre (alta trabada al
/// volver, 2026-12-03). Vive aparte para que ningún archivo pase de 200 líneas.
extension _CicloDeVidaDeLaCamara on _PantallaDeCamaraState {
  /// `hidden`/`paused` y no `inactive`: el diálogo de permiso o el centro de control
  /// también ponen la app en `inactive` sin que se vaya.
  AppLifecycleListener _escucharCicloDeVida() =>
      AppLifecycleListener(onHide: _alIrse, onResume: _alVolver);

  void _alIrse() {
    if (!_lista || _enPausa) return;
    _enPausa = true;
    _actualizar(() => _lista = false);
    _camara.liberar();
  }

  Future<void> _alVolver() async {
    if (!_enPausa) return;
    _enPausa = false;
    await _camara.iniciar(frontal: !widget.cara.esDocumento);
    if (!mounted || _enPausa) return;
    _actualizar(() {
      _lista = true;
      _tomando = false;
    });
  }

  Future<void> _tomarFoto() async {
    _actualizar(() {
      _tomando = true;
      _rechazo = null;
    });
    final EvaluacionDeCaptura evaluacion;
    try {
      final ruta = await _camara.tomarFoto();
      evaluacion = await evaluarCapturaDesdeArchivo(
        ruta,
        recortadaAlCarnet: false,
      );
    } on Object {
      // El sensor se soltó (la app se fue) o falló: se puede volver a intentar.
      if (mounted) {
        _actualizar(() {
          _tomando = false;
          _rechazo = _enPausa ? null : TextosDeCaptura.fotoFallida;
        });
      }
      return;
    }
    if (!mounted) return;
    if (evaluacion.rechazo != null) {
      _actualizar(() {
        _tomando = false;
        _rechazo = evaluacion.rechazo;
        if (widget.cara.esDocumento) {
          _capturaRechazada = evaluacion.captura;
        }
      });
      return;
    }
    Navigator.of(context).pop(evaluacion.captura);
  }
}
