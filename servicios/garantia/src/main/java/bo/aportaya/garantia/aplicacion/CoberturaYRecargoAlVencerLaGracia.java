package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.aplicacion.AperturaAutomaticaDelExpediente.CuotaEnMora;
import bo.aportaya.garantia.aplicacion.CoberturaAutomatica.CuotaImpaga;
import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio;
import bo.aportaya.garantia.infraestructura.FondoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * H2.S1.M9 · el DISPARO del modelo A: al vencer la gracia de una cuota ({@code aportes.cuota_en_mora}) el sistema cubre la
 * cuota con el fondo SEGREGADO del grupo ({@link CoberturaAutomatica}, que deja al moroso debiendole al fondo) y aplica el
 * recargo por mora ({@link RecargoPorMoraAutomatico}, a favor del perjudicado). Es lo que faltaba conectar para retirar la
 * «cobertura del fondo» vieja (el recargo por el evento {@code aporte_aplicado} y la billetera de sistema del fondo).
 *
 * <p>Idempotente de punta a punta: la cobertura lo es por obligacion (indice unico + clave del movimiento) y el recargo
 * por la precondicion en su UPDATE; reprocesar el mismo aviso no repite nada. Todo va en UNA transaccion (la cobertura, la
 * deuda con el fondo y el recargo son del mismo agregado, el expediente): si el recargo falla, la cobertura se deshace y el
 * reintento del aviso la repite entera. Ninguna llamada remota cae dentro: todo lo que lee es de la base de este servicio.
 *
 * <p>Un grupo SIN fondo no es un error ni un reintento eterno: no hay con que cubrir ({@link Resultado#SIN_FONDO}) y el
 * expediente sigue su debido proceso. Sin saldo en el fondo tampoco se cubre ni se aplica recargo (no se inventa una deuda:
 * la deuda con el fondo nace al cubrir); la cuota sigue impaga y la cobertura RECHAZADA con su motivo visible (supuesto S2,
 * a confirmar con Pablo). No sanciona: el expediente ya nacio con su plazo de descargo (regla 91.4).
 */
@Service
@ConditionalOnProperty(name = "aportaya.modelo-a.habilitado", havingValue = "true")
public class CoberturaYRecargoAlVencerLaGracia {

    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-0000000000f4");

    public enum Resultado {
        COBERTURA_Y_RECARGO,
        SIN_FONDO,
        SIN_SALDO,
        GRACIA_NO_VENCIDA,
        SIN_EXPEDIENTE
    }

    private final Datos datos;
    private final FondoRepositorio fondos;
    private final ExpedienteRepositorio expedientes;
    private final CoberturaAutomatica cobertura;
    private final RecargoPorMoraAutomatico recargo;
    private final Reloj reloj;

    public CoberturaYRecargoAlVencerLaGracia(
            Datos datos,
            FondoRepositorio fondos,
            ExpedienteRepositorio expedientes,
            CoberturaAutomatica cobertura,
            RecargoPorMoraAutomatico recargo,
            Reloj reloj) {
        this.datos = datos;
        this.fondos = fondos;
        this.expedientes = expedientes;
        this.cobertura = cobertura;
        this.recargo = recargo;
        this.reloj = reloj;
    }

    /** Lo que el aviso no trae, se deriva: el fin de la gracia es el dia anterior al primer dia de mora. */
    static LocalDate finDeGraciaDe(CuotaEnMora e, LocalDate hoy) {
        return e.finDeGracia() != null ? e.finDeGracia() : hoy.minusDays(e.diasMora());
    }

    @Transactional
    public Resultado aplicar(CuotaEnMora e, UUID usuarioId) {
        LocalDate finDeGracia = finDeGraciaDe(e, reloj.hoy());
        if (!reloj.hoy().isAfter(finDeGracia)) {
            return Resultado.GRACIA_NO_VENCIDA;
        }
        ContextoSesion ctx =
                ContextoSesion.deSistema(PROCESO, new Traza(e.correlationId().toString()));
        record Contexto(Optional<ExpedienteRepositorio.Expediente> expediente, boolean hayFondo) {}
        Contexto previo = datos.conContexto(
                ctx,
                dsl -> new Contexto(
                        expedientes.porObligacion(dsl, e.obligacionId()),
                        fondos.delGrupo(dsl, e.grupoId()).isPresent()));
        if (previo.expediente().isEmpty()) {
            // El expediente lo abre el paso anterior; sin el no hay a que colgar la deuda con el fondo.
            return Resultado.SIN_EXPEDIENTE;
        }
        if (!previo.hayFondo()) {
            return Resultado.SIN_FONDO;
        }
        UUID registroId = previo.expediente().get().id();

        var cubierta = cobertura.cubrir(new CuotaImpaga(
                e.grupoId(),
                registroId,
                e.obligacionId(),
                e.periodoId(),
                e.participanteId(),
                usuarioId,
                e.montoPendiente(),
                finDeGracia,
                e.correlationId()));
        if (cubierta == CoberturaAutomatica.Resultado.SIN_SALDO) {
            return Resultado.SIN_SALDO;
        }
        if (cubierta == CoberturaAutomatica.Resultado.GRACIA_NO_VENCIDA) {
            return Resultado.GRACIA_NO_VENCIDA;
        }
        // CUBIERTA o YA_CUBIERTA: la deuda con el fondo existe; el recargo se suma a ella una sola vez.
        recargo.aplicar(registroId, e.montoPendiente(), finDeGracia, e.correlationId());
        return Resultado.COBERTURA_Y_RECARGO;
    }
}
