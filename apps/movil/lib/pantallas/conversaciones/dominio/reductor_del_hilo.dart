import 'cola_de_envio.dart';

export 'cola_de_envio.dart';

/// Lo que la pantalla del hilo necesita: el encabezado, los mensajes confirmados
/// (por secuencia) y los envíos que todavía no confirmó el servidor.
class EstadoDelHilo {
  const EstadoDelHilo({
    required this.conversacion,
    required this.mensajes,
    this.pendientes = const [],
    this.hayAnteriores = false,
  });

  final Conversacion conversacion;
  final List<Mensaje> mensajes;
  final List<EnvioPendiente> pendientes;
  final bool hayAnteriores;

  EstadoDelHilo con({
    Conversacion? conversacion,
    List<Mensaje>? mensajes,
    List<EnvioPendiente>? pendientes,
    bool? hayAnteriores,
  }) => EstadoDelHilo(
    conversacion: conversacion ?? this.conversacion,
    mensajes: mensajes ?? this.mensajes,
    pendientes: pendientes ?? this.pendientes,
    hayAnteriores: hayAnteriores ?? this.hayAnteriores,
  );
}

/// Inserta o reemplaza por `mensajeId` y deja la lista ordenada por secuencia.
List<Mensaje> conMensaje(List<Mensaje> lista, Mensaje m) {
  final otros = [
    for (final x in lista)
      if (x.mensajeId != m.mensajeId) x,
  ];
  return [...otros, m]..sort((a, b) => a.secuencia.compareTo(b.secuencia));
}

/// Junta una página con lo ya cargado: sin repetidos por `mensajeId` y ordenado
/// por secuencia (una sola pasada, para páginas de 50).
List<Mensaje> conMensajes(List<Mensaje> lista, List<Mensaje> pagina) {
  final porId = {for (final m in lista) m.mensajeId: m};
  for (final m in pagina) {
    porId[m.mensajeId] = m;
  }
  return porId.values.toList()
    ..sort((a, b) => a.secuencia.compareTo(b.secuencia));
}

/// El mensaje sin mi reacción (lo que queda después de quitarla).
Mensaje sinMiReaccion(Mensaje m) => m.con(
  reacciones: [
    for (final x in m.reacciones)
      if (!x.mia)
        x
      else if (x.cantidad > 1)
        ConteoDeReaccion(x.reaccion, x.cantidad - 1, mia: false),
  ],
);

int? _hasta(EventoDeConversacion e) {
  final v = e.datos['hastaSecuencia'];
  return v is int ? v : null;
}

/// Aplica **un** evento ya ordenado por versión (el `OrdenadorDeEventos` decide si
/// llega). Puro: misma entrada, misma salida. Un evento que no se entiende deja la
/// lista como estaba.
List<Mensaje> aplicarEvento(List<Mensaje> lista, EventoDeConversacion e) {
  final m = e.mensaje;
  switch (e.tipo) {
    case TipoEvento.mensajeNuevo:
    case TipoEvento.reaccion:
      return m == null ? lista : conMensaje(lista, m);
    case TipoEvento.mensajeBorrado:
    case TipoEvento.mensajeRetirado:
      if (m != null) return conMensaje(lista, m);
      final estado = e.tipo == TipoEvento.mensajeBorrado
          ? EstadoMensaje.borradoParaTodos
          : EstadoMensaje.retirado;
      return [
        for (final x in lista)
          x.mensajeId == e.mensajeId ? x.con(estado: estado) : x,
      ];
    case TipoEvento.entregado:
    case TipoEvento.visto:
      final hasta = _hasta(e);
      if (hasta == null) return lista;
      final visto = e.tipo == TipoEvento.visto;
      return [
        for (final x in lista)
          x.esMio && x.secuencia <= hasta
              ? x.con(entregado: true, visto: visto || x.visto)
              : x,
      ];
    case TipoEvento.conversacionActualizada:
      return lista;
  }
}

/// La misma conversación con las preferencias que devolvió el servidor.
extension ConPreferencias on Conversacion {
  Conversacion conPreferencias(PreferenciasDeConversacion p) => Conversacion(
    conversacionId: conversacionId,
    socioId: socioId,
    nombreSocio: nombreSocio,
    logoSocioUrl: logoSocioUrl,
    nombreCliente: nombreCliente,
    miLado: miLado,
    activa: activa,
    bloqueadaPorMi: bloqueadaPorMi,
    bloqueadaPorElOtroLado: bloqueadaPorElOtroLado,
    preferencias: p,
    ultimaSecuencia: ultimaSecuencia,
    ultimaVersion: ultimaVersion,
    noLeidos: noLeidos,
    ultimoMensaje: ultimoMensaje,
    ultimoMensajeEn: ultimoMensajeEn,
    creadaEn: creadaEn,
  );
}
