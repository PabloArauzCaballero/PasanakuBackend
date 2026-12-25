package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.infraestructura.ConsumoDeLimitesRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Lo que {@code cumplimiento} necesita para su CU-40 y antes leia de esta base: el nivel de diligencia de la cuenta y
 * lo consumido en las ventanas vigentes (H4.S5.M2, regla 98.1.1).
 *
 * <p>Solo la identidad de servicio {@code SERVICIO_CUMPLIMIENTO} (o el propio backend) lo pide: la ruta lo exige con
 * {@code @Permiso} y esta clase lo vuelve a exigir por el rol del contexto, como {@link ReglasDeEjecucion} hace con
 * entregas e inversiones. La politica de fila de {@code consumo_limite} reserva la lectura al sistema; se lee con ese
 * rol y el filtro por cuenta lo pone la consulta.
 *
 * <p>No decide nada: el acumulado que vale para mover plata es el que el CU-40 de este servicio lee bloqueando dentro
 * de la transaccion de la operacion.
 */
@Service
public class ConsultarConsumoDeLimites {

    static final String SERVICIO_CUMPLIMIENTO = "SERVICIO_CUMPLIMIENTO";

    private final Datos datos;
    private final CuentaBilleteraRepositorio cuentas;
    private final ConsumoDeLimitesRepositorio consumos;
    private final Reloj reloj;

    public ConsultarConsumoDeLimites(
            Datos datos, CuentaBilleteraRepositorio cuentas, ConsumoDeLimitesRepositorio consumos, Reloj reloj) {
        this.datos = datos;
        this.cuentas = cuentas;
        this.consumos = consumos;
        this.reloj = reloj;
    }

    /** Vacio si la cuenta no existe: la ruta responde 404 y quien pregunta deniega. */
    @Transactional(readOnly = true)
    public Optional<Salida> ejecutar(UUID cuentaId, ContextoSesion ctx) {
        ReglasDeEjecucion.exigirServicio(ctx, SERVICIO_CUMPLIMIENTO, CodigoError.de(40, 4));
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(
                ctx,
                dsl -> Datos.comoSistema(dsl, () -> cuentas.ver(dsl, cuentaId)
                        .map(cuenta -> new Salida(
                                cuenta.id(),
                                cuenta.nivelDiligencia(),
                                ahora,
                                consumos.vigentes(dsl, cuenta.id(), ahora).stream()
                                        .map(c -> new Consumo(
                                                c.limiteId(),
                                                c.ventanaInicio(),
                                                c.ventanaFin(),
                                                Dinero.de(c.montoAcumulado(), cuenta.moneda()),
                                                c.cantidadAcumulada()))
                                        .toList()))));
    }

    public record Salida(
            UUID cuentaId, String nivelDebidaDiligencia, OffsetDateTime alCorteDe, List<Consumo> consumos) {}

    /** El acumulado va en la moneda de la cuenta: {@code consumo_limite} no la guarda y un importe no viaja sin ella. */
    public record Consumo(
            UUID limiteId,
            OffsetDateTime ventanaInicio,
            OffsetDateTime ventanaFin,
            Dinero montoAcumulado,
            int cantidadAcumulada) {

        public Moneda moneda() {
            return montoAcumulado.moneda();
        }
    }
}
