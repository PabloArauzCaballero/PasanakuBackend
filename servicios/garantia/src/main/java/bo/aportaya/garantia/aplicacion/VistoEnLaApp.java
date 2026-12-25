package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.dominio.AvisoGuardado.Tipo;
import bo.aportaya.garantia.dominio.PlazoDelExpediente;
import bo.aportaya.garantia.infraestructura.AccesosDePersonas;
import bo.aportaya.garantia.infraestructura.ConstanciasDeAviso;
import bo.aportaya.garantia.infraestructura.ConstanciasDeAviso.Origen;
import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio;
import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio.Expediente;
import bo.aportaya.plataforma.dominio.CalendarioHabil;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * R-GAR-21 · abrir el propio expediente tambien prueba que la persona se entero, aunque ningun aviso le haya llegado (una
 * cuenta suspendida sin correo comprobado no puede abrir su bandeja). Si ya constaba, no mueve la fecha; si no, el plazo
 * corre entero desde ahora. Si despues llega el aviso con una fecha posterior, vale esa.
 *
 * <p>Solo el detalle: ver la lista no alcanza. Corre como sistema, dentro de la transaccion de la lectura, y despues de
 * comprobar que el expediente es de quien lo abre.
 */
@Component
public class VistoEnLaApp {

    private final ExpedienteRepositorio expedientes;
    private final FirmezaDelExpediente firmeza;
    private final Reloj reloj;
    private final CalendarioHabil calendario;
    private final DiasParaResponder diasParaResponder;
    private final RestriccionDelExpediente restricciones;
    private final AccesosDePersonas accesos = new AccesosDePersonas();
    private final ConstanciasDeAviso constancias = new ConstanciasDeAviso();

    public VistoEnLaApp(
            ExpedienteRepositorio expedientes,
            FirmezaDelExpediente firmeza,
            Outbox outbox,
            Reloj reloj,
            CalendarioHabil calendario,
            @Value("${aportaya.incumplimiento.dias-habiles-de-descargo}") int diasDeDescargo,
            @Value("${aportaya.incumplimiento.dias-habiles-de-apelacion}") int diasDeApelacion) {
        this.expedientes = expedientes;
        this.firmeza = firmeza;
        this.restricciones = new RestriccionDelExpediente(outbox);
        this.reloj = reloj;
        this.calendario = calendario;
        this.diasParaResponder = new DiasParaResponder(calendario, diasDeDescargo, diasDeApelacion);
    }

    void anotar(DSLContext dsl, Expediente mio, ContextoSesion persona) {
        if (!falta(dsl, mio)) {
            return; // lo normal: sin candado, la lectura no espera a nadie
        }
        expedientes.bloquear(dsl, mio.id());
        if (!falta(dsl, mio)) {
            return;
        }
        OffsetDateTime ahora = ahora();
        Tipo tipo =
                switch (firmeza.de(dsl, mio, ahora)) {
                    case EN_PLAZO_DE_DESCARGO -> Tipo.DESCARGO_HABILITADO;
                    case EN_PLAZO_DE_APELACION -> Tipo.DESCARGO_RESUELTO;
                    default -> Tipo.APELACION_RESUELTA;
                };
        boolean abrePlazo = tipo != Tipo.APELACION_RESUELTA;
        constancias.registrar(
                dsl,
                mio.id(),
                tipo,
                Origen.APP,
                ahora,
                abrePlazo
                        ? PlazoDelExpediente.limite(ahora, diasParaResponder.de(dsl, mio.id(), tipo), calendario)
                        : ConstanciasDeAviso.sinPlazo(ahora),
                UUID.randomUUID(),
                ahora);
        String estado = expedientes.estadoCorriente(dsl, mio.id());
        expedientes.registrarTransicion(
                dsl,
                mio.id(),
                estado,
                estado,
                abrePlazo
                        ? "La persona abrio su expediente en la app: desde aca corre su plazo"
                        : "La persona abrio su expediente en la app y se entero de que se rechazo su apelacion",
                null,
                persona.usuarioId(),
                false,
                ahora);
        if (abrePlazo) {
            restricciones.levantarPorPlazoAbierto(dsl, mio, persona, ahora);
        }
    }

    /** Con el plazo frenado no se anota: esa constancia no valdria, y cada visita agregaria otra (R-GAR-22). */
    private boolean falta(DSLContext dsl, Expediente mio) {
        return faltaConstancia(dsl, mio) && accesos.frenado(dsl, mio.id()).isEmpty();
    }

    private boolean faltaConstancia(DSLContext dsl, Expediente mio) {
        return switch (firmeza.de(dsl, mio, ahora())) {
            case EN_PLAZO_DE_DESCARGO -> firmeza.limiteDeDescargo(dsl, mio.id()).isEmpty();
            case EN_PLAZO_DE_APELACION ->
                firmeza.limiteDeApelacion(dsl, mio.id()).isEmpty();
            case EN_APELACION -> firmeza.rechazoPorAvisar(dsl, mio.id());
            default -> false;
        };
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }
}
