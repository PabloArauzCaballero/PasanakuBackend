package bo.aportaya.publicidad.socios.aplicacion;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.infraestructura.PartesDeclaradasRepositorio;
import bo.aportaya.publicidad.socios.infraestructura.PartesDeclaradasRepositorio.Dueno;
import bo.aportaya.publicidad.socios.infraestructura.UsuariosDelSocioRepositorio;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * {@code consultarVinculoConElNegocio}: si alguien es parte del negocio (condiciones 188 y 190). El acceso al portal cuenta
 * mientras dura y los {@code meses} siguientes a la baja; haber sido representante legal o dueno declarado cuenta siempre. Un
 * negocio que no existe es 404, y lo que no se pueda averiguar tiene que fallar: con un «no» se podria firmar un retiro.
 *
 * <p>Cada respuesta deja una fila en el rastro de lecturas antes de salir.
 */
@Component
public class VinculosConElNegocio {

    /** Cuanto cuenta un vinculo que ya no esta activo: el mismo plazo que pide `consultarVinculoConElNegocio` por omision. */
    static final int MESES = 12;

    private final TransaccionDeSocios tx;
    private final UsuariosDelSocioRepositorio usuarios;
    private final PartesDeclaradasRepositorio partes;
    private final ParecidoConLosDuenos parecido;
    private final Reloj reloj;

    public VinculosConElNegocio(
            TransaccionDeSocios tx,
            UsuariosDelSocioRepositorio usuarios,
            PartesDeclaradasRepositorio partes,
            ParecidoConLosDuenos parecido,
            Reloj reloj) {
        this.tx = tx;
        this.usuarios = usuarios;
        this.partes = partes;
        this.parecido = parecido;
        this.reloj = reloj;
    }

    private record Sabido(boolean vinculado, List<Dueno> duenos) {}

    public boolean vinculado(UUID socioId, UUID usuarioId, int meses, String ip, ContextoSesion ctx) {
        boolean vinculado = esParte(socioId, usuarioId, meses, ctx);
        var ahora = OffsetDateTime.ofInstant(reloj.ahora(), ZoneOffset.UTC);
        tx.comoSistema(ctx, dsl -> {
            partes.registrarConsulta(dsl, ctx.usuarioId(), usuarioId, socioId, vinculado, ip, ahora);
            return null;
        });
        return vinculado;
    }

    /**
     * Lo mismo sin anotar la consulta: es para quien pregunta por sí mismo antes de decidir. La decisión ya deja su rastro en el
     * expediente, y no se mira el dato de otra persona.
     */
    boolean esParte(UUID socioId, UUID usuarioId, int meses, ContextoSesion ctx) {
        var ahora = OffsetDateTime.ofInstant(reloj.ahora(), ZoneOffset.UTC);
        Sabido sabido = tx.comoSistema(ctx, dsl -> {
            usuarios.estadoDelSocio(dsl, socioId).orElseThrow(ErrorDeSocio::noEncontrado);
            boolean parte = usuarios.vinculadoDesde(dsl, socioId, usuarioId, ahora.minusMonths(meses))
                    || partes.fueRepresentante(dsl, socioId, usuarioId);
            return new Sabido(parte, parte ? List.of() : partes.duenos(dsl, socioId));
        });
        // Fuera de la transaccion: pregunta a kyc y a identidad.
        return sabido.vinculado() || parecido.es(usuarioId, sabido.duenos());
    }
}
