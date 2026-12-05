package bo.aportaya.kyc.aplicacion;

import bo.aportaya.kyc.dominio.ExpedienteDeIdentidad;
import bo.aportaya.kyc.dominio.HechosDeVerificacion;
import bo.aportaya.kyc.infraestructura.RegistroRepositorio;
import bo.aportaya.kyc.infraestructura.RevisionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * H4.S3.M4 · las lecturas del expediente en kyc, cada una en su transaccion corta.
 *
 * <p>Es un bean aparte por la misma razon que {@link AnotarFotoEnExpediente}: la llamada a identidad por los titulares
 * va DESPUES de leer y FUERA de la transaccion (una llamada de red adentro deja la transaccion abierta esperando a un
 * tercero, invariante 6), y {@code @Transactional} solo se aplica si la llamada pasa por el proxy de Spring.
 */
@Service
public class LecturasDelExpediente {

    private final RevisionRepositorio revisiones;
    private final RegistroRepositorio registros;
    private final Datos datos;

    public LecturasDelExpediente(RevisionRepositorio revisiones, RegistroRepositorio registros, Datos datos) {
        this.revisiones = revisiones;
        this.registros = registros;
        this.datos = datos;
    }

    @Transactional(readOnly = true)
    public List<ExpedienteDeIdentidad> enEstado(String estado, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> revisiones.enEstado(dsl, estado));
    }

    @Transactional(readOnly = true)
    public Optional<ExpedienteDeIdentidad> porId(UUID verificacionId, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> revisiones.porId(dsl, verificacionId));
    }

    /**
     * El hash del numero del documento de esa persona, o vacio si no tiene. Rol de sistema SOLO para esta lectura y
     * acotada a un hash: quien pregunta (entregas, con su credencial de servicio) pregunta por OTRA persona y la politica
     * de fila no le deja ver el documento ajeno. Quien puede llegar hasta aca lo decide la guardia de la ruta.
     */
    @Transactional(readOnly = true)
    public Optional<String> hashDelDocumento(UUID usuarioId, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> Datos.comoSistema(dsl, () -> registros.hashDelDocumento(dsl, usuarioId)));
    }

    /**
     * R-UIF-09 (H4.S3.M4): los hechos de una verificacion para la identidad de servicio de organizador. Rol de sistema
     * SOLO para esta lectura, como {@link #hashDelDocumento}: organizador pregunta por la verificacion de OTRA persona.
     * Sale el titular para comparar, el estado y el nivel; nada mas.
     */
    @Transactional(readOnly = true)
    public Optional<HechosDeVerificacion> hechosDe(UUID verificacionId, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> Datos.comoSistema(dsl, () -> registros.hechosDe(dsl, verificacionId)));
    }
}
