package bo.aportaya.auditoria.aplicacion;

import bo.aportaya.auditoria.dominio.DespliegueHecho;
import bo.aportaya.auditoria.dominio.RespaldoHecho;
import bo.aportaya.auditoria.infraestructura.OperacionDePlataformaRepositorio;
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

    /** Technical response size from OpenAPI maxItems; not a regulatory or financial threshold. */
    public static final int FILAS_POR_VENTANA = 2000;

    public record Historial(OffsetDateTime desde, OffsetDateTime hasta, List<DespliegueHecho> items) {}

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
                dsl -> new Historial(desde, hasta, repositorio.despliegues(dsl, desde, servicio, FILAS_POR_VENTANA)));
    }

    @Transactional(readOnly = true)
    public List<RespaldoHecho> respaldos(int limite, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> repositorio.respaldos(dsl, limite));
    }
}
