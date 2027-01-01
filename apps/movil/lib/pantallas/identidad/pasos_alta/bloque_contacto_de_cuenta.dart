import 'package:aportaya_diseno/atomos/campo.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';

import '../dominio/canales_de_verificacion.dart';
import '../dominio/estado_alta.dart';
import '../dominio/verificacion_celular.dart';
import '../textos.dart';
import '../textos_del_alta.dart';
import 'bloque_de_formulario.dart';
import 'canal_de_verificacion.dart';

/// Contacto del alta y canal de confirmación del correo.
class BloqueContactoDeCuenta extends ConsumerWidget {
  const BloqueContactoDeCuenta({
    super.key,
    required this.telefono,
    required this.correo,
    required this.focoTelefono,
    required this.focoCorreo,
    required this.errorTelefono,
    required this.errorCorreo,
    required this.onCambioTelefono,
    required this.onCambioCorreo,
  });

  static const prefijoBolivia = '+591';

  final TextEditingController telefono;
  final TextEditingController correo;
  final FocusNode focoTelefono;
  final FocusNode focoCorreo;
  final String? errorTelefono;
  final String? errorCorreo;
  final ValueChanged<String> onCambioTelefono;
  final ValueChanged<String> onCambioCorreo;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final datos = ref.watch(altaProvider.select((e) => e.datos));
    final canales =
        ref.watch(canalesDelAltaProvider).value ?? canalesDeVerificacionDelAlta;
    final porCelular = datos.canalVerificacion == porWhatsApp;
    final errorDelEnvio = porCelular ? ref.watch(celularProvider).error : null;
    return BloqueDeFormulario(
      icono: IconosDeMarca.contacto,
      titulo: 'Cómo te contactamos',
      hijos: [
        Campo(
          etiqueta: TextosIdentidad.telefono,
          controlador: telefono,
          foco: focoTelefono,
          icono: IconosDeMarca.celular,
          prefijo: prefijoBolivia,
          ejemplo: TextosDelAlta.ejemploTelefono,
          ayuda: TextosIdentidad.telefonoAyuda,
          error: errorTelefono,
          tipoDeTeclado: TextInputType.phone,
          formateadores: [
            FilteringTextInputFormatter.digitsOnly,
            LengthLimitingTextInputFormatter(8),
          ],
          onChanged: onCambioTelefono,
        ),
        if (!porCelular)
          Campo(
            etiqueta: TextosIdentidad.correo,
            controlador: correo,
            foco: focoCorreo,
            icono: IconosDeMarca.correo,
            ejemplo: TextosDelAlta.ejemploCorreo,
            ayuda: TextosIdentidad.correoAyuda,
            // Con letra grande, dos renglones cortan la frase.
            lineasDeAyuda: 4,
            error: errorCorreo,
            tipoDeTeclado: TextInputType.emailAddress,
            onChanged: onCambioCorreo,
          ),
        CanalDeVerificacion(
          canales: canales,
          valor: datos.canalVerificacion,
          onElegido: (canal) => ref
              .read(altaProvider.notifier)
              .actualizarDatos(datos.copiarCon(canalVerificacion: canal)),
        ),
        if (errorDelEnvio != null)
          Alerta(tono: Tono.error, titulo: errorDelEnvio),
      ],
    );
  }
}
