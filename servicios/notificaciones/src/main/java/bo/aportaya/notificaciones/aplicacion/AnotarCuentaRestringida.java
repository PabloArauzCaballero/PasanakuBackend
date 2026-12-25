package bo.aportaya.notificaciones.aplicacion;

import bo.aportaya.notificaciones.infraestructura.BandejaAlAlcanceRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Anota si una persona puede abrir su bandeja, segun lo que dice {@code identidad}. Repetirlo no cambia nada. */
@Service
public class AnotarCuentaRestringida {

    private final Datos datos;
    private final BandejaAlAlcanceRepositorio bandeja;

    public AnotarCuentaRestringida(Datos datos, BandejaAlAlcanceRepositorio bandeja) {
        this.datos = datos;
        this.bandeja = bandeja;
    }

    @Transactional
    public boolean anotar(UUID usuarioId, boolean restringida, Instant desde, ContextoSesion ctx) {
        return datos.conContexto(
                ctx, dsl -> bandeja.anotar(dsl, usuarioId, restringida, desde.atOffset(ZoneOffset.UTC)));
    }
}
