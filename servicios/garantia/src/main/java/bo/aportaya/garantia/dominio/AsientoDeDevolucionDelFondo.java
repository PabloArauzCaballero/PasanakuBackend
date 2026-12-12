package bo.aportaya.garantia.dominio;

import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * D24 · el asiento que el mayor tiene que registrar cuando el fondo de garantia se devuelve a los participantes.
 *
 * <p>Este servicio no escribe el libro (invariante 12): propone, y {@code nucleo-financiero} registra una vez por evento.
 * Es el INVERSO del ingreso del recargo por mora: el recargo entro {@code D SALDO_USUARIOS / H FONDO_DE_GARANTIA}; la
 * devolucion saca lo mismo, {@code D FONDO_DE_GARANTIA / H SALDO_USUARIOS}, por el total devuelto. Cuentas LOGICAS: el
 * codigo del plan lo mapea el mayor (A5).
 *
 * <p>Se asienta agregado por fondo: la billetera de cada participante necesita su usuario, que garantia no tiene
 * (regla 98.1), y queda declarado como pendiente. Un fondo que se cierra en cero no tiene asiento: no hay que asentar.
 */
public record AsientoDeDevolucionDelFondo(UUID fondoId, Dinero totalDevuelto) {

    public static final String RESERVA = "FONDO_DE_GARANTIA";
    public static final String SALDO_USUARIOS = "SALDO_USUARIOS";
    public static final String ORIGEN_TIPO = "AJUSTE";

    public AsientoDeDevolucionDelFondo {
        if (totalDevuelto.esNegativo()) {
            throw new ErrorDeDominio("La devolucion del fondo no puede ser negativa (regla 91.2.2).");
        }
    }

    /** Vacio cuando no hay nada que devolver: el evento sale sin {@code asiento}. */
    public List<Map<String, Object>> partidas() {
        if (totalDevuelto.esCero()) {
            return List.of();
        }
        String monto = totalDevuelto.toString();
        String cero = Dinero.cero(totalDevuelto.moneda()).toString();
        String moneda = totalDevuelto.moneda().name();
        return List.of(
                Map.of("cuenta", RESERVA, "debe", monto, "haber", cero, "moneda", moneda),
                Map.of("cuenta", SALDO_USUARIOS, "debe", cero, "haber", monto, "moneda", moneda));
    }

    /** La forma que viaja en el evento: cadenas decimales, nunca numeros. */
    public Map<String, Object> comoCarga() {
        return Map.of("origenTipo", ORIGEN_TIPO, "origenId", fondoId.toString(), "partidas", partidas());
    }
}
