package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.infraestructura.AccesoRepositorio;
import bo.aportaya.identidad.infraestructura.CierreDeRecuperacionesRepositorio;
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
    private final CierreDeRecuperacionesRepositorio pedidos;
    private final AccesoRepositorio accesos;
    private final RastroDeRecuperacionAsistida rastro;
    private final AlmacenDeArchivos almacen;
    private final Reloj reloj;
    private final Duration vigencia;
    private final Duration conservacion;

    public CU09FrenarRecuperacionAsistida(
            Datos datos,
            CierreDeRecuperacionesRepositorio pedidos,
            AccesoRepositorio accesos,
            RastroDeRecuperacionAsistida rastro,
            AlmacenDeArchivos almacen,
            Reloj reloj,
            @Value("${aportaya.acceso.recuperacion.vigencia-del-pedido:P7D}") Duration vigencia,
            // A confirmar con Cumplimiento: cuanto se conservan las fotos de un pedido que termino.
            @Value("${aportaya.acceso.recuperacion.conservacion-de-fotos:P90D}") Duration conservacion) {
        this.datos = datos;
        this.pedidos = pedidos;
        this.accesos = accesos;
        this.rastro = rastro;
        this.almacen = almacen;
        this.reloj = reloj;
        this.vigencia = vigencia;
        this.conservacion = conservacion;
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
                    // Primero la persona, como quien pide y confirma el codigo: asi no se traban entre si.
                    accesos.serializarPorUsuario(dsl, ctx.usuarioId());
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

    /** El trabajo diario: cierra lo abandonado y da de baja las fotos que ya cumplieron su plazo. */
    @Transactional
    public int vencer(Traza traza) {
        List<String> fotos = datos.conContexto(ContextoSesion.deSistema(CU09PedirClaveOlvidada.PROCESO, traza), dsl -> {
            pedidos.vencer(dsl, ahora().minus(vigencia));
            return pedidos.fotosParaDarDeBaja(dsl, ahora().minus(conservacion), ahora());
        });
        for (String clave : fotos) {
            try {
                almacen.marcarDeBaja(ClaveObjeto.de(clave), "recuperacion asistida terminada");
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
