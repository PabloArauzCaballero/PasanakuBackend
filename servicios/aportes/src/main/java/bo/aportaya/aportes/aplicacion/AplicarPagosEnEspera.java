package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.infraestructura.PagoSinAplicarRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-173 · el QR entro mientras la misma cuota se estaba pagando con saldo. Si ese debito no salio, la cuota se sigue debiendo y
 * este pago la cubre solo. Si salio, son dos pagos de la misma cuota: queda para Tesoreria.
 */
@Service
public class AplicarPagosEnEspera {

    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000173");

    private final Datos datos;
    private final PagoSinAplicarRepositorio pagos;
    private final PagosSinAplicar sinAplicar;
    private final Reloj reloj;

    public AplicarPagosEnEspera(Datos datos, PagoSinAplicarRepositorio pagos, PagosSinAplicar sinAplicar, Reloj reloj) {
        this.datos = datos;
        this.pagos = pagos;
        this.sinAplicar = sinAplicar;
        this.reloj = reloj;
    }

    @Transactional(readOnly = true)
    public List<UUID> enEspera(int limite) {
        return datos.conContexto(contexto(UUID.randomUUID()), dsl -> pagos.enEspera(dsl, limite));
    }

    /** {@code true} si lo aplico. Cada uno en su transaccion: uno que falla no frena a los demas. */
    @Transactional
    public boolean intentar(UUID id) {
        UUID traza = UUID.randomUUID();
        return datos.conContexto(contexto(traza), dsl -> pagos.bloquear(dsl, id)
                .filter(p -> PagoSinAplicarRepositorio.PENDIENTE.equals(p.estado()))
                .map(p -> sinAplicar
                        .aplicar(dsl, p, false, reloj.ahora().atOffset(ZoneOffset.UTC), traza)
                        .isEmpty())
                .orElse(false));
    }

    private static ContextoSesion contexto(UUID traza) {
        return ContextoSesion.deSistema(PROCESO, new Traza(traza.toString()));
    }
}
