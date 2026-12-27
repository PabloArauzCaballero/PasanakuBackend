import 'package:aportaya_cliente_grupos/aportaya_cliente_grupos.dart';
import 'package:aportaya_diseno/moleculas/cabecera.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../proveedores/sesion.dart';
import 'crear_grupo_plan.dart';
import 'crear_grupo_rechazo_por_campo.dart';
import 'dominio/cu20_crear_grupo.dart';
import 'dominio/mis_grupos.dart';
import 'organismos_crear_grupo.dart';
import 'textos.dart';
import 'tope_del_recargo.dart';

/// El contrato que `organismos_crear_grupo.dart` necesita del estado del formulario,
/// sin exponer el `State` completo (arquitectura atómica: la pantalla es dueña del
/// estado, el organismo solo lo lee y lo cambia por acá).
abstract class PantallaCrearGrupoControles {
  TextEditingController get nombre;

  /// El tope del recargo tal como se escribe; se lee con `leerTope`. Vacío = sin tope propio.
  TextEditingController get tope;
  abstract String? monto;
  abstract String periodicidad;
  abstract int cupos;
  abstract int diaCobro;
  abstract DateTime? fechaDeInicio;
  DateTime get hoy;
  bool get completo;

  /// El paso del asistente (0 = nombre y aporte, 1 = plan, 2 = revisar y crear).
  abstract int paso;

  /// Nombre y monto válidos: lo que hace falta para salir del primer paso.
  bool get nombreYMontoListos;

  /// El tope está vacío o es un importe admitido.
  bool get topeListo;

  /// El último rechazo marcó un campo: su aviso se va cuando ese campo se corrige.
  bool get rechazoMarcado;
}

/// CU-20 · crear grupo. D25 (2026-12-09): ya no hay organizador profesional ni habilitación previa; quien
/// crea es un participante con KYC aprobado y queda como administrador del grupo, sin custodia (regla 91.5).
/// Si el servidor rechaza por KYC insuficiente (AP-CU20-05), el formulario muestra el error accionable.
class PantallaCrearGrupo extends ConsumerStatefulWidget {
  const PantallaCrearGrupo({super.key});

  @override
  ConsumerState<PantallaCrearGrupo> createState() => _PantallaCrearGrupoState();
}

class _PantallaCrearGrupoState extends ConsumerState<PantallaCrearGrupo>
    implements PantallaCrearGrupoControles {
  @override
  final nombre = TextEditingController();
  @override
  final tope = TextEditingController();
  @override
  String? monto;
  @override
  String periodicidad = 'MENSUAL';
  @override
  int cupos = cuposSugeridos;
  @override
  int diaCobro = diaDeCobroSugerido;
  int _paso = 0;
  @override
  bool rechazoMarcado = false;

  /// Cambiar de paso reconstruye la pantalla entera: el `PopScope` y el formulario leen lo mismo.
  @override
  int get paso => _paso;
  @override
  set paso(int v) => setState(() => _paso = v);

  /// Se lee una vez, del reloj de la sesión (R3-33): la fecha sugerida no salta si
  /// la pantalla se reconstruye pasada la medianoche.
  @override
  late final DateTime hoy = ref.read(relojDeSesionProvider)();
  @override
  late DateTime? fechaDeInicio = inicioSugerido(hoy);

  @override
  void dispose() {
    nombre.dispose();
    tope.dispose();
    super.dispose();
  }

  /// Se envía lo elegido (UX-M-03); una fecha a medio elegir apaga el botón.
  @override
  bool get completo => nombreYMontoListos && topeListo && fechaDeInicio != null;

  @override
  bool get topeListo => leerTope(tope.text).error == null;

  @override
  bool get nombreYMontoListos =>
      nombre.text.trim().length >= 3 && monto != null && _hayImporte(monto!);

  /// Carril H3: «00,00» era un monto válido para el campo y dejaba «Crear grupo» encendido. Un aporte en
  /// cero no es un aporte: hace falta al menos un dígito distinto de cero.
  static bool _hayImporte(String monto) => RegExp(r'[1-9]').hasMatch(monto);

  @override
  Widget build(BuildContext context) {
    final estado = ref.watch(crearGrupoProvider);
    final resultado = estado.value;

    // Atrás en el paso 2 o 3 vuelve al paso anterior con lo escrito intacto (95.3.3);
    // recién en el primero sale de la pantalla.
    return PopScope(
      canPop: _paso == 0 || resultado != null,
      onPopInvokedWithResult: (salio, _) {
        if (!salio) setState(() => _paso -= 1);
      },
      child: _ConCabecera(
        hijo: FormularioCrearGrupo(
          estado: estado,
          resultado: resultado,
          onEnviar: _enviar,
          controles: this,
        ),
      ),
    );
  }

  Future<void> _enviar() async {
    if (!completo) return;
    await ref
        .read(crearGrupoProvider.notifier)
        .enviar(
          nombre: nombre.text.trim(),
          montoAporte: monto!,
          periodicidad: EntradaGrupoPeriodicidadEnum.values.byName(
            periodicidad,
          ),
          cupos: cupos,
          diaCobro: diaCobro,
          fechaDeInicio: fechaDeInicio!,
          topeRecargoMora: leerTope(tope.text).monto,
        );
    if (!mounted) return;
    // El grupo nuevo, o el que pudo crearse, aparece en «Grupos» sin tener que recargar a mano.
    final creado = ref.read(crearGrupoProvider);
    final fallo = creado.error;
    if (fallo == null ? creado.value != null : puedeHaberseCreado(fallo)) {
      ref.invalidate(misGruposProvider);
    }
    // Un rechazo que señala un campo lleva al paso donde está ese campo (95.3.2).
    if (fallo != null) {
      final enCampo = erroresDeCampo(
        fallo,
        monto: monto,
        cupos: cupos,
        tope: leerTope(tope.text).monto,
      );
      setState(() => rechazoMarcado = enCampo != sinErroresDeCampo);
      if ((enCampo.nombre ?? enCampo.monto ?? enCampo.tope) != null) {
        setState(() => _paso = 0);
      } else if (enCampo.cupos != null) {
        setState(() => _paso = 1);
      }
    }
  }
}

/// Cabecera propia de la pantalla, en vez del `AppBar` con título centrado: la acción
/// de la pantalla queda anclada abajo, así que el `Scaffold` no lleva barra arriba.
class _ConCabecera extends StatelessWidget {
  const _ConCabecera({required this.hijo});

  final Widget hijo;

  @override
  Widget build(BuildContext context) => Scaffold(
    body: SafeArea(
      bottom: false,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          const Padding(
            padding: EdgeInsets.symmetric(horizontal: Espacio.s4),
            child: CabeceraDeSeccion(titulo: TextosPasanaku.tituloCrearGrupo),
          ),
          // El margen lateral lo pone cada parte, no este contenedor: la barra de
          // acción tiene que llegar a los dos bordes de la pantalla para leerse como
          // el piso de la vista, y no como un panel flotando con fondo a los costados.
          Expanded(child: hijo),
        ],
      ),
    ),
  );
}
