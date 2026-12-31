package bo.aportaya.publicidad.socios.aplicacion;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.infraestructura.PartesDeclaradasRepositorio;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Condicion 190 (R-PUB-54) · quien va a firmar por un negocio y no tiene documento comparable declara que no tiene relacion con
 * el. Declara por si mismo, nunca por otra persona, y quien figura como parte no puede declarar. Vale un año o hasta que cambie
 * el representante legal; repetirlo con una vigente devuelve la misma.
 */
@Component
public class DeclararSinVinculo {

    private final TransaccionDeSocios tx;
    private final VinculosConElNegocio vinculos;
    private final PartesDeclaradasRepositorio partes;
    private final Reloj reloj;

    private final boolean exigida;

    public DeclararSinVinculo(
            TransaccionDeSocios tx,
            VinculosConElNegocio vinculos,
            PartesDeclaradasRepositorio partes,
            Reloj reloj,
            @Value("${aportaya.socios.declaracion-sin-vinculo.exigida}") boolean exigida) {
        this.exigida = exigida;
        this.tx = tx;
        this.vinculos = vinculos;
        this.partes = partes;
        this.reloj = reloj;
    }

    /** @return hasta cuando vale. */
    public OffsetDateTime declarar(UUID socioId, boolean declaro, ContextoSesion ctx) {
        if (!exigida) {
            throw ErrorDeSocio.conflicto(
                    "AP-CU145-17", "Por ahora no se pide esa declaración: no hay nada que declarar.");
        }
        if (!declaro) {
            throw ErrorDeSocio.conflicto("AP-CU145-17", "Para declararlo tenés que marcar la declaración.");
        }
        if (vinculos.esParte(socioId, ctx.usuarioId(), VinculosConElNegocio.MESES, ctx)) {
            throw ErrorDeSocio.conflicto(
                    "AP-CU145-17", "Figurás como parte de este negocio: lo tiene que firmar otra persona.");
        }
        var ahora = OffsetDateTime.ofInstant(reloj.ahora(), ZoneOffset.UTC);
        return tx.comoSistema(ctx, dsl -> partes.declaracionVigente(dsl, socioId, ctx.usuarioId(), ahora)
                .orElseGet(() -> partes.declarar(dsl, socioId, ctx.usuarioId(), ahora)));
    }
}
