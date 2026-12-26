package bo.aportaya.kyc.aplicacion;

import bo.aportaya.kyc.dominio.AprobadaVigente;
import bo.aportaya.kyc.dominio.ExpedienteDeIdentidad;
import bo.aportaya.kyc.dominio.HechosDeVerificacion;
import bo.aportaya.kyc.infraestructura.RegistroDeAccesoRepositorio;
import bo.aportaya.kyc.infraestructura.RegistroRepositorio;
import bo.aportaya.kyc.infraestructura.RevisionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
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
    private final RegistroDeAccesoRepositorio accesos;
    private final Datos datos;
    private final Reloj reloj;

    public LecturasDelExpediente(
            RevisionRepositorio revisiones,
            RegistroRepositorio registros,
            RegistroDeAccesoRepositorio accesos,
            Datos datos,
            Reloj reloj) {
        this.revisiones = revisiones;
        this.registros = registros;
        this.accesos = accesos;
        this.datos = datos;
        this.reloj = reloj;
    }

    /**
     * H4.S3.M5 (regla 90.2.7) · el rastro de una lectura del expediente: una fila por persona cuyo expediente se mostro,
     * con quien lo leyo. Se une a la transaccion de la lectura si la hay (las fotos) o abre una corta (la cola, que llama
     * a identidad sin transaccion abierta); en los dos casos ANTES de devolver los datos: si el rastro no se puede
     * escribir, la respuesta no sale.
     */
    @Transactional
    public void registrarLectura(
            UUID consultor,
            Collection<UUID> afectados,
            String operacion,
            String justificacion,
            String ip,
            ContextoSesion ctx) {
        if (afectados.isEmpty()) {
            return;
        }
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        datos.conContexto(ctx, dsl -> {
            for (UUID afectado : afectados) {
                accesos.registrar(dsl, consultor, afectado, operacion, justificacion, ip, ahora);
            }
            return null;
        });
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

    /**
     * Quienes de esas personas estan aprobadas y vigentes HOY, para la identidad de servicio de identidad (puesta al dia
     * de cuentas en revision). Rol de sistema SOLO para esta lectura, como {@link #hechosDe}.
     */
    @Transactional(readOnly = true)
    public List<AprobadaVigente> aprobadasVigentes(Collection<UUID> usuarios, ContextoSesion ctx) {
        return datos.conContexto(
                ctx, dsl -> Datos.comoSistema(dsl, () -> registros.aprobadasVigentes(dsl, usuarios, reloj.hoy())));
    }
}
