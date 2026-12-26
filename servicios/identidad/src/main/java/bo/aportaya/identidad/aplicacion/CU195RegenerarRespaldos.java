package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.dominio.ConTurno;
import bo.aportaya.identidad.infraestructura.FactorTotpRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-195 · El titular de la sesion pide codigos de respaldo nuevos. Exige un codigo vigente de su autenticador, no otro
 * de respaldo: quien encontro la hoja con los codigos no puede fabricarse un juego nuevo. Los anteriores dejan de servir.
 */
@Service
public class CU195RegenerarRespaldos {

    private final Datos datos;
    private final FactorTotpRepositorio factores;
    private final IntentosDeRotacionTotp intentos;
    private final CodigosDeRespaldo respaldos;
    private final BitacoraDeCuenta bitacora;
    private final Reloj reloj;

    public CU195RegenerarRespaldos(
            Datos datos,
            FactorTotpRepositorio factores,
            IntentosDeRotacionTotp intentos,
            CodigosDeRespaldo respaldos,
            BitacoraDeCuenta bitacora,
            Reloj reloj) {
        this.datos = datos;
        this.factores = factores;
        this.intentos = intentos;
        this.respaldos = respaldos;
        this.bitacora = bitacora;
        this.reloj = reloj;
    }

    @Transactional(readOnly = true)
    public int disponibles(ContextoSesion ctx) {
        return datos.conContexto(ctx.comoSistema(), dsl -> respaldos.disponibles(dsl, ctx.usuarioId()));
    }

    @ConTurno(conexionesDeMas = 2)
    @Transactional
    public List<String> ejecutar(String codigoActual, ContextoSesion ctx, String ip, String agente) {
        datos.conContexto(ctx.comoSistema(), dsl -> {
            if (!factores.tieneTotpConfirmado(dsl, ctx.usuarioId())) {
                throw new ErrorDeNegocio(CodigoError.de(4, 6), "Todavia no tenes un autenticador activo.");
            }
            return null;
        });
        intentos.exigir(codigoActual, ctx, ip, agente);
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(ctx.comoSistema(), dsl -> {
            List<String> nuevos = respaldos.renovarSiEsOperador(dsl, ctx.usuarioId(), ahora);
            if (nuevos.isEmpty()) {
                throw new ErrorDeNegocio(CodigoError.de(4, 7), "Los codigos de respaldo son del personal interno.");
            }
            bitacora.registrar(
                    dsl,
                    BitacoraDeCuenta.Accion.RESPALDO_REGENERADO,
                    ctx.usuarioId(),
                    new BitacoraDeCuenta.Actor(ctx.usuarioId(), ctx.rol(), BitacoraDeCuenta.ORIGEN_PANEL),
                    "Codigos de respaldo nuevos; los anteriores dejaron de servir",
                    Map.of("cantidad", nuevos.size()),
                    UUID.fromString(ctx.traza().id()),
                    ahora);
            return nuevos;
        });
    }
}
