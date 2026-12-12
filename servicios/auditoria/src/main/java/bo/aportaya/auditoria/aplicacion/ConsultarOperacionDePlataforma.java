package bo.aportaya.auditoria.aplicacion;

import bo.aportaya.auditoria.infraestructura.OperacionDePlataformaRepositorio;
import bo.aportaya.auditoria.infraestructura.OperacionDePlataformaRepositorio.FilaDeDespliegue;
import bo.aportaya.auditoria.infraestructura.OperacionDePlataformaRepositorio.FilaDeRespaldo;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Sistemas › Despliegues and Sistemas › Respaldos: what the platform registered, read-only. */
@Service
public class ConsultarOperacionDePlataforma {

    /** Hard cap of rows in one history window, the same as the contract's {@code maxItems}. */
    public static final int TOPE_DE_DESPLIEGUES = 2000;

    public record Historial(OffsetDateTime desde, OffsetDateTime hasta, List<FilaDeDespliegue> items) {}

    private final Datos datos;
    private final OperacionDePlataformaRepositorio repositorio;
    private final Reloj reloj;

    public ConsultarOperacionDePlataforma(Datos datos, OperacionDePlataformaRepositorio repositorio, Reloj reloj) {
        this.datos = datos;
        this.repositorio = repositorio;
        this.reloj = reloj;
    }

    @Transactional(readOnly = true)
    public Historial despliegues(int dias, Optional<String> servicio, ContextoSesion ctx) {
        OffsetDateTime hasta = OffsetDateTime.ofInstant(reloj.ahora(), ZoneOffset.UTC);
        OffsetDateTime desde = hasta.minus(Duration.ofDays(dias));
        return datos.conContexto(
                ctx,
                dsl -> new Historial(desde, hasta, repositorio.despliegues(dsl, desde, servicio, TOPE_DE_DESPLIEGUES)));
    }

    @Transactional(readOnly = true)
    public List<FilaDeRespaldo> respaldos(int limite, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> repositorio.respaldos(dsl, limite));
    }
}
