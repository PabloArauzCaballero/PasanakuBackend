import 'dart:async';

import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

export 'localizacion.dart'
    show localeDeAportaYa, idiomasDeLaApp, delegadosDeIdioma;

import 'localizacion.dart';

import 'dominio/cierre_de_sesion.dart';
import 'dominio/vigilante_de_sesion.dart';
import 'dominio/tope_de_sesion.dart';
import 'navegacion/rutas.dart';
import 'navegacion/url_en_web.dart';
import 'pantallas/identidad/dominio/fotos_de_identidad.dart';
import 'pantallas/soporte/arranque_segun_capacidades.dart';
import 'proveedores/bloqueo.dart';
import 'proveedores/sesion.dart';
import 'app_real.dart';
import 'package:aportaya_diseno/moviles/apertura_de_marca.dart';
import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';

class AppAportaYa extends ConsumerStatefulWidget {
  /// [inicial] nulo significa «la que diga el enrutador». Antes esta clase repetía su
  /// propia ruta de arranque, y cuando la del enrutador cambió a la portada, esta
  /// copia siguió mandando a la billetera: la app abría adentro igual. Un valor por
  /// defecto en dos lugares es un valor por defecto que va a divergir.
  const AppAportaYa({super.key, this.inicial});

  final String? inicial;

  @override
  ConsumerState<AppAportaYa> createState() => _AppAportaYaState();
}

