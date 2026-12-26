import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/campo.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../continuar_alta.dart';
import '../dominio/canales_de_verificacion.dart';
import '../dominio/estado_alta.dart';
import '../dominio/validaciones.dart';
import '../textos.dart';
import '../textos_del_alta.dart';
import 'tarjeta_de_confianza.dart';

/// «Continuar mi registro»: solo el correo (pedido de Pablo, 2026-12-03).
///
/// Un toque manda el código y lleva a confirmarlo; al confirmarlo, el servidor
/// devuelve el borrador y el alta salta al paso pendiente con lo cargado
/// (`AltaNotifier.confirmarCodigoCorreo`). Sin código no se abre nada: el borrador
/// tiene documento y datos de alguien (regla 90). El servidor no dice si el correo ya
/// tiene una cuenta terminada (F1.L4.M13): en ese caso no hay borrador que retomar y el código no llega; el paso del
/// código ofrece iniciar sesión.
class PasoRetomarAlta extends ConsumerStatefulWidget {
  const PasoRetomarAlta({super.key});

  @override
  ConsumerState<PasoRetomarAlta> createState() => _PasoRetomarAltaState();
}

class _PasoRetomarAltaState extends ConsumerState<PasoRetomarAlta> {
  late final _correo = TextEditingController(
    text: ref.read(altaProvider).datos.correo,
  );
  final _foco = FocusNode();
  var _intentado = false;
  @override
  void dispose() {
    _correo.dispose();
    _foco.dispose();
    super.dispose();
  }

  Future<void> _enviar() async {
    setState(() => _intentado = true);
    if (errorCorreo(_correo.text) != null) {
      _foco.requestFocus();
      return;
    }
    final alta = ref.read(altaProvider.notifier);
    alta.actualizarDatos(
      ref
          .read(altaProvider)
          .datos
          .copiarCon(
            correo: _correo.text.trim(),
            canalVerificacion: canalesDeVerificacionDelAlta.single,
          ),
    );
    // Sin `nuevo`: un segundo toque con la misma clave de idempotencia devuelve la
    // misma verificación y no manda otro correo ni gasta el tope por hora.
    final enviado = await alta.solicitarCodigoCorreo();
    if (!mounted) return;
    // F1.L4.M13: el servidor responde igual exista o no una cuenta con ese correo (a la persona dueña se le
    // avisa por correo): el camino es siempre el código. El paso del código ofrece «Ya tengo una cuenta».
    if (enviado) alta.siguiente();
  }

  @override
  Widget build(BuildContext context) {
    final alta = ref.watch(altaProvider);
    return Padding(
      padding: const EdgeInsets.all(Espacio.s4),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          const AvisoDeContinuarAlta(),
          Campo(
            etiqueta: TextosIdentidad.correo,
            controlador: _correo,
            foco: _foco,
            icono: IconosDeMarca.correo,
            ejemplo: TextosDelAlta.ejemploCorreo,
            ayuda: TextosIdentidad.correoAyuda,
            // Con letra grande, dos renglones cortan la frase.
            lineasDeAyuda: 4,
            error: _intentado ? errorCorreo(_correo.text) : null,
            tipoDeTeclado: TextInputType.emailAddress,
          ),
          const SizedBox(height: Espacio.s5),
          Boton(
            texto: TextosContinuarAlta.enviarCodigo,
            variante: BotonVariante.primario,
            expandido: true,
            cargando: alta.enviandoCodigo,
            // Bloqueado mientras se envía: sin doble envío (regla 95.3.4).
            onPressed: alta.enviandoCodigo ? null : _enviar,
          ),
          const SizedBox(height: Espacio.s4),
          const TarjetaDeConfianza(),
        ],
      ),
    );
  }
}
