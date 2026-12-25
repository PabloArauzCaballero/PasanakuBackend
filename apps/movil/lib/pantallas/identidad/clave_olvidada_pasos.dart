import 'package:aportaya_diseno/atomos/campo.dart';
import 'package:aportaya_diseno/atomos/campo_contrasena.dart';
import 'package:aportaya_diseno/atomos/fecha.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/moleculas/intro_de_pantalla.dart';
import 'package:aportaya_diseno/moleculas/referencia_de_error.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import 'campos_de_sesion.dart';
import 'dominio/clave_del_alta.dart' show errorDeClaveRepetida;
import 'dominio/estado_clave_olvidada.dart';
import 'dominio/validaciones.dart';
import 'reenvio_con_espera.dart';
import 'textos_de_clave_olvidada.dart';
import 'textos_del_alta.dart';

/// Lo que falló, arriba del formulario y anunciado a los lectores de pantalla.
class _Aviso extends StatelessWidget {
  const _Aviso(this.estado);
  final EstadoClaveOlvidada estado;

  @override
  Widget build(BuildContext context) {
    final error = estado.error;
    if (error == null) return const SizedBox.shrink();
    return Padding(
      padding: const EdgeInsets.only(bottom: Espacio.s4),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Semantics(
            liveRegion: true,
            child: Alerta(tono: Tono.error, titulo: error),
          ),
          ReferenciaDeError(trazaId: estado.trazaId),
        ],
      ),
    );
  }
}

/// Paso 1: con qué celular o correo abrió la cuenta. El mismo campo que el ingreso.
class PasoQuien extends StatelessWidget {
  const PasoQuien({
    super.key,
    required this.identificador,
    required this.estado,
    required this.onChanged,
  });

  final IdentificadorDeIngreso identificador;
  final EstadoClaveOlvidada estado;
  final VoidCallback onChanged;

  @override
  Widget build(BuildContext context) => Column(
    crossAxisAlignment: CrossAxisAlignment.stretch,
    children: [
      const IntroDePantalla(
        icono: IconosDeMarca.contrasena,
        titulo: TextosDeClaveOlvidada.quienTitulo,
        explicacion: TextosDeClaveOlvidada.quienExplicacion,
      ),
      _Aviso(estado),
      Tarjeta(
        child: CampoDelIdentificador(
          identificador: identificador,
          habilitado: !estado.enviando,
          textoUsarCelular: TextosDeClaveOlvidada.usarCelular,
          textoUsarCorreo: TextosDeClaveOlvidada.usarCorreo,
          onChanged: onChanged,
        ),
      ),
    ],
  );
}

/// Paso 2: el código y la clave nueva, juntos: el código solo sirve para esto.
class PasoCodigoYClave extends StatelessWidget {
  const PasoCodigoYClave({
    super.key,
    required this.estado,
    required this.codigo,
    required this.clave,
    required this.repetida,
    required this.onChanged,
    required this.onReenviar,
    required this.onOtroDato,
  });

  final EstadoClaveOlvidada estado;
  final TextEditingController codigo;
  final TextEditingController clave;
  final TextEditingController repetida;
  final VoidCallback onChanged;
  final VoidCallback onReenviar;
  final VoidCallback onOtroDato;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        IntroDePantalla(
          icono: IconosDeMarca.correo,
          titulo: TextosDeClaveOlvidada.codigoTitulo,
          explicacion: TextosDeClaveOlvidada.codigoExplicacion(
            estado.minutosDeVigencia,
          ),
        ),
        _Aviso(estado),
        if (estado.reenviado) ...[
          Semantics(
            liveRegion: true,
            child: const Alerta(
              tono: Tono.info,
              titulo: TextosDeClaveOlvidada.reenviado,
            ),
          ),
          const SizedBox(height: Espacio.s4),
        ],
        Tarjeta(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              Campo(
                key: const Key('campo-codigo-de-clave'),
                etiqueta: TextosDeClaveOlvidada.codigo,
                ayuda: TextosDeClaveOlvidada.codigoAyuda,
                ejemplo: TextosDeClaveOlvidada.codigoEjemplo,
                icono: IconosDeMarca.correo,
                controlador: codigo,
                habilitado: !estado.enviando,
                tipoDeTeclado: TextInputType.number,
                accionDeTeclado: TextInputAction.next,
                autocorreccion: false,
                sugerenciasDeAutocompletado: const [AutofillHints.oneTimeCode],
                formateadores: [
                  FilteringTextInputFormatter.digitsOnly,
                  LengthLimitingTextInputFormatter(8),
                ],
                onChanged: (_) => onChanged(),
              ),
              const SizedBox(height: Espacio.s3),
              CampoContrasena(
                etiqueta: TextosDeClaveOlvidada.claveNueva,
                ayuda: TextosDelAlta.claveAyuda,
                controlador: clave,
                fortaleza: fortalezaContrasena(clave.text),
                error:
                    estado.errorDeClave ??
                    (clave.text.isEmpty ? null : errorContrasena(clave.text)),
                onChanged: (_) => onChanged(),
              ),
              const SizedBox(height: Espacio.s3),
              CampoContrasena(
                etiqueta: TextosDeClaveOlvidada.claveRepetida,
                queMuestraElOjo: TextosDelAlta.claveRepetidaOjo,
                controlador: repetida,
                error: repetida.text.isEmpty
                    ? null
                    : errorDeClaveRepetida(clave.text, repetida.text),
                onChanged: (_) => onChanged(),
              ),
            ],
          ),
        ),
        const SizedBox(height: Espacio.s3),
        ReenvioConEspera(
          desde: estado.reenviarDesde,
          habilitado: !estado.enviando,
          onReenviar: onReenviar,
        ),
        Align(
          alignment: Alignment.centerLeft,
          child: TextButton(
            onPressed: estado.enviando ? null : onOtroDato,
            child: const Text(TextosDeClaveOlvidada.otroDato),
          ),
        ),
        const SizedBox(height: Espacio.s2),
        Text(
          TextosDeClaveOlvidada.sinCorreo,
          style: Tipo.cuerpoChico.copyWith(color: t.text2),
        ),
      ],
    );
  }
}

/// Paso 3: qué cambió, y qué queda en pausa y hasta cuándo.
class PasoLista extends StatelessWidget {
  const PasoLista({super.key, required this.retirosDesde});
  final DateTime? retirosDesde;

  @override
  Widget build(BuildContext context) => Column(
    crossAxisAlignment: CrossAxisAlignment.stretch,
    children: [
      Semantics(
        liveRegion: true,
        child: const IntroDePantalla(
          icono: IconosDeMarca.listo,
          titulo: TextosDeClaveOlvidada.listaTitulo,
          explicacion: TextosDeClaveOlvidada.listaExplicacion,
        ),
      ),
      if (retirosDesde case final desde?)
        Alerta(
          tono: Tono.info,
          titulo: TextosDeClaveOlvidada.esperaTitulo,
          detalle: TextosDeClaveOlvidada.esperaDetalle(
            Fecha.formatear(desde.toIso8601String()),
          ),
        ),
    ],
  );
}
