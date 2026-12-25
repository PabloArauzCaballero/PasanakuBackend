package bo.aportaya.garantia.dominio;

import static bo.aportaya.garantia.dominio.AporteAlFondo.CUENTA_POR_COBRAR_AL_MOROSO;
import static bo.aportaya.garantia.dominio.AporteAlFondo.FONDO_DEL_GRUPO;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * F3.S3.M6 · cierre del ciclo del modelo A: cada uno recupera lo que aporto MENOS su parte del incobrable.
 *
 * <p>El incobrable (lo que el fondo cubrio y no recupero) se reparte en partes iguales entre los aportantes (supuesto S5,
 * a confirmar con Pablo). Nadie pierde mas de lo que puso: si la parte igual supera lo aportado por alguien, ese paga
 * todo lo suyo y el resto se reparte entre los demas. El residuo de redondeo se asigna de a un centavo
 * ({@link ResiduoDeRedondeo}, M5): la suma devuelta mas el incobrable es igual al total aportado, siempre (regla 91.6.5).
 */
public final class CierreDelCiclo {

    private CierreDelCiclo() {}

    /** {@code nivel}: mayor = mas puntual. {@code ordenDeSorteo}: menor = antes. Solo ordenan el residuo. */
    public record Aporte(UUID participanteId, Dinero aportado, int nivel, int ordenDeSorteo) {}

    public record Devolucion(UUID participanteId, Dinero aportado, Dinero parteDelIncobrable, Dinero aDevolver) {}

    public record Cierre(Dinero totalAportado, Dinero incobrable, List<Devolucion> devoluciones) {

        public Dinero totalDevuelto() {
            return devoluciones.stream()
                    .map(Devolucion::aDevolver)
                    .reduce(Dinero.cero(incobrable.moneda()), Dinero::mas);
        }
    }

    public static Cierre calcular(List<Aporte> aportes, Dinero incobrable) {
        var moneda = incobrable.moneda();
        if (aportes.isEmpty()) {
            throw new ErrorDeNegocio(CodigoError.de(31, 1), "No hay aportantes a quienes devolver.");
        }
        if (incobrable.esNegativo()) {
            throw new ErrorDeNegocio(CodigoError.de(31, 1), "El incobrable no puede ser negativo (regla 91.2.2).");
        }
        if (aportes.stream()
                .anyMatch(a -> a.aportado().moneda() != moneda || a.aportado().esNegativo())) {
            throw new ErrorDeNegocio(CodigoError.de(31, 1), "Los aportes deben ser no negativos y de la misma moneda.");
        }
        Dinero total = aportes.stream().map(Aporte::aportado).reduce(Dinero.cero(moneda), Dinero::mas);
        if (incobrable.esMayorQue(total)) {
            throw new ErrorDeNegocio(
                    CodigoError.de(31, 2),
                    "El incobrable supera lo aportado por todos: no hay con que cerrar (DECISION_REQUIRED, Pablo).");
        }

        // Cascada: partes iguales entre los que aun tienen capacidad; quien no alcanza paga todo lo suyo y sale.
        var parte = new java.util.LinkedHashMap<UUID, Dinero>();
        aportes.forEach(a -> parte.put(a.participanteId(), Dinero.cero(moneda)));
        var activos = new ArrayList<>(aportes);
        Dinero restante = incobrable;
        while (!restante.esCero() && !activos.isEmpty()) {
            var partes = activos.stream()
                    .map(a -> new ResiduoDeRedondeo.Parte(
                            a.participanteId(), BigDecimal.ONE, a.nivel(), a.ordenDeSorteo()))
                    .toList();
            var reparto = ResiduoDeRedondeo.repartir(restante, partes);
            boolean alguienNoAlcanza = false;
            for (int i = 0; i < activos.size(); i++) {
                var a = activos.get(i);
                Dinero capacidad = a.aportado().menos(parte.get(a.participanteId()));
                if (reparto.get(i).monto().esMayorQue(capacidad)) {
                    alguienNoAlcanza = true;
                }
            }
            if (!alguienNoAlcanza) {
                for (int i = 0; i < activos.size(); i++) {
                    parte.merge(activos.get(i).participanteId(), reparto.get(i).monto(), Dinero::mas);
                }
                restante = Dinero.cero(moneda);
                break;
            }
            // Los que no alcanzan pagan su capacidad completa y salen; se vuelve a repartir lo que falta.
            var quedan = new ArrayList<Aporte>();
            for (int i = 0; i < activos.size(); i++) {
                var a = activos.get(i);
                Dinero capacidad = a.aportado().menos(parte.get(a.participanteId()));
                if (reparto.get(i).monto().esMayorQue(capacidad)) {
                    parte.merge(a.participanteId(), capacidad, Dinero::mas);
                    restante = restante.menos(capacidad);
                } else {
                    quedan.add(a);
                }
            }
            activos = quedan;
        }
        if (!restante.esCero()) {
            throw new ErrorDeNegocio(CodigoError.de(31, 2), "El incobrable no se pudo repartir entre los aportantes.");
        }

        var devoluciones = new ArrayList<Devolucion>();
        for (var a : aportes) {
            Dinero suya = parte.get(a.participanteId());
            devoluciones.add(new Devolucion(
                    a.participanteId(), a.aportado(), suya, a.aportado().menos(suya)));
        }
        return new Cierre(total, incobrable, List.copyOf(devoluciones));
    }

    /** {@code D FONDO_DEL_GRUPO / H CUENTA_POR_COBRAR_AL_MOROSO}: el castigo, que no borra la deuda del moroso. */
    /** El castigo como lo registra el mayor: origen AJUSTE, identificado por el fondo; sin partidas si no hay incobrable. */
    public static Map<String, Object> castigoComoCarga(UUID fondoId, Dinero incobrable) {
        return Map.of(
                "origenTipo", "AJUSTE", "origenId", fondoId.toString(), "partidas", asientoDelCastigo(incobrable));
    }

    public static List<Map<String, Object>> asientoDelCastigo(Dinero incobrable) {
        return Partidas.dos(FONDO_DEL_GRUPO, CUENTA_POR_COBRAR_AL_MOROSO, incobrable);
    }

    /** {@code D FONDO_DEL_GRUPO / H CAJA_CUSTODIA}: lo que sale a los participantes (cada uno como desembolso). */
    public static List<Map<String, Object>> asientoDeLaDevolucion(Dinero devuelto) {
        return Partidas.dos(FONDO_DEL_GRUPO, AporteAlFondo.CAJA_CUSTODIA, devuelto);
    }
}
