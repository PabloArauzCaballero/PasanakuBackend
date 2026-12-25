import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/campo.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/organismos/pantalla_con_cabecera.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import 'textos_del_expediente.dart';
import 'tope_del_escrito.dart';

/// Escribir una respuesta o un pedido de otra revisión. Solo dibuja: qué se manda, adónde y qué se
/// conserva lo decide la pantalla que lo usa (el caso por mora y la cuenta suspendida).
class FormularioDelEscrito extends StatelessWidget {
  const FormularioDelEscrito({
    super.key,
    required this.titulo,
    required this.campo,
    required this.ayuda,
    required this.texto,
    required this.alEscribir,
    required this.alEnviar,
    required this.enviando,
    this.plazo,
    this.falta,
    this.fallo,
    this.comprobante,
    this.alEscribirComprobante,
    this.nota,
    this.alVerLoRecibido,
  });
  final String titulo;
  final String campo;
  final String ayuda;
  final TextEditingController texto;
  final ValueChanged<String> alEscribir;
  final VoidCallback alEnviar;
  final bool enviando;
  final String? plazo;
  final String? falta;
  final String? fallo;

  /// Sin controlador no se pide.
  final TextEditingController? comprobante;
  final ValueChanged<String>? alEscribirComprobante;
  final String? nota;

  /// No nulo: el servidor ya tenía un envío anterior y vale ese.
  final VoidCallback? alVerLoRecibido;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    const aire = SizedBox(height: Espacio.s4);
    return PantallaConCabecera(
      titulo: titulo,
      cuerpo: SafeArea(
        top: false,
        child: SingleChildScrollView(
          padding: const EdgeInsets.all(Espacio.s4),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              if (plazo case final p?) ...[
                Text(p, style: Tipo.cuerpoFuerte.copyWith(color: t.text)),
                aire,
              ],
              Campo(
                key: const ValueKey('caso-texto'),
                etiqueta: campo,
                ayuda: ayuda,
                lineasDeAyuda: 5,
                controlador: texto,
                habilitado: !enviando,
                error: falta,
                lineas: 6,
                accionDeTeclado: TextInputAction.newline,
                tipoDeTeclado: TextInputType.multiline,
                formateadores: const [
                  TextInputFormatter.withFunction(hastaElTope),
                ],
                onChanged: alEscribir,
              ),
              ListenableBuilder(
                listenable: texto,
                builder: (context, _) => Text(
                  TextosDelExpediente.contador(
                    texto.text.length,
                    topeDelEscrito,
                  ),
                  textAlign: TextAlign.end,
                  style: Tipo.ayuda.copyWith(color: t.text3),
                ),
              ),
              if (comprobante case final c?) ...[
                aire,
                Campo(
                  key: const ValueKey('caso-comprobante'),
                  etiqueta: TextosDelExpediente.comprobante,
                  ayuda: TextosDelExpediente.comprobanteAyuda,
                  lineasDeAyuda: 5,
                  controlador: c,
                  habilitado: !enviando,
                  autocorreccion: false,
                  formateadores: [LengthLimitingTextInputFormatter(60)],
                  onChanged: alEscribirComprobante,
                ),
              ],
              if (nota case final n?) ...[
                aire,
                Text(n, style: Tipo.cuerpoChico.copyWith(color: t.text2)),
              ],
              if (fallo case final f?) ...[
                aire,
                Alerta(
                  key: const ValueKey('caso-error'),
                  titulo: f,
                  tono: Tono.error,
                ),
              ],
              if (alVerLoRecibido != null) ...[
                aire,
                const Alerta(
                  key: ValueKey('caso-vale-el-anterior'),
                  titulo: TextosDelExpediente.valeElAnterior,
                  detalle: TextosDelExpediente.valeElAnteriorDetalle,
                  tono: Tono.aviso,
                ),
              ],
              aire,
              Boton(
                key: const ValueKey('caso-enviar'),
                texto: alVerLoRecibido != null
                    ? TextosDelExpediente.verLoRecibido
                    : TextosDelExpediente.enviar,
                variante: BotonVariante.primario,
                expandido: true,
                cargando: enviando,
                onPressed: enviando ? null : alVerLoRecibido ?? alEnviar,
              ),
            ],
          ),
        ),
      ),
    );
  }
}
