import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/campo_contrasena.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/moleculas/referencia_de_error.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:flutter/material.dart';

import '../textos.dart';
import '../textos_del_alta.dart';
import 'bloque_de_formulario.dart';

/// Clave y envío del código de confirmación del correo.
///
/// H6 (2026-12-04): la contraseña se escribe **dos veces**, cada campo con su ojo.
/// Pablo lo pidió textual («debe pedir repetir la contraseña y mostrarlas dos
/// veces»); revierte la decisión del 2026-10-30 de pedirla una sola vez. El error de
/// la repetición va en su propio campo, no en el de arriba.
class BloqueClaveDeCuenta extends StatelessWidget {
  const BloqueClaveDeCuenta({
    super.key,
    required this.clave,
    required this.focoClave,
    required this.repetida,
    required this.focoRepetida,
    required this.errorClave,
    required this.errorRepetida,
    required this.errorRemoto,
    required this.trazaId,
    required this.errorCodigo,
    required this.cargando,
    required this.onCambioClave,
    required this.onCambioRepetida,
    required this.onContinuar,
  });

  final TextEditingController clave;
  final FocusNode focoClave;
  final TextEditingController repetida;
  final FocusNode focoRepetida;
  final String? errorClave;
  final String? errorRepetida;
  final String? errorRemoto;
  final String? trazaId;
  final String? errorCodigo;
  final bool cargando;
  final ValueChanged<String> onCambioClave;
  final ValueChanged<String> onCambioRepetida;
  final VoidCallback onContinuar;

  @override
  Widget build(BuildContext context) => Column(
    crossAxisAlignment: CrossAxisAlignment.stretch,
    children: [
      BloqueDeFormulario(
        icono: IconosDeMarca.candado,
        titulo: 'Cómo entrás',
        hijos: [
          Text(
            TextosDelAlta.claveIntro,
            style: Tipo.cuerpoChico.copyWith(color: Tokens.of(context).text2),
          ),
          Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              CampoContrasena(
                etiqueta: TextosDelAlta.claveNueva,
                controlador: clave,
                foco: focoClave,
                // UX-M-23: la regla vive solo en la ayuda.
                ayuda: TextosDelAlta.claveAyuda,
                error: errorRemoto ?? errorClave,
                onChanged: onCambioClave,
              ),
              if (errorRemoto != null) ReferenciaDeError(trazaId: trazaId),
            ],
          ),
          CampoContrasena(
            etiqueta: TextosDelAlta.claveRepetida,
            controlador: repetida,
            foco: focoRepetida,
            ayuda: TextosDelAlta.claveRepetidaAyuda,
            queMuestraElOjo: TextosDelAlta.claveRepetidaOjo,
            error: errorRepetida,
            onChanged: onCambioRepetida,
          ),
        ],
      ),
      const SizedBox(height: Espacio.s4),
      const Alerta(
        tono: Tono.info,
        titulo: TextosDelAlta.claveAvisoTitulo,
        detalle: TextosDelAlta.claveAvisoDetalle,
      ),
      if (errorCodigo != null) ...[
        const SizedBox(height: Espacio.s4),
        Alerta(tono: Tono.error, titulo: errorCodigo!),
        ReferenciaDeError(trazaId: trazaId),
      ],
      const SizedBox(height: Espacio.s5),
      Boton(
        texto: TextosIdentidad.continuar,
        variante: BotonVariante.primario,
        expandido: true,
        cargando: cargando,
        onPressed: onContinuar,
      ),
    ],
  );
}
