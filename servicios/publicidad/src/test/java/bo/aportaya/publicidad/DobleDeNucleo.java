package bo.aportaya.publicidad;

import bo.aportaya.publicidad.dominio.BilleteraDeCompras;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * DOBLE DECLARADO de nucleo-financiero 1.9.0: misma clave → misma retencion (como R-BIL-06/R-BIL-19); despues de
 * ejecutar, pagar otra vez devuelve la misma transaccion (R-BIL-24). Los resultados se programan por prueba.
 */
final class DobleDeNucleo implements BilleteraDeCompras {
    volatile Resultado alRetener = Resultado.HECHO;
    volatile Resultado alMarcar = Resultado.HECHO;
    volatile Resultado alPagar = Resultado.HECHO;
    volatile String codigoAlPagar = "SIN_RESPUESTA";
    volatile Resultado alLiberar = Resultado.HECHO;
    /** Aparta el saldo y la respuesta no llega (corte, o un 429 o 401 del camino). */
    volatile boolean apartaYSePierdeLaRespuesta;
    /** No contesta y no hace nada, aunque la clave ya sea conocida. */
    volatile boolean retenerSinContestar;

    volatile boolean consultaCaida;
    /** La consulta falla de un modo que nadie previo. */
    volatile boolean consultaInesperada;

    final java.util.Set<UUID> devueltas = ConcurrentHashMap.newKeySet();
    volatile boolean exigeConfirmacion;
    volatile boolean pagaYSePierdeLaRespuesta;
    /** Lo que corre mientras nucleo aparta o libera: para meter otra operacion justo en el medio. */
    volatile Runnable enElMedio = () -> {};
    /** Lo que corre con el saldo ya apartado y antes de que publicidad lo sepa. */
    volatile Runnable yaApartado = () -> {};

    /** A que quedo ligada una evidencia (contrato de E1): publicacion, clave de la persona e importe. */
    record Ligada(UUID publicacionId, String claveDeCompra, String monto) {}

    final Map<String, Ligada> evidencias = new ConcurrentHashMap<>();
    final java.util.Set<UUID> noSePaga = ConcurrentHashMap.newKeySet();
    final List<Apartado> apartados = java.util.Collections.synchronizedList(new ArrayList<>());
    final Map<String, UUID> retenciones = new ConcurrentHashMap<>();
    final Map<UUID, UUID> pagos = new ConcurrentHashMap<>();
    final List<String> clavesDeRetencion = java.util.Collections.synchronizedList(new ArrayList<>());
    final List<String> clavesDePago = java.util.Collections.synchronizedList(new ArrayList<>());
    final List<UUID> liberaciones = java.util.Collections.synchronizedList(new ArrayList<>());
    final List<String> orden = java.util.Collections.synchronizedList(new ArrayList<>());

    @Override
    public Respuesta retener(Apartado a, String clave) {
        clavesDeRetencion.add(clave);
        apartados.add(a);
        if (retenerSinContestar) {
            return Respuesta.de(Resultado.NO_DISPONIBLE);
        }
        if (retenciones.containsKey(clave)) {
            return Respuesta.hecho(
                    retenciones.get(clave), a.expiraEn()); // la misma clave: la original, sin otra evidencia
        }
        if (exigeConfirmacion) {
            var ligada = evidencias.get(a.evidenciaMfa().orElse(""));
            if (a.evidenciaMfa().isEmpty()) {
                return Respuesta.de(Resultado.SIN_CONFIRMACION);
            }
            if (!new Ligada(a.publicacionId(), a.claveDeCompra(), a.monto().toPlainString()).equals(ligada)) {
                return Respuesta.de(Resultado.CONFIRMACION_INVALIDA);
            }
            evidencias.remove(a.evidenciaMfa().get()); // de un solo uso
        }
        if (alRetener != Resultado.HECHO) {
            return Respuesta.de(alRetener);
        }
        orden.add("retener");
        enElMedio.run();
        UUID retencion = retenciones.computeIfAbsent(clave, k -> UUID.randomUUID());
        yaApartado.run();
        if (apartaYSePierdeLaRespuesta) {
            return Respuesta.de(Resultado.NO_DISPONIBLE);
        }
        return Respuesta.hecho(retencion, a.expiraEn());
    }

    /** Un pedido viejo que nucleo termina tarde, y cuya respuesta no recibe nadie. */
    UUID apartaTarde(UUID compraId) {
        UUID retencion = UUID.randomUUID();
        retenciones.put(claveDeRetener(compraId), retencion);
        return retencion;
    }

    private static String claveDeRetener(UUID compraId) {
        return UUID.nameUUIDFromBytes(("retener:" + compraId).getBytes(java.nio.charset.StandardCharsets.UTF_8))
                .toString();
    }

    @Override
    public Consulta consultar(UUID compraId) {
        if (consultaInesperada) {
            throw new IllegalStateException("fallo sintetico");
        }
        if (consultaCaida || alRetener == Resultado.NO_DISPONIBLE) {
            return Consulta.de(Consulta.Hallazgo.NO_DISPONIBLE, "HTTP_404");
        }
        UUID retencion = retenciones.get(claveDeRetener(compraId));
        if (retencion == null) {
            return Consulta.de(Consulta.Hallazgo.NINGUNA, "");
        }
        return new Consulta(
                devueltas.contains(retencion) ? Consulta.Hallazgo.DEVUELTA : Consulta.Hallazgo.APARTADA,
                java.util.Optional.of(retencion),
                java.util.Optional.of(java.time.OffsetDateTime.now().plusDays(7)),
                "");
    }

    @Override
    public Respuesta marcarEjecucionPendiente(UUID retencionId, String clave) {
        orden.add("marcar");
        return alMarcar == Resultado.HECHO ? Respuesta.hecho(retencionId, null) : Respuesta.de(alMarcar);
    }

    @Override
    public Respuesta pagar(UUID retencionId, String clave) {
        clavesDePago.add(clave);
        if (noSePaga.contains(retencionId)) {
            throw new IllegalStateException("falla inesperada de una sola retencion");
        }
        if (pagaYSePierdeLaRespuesta) {
            pagos.computeIfAbsent(retencionId, k -> UUID.randomUUID());
            return Respuesta.de(Resultado.NO_DISPONIBLE);
        }
        if (alPagar != Resultado.HECHO) {
            return Respuesta.de(alPagar, codigoAlPagar);
        }
        orden.add("pagar");
        return Respuesta.hecho(pagos.computeIfAbsent(retencionId, k -> UUID.randomUUID()), null);
    }

    @Override
    public Respuesta liberar(UUID retencionId, String clave) {
        liberaciones.add(retencionId);
        enElMedio.run();
        return alLiberar == Resultado.HECHO ? Respuesta.hecho(retencionId, null) : Respuesta.de(alLiberar);
    }
}
