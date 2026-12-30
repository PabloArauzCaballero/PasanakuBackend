package bo.aportaya.garantia.dominio;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * ADR-056 A5 · como se cierra el fondo del grupo. Primero la deuda del moroso se compensa con lo que el fondo le iba a
 * devolver; lo que queda sin recuperar se reparte en partes iguales SOLO entre quienes no deben nada, y el moroso no
 * recibe devolucion mientras deba. Nadie pierde mas de lo que puso: quien no alcanza paga todo lo suyo y el resto se
 * reparte entre los demas cumplidores. El residuo de redondeo lo asigna {@link ResiduoDeRedondeo}.
 *
 * <p>Invariante: lo devuelto es igual a lo aportado menos las deudas, que es la caja que le queda al fondo.
 */
public final class RepartoDelCierreA5 {

    private RepartoDelCierreA5() {}

    /** {@code deuda}: lo que todavia le debe al fondo. {@code nivel} y {@code ordenDeSorteo} solo ordenan el residuo. */
    public record Persona(UUID participanteId, Dinero aportado, Dinero deuda, int nivel, int ordenDeSorteo) {}

    public record Linea(
            UUID participanteId, Dinero aportado, Dinero compensado, Dinero parteDelIncobrable, Dinero aDevolver) {}

    /** {@code compensado}: deuda saldada con la devolucion del propio moroso. {@code repartido}: la que pagan los demas. */
    public record Cierre(Dinero totalAportado, Dinero compensado, Dinero repartido, List<Linea> lineas) {

        public Dinero totalDevuelto() {
            return lineas.stream().map(Linea::aDevolver).reduce(Dinero.cero(repartido.moneda()), Dinero::mas);
        }
    }

    public static Cierre calcular(List<Persona> personas, Moneda moneda) {
        Dinero cero = Dinero.cero(moneda);
        if (personas.isEmpty()) {
            throw new ErrorDeNegocio(CodigoError.de(31, 1), "No hay aportantes a quienes devolver.");
        }
        if (personas.stream()
                .anyMatch(p -> p.aportado().moneda() != moneda
                        || p.deuda().moneda() != moneda
                        || p.aportado().esNegativo()
                        || p.deuda().esNegativo())) {
            throw new ErrorDeNegocio(
                    CodigoError.de(31, 1), "Los importes deben ser no negativos y de la misma moneda.");
        }
        Dinero total = cero;
        Dinero compensado = cero;
        Dinero pendiente = cero;
        var compensacion = new LinkedHashMap<UUID, Dinero>();
        var parte = new LinkedHashMap<UUID, Dinero>();
        var cumplidores = new ArrayList<Persona>();
        for (Persona p : personas) {
            Dinero suya = p.deuda().esMenorQue(p.aportado()) ? p.deuda() : p.aportado();
            total = total.mas(p.aportado());
            compensado = compensado.mas(suya);
            pendiente = pendiente.mas(p.deuda().menos(suya));
            compensacion.put(p.participanteId(), suya);
            parte.put(p.participanteId(), cero);
            if (p.deuda().esCero()) {
                cumplidores.add(p);
            }
        }
        Dinero repartido = pendiente;
        repartirEntre(cumplidores, pendiente, parte);

        var lineas = new ArrayList<Linea>(personas.size());
        for (Persona p : personas) {
            Dinero suya = compensacion.get(p.participanteId());
            Dinero incobrable = parte.get(p.participanteId());
            lineas.add(new Linea(
                    p.participanteId(),
                    p.aportado(),
                    suya,
                    incobrable,
                    p.aportado().menos(suya).menos(incobrable)));
        }
        return new Cierre(total, compensado, repartido, List.copyOf(lineas));
    }

    private static void repartirEntre(List<Persona> cumplidores, Dinero pendiente, Map<UUID, Dinero> parte) {
        var activos = new ArrayList<>(cumplidores);
        Dinero restante = pendiente;
        while (!restante.esCero()) {
            if (activos.isEmpty()) {
                throw new ErrorDeNegocio(
                        CodigoError.de(31, 2),
                        "Lo incobrable supera lo aportado por quienes cumplieron: no hay con que cerrar y falta decidir"
                                + " quien lo absorbe.");
            }
            var reparto = ResiduoDeRedondeo.repartir(
                    restante,
                    activos.stream()
                            .map(p -> new ResiduoDeRedondeo.Parte(
                                    p.participanteId(), BigDecimal.ONE, p.nivel(), p.ordenDeSorteo()))
                            .toList());
            var quedan = new ArrayList<Persona>();
            var quePagan = new LinkedHashMap<UUID, Dinero>();
            for (int i = 0; i < activos.size(); i++) {
                Persona p = activos.get(i);
                Dinero capacidad = p.aportado().menos(parte.get(p.participanteId()));
                if (reparto.get(i).monto().esMayorQue(capacidad)) {
                    quePagan.put(p.participanteId(), capacidad);
                } else {
                    quedan.add(p);
                }
            }
            if (quePagan.isEmpty()) {
                for (var asignacion : reparto) {
                    parte.merge(asignacion.participanteId(), asignacion.monto(), Dinero::mas);
                }
                return;
            }
            // Los que no alcanzan pagan lo que les queda y salen; lo que falta se vuelve a repartir.
            for (var pago : quePagan.entrySet()) {
                parte.merge(pago.getKey(), pago.getValue(), Dinero::mas);
                restante = restante.menos(pago.getValue());
            }
            activos = quedan;
        }
    }
}
