part of 'controlador_prueba_de_vida.dart';

/// Ir y volver de segundo plano con la cámara abierta. El plugin no suelta ni reabre
/// el sensor solo: sin esto, al volver el visor quedaba congelado y la pose no
/// avanzaba nunca (alta trabada al volver, 2026-12-03). Vive aparte para que ningún
/// archivo pase de 200 líneas; es parte de la misma clase.
extension _CicloDeVidaDeLaPrueba on ControladorPruebaDeVida {
  /// `hidden`/`paused` y no `inactive`: el diálogo de permiso o el centro de control
  /// también ponen la app en `inactive` sin que se vaya.
  AppLifecycleListener _escucharCicloDeVida() => AppLifecycleListener(
    onHide: () => unawaited(pausar()),
    onResume: () => unawaited(reanudar()),
  );

  /// Al irse la app: suelta el sensor y corta el reloj de la pose.
  Future<void> pausar() async {
    if (_cerrado || _enPausa || !camaraLista) return;
    _enPausa = true;
    _ticker?.cancel();
    camaraLista = false;
    _avisar();
    await _camara.dejarDeEscuchar();
    await _camara.liberar();
  }

  /// Al volver: reabre el sensor y repite la pose en curso desde el principio. Lo ya
  /// capturado se conserva.
  Future<void> reanudar() async {
    if (_cerrado || !_enPausa) return;
    _enPausa = false;
    if (finalizada) return;
    await _camara.iniciar(frontal: true, conDeteccion: true);
    if (_cerrado || _enPausa) return;
    camaraLista = true;
    tomando = false;
    _avisar();
    await _empezarPose();
  }

  Future<void> _reanudarPose() async {
    if (_enPausa) return;
    _ciclo = CicloDePose(inicio: _ahora(), hayDetector: true);
    _juez = JuezDePose(pose);
    _iniciarTicker();
    final hayDetector = await _camara.escucharRostros(_alLeer);
    if (_cerrado) return;
    _ciclo?.hayDetector = hayDetector;
  }
}
