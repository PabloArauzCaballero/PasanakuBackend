import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../continuar_alta.dart';
import '../dominio/clave_del_alta.dart';
import '../dominio/estado_alta.dart';
import '../dominio/validaciones.dart';
import 'bloque_clave_de_cuenta.dart';

/// La contraseña de quien retomó el alta. El borrador del servidor no la guarda (y
/// el teléfono tampoco: `EstadoAlta.contrasena`), así que quien confirmó el código
/// y saltó al paso pendiente la elige acá, justo antes del contrato que crea la
/// cuenta. Mismas reglas que el paso 1 (`errorDeClaveDelAlta`).
class PasoClaveAlFinal extends ConsumerStatefulWidget {
  const PasoClaveAlFinal({super.key});

  @override
  ConsumerState<PasoClaveAlFinal> createState() => _PasoClaveAlFinalState();
}

class _PasoClaveAlFinalState extends ConsumerState<PasoClaveAlFinal> {
  final _clave = TextEditingController();
  final _foco = FocusNode();
  final _repetida = TextEditingController();
  final _focoRepetida = FocusNode();
  final _sugerencia = sugerirContrasena();
  var _intentado = false;

  @override
  void dispose() {
    _clave.dispose();
    _foco.dispose();
    _repetida.dispose();
    _focoRepetida.dispose();
    super.dispose();
  }

  String? get _error => errorDeClaveDelAlta(
    _clave.text,
    ref.read(altaProvider).datos,
    sugerencia: _sugerencia,
  );

  void _continuar() {
    setState(() => _intentado = true);
    if (_error != null) {
      _foco.requestFocus();
      return;
    }
    if (errorDeClaveRepetida(_clave.text, _repetida.text) != null) {
      _focoRepetida.requestFocus();
      return;
    }
    // Recién acá se fija: con la clave elegida, la pantalla muestra el contrato.
    ref.read(altaProvider.notifier).elegirContrasena(_clave.text);
  }

  @override
  Widget build(BuildContext context) => Padding(
    padding: const EdgeInsets.all(Espacio.s4),
    child: Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        const Padding(
          padding: EdgeInsets.only(bottom: Espacio.s4),
          child: Alerta(
            tono: Tono.info,
            titulo: TextosContinuarAlta.claveAlFinalTitulo,
            detalle: TextosContinuarAlta.claveAlFinalDetalle,
          ),
        ),
        BloqueClaveDeCuenta(
          clave: _clave,
          focoClave: _foco,
          repetida: _repetida,
          focoRepetida: _focoRepetida,
          errorRepetida: _intentado
              ? errorDeClaveRepetida(_clave.text, _repetida.text)
              : null,
          onCambioRepetida: (_) => setState(() {}),
          errorClave: tieneEspacios(_clave.text) || _intentado ? _error : null,
          errorRemoto: null,
          trazaId: null,
          errorCodigo: null,
          cargando: false,
          onCambioClave: (_) => setState(() {}),
          onContinuar: _continuar,
        ),
      ],
    ),
  );
}
