import 'package:aportaya_diseno/atomos/campo_o_t_p.dart';
import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../dominio/estado_alta.dart';
import '../textos.dart';
import '../textos_del_alta.dart';
import '../dominio/vigencia_del_contacto.dart';
import 'al_vencer.dart';
import 'bloque_de_formulario.dart';
import 'paso_celular.dart';
import 'tarjeta_de_confianza.dart';

/// Paso de confirmación del correo con un código de seis dígitos (CU-01, flujo 1).
/// La validez del código la decide el servidor; acá solo se junta el dato.
class PasoCorreo extends ConsumerWidget {
  const PasoCorreo({super.key});

  /// El destino enmascarado mientras llega la respuesta del servidor.
  static String _aDonde(DatosPersonales datos) {
    if (datos.canalVerificacion == 'CORREO') {
      final partes = datos.correo.split('@');
      final nombre = partes.first;
      final visible = nombre.length <= 2 ? nombre : nombre.substring(0, 2);
      final dominio = partes.length > 1 ? '@${partes.last}' : '';
      return '$visible•••$dominio';
    }
    final telefono = datos.telefono;
    final ultimos = telefono.length >= 2
        ? telefono.substring(telefono.length - 2)
        : telefono;
    return '+591 •••••• $ultimos';
  }

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final estado = ref.watch(altaProvider);
    if (estado.datos.canalVerificacion == 'WHATSAPP') {
      return const PasoCelular();
    }
    final t = Tokens.of(context);
    final porSms = estado.datos.canalVerificacion != 'CORREO';
    return Padding(
      padding: const EdgeInsets.all(Espacio.s4),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          BloqueDeFormulario(
            icono: IconosDeMarca.correo,
            titulo: TextosDelCodigoDeAlta.titulo,
            hijos: [
              Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  // El destino y el aviso de spam, juntos y en un solo anuncio para el lector.
                  MergeSemantics(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.stretch,
                      children: [
                        Text(
                          porSms
                              ? TextosDelCodigoDeAlta.buscaEnSms
                              : TextosDelCodigoDeAlta.buscaEn,
                        ),
                        Text(
                          estado.destinoVerificacion ?? _aDonde(estado.datos),
                          style: Theme.of(context).textTheme.titleMedium,
                        ),
                        const SizedBox(height: Espacio.s2),
                        const Text(TextosDelCodigoDeAlta.revisaSpam),
                      ],
                    ),
                  ),
                  const SizedBox(height: Espacio.s4),
                  // F1.L4.M13: el servidor no dice si el correo ya tiene cuenta; el bloque es igual para todos.
                  // En una línea si entra; con letra grande o pantalla angosta, en dos.
                  Wrap(
                    alignment: WrapAlignment.spaceBetween,
                    crossAxisAlignment: WrapCrossAlignment.center,
                    spacing: Espacio.s3,
                    runSpacing: Espacio.s2,
                    children: [
                      Text(
                        TextosDelCodigoDeAlta.yaTenesCuenta,
                        style: Theme.of(context).textTheme.titleSmall,
                      ),
                      Boton(
                        texto: TextosIdentidad.yaTengoCuenta,
                        onPressed: () => context.go('/ingreso'),
                      ),
                    ],
                  ),
                  const SizedBox(height: Espacio.s4),
                  CampoOTP(
                    ejemplo: TextosDelAlta.ejemploCodigo,
                    error: estado.errorCodigo?.isEmpty == true
                        ? null
                        : estado.errorCodigo,
                    onCompleto: (codigo) => ref
                        .read(altaProvider.notifier)
                        .confirmarCodigoCorreo(codigo),
                  ),
                  if (estado.codigoConfirmado)
                    AlVencer(
                      hasta: ref.read(vigenciaDelCorreoProvider).hasta,
                      alVencer: ref
                          .read(altaProvider.notifier)
                          .caducarConfirmacion,
                      child: const SizedBox.shrink(),
                    ),
                  const SizedBox(height: Espacio.s5),
                  Boton(
                    texto: estado.verificandoCodigo
                        ? TextosIdentidad.verificandoCodigo
                        : TextosIdentidad.continuar,
                    variante: BotonVariante.primario,
                    expandido: true,
                    cargando: estado.verificandoCodigo,
                    onPressed: estado.codigoConfirmado
                        ? () => ref.read(altaProvider.notifier).siguiente()
                        : null,
                  ),
                  const SizedBox(height: Espacio.s3),
                  Boton(
                    texto: estado.enviandoCodigo
                        ? TextosIdentidad.enviandoCodigo
                        : TextosIdentidad.reenviarCodigo,
                    variante: BotonVariante.fantasma,
                    expandido: true,
                    cargando: estado.enviandoCodigo,
                    onPressed: estado.verificandoCodigo
                        ? null
                        : () => ref
                              .read(altaProvider.notifier)
                              .solicitarCodigoCorreo(nuevo: true),
                  ),
                  const SizedBox(height: Espacio.s3),
                  Text(
                    TextosIdentidad.codigoNoLlega,
                    style: Tipo.ayuda.copyWith(color: t.text3),
                  ),
                ],
              ),
            ],
          ),
          const SizedBox(height: Espacio.s4),
          const TarjetaDeConfianza(),
        ],
      ),
    );
  }
}
