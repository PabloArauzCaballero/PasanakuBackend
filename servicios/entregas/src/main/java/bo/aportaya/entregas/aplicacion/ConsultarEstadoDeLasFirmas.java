package bo.aportaya.entregas.aplicacion;

import bo.aportaya.entregas.infraestructura.LecturaDeEntregasRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * R10-16 (REV-10, 2.ª pasada) · lo que el portal necesita para mostrar un estado HONESTO en vez de una caida sin aviso:
 * desde cuando el segundo factor es obligatorio (configuracion, P-18), si la convivencia sigue, que evidencia se exige,
 * cuantas entregas vivas no se pueden pagar ni mostrar porque grupos todavia no confirmo a su titular, y si existe un
 * verificador de titularidad de cuentas (P-25). Solo cifras y fechas: ningun dato de personas.
 */
@Service
public class ConsultarEstadoDeLasFirmas {

    /** Entregas que todavia esperan autorizacion o emision. */
    private static final List<String> VIVAS = List.of(
            "PROGRAMADA",
            "LISTA_PARA_ENTREGA",
            "AUTORIZADA",
            "BLOQUEADA_POR_FONDO_INCOMPLETO",
            "BLOQUEADA_POR_VALIDACION");

    private final Datos datos;
    private final LecturaDeEntregasRepositorio lecturas;
    private final ExigenciaDeStepUp stepUp;
    private final Reloj reloj;

    public ConsultarEstadoDeLasFirmas(
            Datos datos, LecturaDeEntregasRepositorio lecturas, ExigenciaDeStepUp stepUp, Reloj reloj) {
        this.datos = datos;
        this.lecturas = lecturas;
        this.stepUp = stepUp;
        this.reloj = reloj;
    }

    /**
     * {@code verificadorDeCuentas}: hoy siempre {@code false}. No existe verificador de titularidad (R10-02, P-25): ninguna
     * cuenta puede quedar VERIFICADA y no hay desembolso posible hasta que exista.
     */
    public record Estado(
            OffsetDateTime stepUpExigidoDesde,
            boolean convivenciaVigente,
            String evidenciaExigida,
            int entregasSinTitularConfirmado,
            boolean verificadorDeCuentas) {}

    @Transactional(readOnly = true)
    public Estado ver(ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        int sinTitular = datos.conContexto(ctx, dsl -> lecturas.omitidasSinTitular(dsl, VIVAS, false));
        return new Estado(
                stepUp.exigidoDesde(), ahora.isBefore(stepUp.exigidoDesde()), "STEP_UP_V2", sinTitular, false);
    }
}
