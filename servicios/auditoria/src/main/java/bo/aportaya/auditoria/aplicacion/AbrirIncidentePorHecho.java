package bo.aportaya.auditoria.aplicacion;

import bo.aportaya.auditoria.dominio.HechoGrave;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-159 · Un hecho grave abre su incidente. Mientras siga sin resolver, el mismo hecho no abre otro (R-AUD-17); si vuelve
 * despues de resuelto, si: quien lo cerro creyo que estaba arreglado.
 */
@Service
public class AbrirIncidentePorHecho {

    public static final String CONSUMIDOR = "auditoria.hechos-graves";

    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000159");

    public enum Resultado {
        ABIERTO,
        YA_HABIA_UNO,
        DUPLICADO
    }

    private final Datos datos;
    private final CU159GestionarIncidente incidentes;
    private final Consumidos consumidos = new Consumidos("auditoria");

    public AbrirIncidentePorHecho(Datos datos, CU159GestionarIncidente incidentes) {
        this.datos = datos;
        this.incidentes = incidentes;
    }

    @Transactional
    public Resultado abrir(UUID eventoId, HechoGrave hecho, UUID agregadoId, UUID correlacion) {
        var ctx = ContextoSesion.deSistema(PROCESO, new Traza(correlacion.toString()));
        return datos.conContexto(ctx, dsl -> {
            if (!consumidos.registrar(dsl, eventoId, CONSUMIDOR)) {
                return Resultado.DUPLICADO;
            }
            return incidentes.declararDetectado(dsl, hecho, agregadoId, ctx).isPresent()
                    ? Resultado.ABIERTO
                    : Resultado.YA_HABIA_UNO;
        });
    }
}
