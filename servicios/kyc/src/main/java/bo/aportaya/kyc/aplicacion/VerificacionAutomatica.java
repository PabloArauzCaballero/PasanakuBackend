package bo.aportaya.kyc.aplicacion;

import bo.aportaya.kyc.dominio.ExpedienteDeIdentidad;
import bo.aportaya.kyc.dominio.puertos.VerificadorDeIdentidad;
import bo.aportaya.kyc.dominio.puertos.VerificadorDeIdentidad.Resultado;
import bo.aportaya.kyc.dominio.puertos.VerificadorDeIdentidad.SolicitudDeVerificacion;
import bo.aportaya.kyc.dominio.puertos.VerificadorDeIdentidad.Veredicto;
import bo.aportaya.kyc.infraestructura.RevisionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * H3.S5.M1 · un KYC claro se aprueba sin persona; uno dudoso va a la bandeja.
 *
 * <p>Se llama cuando el expediente queda completo. Decide con el {@link VerificadorDeIdentidad}:
 *
 * <ul>
 *   <li>{@code CLARO} y no PEP, con el expediente completo y el documento vigente: se aprueba por el MISMO camino que la
 *       decision humana ({@link CU02RevisarExpediente#resolver}), asi que valen las mismas reglas y sale el mismo
 *       {@code kyc.verificacion_resuelta}, con el proceso del sistema como revisor.
 *   <li>{@code DUDOSO}, PEP, expediente incompleto o documento no vigente: se queda en la bandeja. Si es PEP, ademas se
 *       avisa a Cumplimiento ({@code kyc.verificacion_requiere_cumplimiento}) por el outbox; si fue DUDOSO, el aviso va como
 *       {@code PEP_SIN_CONFIRMAR}.
 *   <li>El proveedor falla o tarda: se queda en la bandeja. Nunca se aprueba por un error ni se rechaza sin persona.
 * </ul>
 *
 * <p>Idempotente: si el expediente ya no espera decision no hace nada, y la aprobacion tiene su precondicion en la
 * escritura. Un fallo aqui NO frena la subida de fotos: quien llama lo trata como mejor esfuerzo.
 */
@Service
public class VerificacionAutomatica {

    private static final Logger LOG = LoggerFactory.getLogger(VerificacionAutomatica.class);

    /** El proceso del sistema que figura como revisor de una aprobacion automatica. */
    public static final UUID PROCESO_VERIFICADOR = UUID.fromString("00000000-0000-4000-8000-000000000003");

    public static final String EVENTO_A_CUMPLIMIENTO = "kyc.verificacion_requiere_cumplimiento";

    public enum Destino {
        APROBADA_AUTOMATICAMENTE,
        BANDEJA_POR_EXCEPCION,
        BANDEJA_POR_PEP,
        BANDEJA_POR_FALLO_DEL_PROVEEDOR,
        SIN_ACCION
    }

    private final VerificadorDeIdentidad verificador;
    private final CU02RevisarExpediente revision;
    private final RevisionRepositorio revisiones;
    private final Datos datos;
    private final Outbox outbox;
    private final TransactionTemplate transaccion;
    private final Reloj reloj;

    public VerificacionAutomatica(
            VerificadorDeIdentidad verificador,
            CU02RevisarExpediente revision,
            RevisionRepositorio revisiones,
            Datos datos,
            Outbox outbox,
            TransactionTemplate transaccion,
            Reloj reloj) {
        this.verificador = verificador;
        this.revision = revision;
        this.revisiones = revisiones;
        this.datos = datos;
        this.outbox = outbox;
        this.transaccion = transaccion;
        this.reloj = reloj;
    }

    /** Intenta la verificacion automatica de la verificacion abierta de {@code usuarioId}, si tiene una. */
    public Destino alCompletarse(UUID usuarioId, String trazaId) {
        ContextoSesion sistema = ContextoSesion.deSistema(PROCESO_VERIFICADOR, new Traza(trazaId));
        Optional<ExpedienteDeIdentidad> expediente =
                transaccion.execute(t -> datos.conContexto(sistema, dsl -> dsl.fetchOptional(
                                """
                                SELECT id FROM kyc.verificacion_kyc
                                 WHERE usuario_id = ? AND estado IN ('PENDIENTE', 'EN_REVISION')
                                 ORDER BY iniciada_en DESC LIMIT 1
                                """,
                                usuarioId)
                        .flatMap(r -> revisiones.porId(dsl, r.get("id", UUID.class)))));
        if (expediente.isEmpty()) {
            return Destino.SIN_ACCION;
        }
        return decidir(expediente.get(), sistema);
    }

    Destino decidir(ExpedienteDeIdentidad e, ContextoSesion sistema) {
        if (!e.esperaDecision()) {
            return Destino.SIN_ACCION;
        }
        // Un expediente que una persona no podria aprobar tampoco lo aprueba el sistema.
        if (!e.completo() || !e.documentoVigente(reloj.hoy())) {
            return Destino.BANDEJA_POR_EXCEPCION;
        }
        Veredicto veredicto;
        try {
            veredicto = verificador.verificar(new SolicitudDeVerificacion(e.verificacionId(), e.usuarioId()));
        } catch (RuntimeException fallo) {
            // Solo la clase: el mensaje del proveedor puede traer datos de la persona (regla 90.2.1).
            LOG.warn(
                    "H3.S5.M1 · el verificador fallo ({}) en la verificacion {}: queda en la bandeja",
                    fallo.getClass().getSimpleName(),
                    e.verificacionId());
            return Destino.BANDEJA_POR_FALLO_DEL_PROVEEDOR;
        }
        if (veredicto == null || veredicto.resultado() != Resultado.CLARO) {
            if (veredicto != null && veredicto.esPep()) {
                avisarACumplimiento(e, "PEP_SIN_CONFIRMAR", sistema);
            }
            return Destino.BANDEJA_POR_EXCEPCION;
        }
        if (veredicto.esPep()) {
            avisarACumplimiento(e, "PEP", sistema);
            return Destino.BANDEJA_POR_PEP;
        }
        // Una sola transaccion: la decision y su aviso (outbox) quedan las dos o ninguna.
        transaccion.executeWithoutResult(t -> revision.resolver(e.verificacionId(), "APROBAR", null, sistema));
        return Destino.APROBADA_AUTOMATICAMENTE;
    }

    private void avisarACumplimiento(ExpedienteDeIdentidad e, String motivo, ContextoSesion sistema) {
        transaccion.executeWithoutResult(t -> datos.conContexto(sistema, dsl -> {
            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            EVENTO_A_CUMPLIMIENTO,
                            "verificacion_kyc",
                            e.verificacionId(),
                            Map.of(
                                    "verificacionId", e.verificacionId().toString(),
                                    "usuarioId", e.usuarioId().toString(),
                                    "motivo", motivo),
                            UUID.fromString(sistema.traza().id())));
            return null;
        }));
    }
}
