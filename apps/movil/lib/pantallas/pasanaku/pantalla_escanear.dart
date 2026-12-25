import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/campo.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/moleculas/seccion.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:aportaya_diseno/organismos/pantalla_con_cabecera.dart';

import '../../dominio/cu12_cobro_por_qr.dart';
import '../../dominio/puertos/visor_qr.dart';
import '../../navegacion/acceso_a_rutas.dart' show rutaDeConfirmarPago;
import '../../navegacion/lectura_de_qr.dart';
import '../../proveedores/ajustes_del_sistema.dart';
import '../../proveedores/pagos_de_prueba.dart';
import '../../proveedores/visor_qr.dart';
import '../billetera/qr_de_negocio_de_prueba.dart';

import 'aviso_de_camara.dart';
import 'textos_invitacion.dart';
import 'visor_de_escaneo.dart';

/// El escáner de los QR de AportaYa: la invitación a un grupo y el cobro de un negocio.
/// **Solo lleva a la pantalla donde la persona confirma**: escanear no paga, no acredita ni
/// mueve nada. Lo que dice el QR no se guarda ni se registra, y el de un cobro no va en la URL.
/// Si la cámara no anda, se puede copiar y pegar el enlace o el código.
///
/// Con [paraPagar] (el «Pagar» de Inicio) los textos hablan del cobro; lee los mismos QR.
class PantallaEscanear extends ConsumerStatefulWidget {
  const PantallaEscanear({super.key, this.paraPagar = false});
  final bool paraPagar;

  @override
  ConsumerState<PantallaEscanear> createState() => _PantallaEscanearState();
}

class _PantallaEscanearState extends ConsumerState<PantallaEscanear> {
  final _cerrojo = CerrojoDeLectura();
  final _enlace = TextEditingController();
  String? _rechazo;

  /// El último QR leído no era una invitación: el marco se pone rojo hasta reabrir.
  bool _qrRechazado = false;
  ProblemaDeCamara? _problemaDeCamara;

  @override
  void dispose() {
    _enlace.dispose();
    super.dispose();
  }

  /// Un QR válido reemplaza esta pantalla (así la cámara se apaga); uno inválido se
  /// avisa una sola vez y se vuelve a abrir el cerrojo pasado un momento.
  void _alLeer(String texto) {
    if (!_cerrojo.tomar()) return;
    if (_abrir(texto)) return;
    setState(() {
      _rechazo = _motivoDe(texto, escaneado: true);
      _qrRechazado = true;
    });
    Future<void>.delayed(const Duration(seconds: 2), () {
      if (!mounted) return;
      _cerrojo.liberar();
      setState(() => _qrRechazado = false);
    });
  }

  void _usarEnlace() {
    if (_abrir(_enlace.text)) return;
    setState(() => _rechazo = _motivoDe(_enlace.text, escaneado: false));
  }

  /// Abre lo que dice el QR si es de AportaYa; `false` si no se reconoce.
  bool _abrir(String texto) {
    final cobro = cobroDesdeQr(texto);
    if (cobro != null) {
      ref.read(qrPorPagarProvider.notifier).tomar(cobro);
      // Esta pantalla está fuera de las pestañas y la confirmación vive en la de Inicio: se
      // vuelve a Inicio y se apila ahí, así «volver» deja a la persona en su billetera.
      GoRouter.of(context)
        ..go('/billetera/inicio')
        ..push(rutaDeConfirmarPago);
      return true;
    }
    final invitacion = rutaDeInvitacionDesdeQr(texto);
    if (invitacion == null) return false;
    context.pushReplacement(invitacion);
    return true;
  }

  String _motivoDe(String texto, {required bool escaneado}) =>
      esQrDeOtraRed(texto)
      ? TextosInvitacion.qrDeOtraRed
      : escaneado
      ? TextosInvitacion.escanearRechazo
      : TextosInvitacion.enlaceInvalido;

  /// El visor avisa que la cámara no anda. No se puede cambiar el estado en medio del
  /// `build`, así que se anota después del cuadro y el visor sale de la pantalla: el
  /// aviso ocupa su lugar (con el botón de ajustes a la vista, no dentro de una caja).
  Widget _alFallarLaCamara(ProblemaDeCamara problema) {
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (mounted && _problemaDeCamara != problema) {
        setState(() => _problemaDeCamara = problema);
      }
    });
    return const SizedBox.shrink();
  }

  String get _titulo => widget.paraPagar
      ? TextosInvitacion.tituloEscanearPagar
      : TextosInvitacion.tituloEscanear;

  @override
  Widget build(BuildContext context) {
    final construirVisor = ref.watch(visorQrProvider);
    return Scaffold(
      // Cabecera grande que se compacta al desplazar (ADR-053, H4.S2.M6).
      body: PantallaConCabecera(
        titulo: _titulo,
        cuerpo: SafeArea(
          top: false,
          child: SingleChildScrollView(
            padding: const EdgeInsets.all(Espacio.s4),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                Text(
                  widget.paraPagar
                      ? TextosInvitacion.escanearAyudaPagar
                      : TextosInvitacion.escanearAyuda,
                ),
                const SizedBox(height: Espacio.s3),
                if (_problemaDeCamara case final problema?)
                  AvisoDeCamara(
                    problema: problema,
                    alAbrirAjustes: () =>
                        ref.read(ajustesDelSistemaProvider).abrir(),
                  )
                else
                  VisorDeEscaneo(
                    etiqueta: _titulo,
                    rechazado: _qrRechazado,
                    visor: construirVisor(
                      alLeer: _alLeer,
                      problema: _alFallarLaCamara,
                    ),
                  ),
                if (_rechazo != null) ...[
                  const SizedBox(height: Espacio.s3),
                  Semantics(
                    liveRegion: true,
                    child: Alerta(titulo: _rechazo!, tono: Tono.error),
                  ),
                ],
                if (pagosDePruebaCompilados &&
                    widget.paraPagar &&
                    ref.watch(pagosDePruebaProvider)) ...[
                  const SizedBox(height: Espacio.s4),
                  QrDeNegocioDePrueba(alGenerar: _alLeer),
                ],
                const SizedBox(height: Espacio.s6),
                // La salida para cuando la cámara no sirve: aparte del visor, con su
                // propio título, para que no parezca parte del escaneo.
                const TituloDeSeccion(titulo: TextosInvitacion.sinCamaraTitulo),
                Tarjeta(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.stretch,
                    children: [
                      Campo(
                        etiqueta: TextosInvitacion.pegarEnlaceEtiqueta,
                        controlador: _enlace,
                        tipoDeTeclado: TextInputType.url,
                        onSubmitted: (_) => _usarEnlace(),
                      ),
                      const SizedBox(height: Espacio.s3),
                      Boton(
                        texto: TextosInvitacion.usarEnlace,
                        variante: BotonVariante.secundario,
                        expandido: true,
                        onPressed: _usarEnlace,
                      ),
                    ],
                  ),
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}
