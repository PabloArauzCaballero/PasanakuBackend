package bo.aportaya.kyc.aplicacion;

import bo.aportaya.kyc.dominio.DocumentoDeIdentidad;
import bo.aportaya.kyc.infraestructura.RegistroRepositorio;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;

/**
 * H4.S3.M4 · abrir el expediente de una persona: su documento, su verificacion BASICO y el aviso
 * {@code kyc.verificacion_iniciada}, todo en la transaccion de quien llama.
 *
 * <p>Lo comparten {@link CU02IniciarVerificacion} (la persona ya registrada envia su documento) y
 * {@link DocumentosDelAlta} (identidad reenvia el documento del alta CU-01): es el mismo hecho y no puede tener dos
 * versiones. Quien llama ya tomo el candado del titular ({@link RegistroRepositorio#bloquearExpedienteDe}) y ya decidio
 * que la persona no tiene expediente.
 */
@Service
public class AperturaDelExpediente {

    /** El nivel que pide el expediente que se abre con el documento. */
    static final String NIVEL_INICIAL = "BASICO";

    private final RegistroRepositorio registros;
    private final AvisoDeVerificacionIniciada aviso;

    public AperturaDelExpediente(RegistroRepositorio registros, AvisoDeVerificacionIniciada aviso) {
        this.registros = registros;
        this.aviso = aviso;
    }

    /**
     * Guarda el documento y abre la verificacion. El documento de OTRA persona es {@code AP-CU01-03} con
     * {@code detalle.campo = documento}: se pregunta antes (mensaje claro) y lo vuelve a decidir el indice UNIQUE al
     * insertar, para la carrera entre dos altas que el {@code SELECT} previo no ve.
     */
    UUID abrir(
            DSLContext dsl,
            UUID usuarioId,
            DocumentoDeIdentidad documento,
            String numeroCifrado,
            OffsetDateTime ahora,
            Traza traza) {
        if (registros.documentoYaRegistradoPorOtro(
                dsl, documento.hashNumero(), documento.lugarExpedicion(), usuarioId)) {
            throw documentoDeOtro();
        }
        // F1.L4.M20 · una RECAPTURA con el mismo documento lo reutiliza (vuelve a EN_REVISION, sin fotos vigentes); con
        // otro documento se guarda uno nuevo. En los dos casos se abre una verificacion NUEVA: la anterior queda
        // intacta.
        UUID documentoId = registros
                .documentoPropio(dsl, usuarioId, documento.hashNumero(), documento.lugarExpedicion())
                .map(existente -> {
                    registros.reabrirDocumento(dsl, existente, documento, numeroCifrado);
                    return existente;
                })
                .orElseGet(() -> registros
                        .guardarDocumento(dsl, usuarioId, documento, numeroCifrado)
                        .orElseThrow(AperturaDelExpediente::documentoDeOtro));
        UUID verificacionId = registros.iniciarVerificacion(dsl, usuarioId, documentoId, NIVEL_INICIAL, ahora);
        aviso.emitir(
                dsl, verificacionId, usuarioId, NIVEL_INICIAL, ahora, AvisoDeVerificacionIniciada.correlacionDe(traza));
        return verificacionId;
    }

    static ErrorDeNegocio documentoDeOtro() {
        return new ErrorDeNegocio(
                CodigoError.de(1, 3),
                "Ya hay una cuenta con ese documento. Podes recuperar el acceso.",
                Map.of("campo", "documento"));
    }

    static ErrorDeNegocio yaIniciada() {
        return new ErrorDeNegocio(CodigoError.de(1, 12), "Tu verificacion ya esta en curso.");
    }
}
