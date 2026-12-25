package bo.aportaya.notificaciones.dominio;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

/**
 * Las variables con que se renderiza cada plantilla del ciclo, armadas SOLO con lo que trae el evento. Puro.
 *
 * <p><b>D-1 (resuelta con B-58, pacto v2):</b> las plantillas aprobadas piden el nombre del grupo y el numero de
 * periodo. Notificaciones no puede leer la base de grupos ni de aportes (invariante 11) y no inventa: los recibe en el
 * evento ({@code grupoNombre}, {@code periodoNumero}). Si el evento no los trae, NO se arma el aviso (antes se
 * renderizaba «(sin dato)»): quien decide no avisar es {@code AvisosDelCiclo}. Lo que se usa: el importe CON su moneda
 * (regla 91.1.2), el grupo y el periodo tal como los informo grupos, y el pago como comprobante.
 */
public final class VariablesDelAviso {

    private VariablesDelAviso() {}

    /** {@code APORTE_ACREDITADO_*}: {@code monto, grupo, periodo, comprobante}. */
    public static Map<String, String> aporteAcreditado(
            BigDecimal monto, String moneda, String grupoNombre, int periodoNumero, UUID pagoId) {
        return Map.of(
                "monto",
                monto.toPlainString() + " " + moneda,
                "grupo",
                grupoNombre,
                "periodo",
                Integer.toString(periodoNumero),
                "comprobante",
                pagoId.toString());
    }

    /** D-16: las fechas de los avisos, como se leen en Bolivia ({@code dd/MM/aaaa}). */
    private static final java.time.format.DateTimeFormatter FECHA =
            java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy");

    /** El importe CON su moneda (regla 91.1.2), sin redondear: tal como lo dijo el dueño. */
    public static String importe(BigDecimal monto, String moneda) {
        return monto.toPlainString() + " " + moneda;
    }

    public static String fecha(java.time.LocalDate dia) {
        return FECHA.format(dia);
    }

    private static final java.time.format.DateTimeFormatter FECHA_Y_HORA = java.time.format.DateTimeFormatter.ofPattern(
                    "dd/MM/yyyy HH:mm")
            .withZone(bo.aportaya.plataforma.dominio.Reloj.ZONA);

    /** Cuando ocurrio el hecho, en hora de Bolivia: un aviso puede llegar mucho despues. */
    public static String fechaYHora(java.time.Instant cuando) {
        return FECHA_Y_HORA.format(cuando);
    }

    /** «2», «2 y 5» o «2, 5 y 7»: los turnos de quien tiene mas de un cupo. */
    public static String enumerar(java.util.SortedSet<Integer> numeros) {
        var textos = numeros.stream().map(String::valueOf).toList();
        int ultimo = textos.size() - 1;
        return ultimo <= 0
                ? String.join("", textos)
                : String.join(", ", textos.subList(0, ultimo)) + " y " + textos.get(ultimo);
    }

    /** {@code GRUPO_COMPLETO_*}: {@code grupo, cupos, fecha_sorteo} (D-16: consultados a grupos). */
    public static Map<String, String> grupoCompleto(String grupo, int cupos, java.time.LocalDate fechaSorteo) {
        return Map.of("grupo", grupo, "cupos", Integer.toString(cupos), "fecha_sorteo", fecha(fechaSorteo));
    }

    /** {@code SORTEO_REALIZADO_*}: {@code grupo, turno, total, fecha_turno}. */
    public static Map<String, String> sorteoRealizado(
            String grupo, int turno, int total, java.time.LocalDate fechaTurno) {
        return Map.of(
                "grupo",
                grupo,
                "turno",
                Integer.toString(turno),
                "total",
                Integer.toString(total),
                "fecha_turno",
                fecha(fechaTurno));
    }

    /** {@code ENTREGA_ACREDITADA_*}: {@code monto, grupo, turno, saldo} (neto de entregas, saldo del mayor). */
    public static Map<String, String> entregaAcreditada(
            BigDecimal neto, String moneda, String grupo, int turno, BigDecimal saldo) {
        return Map.of(
                "monto",
                importe(neto, moneda),
                "grupo",
                grupo,
                "turno",
                Integer.toString(turno),
                "saldo",
                importe(saldo, moneda));
    }

    /** {@code ENTREGA_DEVUELTA_*}: {@code monto, que_corregir}. */
    public static Map<String, String> entregaDevuelta(BigDecimal neto, String moneda, String motivo) {
        return Map.of("monto", importe(neto, moneda), "que_corregir", queCorregir(motivo));
    }

    /** Lo que la persona puede hacer, segun el motivo que informo entregas. Uno que no conocemos pide revisar los datos. */
    static String queCorregir(String motivo) {
        return switch (motivo) {
            case "CUENTA_INEXISTENTE" -> "El número de cuenta no existe: registrá la cuenta con el número correcto.";
            case "CUENTA_CERRADA" -> "La cuenta está cerrada: registrá otra cuenta a tu nombre.";
            case "TITULAR_NO_COINCIDE" -> "El nombre del titular no coincide: registrá una cuenta a tu nombre.";
            case "MONEDA_INCOMPATIBLE" -> "La cuenta es de otra moneda: registrá una en la moneda del grupo.";
            case "CUENTA_INACTIVA" -> "La cuenta no puede recibir depósitos: registrá otra cuenta a tu nombre.";
            default -> "Revisá los datos de tu cuenta de cobro.";
        };
    }

    /** {@code APORTE_POR_VENCER_*} / {@code APORTE_VENCIDO_*}: {@code monto, grupo, fecha_limite}. */
    public static Map<String, String> recordatorioDeAporte(
            BigDecimal saldoPendiente, String moneda, String grupo, java.time.LocalDate fechaLimite) {
        return Map.of("monto", importe(saldoPendiente, moneda), "grupo", grupo, "fecha_limite", fecha(fechaLimite));
    }
}
