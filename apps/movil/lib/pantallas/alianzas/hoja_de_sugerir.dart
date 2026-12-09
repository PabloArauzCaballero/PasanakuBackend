import 'package:aportaya_cliente_publicidad/aportaya_cliente_publicidad.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/moleculas/chips_de_filtro.dart';
import 'package:aportaya_diseno/moleculas/estrellas.dart';
import 'package:aportaya_diseno/moviles/hoja_de_confirmacion.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'campo_de_resena.dart';
import 'dominio/cu142_sugerir_al_socio.dart';
import 'dominio/errores_de_la_tienda.dart';
import 'hoja_de_calificar.dart' show mensajeDeError;
import 'mostrar_hoja.dart';
import 'textos_de_mis_compras.dart';

/// La hoja «Sugerile algo» (CU-142, H1.S5.M5): sobre qué, cuántas estrellas y el texto. Lo
/// escrito queda en la hoja ante un rechazo; el rechazo por el texto va al campo; un 409
/// (sin compra entregada a este socio) se explica arriba del botón. Doble envío bloqueado.
class HojaDeSugerir extends ConsumerStatefulWidget {
  const HojaDeSugerir({super.key, required this.perfil});
  final PerfilPublicoDeSocio perfil;

  static Future<void> mostrar(BuildContext context, PerfilPublicoDeSocio p) =>
      mostrarHojaDeLaTienda<void>(context, HojaDeSugerir(perfil: p));

  @override
  ConsumerState<HojaDeSugerir> createState() => _HojaDeSugerirState();
}

class _HojaDeSugerirState extends ConsumerState<HojaDeSugerir> {
  final _texto = TextEditingController();
  var _tipo = EntradaSugerenciaTipoEnum.PRODUCTO;
  int _estrellas = 0;
  bool _intento = false;

  @override
  void dispose() {
    _texto.dispose();
    super.dispose();
  }

  void _enviar() {
    setState(() => _intento = true);
    if (_estrellas == 0 || _texto.text.trim().isEmpty) return;
    ref
        .read(sugerirAlSocioProvider(widget.perfil.socioId).notifier)
        .enviar(tipo: _tipo, estrellas: _estrellas, texto: _texto.text);
  }

  @override
  Widget build(BuildContext context) {
    final p = widget.perfil;
    final envio = ref.watch(sugerirAlSocioProvider(p.socioId));
    if (envio.value != null) {
      return HojaDeConfirmacion(
        key: const ValueKey('sugerir-listo'),
        titulo: TextosDeMisCompras.sugerenciaLista(p.nombre),
        detalle: const SizedBox.shrink(),
        textoConfirmar: TextosDeMisCompras.entendido,
        onConfirmar: () => Navigator.of(context).maybePop(),
      );
    }
    final enviando = envio.isLoading;
    final error = envio.hasError ? envio.error : null;
    final delTexto = error is ErrorDeLaTienda && error.esDelTexto;
    final vacio = _intento && _texto.text.trim().isEmpty;
    return Padding(
      padding: EdgeInsets.only(bottom: MediaQuery.viewInsetsOf(context).bottom),
      child: SingleChildScrollView(
        child: HojaDeConfirmacion(
          key: const ValueKey('sugerir-hoja'),
          titulo: TextosDeMisCompras.sugerirTitulo(p.nombre),
          detalle: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              Text(
                TextosDeMisCompras.tipo,
                style: Tipo.campoEtiqueta.copyWith(
                  color: Tokens.of(context).text,
                ),
              ),
              const SizedBox(height: Espacio.s2),
              ChipsDeFiltro<EntradaSugerenciaTipoEnum>(
                opciones: const [
                  (
                    clave: EntradaSugerenciaTipoEnum.PRODUCTO,
                    texto: TextosDeMisCompras.tipoProducto,
                    icono: IconosDeMarca.inventario,
                  ),
                  (
                    clave: EntradaSugerenciaTipoEnum.MEJORA,
                    texto: TextosDeMisCompras.tipoMejora,
                    icono: IconosDeMarca.mejorar,
                  ),
                  (
                    clave: EntradaSugerenciaTipoEnum.OTRO,
                    texto: TextosDeMisCompras.tipoOtro,
                    icono: IconosDeMarca.chat,
                  ),
                ],
                valor: _tipo,
                onChanged: (v) {
                  if (!enviando) setState(() => _tipo = v);
                },
              ),
              const SizedBox(height: Espacio.s3),
              ElegirEstrellas(
                key: const ValueKey('sugerir-estrellas'),
                etiqueta: TextosDeMisCompras.estrellas,
                valor: _estrellas,
                error: _intento && _estrellas == 0
                    ? TextosDeMisCompras.faltanEstrellas
                    : null,
                onChanged: enviando
                    ? null
                    : (v) => setState(() => _estrellas = v),
              ),
              const SizedBox(height: Espacio.s3),
              CampoDeResena(
                key: const ValueKey('sugerir-texto'),
                etiqueta: TextosDeMisCompras.sugerencia,
                ayuda: TextosDeMisCompras.sugerenciaAyuda,
                controlador: _texto,
                habilitado: !enviando,
                error: delTexto
                    ? error.mensaje
                    : vacio
                    ? TextosDeMisCompras.sugerenciaVacia
                    : null,
              ),
              if (error != null && !delTexto) ...[
                const SizedBox(height: Espacio.s3),
                Alerta(
                  key: const ValueKey('sugerir-error'),
                  titulo: mensajeDeError(error),
                  tono: Tono.error,
                ),
              ],
            ],
          ),
          textoConfirmar: TextosDeMisCompras.enviarSugerencia,
          cargando: enviando,
          onConfirmar: enviando ? null : _enviar,
        ),
      ),
    );
  }
}
