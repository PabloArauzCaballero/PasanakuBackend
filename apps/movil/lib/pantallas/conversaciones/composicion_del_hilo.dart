import 'dart:async';

import 'package:aportaya_diseno/moviles/mostrar_snackbar.dart';
import 'package:aportaya_diseno/organismos/chat/barra_de_composicion.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../proveedores/ajustes_del_sistema.dart';
import '../identidad/dominio/camara_identidad.dart';
import 'dominio/control_de_grabacion.dart';
import 'estado/envio_de_adjuntos.dart';
import 'estado/envios.dart';
import 'estado/hilo.dart';
import 'estado/proveedores.dart';
import 'presentacion/aviso_de_permiso.dart';
import 'presentacion/hoja_de_adjuntos.dart';
import 'presentacion/resumen.dart';
import 'textos.dart';

/// Contenedor de la barra de composición: texto por la cola, fotos e instantáneas
/// (subir → enviar), audio (mantener, soltar, deslizar; tope 5 min) y ubicación.
class ComposicionDelHilo extends ConsumerStatefulWidget {
  const ComposicionDelHilo({
    super.key,
    required this.conversacionId,
    this.alPedirUbicacion,
    this.leerBytes = leerArchivo,
  });

  final String conversacionId;
  final VoidCallback? alPedirUbicacion;
  final LeerBytes leerBytes;

  @override
  ConsumerState<ComposicionDelHilo> createState() => _Estado();
}

class _Estado extends ConsumerState<ComposicionDelHilo> {
  late final TextEditingController _texto;
  late final ControlDeGrabacion _grabacion;
  StreamSubscription<Duration>? _tic;
  Duration? _transcurrido;

  @override
  void initState() {
    super.initState();
    // El borrador sobrevive a salir del hilo (R0 #4, regla 95.3.3).
    final borrador = ref.read(borradorProvider(widget.conversacionId).notifier);
    _texto = TextEditingController(
      text: ref.read(borradorProvider(widget.conversacionId)),
    )..addListener(() => borrador.fijar(_texto.text));
    _grabacion = ControlDeGrabacion(
      ref.read(grabadoraDeAudioProvider),
      alTope: (a) => _enviarAudio(a),
    );
    _tic = _grabacion.transcurrido.listen(
      (d) => setState(() => _transcurrido = d),
    );
  }

  @override
  void dispose() {
    unawaited(_tic?.cancel());
    unawaited(_grabacion.cerrar());
    _texto.dispose();
    super.dispose();
  }

  Hilo get _hilo => ref.read(hiloProvider(widget.conversacionId).notifier);

  void _enviarTexto() {
    final t = _texto.text.trim();
    if (t.isEmpty) return;
    _texto.clear();
    unawaited(_hilo.cola.enviar(tipo: TipoMensaje.texto, texto: t));
  }

  Future<void> _subir(AdjuntoPorEnviar a) async {
    final api = ref.read(apiDeConversacionesProvider);
    final f = await enviarAdjunto(api, _hilo.cola, a);
    if (f == null || !mounted) return;
    mostrarSnackbar(
      context,
      f.mensaje,
      accion: f.motivo.reintentable ? TextosDelChat.reintentar : null,
      onAccion: () => _subir(a),
    );
  }

  Future<void> _adjuntar() async {
    final origen = await elegirAdjunto(context);
    if (origen == null) return;
    if (origen == OrigenDeAdjunto.ubicacion) {
      return widget.alPedirUbicacion?.call();
    }
    final camara = ref.read(camaraProvider);
    if (origen == OrigenDeAdjunto.camara && !await _hayPermisoDeCamara()) {
      return;
    }
    // `esDocumento: true` es lo único del puerto que elige la cámara trasera: la
    // foto de un chat es de lo que tenés enfrente, no un selfi.
    final ruta = origen == OrigenDeAdjunto.camara
        ? await camara.capturar(esDocumento: true)
        : await camara.elegirDeLasFotos();
    if (ruta == null) return;
    await _subir(
      AdjuntoPorEnviar(
        tipo: origen == OrigenDeAdjunto.camara
            ? TipoMensaje.instantanea
            : TipoMensaje.imagen,
        bytes: await widget.leerBytes(ruta),
        nombre: nombreDeFoto(ruta),
      ),
    );
  }

  /// Pide la cámara; si se negó, explica y ofrece Ajustes (el sistema no vuelve a
  /// preguntar) o seguir con una foto de la galería.
  Future<bool> _hayPermisoDeCamara() async {
    if (await ref.read(permisoDeCamaraProvider).concedido()) return true;
    if (!mounted) return false;
    final ir = await avisarPermiso(
      context,
      titulo: TextosDelChat.sinCamara,
      explicacion: TextosDelChat.sinCamaraDetalle,
    );
    if (ir) await ref.read(ajustesDelSistemaProvider).abrir();
    return false;
  }

  Future<void> _empezar() async {
    final r = await _grabacion.empezar();
    if (!mounted) return;
    if (r is SinPermisoDeMicrofono) {
      final ir = await avisarPermiso(
        context,
        titulo: TextosDelChat.sinMicrofono,
        explicacion: TextosDelChat.sinMicrofonoDetalle,
      );
      if (ir) await ref.read(ajustesDelSistemaProvider).abrir();
      return;
    }
    setState(() => _transcurrido = Duration.zero);
  }

  Future<void> _terminar() async {
    final r = await _grabacion.terminar();
    setState(() => _transcurrido = null);
    if (r is AudioListo) await _enviarAudio(r);
  }

  Future<void> _enviarAudio(AudioListo r) async {
    if (mounted) setState(() => _transcurrido = null);
    await _subir(
      AdjuntoPorEnviar(
        tipo: TipoMensaje.audio,
        bytes: r.audio.bytes,
        nombre: r.audio.nombre,
        duracionMs: r.audio.duracionMs,
      ),
    );
  }

  Future<void> _cancelar() async {
    await _grabacion.cancelar();
    setState(() => _transcurrido = null);
  }

  @override
  Widget build(BuildContext context) {
    // «Editar» en una burbuja fallida devuelve el texto al campo.
    ref.listen(borradorProvider(widget.conversacionId), (_, texto) {
      if (_texto.text != texto) _texto.text = texto;
    });
    final hilo = ref.watch(hiloProvider(widget.conversacionId)).value;
    final t = _transcurrido;
    return BarraDeComposicion(
      controlador: _texto,
      habilitada: hilo != null && !hilo.conversacion.bloqueada,
      grabando: t != null,
      duracion: TextosDelChat.grabando(duracionCorta(t?.inMilliseconds ?? 0)),
      onEnviar: _enviarTexto,
      onAdjuntar: _adjuntar,
      onEmpezarGrabacion: _empezar,
      onTerminarGrabacion: _terminar,
      onCancelarGrabacion: _cancelar,
    );
  }
}
