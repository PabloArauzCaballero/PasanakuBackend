package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.dominio.ActoDeGobierno;
import bo.aportaya.identidad.dominio.RegistroDeMedida.Expediente;
import bo.aportaya.identidad.dominio.puertos.EvidenciaDeStepUp;
import bo.aportaya.identidad.infraestructura.AccesosRepositorio;
import bo.aportaya.identidad.infraestructura.MedidasDeCuentaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** CU-134 · la segunda instancia: la apelacion la resuelve una tercera persona (R-SEG-13). */
@Service
public class CU134ResolverApelacion {

    private final Datos datos;
    private final MedidasDeCuentaRepositorio medidas;
    private final EfectosDeMedida efectos;
    private final Reloj reloj;

    public CU134ResolverApelacion(
            Datos datos,
            MedidasDeCuentaRepositorio medidas,
            AccesosRepositorio accesos,
            EvidenciaDeStepUp evidencias,
            Outbox outbox,
            Reloj reloj) {
        this.datos = datos;
        this.medidas = medidas;
        this.efectos = new EfectosDeMedida(medidas, accesos, evidencias, outbox, datos);
        this.reloj = reloj;
    }

    @Transactional
    public CU134GestionarMedida.Vista resolver(
            UUID expedienteId, String resultado, String resolucion, String evidenciaMfa, ContextoSesion ctx) {
        efectos.exigirSegundoFactor(ctx, evidenciaMfa, ActoDeGobierno.RESOLVER_MEDIDA, expedienteId);
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(ctx, dsl -> {
            Expediente e = efectos.abierto(dsl, expedienteId);
            CU134ConsultarParticipante.noSobreSiMismo(ctx, e.usuarioId());
            if (ctx.usuarioId().equals(e.propuestaPor()) || ctx.usuarioId().equals(e.decididaPor())) {
                throw new ErrorDeNegocio(
                        CodigoError.de(134, 8),
                        "La apelacion la resuelve quien no propuso ni decidio la medida (R-SEG-13).");
            }
            var apelacion = medidas.apelacion(dsl, e.id())
                    .filter(a -> "PRESENTADA".equals(a.estado()))
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(134, 9), "No hay apelacion pendiente."));
            if (efectos.vencioApelacion(apelacion, ahora)) {
                efectos.aceptarPorVencimiento(dsl, e, apelacion, ctx, ahora);
                return efectos.vista(dsl, expedienteId);
            }
            medidas.resolverApelacion(dsl, apelacion.id(), resultado, ctx.usuarioId(), resolucion, ahora);
            if ("ACEPTADA".equals(resultado)) {
                medidas.transicion(dsl, e, "REVOCADA", ctx.usuarioId(), "Apelacion aceptada", ahora);
                efectos.revertir(dsl, e, ctx.usuarioId(), ctx, ahora);
                efectos.emitir(dsl, "identidad.medida_cuenta_revocada", e.id(), e.usuarioId(), ctx);
            } else {
                efectos.quedaFirme(dsl, e, ctx, ahora);
            }
            return efectos.vista(dsl, expedienteId);
        });
    }
}
