package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.infraestructura.RecuperacionAsistidaRepositorio;
import bo.aportaya.plataforma.archivos.AlmacenDeArchivos;
import bo.aportaya.plataforma.archivos.ClaveObjeto;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** CU-09 §4b · la duena frena una recuperacion que no pidio, y las que nadie siguio vencen. */
@Service
public class CU09FrenarRecuperacionAsistida {

    private static final Logger LOG = LoggerFactory.getLogger(CU09FrenarRecuperacionAsistida.class);

    private final Datos datos;
    private final RecuperacionAsistidaRepositorio pedidos;
    private final RastroDeRecuperacionAsistida rastro;
    private final AlmacenDeArchivos almacen;
    private final Reloj reloj;
    private final Duration vigencia;

    public CU09FrenarRecuperacionAsistida(
            Datos datos,
            RecuperacionAsistidaRepositorio pedidos,
            RastroDeRecuperacionAsistida rastro,
            AlmacenDeArchivos almacen,
            Reloj reloj,
            @Value("${aportaya.acceso.recuperacion.vigencia-del-pedido:P7D}") Duration vigencia) {
        this.datos = datos;
        this.pedidos = pedidos;
        this.rastro = rastro;
        this.almacen = almacen;
        this.reloj = reloj;
        this.vigencia = vigencia;
    }

    // Como sistema: la fila no es legible para la persona (dice quien la reviso); de aca sale solo la fecha.
    @Transactional
    public Optional<OffsetDateTime> enEspera(ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> Datos.comoSistema(dsl, () -> pedidos.enEspera(dsl, ctx.usuarioId())));
    }

    @Transactional
    public int frenar(ContextoSesion ctx) {
        OffsetDateTime ahora = ahora();
        return datos.conContexto(
                ctx,
                dsl -> Datos.comoSistema(dsl, () -> {
                    List<UUID> frenadas = pedidos.frenar(dsl, ctx.usuarioId(), ahora);
                    frenadas.forEach(id -> rastro.registrar(
                            dsl,
                            RastroDeRecuperacionAsistida.Paso.FRENADA,
                            id,
                            ctx.usuarioId(),
                            "La duena de la cuenta dijo que no fue ella",
                            ctx,
                            ahora));
                    return frenadas.size();
                }));
    }

    /** El trabajo diario: cierra lo abandonado y marca sus fotos para que la retencion las borre. */
    @Transactional
    public int vencer(Traza traza) {
        List<String> fotos = datos.conContexto(
                ContextoSesion.deSistema(CU09PedirClaveOlvidada.PROCESO, traza),
                dsl -> pedidos.vencer(dsl, ahora().minus(vigencia)));
        for (String clave : fotos) {
            try {
                almacen.marcarDeBaja(ClaveObjeto.de(clave), "recuperacion asistida vencida");
            } catch (RuntimeException fallo) {
                LOG.warn(
                        "recuperacion asistida: una foto vencida no se pudo dar de baja ({})",
                        fallo.getClass().getSimpleName());
            }
        }
        return fotos.size();
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }
}
