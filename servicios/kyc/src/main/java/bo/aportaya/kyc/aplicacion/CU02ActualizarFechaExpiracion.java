package bo.aportaya.kyc.aplicacion;

import bo.aportaya.kyc.infraestructura.FechaDeExpiracionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** CU-02 · permite al titular completar o corregir su fecha mientras la revisión sigue abierta (H4.S3.M4: mudado sin cambios). */
@Service
public class CU02ActualizarFechaExpiracion {

    private final FechaDeExpiracionRepositorio revisiones;
    private final Datos datos;

    public CU02ActualizarFechaExpiracion(FechaDeExpiracionRepositorio revisiones, Datos datos) {
        this.revisiones = revisiones;
        this.datos = datos;
    }

    /**
     * El controlador ya exigio que {@code usuarioId} sea quien tiene la sesion. Se escribe como sistema porque la persona
     * lee su expediente y no lo escribe (politica de fila): con su propia sesion la fila bloqueada no aparecia y
     * respondia «no hay un expediente abierto» (ADR-093).
     */
    @Transactional
    public void ejecutar(UUID usuarioId, LocalDate fecha, ContextoSesion actor, LocalDate hoy) {
        if (fecha == null || fecha.isBefore(hoy)) {
            throw new ErrorDeNegocio(CodigoError.de(1, 11), "Ingresá una fecha de vencimiento vigente.");
        }
        datos.conContexto(actor.comoSistema(), dsl -> {
            revisiones.actualizarFechaExpiracion(dsl, usuarioId, fecha);
            return null;
        });
    }
}
