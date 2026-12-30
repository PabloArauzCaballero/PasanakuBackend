package bo.aportaya.auditoria.aplicacion;

import bo.aportaya.auditoria.dominio.EnvioFallido;
import bo.aportaya.auditoria.infraestructura.EnviosFallidosRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** CU-191 · Los envios que no salieron, uno por uno. Solo lectura: los reintenta el relevo de cada servicio. */
@Service
public class CU191ListarEnviosFallidos {

    public record Pagina(List<EnvioFallido> envios, boolean hayMas) {}

    private final Datos datos;
    private final EnviosFallidosRepositorio envios;

    public CU191ListarEnviosFallidos(Datos datos, EnviosFallidosRepositorio envios) {
        this.datos = datos;
        this.envios = envios;
    }

    @Transactional(readOnly = true)
    public Pagina pagina(OffsetDateTime despuesDe, UUID despuesDeId, int limite, ContextoSesion ctx) {
        var filas = datos.conContexto(ctx, dsl -> envios.pagina(dsl, despuesDe, despuesDeId, limite + 1));
        return new Pagina(filas.stream().limit(limite).toList(), filas.size() > limite);
    }
}
