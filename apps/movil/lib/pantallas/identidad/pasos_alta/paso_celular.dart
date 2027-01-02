import 'dart:async';

import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/campo_o_t_p.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../dominio/estado_alta.dart';
import '../dominio/verificacion_celular.dart';
import '../textos.dart';
import '../textos_del_alta.dart';
import 'al_vencer.dart';
import 'bloque_de_formulario.dart';
import 'tarjeta_de_confianza.dart';

/// El paso del código cuando se eligió el celular (CU-01, ADR-100).
class PasoCelular extends ConsumerStatefulWidget {
  const PasoCelular({super.key});

  @override
  ConsumerState<PasoCelular> createState() => _PasoCelularState();
}

class _PasoCelularState extends ConsumerState<PasoCelular> {
  Timer? _reloj;
  var _faltan = 0;

  @override
  void initState() {
    super.initState();
    _contar(ref.read(celularProvider).espera);
  }

  void _contar(int segundos) {
    _reloj?.cancel();
    _faltan = segundos;
    if (segundos <= 0) return;
    _reloj = Timer.periodic(const Duration(seconds: 1), (reloj) {
      setState(() => _faltan--);
      if (_faltan <= 0) reloj.cancel();
    });
  }

  @override
  void dispose() {
    _reloj?.cancel();
    super.dispose();
  }

  Future<void> _confirmar(String codigo) async {
    if (await ref.read(celularProvider.notifier).confirmar(codigo) && mounted) {
      ref.read(altaProvider.notifier).confirmarCelular();
    }
  }

  void _usarCorreo() {
    final alta = ref.read(altaProvider.notifier);
    alta.atras();
    alta.actualizarDatos(
      ref.read(altaProvider).datos.copiarCon(canalVerificacion: 'CORREO'),
    );
  }

  @override
  Widget build(BuildContext context) {
    final estado = ref.watch(altaProvider);
    final celular = ref.watch(celularProvider);
    final t = Tokens.of(context);
    ref.listen(celularProvider.select((c) => c.envios), (_, _) {
      setState(() => _contar(ref.read(celularProvider).espera));
    });
    return Padding(
      padding: const EdgeInsets.all(Espacio.s4),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          BloqueDeFormulario(
            icono: IconosDeMarca.celular,
            titulo: TextosDelCelular.titulo,
            hijos: [
              Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  MergeSemantics(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.stretch,
                      children: [
                        const Text(TextosDelCelular.buscaEn),
                        Text(
                          celular.destino ?? estado.datos.telefono,
                          style: Theme.of(context).textTheme.titleMedium,
                        ),
                      ],
                    ),
                  ),
                  const SizedBox(height: Espacio.s4),
                  if (estado.codigoConfirmado)
                    AlVencer(
                      hasta: celular.venceEn,
                      alVencer: ref
                          .read(altaProvider.notifier)
                          .caducarConfirmacion,
                      child: const Text(TextosDelCelular.confirmado),
                    )
                  else
                    CampoOTP(
                      ejemplo: TextosDelAlta.ejemploCodigo,
                      error: celular.error,
                      onCompleto: _confirmar,
                    ),
                  const SizedBox(height: Espacio.s5),
                  Boton(
                    texto: celular.verificando
                        ? TextosIdentidad.verificandoCodigo
                        : TextosIdentidad.continuar,
                    variante: BotonVariante.primario,
                    expandido: true,
                    cargando: celular.verificando,
                    onPressed: estado.codigoConfirmado
                        ? () => ref.read(altaProvider.notifier).siguiente()
                        : null,
                  ),
                  const SizedBox(height: Espacio.s3),
                  Boton(
                    texto: celular.enviando
                        ? TextosIdentidad.enviandoCodigo
                        : TextosIdentidad.reenviarCodigo,
                    variante: BotonVariante.fantasma,
                    expandido: true,
                    cargando: celular.enviando,
                    onPressed:
                        _faltan > 0 ||
                            celular.verificando ||
                            estado.codigoConfirmado
                        ? null
                        : () => ref
                              .read(celularProvider.notifier)
                              .pedir(estado.datos.telefono, nuevo: true),
                  ),
                  if (_faltan > 0 && !estado.codigoConfirmado)
                    Text(
                      TextosDelCelular.reenviarEn(_faltan),
                      style: Tipo.ayuda.copyWith(color: t.text3),
                    ),
                  const SizedBox(height: Espacio.s3),
                  Boton(
                    texto: TextosDelCelular.usarCorreo,
                    variante: BotonVariante.fantasma,
                    expandido: true,
                    onPressed: _usarCorreo,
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
