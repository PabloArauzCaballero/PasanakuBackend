package bo.aportaya.plataforma.mensajeria;

import bo.aportaya.plataforma.dominio.Indicador;
import bo.aportaya.plataforma.mensajeria.CalculadorDeIndicadores.Calculado;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import org.jooq.DSLContext;

/**
 * Tableros (CU-98) · el lado que CALCULA: un servicio dueño publica sus indicadores para que {@code auditoria} los
 * guarde en {@code indicador_kpi} y los publique. Ningun otro servicio lee la base de este (invariante 11): el numero
 * viaja como hecho.
 *
 * <p>Es la excepcion declarada a «la carga lleva identificadores» de {@link EventoDominio}: aca el valor ES el hecho
 * (lo que medio el dueño en ese momento), y {@code auditoria} no tiene a quien preguntarlo despues.
 *
 * <p>Un indicador sin valor ({@code SIN_DATOS}, {@code MUESTRA_INSUFICIENTE}...) no va por ese evento: emitir un cero
 * seria mentir. Sale por otro, {@code <modulo>.indicador_sin_valor}, que lleva solo el motivo, para que el tablero explique
 * el hueco. Es un tipo aparte para no cambiarle nada a quien ya lee el primero.
 */
public final class PublicadorDeIndicadores {

    /** AAAA, AAAA-MM o AAAA-MM-DD: la granularidad de CU-98. */
    private static final Pattern PERIODO = Pattern.compile("^\\d{4}(-\\d{2}(-\\d{2})?)?$");

    private final Outbox outbox;
    private final String modulo;

    public PublicadorDeIndicadores(Outbox outbox, String modulo) {
        this.outbox = outbox;
        this.modulo = modulo;
    }

    /** Emite por outbox, en la transaccion del que llama. Devuelve si emitio. */
    public boolean publicar(
            DSLContext dsl, Calculado calculado, String periodo, boolean provisorio, UUID correlationId) {
        var evento = evento(modulo, calculado, periodo, provisorio, correlationId);
        outbox.emitir(
                dsl,
                evento.orElseGet(() -> eventoSinValor(
                        modulo, calculado.indicador(), periodo, calculado.reconstruible(), correlationId)));
        return evento.isPresent();
    }

    /** Puro: por que ese indicador no tiene valor en ese periodo. */
    static EventoDominio eventoSinValor(
            String modulo, Indicador indicador, String periodo, boolean reconstruible, UUID correlationId) {
        var carga = new HashMap<String, Object>();
        carga.put("codigo", indicador.codigo());
        carga.put("periodo", periodo);
        carga.put("motivo", indicador.motivo().name());
        carga.put("reconstruible", reconstruible);
        if (indicador.unidad() != Indicador.Unidad.DINERO || indicador.moneda() != null) {
            carga.put("unidad", unidad(indicador));
        }
        return new EventoDominio(
                modulo + ".indicador_sin_valor",
                "indicador",
                agregado(modulo, indicador, periodo),
                carga,
                correlationId);
    }

    /** Determinista por (modulo, codigo, periodo): un recalculo del mismo periodo es el MISMO agregado. */
    private static UUID agregado(String modulo, Indicador indicador, String periodo) {
        return UUID.nameUUIDFromBytes(
                (modulo + "|" + indicador.codigo() + "|" + periodo).getBytes(StandardCharsets.UTF_8));
    }

    /** Puro: el evento que corresponde, o nada si el indicador no tiene valor. */
    public static Optional<EventoDominio> evento(
            String modulo, Calculado calculado, String periodo, boolean provisorio, UUID correlationId) {
        Indicador indicador = calculado.indicador();
        String nombre = calculado.nombre();
        if (nombre == null || nombre.isBlank() || nombre.length() > 80) {
            throw new IllegalArgumentException(
                    "El nombre del indicador " + indicador.codigo() + " es obligatorio y" + " de hasta 80 caracteres.");
        }
        if (periodo == null || !PERIODO.matcher(periodo).matches()) {
            throw new IllegalArgumentException("El periodo es AAAA, AAAA-MM o AAAA-MM-DD; llego «" + periodo + "».");
        }
        if (indicador.valor() == null) {
            return Optional.empty();
        }
        var carga = new HashMap<String, Object>();
        carga.put("codigo", indicador.codigo());
        carga.put("nombre", nombre);
        carga.put("valor", indicador.valor().toPlainString());
        carga.put("unidad", unidad(indicador));
        carga.put("periodo", periodo);
        carga.put("casos", indicador.muestra());
        carga.put("provisorio", provisorio);
        carga.put("dimension", "GLOBAL");
        carga.put("reconstruible", calculado.reconstruible());
        carga.put("soloLibro", calculado.soloLibro());
        PersonasDetras personas = calculado.personas();
        if (personas != null) {
            carga.put("personas", personas.total());
            carga.put("esSaldo", personas.esSaldo());
            if (personas.margen() != null) {
                carga.put("margen", personas.margen().toPlainString());
            }
        }
        return Optional.of(new EventoDominio(
                modulo + ".indicador_calculado",
                "indicador",
                agregado(modulo, indicador, periodo),
                carga,
                correlationId));
    }

    /** La unidad tal como la guarda {@code indicador_kpi} (15 caracteres): el dinero, por su moneda. */
    static String unidad(Indicador i) {
        return switch (i.unidad()) {
            case DINERO -> i.moneda().name();
            case CONTEO -> "CONTEO";
            case PORCENTAJE -> "PORCENTAJE";
            case DIAS -> "DIAS";
            case RAZON -> "VECES";
            case MILISEGUNDOS -> "MILISEGUNDOS";
            case HORAS -> "HORAS";
        };
    }
}
