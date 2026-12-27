package bo.aportaya.identidad.infraestructura;

import bo.aportaya.identidad.dominio.RepartoDeCorreos.Motivo;
import bo.aportaya.identidad.dominio.RepartoDeCorreos.Parte;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Component;

/** Cuantos codigos de alta salen: por correo de destino, por red y entre todos (condicion 158). */
@Component
public class LimitesDelCodigoDeAlta {

    /** Desde esta red ya se pidieron los del dia. */
    static final CodigoError RED_AL_TOPE = CodigoError.de(1, 15);
    /** Entre todos ya se mandaron los del dia. */
    static final CodigoError ALTA_AL_TOPE = CodigoError.de(1, 16);

    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("d/M 'a las' HH:mm");

    private final CupoDeCorreosEnBase cupo;
    private final GeneradorDeCodigoDeCorreo codigos;

    public LimitesDelCodigoDeAlta(CupoDeCorreosEnBase cupo, GeneradorDeCodigoDeCorreo codigos) {
        this.cupo = cupo;
        this.codigos = codigos;
    }

    /**
     * El lugar en el cupo comun. Se pide tambien cuando el correo ya tiene cuenta y no se le manda nada: si no contara, la
     * respuesta con el cupo lleno diria cual tiene cuenta. Con el codigo fijo de TEST no sale ningun correo y no se cuenta.
     */
    UUID reservar(DSLContext dsl, String ip) {
        if (!codigos.seEnviaPorCorreo()) {
            return null;
        }
        var lugar = cupo.pedir(dsl, Parte.ALTA, null, ip);
        if (lugar.hay()) {
            return lugar.reserva();
        }
        String desde = lugar.desde().atZoneSameInstant(Reloj.ZONA).format(HORA);
        Map<String, Object> detalle = Map.of("desde", lugar.desde().toString());
        if (lugar.motivo() == Motivo.RED) {
            throw new ErrorDeNegocio(
                    RED_AL_TOPE,
                    "Ahora no podemos mandar el codigo por esta conexion, que pueden compartir muchas personas. Proba a"
                            + " partir del " + desde + ", o desde otra.",
                    detalle);
        }
        throw new ErrorDeNegocio(
                ALTA_AL_TOPE,
                "Por hoy no podemos mandar mas codigos. Volve a intentar a partir del " + desde + ".",
                detalle);
    }

    /**
     * El lugar para que alguien del personal confirme su correo. Sale de su parte: que las altas hayan llenado la suya no lo
     * deja afuera. Va por la misma conexion que el codigo: si el codigo no se guarda, el lugar tampoco queda gastado.
     */
    UUID reservarDelPersonal(DSLContext dsl, UUID operador) {
        if (!codigos.seEnviaPorCorreo()) {
            return null;
        }
        var lugar = cupo.pedir(dsl, Parte.INTERNO, operador, null);
        if (lugar.hay()) {
            return lugar.reserva();
        }
        throw new ErrorDeNegocio(
                CodigoError.de(1, 7),
                "Por ahora no podemos mandar mas correos. Intenta mas tarde.",
                Map.of("desde", lugar.desde().toString()));
    }

    void verificar(DSLContext dsl, String huella, OffsetDateTime ahora, Record pol) {
        Integer dia = (Integer) dsl.fetchValue(
                "SELECT count(*)::int FROM identidad.token_verificacion WHERE proposito = ? AND firma_hmac = ? AND emitido_en >= ?::timestamptz",
                VerificacionCorreoRepositorio.PROPOSITO,
                huella,
                ahora.minusDays(1));
        if (dia != null && dia >= pol.get("max_emisiones_por_dia", Short.class)) {
            throw new ErrorDeNegocio(CodigoError.de(1, 8), "Alcanzaste el limite diario de codigos para este correo.");
        }
        Integer hora = (Integer) dsl.fetchValue(
                "SELECT count(*)::int FROM identidad.token_verificacion WHERE proposito = ? AND firma_hmac = ? AND emitido_en >= ?::timestamptz",
                VerificacionCorreoRepositorio.PROPOSITO,
                huella,
                ahora.minusHours(1));
        if (hora != null && hora >= pol.get("max_reenvios_por_hora", Short.class) + 1) {
            throw new ErrorDeNegocio(
                    CodigoError.de(1, 8), "Alcanzaste el limite de codigos por hora para este correo.");
        }
        OffsetDateTime ultima = (OffsetDateTime) dsl.fetchValue(
                "SELECT max(emitido_en) FROM identidad.token_verificacion WHERE proposito = ? AND firma_hmac = ?",
                VerificacionCorreoRepositorio.PROPOSITO,
                huella);
        if (ultima != null
                && ultima.plusSeconds(pol.get("cooldown_reenvio_segundos", Integer.class))
                        .isAfter(ahora)) {
            throw new ErrorDeNegocio(CodigoError.de(1, 8), "Espera un momento antes de pedir otra combinacion.");
        }
    }
}
