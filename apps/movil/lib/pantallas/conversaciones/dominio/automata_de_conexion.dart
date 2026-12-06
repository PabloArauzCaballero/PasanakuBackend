import 'dart:math';

/// En qué está el canal en vivo. Lo pinta la conversación («Conectando…») y lo
/// decide **solo** este autómata: ni la pantalla ni el adaptador eligen cuándo
/// reconectar.
enum EstadoDeConexion {
  inactivo,
  pidiendoBoleto,
  conectando,
  autenticando,
  listo,
  esperandoReintento,

  /// 401 al pedir boleto: la sesión no sirve; el guardián lleva al ingreso.
  requiereSesion,

  /// 1002: el servidor no habla `aportaya.chat.v1`; hay que actualizar la app.
  requiereActualizar,

  /// 4403: la persona ya no tiene acceso a ninguna conversación del socket. No
  /// reconecta sola: la pantalla vuelve a pedir la lista por REST.
  sinAcceso,

  /// 1000 o `detener()`: nadie reconecta.
  cerrado,
}

/// Lo que el conductor tiene que hacer después de una transición.
sealed class Efecto {
  const Efecto();
}

class PedirBoleto extends Efecto {
  const PedirBoleto();
}

class AbrirSocket extends Efecto {
  const AbrirSocket(this.boleto);
  final String boleto;
}

class Esperar extends Efecto {
  const Esperar(this.duracion);
  final Duration duracion;
}

class Nada extends Efecto {
  const Nada();
}

/// El autómata de `tiempo-real-v1.md`: **boleto nuevo en cada intento**, backoff
/// exponencial con jitter de 0,5 s a 30 s, y la tabla de cierres. Puro: el azar se
/// inyecta para probarlo.
class AutomataDeConexion {
  AutomataDeConexion({Random? azar}) : _azar = azar ?? Random();

  static const minimo = Duration(milliseconds: 500);
  static const maximo = Duration(seconds: 30);

  final Random _azar;
  EstadoDeConexion estado = EstadoDeConexion.inactivo;
  int _intentos = 0;
  int _rechazosDeBoleto = 0;

  int get intentos => _intentos;

  Efecto iniciar() {
    if (estado != EstadoDeConexion.inactivo &&
        estado != EstadoDeConexion.cerrado &&
        estado != EstadoDeConexion.sinAcceso) {
      return const Nada();
    }
    _intentos = 0;
    return _pedirBoleto();
  }

  Efecto boletoObtenido(String boleto) {
    if (estado != EstadoDeConexion.pidiendoBoleto) return const Nada();
    estado = EstadoDeConexion.conectando;
    return AbrirSocket(boleto);
  }

  /// [estadoHttp] `null` = sin red o timeout.
  Efecto boletoFallido(int? estadoHttp) {
    if (estado != EstadoDeConexion.pidiendoBoleto) return const Nada();
    if (estadoHttp == 401) {
      estado = EstadoDeConexion.requiereSesion;
      return const Nada();
    }
    return _reintentar();
  }

  Efecto abierto() {
    if (estado != EstadoDeConexion.conectando) return const Nada();
    estado = EstadoDeConexion.autenticando;
    return const Nada();
  }

  Efecto listoRecibido() {
    estado = EstadoDeConexion.listo;
    _intentos = 0;
    _rechazosDeBoleto = 0;
    return const Nada();
  }

  /// El socket se cerró (o no se pudo abrir: [codigo] `null`).
  Efecto cerrado(int? codigo, {Duration? esperaIndicada}) {
    if (estado == EstadoDeConexion.cerrado ||
        estado == EstadoDeConexion.requiereSesion ||
        estado == EstadoDeConexion.requiereActualizar ||
        estado == EstadoDeConexion.sinAcceso) {
      return const Nada();
    }
    switch (codigo) {
      case 1000:
        estado = EstadoDeConexion.cerrado;
        return const Nada();
      case 1002:
        estado = EstadoDeConexion.requiereActualizar;
        return const Nada();
      case 4403:
        estado = EstadoDeConexion.sinAcceso;
        return const Nada();
      case 1001:
        // El servidor se va (despliegue): reconecta ya, con boleto nuevo.
        return _pedirBoleto();
      case 4401:
        // Boleto vencido o usado: otro boleto al toque, una vez. Si se repite, con
        // backoff (no martillar el emisor de boletos).
        _rechazosDeBoleto++;
        return _rechazosDeBoleto == 1 ? _pedirBoleto() : _reintentar();
      case 4429:
        return _reintentar(fija: esperaIndicada ?? maximo);
      default:
        // 1008, 1009, 1011, 4408, cierre anormal o red caída.
        return _reintentar();
    }
  }

  /// Pasó la espera del backoff.
  Efecto esperaCumplida() {
    if (estado != EstadoDeConexion.esperandoReintento) return const Nada();
    return _pedirBoleto();
  }

  Efecto detener() {
    estado = EstadoDeConexion.cerrado;
    return const Nada();
  }

  /// Exponencial con jitter «igual»: entre la mitad y el total de
  /// `0,5 s · 2^intento`, acotado a [minimo, maximo].
  Duration esperaPara(int intento) {
    final techo = minimo.inMilliseconds * pow(2, min(intento, 10));
    final acotado = min(techo.toInt(), maximo.inMilliseconds);
    final mitad = acotado ~/ 2;
    final ms = mitad + _azar.nextInt(mitad + 1);
    return Duration(milliseconds: max(ms, minimo.inMilliseconds));
  }

  Efecto _pedirBoleto() {
    estado = EstadoDeConexion.pidiendoBoleto;
    return const PedirBoleto();
  }

  Efecto _reintentar({Duration? fija}) {
    estado = EstadoDeConexion.esperandoReintento;
    final espera = fija ?? esperaPara(_intentos);
    _intentos++;
    return Esperar(espera > maximo && fija == null ? maximo : espera);
  }
}
