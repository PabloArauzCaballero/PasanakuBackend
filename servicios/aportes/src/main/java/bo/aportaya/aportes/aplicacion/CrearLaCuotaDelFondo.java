package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.infraestructura.CoberturaEnLaCuotaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * ADR-056 A1 · {@code garantia.aporte_al_fondo_calculado}: se crea el concepto aparte {@code APORTE_FONDO_GARANTIA}. No
 * es parte del pozo: no cuenta para el recaudo, ni genera mora ni recargo. El aviso solo sale con el modelo A encendido.
 */
@Service
public class CrearLaCuotaDelFondo {

    public static final String CONSUMIDOR = "aportes.cuota-del-fondo";

    private static final UUID PROCESO = UUID.fromString("00000000-0000-0000-0000-00000000c0c1");

    public record Calculado(
            UUID eventoId,
            UUID correlationId,
            UUID grupoId,
            UUID periodoId,
            UUID cupoId,
            UUID participanteId,
            Dinero monto,
            LocalDate vence,
            LocalDate finDeGracia) {}

    private final Datos datos;
    private final CoberturaEnLaCuotaRepositorio cuotas;
    private final Consumidos consumidos;

    public CrearLaCuotaDelFondo(Datos datos, CoberturaEnLaCuotaRepositorio cuotas, Consumidos consumidos) {
        this.datos = datos;
        this.cuotas = cuotas;
        this.consumidos = consumidos;
    }

    @Transactional
    public boolean crear(Calculado c) {
        var ctx = ContextoSesion.deSistema(PROCESO, new Traza(c.correlationId().toString()));
        return datos.conContexto(
                ctx,
                dsl -> consumidos.registrar(dsl, c.eventoId(), CONSUMIDOR)
                        && cuotas.crearAporteAlFondo(
                                dsl,
                                c.grupoId(),
                                c.periodoId(),
                                c.cupoId(),
                                c.participanteId(),
                                c.monto(),
                                c.vence(),
                                c.finDeGracia()));
    }
}
