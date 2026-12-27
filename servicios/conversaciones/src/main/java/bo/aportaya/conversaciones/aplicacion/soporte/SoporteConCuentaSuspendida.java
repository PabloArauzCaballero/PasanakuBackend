package bo.aportaya.conversaciones.aplicacion.soporte;

import bo.aportaya.conversaciones.dominio.soporte.ErroresDeSoporte;
import bo.aportaya.conversaciones.generado.tables.records.TicketAtencionRecord;
import bo.aportaya.conversaciones.infraestructura.soporte.TicketRepositorio;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * CU-160 · lo que cambia cuando pide ayuda alguien con la cuenta suspendida: un tope de casos por dia, y la marca que le avisa a
 * quien atiende que no hable del motivo. Sin suspension no cambia nada.
 */
@Component
public class SoporteConCuentaSuspendida {

    private static final Duration DIA = Duration.ofDays(1);

    private final CuentaSuspendida cuenta;
    private final TicketRepositorio tickets;
    private final ParametrosDeSoporte parametros;

    public SoporteConCuentaSuspendida(
            CuentaSuspendida cuenta, TicketRepositorio tickets, ParametrosDeSoporte parametros) {
        this.cuenta = cuenta;
        this.tickets = tickets;
        this.parametros = parametros;
    }

    /** Las ultimas 24 horas, y no el dia del calendario. Quien llama ya serializo las aperturas de la persona. */
    public void exigirCasoDelDia(DSLContext dsl, UUID persona, OffsetDateTime ahora) {
        if (!cuenta.ahora()) {
            return;
        }
        int tope = parametros.casosPorDiaConCuentaSuspendida();
        var recientes = tickets.abiertosDesde(dsl, persona, ahora.minus(DIA));
        if (recientes.size() >= tope) {
            var libera = recientes.get(recientes.size() - tope).plus(DIA);
            throw ErroresDeSoporte.casosDelDia(Duration.between(ahora, libera));
        }
    }

    /** Vale lo ultimo: cuando la persona vuelve a escribir sin la suspension, la marca se va. */
    public void anotar(TicketAtencionRecord t) {
        t.setCuentaSuspendida(cuenta.ahora());
    }

    public boolean suspendida() {
        return cuenta.ahora();
    }
}
