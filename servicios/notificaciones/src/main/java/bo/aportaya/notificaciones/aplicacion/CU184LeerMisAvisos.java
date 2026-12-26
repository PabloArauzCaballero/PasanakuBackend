package bo.aportaya.notificaciones.aplicacion;

import bo.aportaya.notificaciones.dominio.AvisoRecibido;
import bo.aportaya.notificaciones.dominio.AvisosSinLeer;
import bo.aportaya.notificaciones.infraestructura.BandejaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-184 · la persona lee SUS avisos. La bandeja es el expediente (D-15): el aviso esta aca aunque el telefono no haya
 * sonado. La persona sale siempre de la sesion.
 */
@Service
public class CU184LeerMisAvisos {

    private final Datos datos;
    private final BandejaRepositorio bandeja;
    private final Reloj reloj;

    public CU184LeerMisAvisos(Datos datos, BandejaRepositorio bandeja, Reloj reloj) {
        this.datos = datos;
        this.bandeja = bandeja;
        this.reloj = reloj;
    }

    /** {@code comercial} nulo trae los dos grupos. Pide uno de mas para saber si hay otra pagina. */
    @Transactional(readOnly = true)
    public Pagina listar(Boolean comercial, int limite, OffsetDateTime antesDe, UUID antesDeId, ContextoSesion ctx) {
        if ((antesDe == null) != (antesDeId == null)) {
            throw new ErrorDeNegocio(CodigoError.de(184, 2), "Para seguir hacen falta la fecha y el aviso.");
        }
        return datos.conContexto(ctx, dsl -> {
            var filas = bandeja.listar(dsl, ctx.usuarioId(), comercial, limite + 1, antesDe, antesDeId);
            return new Pagina(
                    filas.subList(0, Math.min(limite, filas.size())),
                    filas.size() > limite,
                    bandeja.sinLeer(dsl, ctx.usuarioId()));
        });
    }

    @Transactional
    public void marcarLeido(UUID avisoId, ContextoSesion ctx) {
        if (!datos.conContexto(ctx, dsl -> bandeja.marcarLeido(dsl, ctx.usuarioId(), avisoId, ahora()))) {
            throw new AvisoNoEncontrado();
        }
    }

    /** Solo lo que la persona tenia a la vista: lo que llego despues de {@code hasta} sigue sin leer. */
    @Transactional
    public void marcarLeidos(Boolean comercial, OffsetDateTime hasta, ContextoSesion ctx) {
        datos.conContexto(ctx, dsl -> bandeja.marcarLeidosHasta(dsl, ctx.usuarioId(), comercial, hasta, ahora()));
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }

    public record Pagina(List<AvisoRecibido> avisos, boolean hayMas, AvisosSinLeer sinLeer) {}

    /** AP-CU184-01 · no existe o es de otra persona: responde igual, para no confirmar que existe. */
    public static final class AvisoNoEncontrado extends ErrorDeNegocio {
        private static final long serialVersionUID = 1L;

        public AvisoNoEncontrado() {
            super(CodigoError.de(184, 1), "Ese aviso no existe.");
        }

        @Override
        public int estadoHttp() {
            return 404;
        }
    }
}
