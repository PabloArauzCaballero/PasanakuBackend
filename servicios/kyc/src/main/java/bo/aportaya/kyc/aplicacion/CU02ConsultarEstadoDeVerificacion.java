package bo.aportaya.kyc.aplicacion;

import bo.aportaya.kyc.dominio.ExpedienteDeIdentidad;
import bo.aportaya.kyc.infraestructura.RevisionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-02 · el estado de la verificacion, para quien todavia no puede abrir sesion.
 *
 * <p>Corre con el contexto del sistema, igual que {@link AnotarFotoEnExpediente}: el
 * alta no abre sesion, asi que no hay sesion que presentar, y esta consulta es publica
 * por el mismo motivo que {@code subirDocumento}.
 *
 * <p>Devuelve el {@link ExpedienteDeIdentidad} completo porque eso es lo que ya sabe
 * mapear la pagina; la respuesta minima (sin nombre ni documento) la recorta el
 * controlador, no este caso de uso.
 *
 * <p>H4.S3.M4: se mudo de identidad sin cambios; el expediente sale sin datos del titular, que esta respuesta no usa.
 */
@Service
public class CU02ConsultarEstadoDeVerificacion {

    static final String JUSTIFICACION = "CU-02: la persona consulta el estado de su propia verificacion";

    /** El rol con el que queda la lectura propia: la persona, que el controlador ya acredito (token de alta o sesion). */
    static final String ROL_DE_LA_PERSONA = "PARTICIPANTE";

    private final RevisionRepositorio revisiones;
    private final LecturasDelExpediente lecturas;
    private final Datos datos;

    public CU02ConsultarEstadoDeVerificacion(
            RevisionRepositorio revisiones, LecturasDelExpediente lecturas, Datos datos) {
        this.revisiones = revisiones;
        this.lecturas = lecturas;
        this.datos = datos;
    }

    /**
     * H4.S3.M5 (90.2.7): la lectura deja su fila en la bitacora en la misma transaccion, con la persona como consultora
     * y afectada a la vez (el controlador ya exigio que sea ella: su token de alta o su sesion), igual que «mi cuenta de
     * cobro» en entregas. Sin expediente no se leyo nada y no se registra.
     */
    @Transactional
    public ExpedienteDeIdentidad ejecutar(UUID usuarioId, String ip, String trazaId) {
        ContextoSesion ctx =
                ContextoSesion.deSistema(CU02GuardarFotoDelExpediente.PROCESO_EXPEDIENTE, new Traza(trazaId));
        ExpedienteDeIdentidad expediente = datos.conContexto(ctx, dsl -> revisiones.deUsuario(dsl, usuarioId))
                .orElseThrow(() -> new ErrorDeDominio("Todavia no hay un expediente abierto para esa persona"));
        // El rastro va con el contexto de LA PERSONA, no el del proceso: la politica de fila de la bitacora solo deja
        // escribir una lectura propia cuando consultor = afectado = app.usuario_id (pol_registro_acceso_datos_propio).
        lecturas.registrarLectura(
                usuarioId,
                List.of(usuarioId),
                "LECTURA",
                JUSTIFICACION,
                ip,
                ContextoSesion.de(usuarioId, ROL_DE_LA_PERSONA, new Traza(trazaId)));
        return expediente;
    }
}
