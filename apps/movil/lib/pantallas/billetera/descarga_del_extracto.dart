import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/moviles/mostrar_snackbar.dart';
import 'package:aportaya_diseno/errores.dart' show ErrorPresentable;
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../dominio/cu15_descargar_extracto.dart';
import '../../dominio/cu15_emitir_extracto.dart';
import '../../dominio/errores.dart';
import '../../proveedores/entrega_de_archivo.dart';
import 'textos_del_extracto.dart';

/// Bajar el extracto en PDF o en planilla. Mientras baja uno, los dos botones esperan; si
/// falla, dice por qué acá mismo y se puede volver a tocar.
class DescargaDelExtracto extends ConsumerStatefulWidget {
  const DescargaDelExtracto({super.key, required this.parametros});
  final ParametrosExtracto parametros;

  @override
  ConsumerState<DescargaDelExtracto> createState() =>
      _DescargaDelExtractoState();
}

class _DescargaDelExtractoState extends ConsumerState<DescargaDelExtracto> {
  FormatoDeExtracto? _bajando;
  String? _error;

  Future<void> _bajar(FormatoDeExtracto formato) async {
    setState(() {
      _bajando = formato;
      _error = null;
    });
    String? error;
    try {
      final bytes = await ref.read(descargarExtractoProvider)(
        widget.parametros,
        formato,
      );
      final entregado = await ref
          .read(entregaDeArchivoProvider)
          .entregar(
            nombre: nombreDelExtracto(widget.parametros, formato),
            tipo: formato.tipo,
            bytes: bytes,
          );
      if (!entregado) error = TextosDelExtracto.noSePudoEntregar;
    } on Object catch (e) {
      error = _mensaje(e);
    }
    if (!mounted) return;
    setState(() {
      _bajando = null;
      _error = error;
    });
    if (error == null) {
      mostrarSnackbar(context, TextosDelExtracto.descargaLista);
    }
  }

  static String _mensaje(Object e) => switch (e) {
    ErrorDeApi(codigo: 'AP-CU15-02') => TextosDelExtracto.extractoNoDisponible,
    ErrorDeApi(codigo: 'AP-CU15-04') => TextosDelExtracto.extractoRangoInvalido,
    ErrorDeApi(codigo: 'AP-CU15-05') => TextosDelExtracto.extractoMuyLargo,
    ErrorDeApi(codigo: 'AP-CU15-07') => TextosDelExtracto.extractoOcupado,
    ErrorDeApi(codigo: 'AP-CU15-08') => TextosDelExtracto.extractoSinNombre,
    ErrorDeApi(codigo: 'AP-CU15-09') => TextosDelExtracto.extractoPorSoporte,
    ErrorPresentable() => e.mensaje,
    _ => TextosDelExtracto.noSePudoEntregar,
  };

  Widget _boton(FormatoDeExtracto formato, String texto, BotonVariante v) =>
      Boton(
        texto: texto,
        icono: IconosDeMarca.bajar,
        variante: v,
        expandido: true,
        cargando: _bajando == formato,
        onPressed: _bajando == null ? () => _bajar(formato) : null,
      );

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final error = _error;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        _boton(
          FormatoDeExtracto.pdf,
          TextosDelExtracto.descargarPdf,
          BotonVariante.primario,
        ),
        const SizedBox(height: Espacio.s2),
        _boton(
          FormatoDeExtracto.csv,
          TextosDelExtracto.descargarPlanilla,
          BotonVariante.secundario,
        ),
        const SizedBox(height: Espacio.s2),
        Semantics(
          liveRegion: true,
          child: Text(
            error ?? TextosDelExtracto.descargaExplicada,
            style: Tipo.cuerpoChico.copyWith(
              color: error == null ? t.text2 : t.errTexto,
            ),
          ),
        ),
      ],
    );
  }
}