class _AppAportaYaState extends ConsumerState<AppAportaYa>
    with WidgetsBindingObserver {
  GoRouter? _enrutador;

  /// Enlace que el SO entregó antes de que existiera el enrutador. Solo en memoria: lleva
  /// el código de invitación, que tiene un secreto (nunca a un log).
  String? _enlacePendiente;
  late final Sesion _sesion;
  late final Vigilante _vigilante;
  late final TopeDeSesion _tope;
  late final AppLifecycleListener _cicloDeVida;
  Timer? _timerDeMantenimiento;
  int _ticksDeMantenimiento = 0;
  bool _estuvoEnSegundoPlano = false;

  @override
  void initState() {
    super.initState();
    // En la web, la apertura borra de la barra el enlace con el que se entró: se guarda antes.
    final entrada = WidgetsBinding.instance.platformDispatcher.defaultRouteName;
    if (entrada != Navigator.defaultRouteName) _enlacePendiente = entrada;
    _sesion = ref.read(sesionProvider);
    final ahora = ref.read(relojDeSesionProvider);
    final bloqueo = ref.read(bloqueoProvider);
    _vigilante = Vigilante(
      ahora: ahora,
      bloquear: bloqueo.bloquear,
      bloqueada: () => bloqueo.bloqueada,
      haySesion: () => _sesion.activa,
    );
    _tope = TopeDeSesion(
      sesion: _sesion,
      ahora: ahora,
      cerrar: ({required motivo}) =>
          ref.read(cierreDeSesionProvider).ejecutar(motivo: motivo),
    );
    _sesion.addListener(_alCambiarSesion);
    // Antes que cualquier `MaterialApp` de abajo: el binding consulta a los observadores en
    // orden de alta y el primero que devuelve `true` se queda con el enlace.
    WidgetsBinding.instance.addObserver(this);
    _cicloDeVida = AppLifecycleListener(onStateChange: _alCambiarEstado);
    _timerDeMantenimiento = Timer.periodic(
      revisionDeInactividad,
      (_) => _revisarMantenimiento(),
    );
    _hidratarSesion();
  }

  void _revisarMantenimiento() {
    _vigilante.revisar();
    _ticksDeMantenimiento++;
    if (_ticksDeMantenimiento % 4 == 0) {
      unawaited(_tope.revisar());
    }
  }

  Future<void> _hidratarSesion() async {
    // R-B-10: fotos de identidad que quedaron sueltas de una ejecución anterior.
    unawaited(ref.read(fotosDeIdentidadProvider).borrarTodas());
    await _sesion.hidratar();
    if (!mounted) return;
    if (_sesion.activa) {
      // La sesión se cubre antes de crear el router: no hay un primer frame
      // privado sin candado tras un arranque en frío.
      ref.read(bloqueoProvider).bloquearAlArrancar();
      await _tope.revisar();
      if (!mounted) return;
    }
    urlReflejaLaPantallaEmpujada();
    setState(() {
      _enrutador = crearEnrutador(
        inicial: _enlacePendiente ?? widget.inicial ?? '/portada',
        sesion: _sesion,
      );
    });
  }

  /// Un enlace `aportaya://` (o cualquier ruta) que el SO entrega con la app abierta, por
  /// `flutter/navigation` → `pushRouteInformation`.
  ///
  /// Mientras se hidrata la sesión no hay enrutador, solo la apertura de marca: el enlace se
  /// guarda y es la ubicación inicial del enrutador. Con enrutador, se le entrega con `go`, que es lo mismo
  /// que hace go_router con un enlace del SO, sin depender de que su `Router` ya esté
  /// escuchando (docs/trabajo/2026-12-05-deep-link-intermitente).
  @override
  Future<bool> didPushRouteInformation(RouteInformation routeInformation) {
    final enrutador = _enrutador;
    if (enrutador == null) {
      _enlacePendiente = routeInformation.uri.toString();
    } else {
      enrutador.go(routeInformation.uri.toString());
    }
    return SynchronousFuture<bool>(true);
  }

  void _alCambiarEstado(AppLifecycleState estado) {
    _vigilante.cambioDeEstado(estado);
    if (estado == AppLifecycleState.hidden ||
        estado == AppLifecycleState.paused) {
      _estuvoEnSegundoPlano = true;
      return;
    }
    if (estado == AppLifecycleState.resumed) {
      final reintentarBiometria = _estuvoEnSegundoPlano;
      _estuvoEnSegundoPlano = false;
      unawaited(_alReanudar(reintentarBiometria));
    }
  }

  Future<void> _alReanudar(bool reintentarBiometria) async {
    await _tope.revisar();
    if (!mounted || !reintentarBiometria || !_sesion.activa) return;
    final bloqueo = ref.read(bloqueoProvider);
    if (bloqueo.bloqueada) bloqueo.nuevoEpisodioBiometrico();
  }

  void _alCambiarSesion() {
    if (_sesion.estado == EstadoDeSesion.anonima) {
      ref.read(bloqueoProvider).olvidar();
    }
  }

  @override
  void dispose() {
    _timerDeMantenimiento?.cancel();
    WidgetsBinding.instance.removeObserver(this);
    _cicloDeVida.dispose();
    _sesion.removeListener(_alCambiarSesion);
    _enrutador?.dispose();
    super.dispose();
  }

  static Route<void> _apertura() => MaterialPageRoute<void>(
    builder: (_) => Scaffold(body: AperturaDeMarca(alTerminar: () {})),
  );

  @override
  Widget build(BuildContext context) {
    final enrutador = _enrutador;
    if (enrutador == null) {
      // No se construye ninguna ruta privada hasta terminar la hidratación.
      return Listener(
        onPointerDown: (_) => _vigilante.interaccion(),
        child: MaterialApp(
          title: 'AportaYa',
          locale: localeDeAportaYa,
          supportedLocales: idiomasDeLaApp,
          localizationsDelegates: delegadosDeIdioma,
          theme: temaDesde(Tokens.claro, Brightness.light),
          // Para cualquier ruta: con `home`, un enlace de entrada iría a parar al registro.
          onGenerateRoute: (_) => _apertura(),
          onGenerateInitialRoutes: (_) => [_apertura()],
        ),
      );
    }
    // H2.S2.M3 (madre H6.S2.M3): en un release de iOS sin almacén seguro ni
    // protección de pantalla soportados, `builder` de acá abajo NUNCA se llama --
    // ni `verificacionContratoProvider` ni el cliente HTTP que crea se tocan.
    return Listener(
      onPointerDown: (_) => _vigilante.interaccion(),
      child: ArranqueSegunCapacidades(
        builder: (context) => AppAportaYaReal(enrutador: enrutador, ref: ref),
      ),
    );
  }
}
