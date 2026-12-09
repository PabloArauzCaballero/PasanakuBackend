import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/campo.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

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
/// tiene documento y datos de alguien (regla 90). Si el correo ya tiene una cuenta
/// terminada, el camino es iniciar sesión, no retomar.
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
  var _correoConCuenta = false;

  @override
  void dispose() {
    _correo.dispose();
    _foco.dispose();
    super.dispose();
  }

  Future<void> _enviar() async {
    setState(() {
      _intentado = true;
      _correoConCuenta = false;
    });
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
    if (enviado) {
      alta.siguiente();
    } else if (alta.correoConCuenta) {
      // El aviso de abajo ya lo explica y ofrece la salida; el rojo genérico de
      // arriba sobra (cualquier cambio de estado lo limpia).
      alta.actualizarDatos(ref.read(altaProvider).datos);
      setState(() => _correoConCuenta = true);
    }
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
            error: _intentado ? errorCorreo(_correo.text) : null,
            tipoDeTeclado: TextInputType.emailAddress,
            onChanged: (_) => setState(() => _correoConCuenta = false),
          ),
          if (_correoConCuenta) ...[
            const SizedBox(height: Espacio.s4),
            Alerta(
              tono: Tono.info,
              titulo: TextosContinuarAlta.cuentaExistenteTitulo,
              detalle: TextosContinuarAlta.cuentaExistenteDetalle,
              accion: TextButton(
                onPressed: () => context.go('/ingreso'),
                child: const Text(TextosContinuarAlta.iniciarSesion),
              ),
            ),
          ],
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
