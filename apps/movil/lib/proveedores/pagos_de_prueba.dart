import 'package:flutter_riverpod/flutter_riverpod.dart';

/// FLUJO-QR-001: «Simular pago» acredita saldo sin dinero real. Antes solo lo apagaba
/// una propiedad del servidor; ahora además la build tiene que pedirlo explícitamente
/// con `--dart-define=PAGOS_DE_PRUEBA=true` (APK de prueba contra TEST). Sin ese
/// interruptor el botón no existe, aunque un servidor mal configurado mande un QR de
/// origen PRUEBA.
///
/// F1.L6.M05: la bandera es una CONSTANTE de compilación y cada uso de «simular» pregunta primero
/// por ella. Sin el define, el compilador (AOT) elimina el código inalcanzable: en el binario de
/// release no quedan el texto «Simular pago» ni la ruta `/recargas-de-prueba`. Las pruebas que
/// ejercen el camino de prueba se corren con `--dart-define=PAGOS_DE_PRUEBA=true`.
const bool pagosDePruebaCompilados = bool.fromEnvironment('PAGOS_DE_PRUEBA');

final pagosDePruebaProvider = Provider<bool>((_) => pagosDePruebaCompilados);
