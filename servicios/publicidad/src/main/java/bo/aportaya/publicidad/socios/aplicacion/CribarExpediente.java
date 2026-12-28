package bo.aportaya.publicidad.socios.aplicacion;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.publicidad.socios.dominio.AccesosDeIdentidad;
import bo.aportaya.publicidad.socios.dominio.AccesosDeIdentidad.Persona;
import bo.aportaya.publicidad.socios.dominio.BeneficiarioFinal;
import bo.aportaya.publicidad.socios.dominio.ControlEnListas;
import bo.aportaya.publicidad.socios.dominio.CribadoDeCumplimiento;
import bo.aportaya.publicidad.socios.dominio.CribadoDeCumplimiento.Beneficiario;
import bo.aportaya.publicidad.socios.dominio.CribadoDeCumplimiento.Pedido;
import bo.aportaya.publicidad.socios.dominio.CribadoDeCumplimiento.Representante;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.dominio.ExpedienteKyb.Actuacion;
import bo.aportaya.publicidad.socios.dominio.ExpedienteKyb.Ficha;
import bo.aportaya.publicidad.socios.infraestructura.CargaDelExpedienteRepositorio;
import bo.aportaya.publicidad.socios.infraestructura.ControlesEnListasRepositorio;
import bo.aportaya.publicidad.socios.infraestructura.ExpedienteKybRepositorio;
import bo.aportaya.publicidad.socios.infraestructura.FrenoDelNegocio;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;

/**
 * CU-143 paso 5 · el cribado contra las listas: la empresa con su representante y, uno por uno, los beneficiarios finales
 * que todavia no tienen un resultado limpio (E7). Cumplimiento coteja nombres, asi que el del representante se le pide a
 * identidad (sin el, cumplimiento lo rechaza: C3). Las llamadas van fuera de toda transaccion; si una falla, lo ya
 * cribado queda y repetir con la misma clave retoma (la clave de cada persona se deriva de la del pedido).
 */
@Service
public class CribarExpediente {

    private final TransaccionDeSocios tx;
    private final ExpedienteKybRepositorio expedientes;
    private final CargaDelExpedienteRepositorio carga;
    private final ControlesEnListasRepositorio controles;
    private final FrenoDelNegocio freno;
    private final ExpedientesDeSocio lectura;
    private final AccesosDeIdentidad identidad;
    private final CribadoDeCumplimiento cribado;
    private final Reloj reloj;

    public CribarExpediente(
            TransaccionDeSocios tx,
            ExpedienteKybRepositorio expedientes,
            CargaDelExpedienteRepositorio carga,
            ControlesEnListasRepositorio controles,
            FrenoDelNegocio freno,
            ExpedientesDeSocio lectura,
            AccesosDeIdentidad identidad,
            CribadoDeCumplimiento cribado,
            Reloj reloj) {
        this.tx = tx;
        this.expedientes = expedientes;
        this.carga = carga;
        this.controles = controles;
        this.freno = freno;
        this.lectura = lectura;
        this.identidad = identidad;
        this.cribado = cribado;
        this.reloj = reloj;
    }

    private record Leido(Ficha ficha, List<BeneficiarioFinal> beneficiarios) {}

    public ExpedientesDeSocio.Vista solicitar(UUID socioId, String clave, ContextoSesion ctx) {
        Leido leido = tx.en(ctx, dsl -> {
            Ficha f = CargarExpediente.abierto(expedientes.ficha(dsl, socioId).orElseThrow(ErrorDeSocio::noEncontrado));
            return new Leido(f, carga.beneficiarios(dsl, socioId));
        });
        Ficha f = leido.ficha();
        if (f.representanteLegalId() == null) {
            throw new ErrorDeSocio(
                    409,
                    "AP-CU143-05",
                    "Antes del cribado hay que designar al representante legal.",
                    Map.of("faltantes", List.of("REPRESENTANTE_LEGAL")));
        }
        Persona representante = identidad
                .consultar(List.of(f.representanteLegalId()))
                .orElseThrow(CU143AltaDeSocioConKyb::dependenciaCaida)
                .stream()
                .findFirst()
                .orElseThrow(CU143AltaDeSocioConKyb::dependenciaCaida);
        OffsetDateTime pedidoEn = ahora();
        var resultado = cribado.cribar(
                        new Pedido(
                                socioId,
                                f.razonSocial(),
                                f.nit(),
                                new Representante(f.representanteLegalId(), representante.nombreCompleto()),
                                null),
                        clave)
                .orElseThrow(CU143AltaDeSocioConKyb::dependenciaCaida);
        int guardado = tx.en(ctx, dsl -> {
            // Se anota siempre: si mientras tanto cambio el representante, lo que se encontro no se pierde (R-PUB-35).
            anotar(
                    dsl,
                    ctx,
                    pedidoEn,
                    new ControlEnListas.Nuevo(
                            socioId,
                            resultado.cribadoId(),
                            true,
                            f.razonSocial(),
                            f.nit(),
                            f.representanteLegalId(),
                            resultado.resultado(),
                            resultado.listasSimuladas()));
            int n = mismaEmpresa(f, expedientes.fichaParaDecidir(dsl, socioId).orElseThrow(ErrorDeSocio::noEncontrado))
                    ? expedientes.guardarCribado(
                            dsl,
                            socioId,
                            f.representanteLegalId(),
                            resultado.cribadoId(),
                            resultado.resultado(),
                            resultado.listasSimuladas(),
                            ahora())
                    : 0;
            if (n == 1) {
                carga.anotar(dsl, socioId, ctx.usuarioId(), Actuacion.CRIBADO, ahora());
                controles.observarSiEstaFrenado(dsl, socioId, ahora());
            }
            return n;
        });
        if (guardado == 0) {
            Ficha ahoraFicha =
                    tx.en(ctx, dsl -> expedientes.ficha(dsl, socioId).orElseThrow(ErrorDeSocio::noEncontrado));
            if (CU143AltaDeSocioConKyb.yaResuelto(ahoraFicha)) {
                return lectura.ver(socioId, ctx); // resuelto mientras cumplimiento respondia: nada que guardar
            }
            // R1-641 #1: el representante (o la empresa) cambio durante la llamada remota; ese cribado era de otro
            throw new ErrorDeSocio(
                    409,
                    "AP-CU143-05",
                    "El representante legal o la empresa cambio mientras se cribaba: hay que pedir el cribado de nuevo con una Idempotency-Key nueva.",
                    Map.of("faltantes", List.of("CRIBADO")));
        }
        for (BeneficiarioFinal b : leido.beneficiarios()) {
            if (!b.cribadoLimpio()) {
                cribar(f, b, clave, ctx);
            }
        }
        return lectura.ver(socioId, ctx);
    }

    private void cribar(Ficha f, BeneficiarioFinal b, String clave, ContextoSesion ctx) {
        String propia = UUID.nameUUIDFromBytes((clave + ":" + b.id()).getBytes(StandardCharsets.UTF_8))
                .toString();
        OffsetDateTime pedidoEn = ahora();
        var r = cribado.cribar(
                        new Pedido(
                                f.socioId(),
                                f.razonSocial(),
                                f.nit(),
                                null,
                                new Beneficiario(b.nombre(), b.documento())),
                        propia)
                .orElseThrow(CU143AltaDeSocioConKyb::dependenciaCaida);
        tx.en(ctx, dsl -> {
            anotar(
                    dsl,
                    ctx,
                    pedidoEn,
                    new ControlEnListas.Nuevo(
                            f.socioId(),
                            r.cribadoId(),
                            false,
                            b.nombre(),
                            b.documento(),
                            null,
                            r.resultado(),
                            r.listasSimuladas()));
            Ficha actual = expedientes.fichaParaDecidir(dsl, f.socioId()).orElseThrow(ErrorDeSocio::noEncontrado);
            if (mismaEmpresa(f, actual) && !CU143AltaDeSocioConKyb.yaResuelto(actual)) {
                carga.guardarCribado(dsl, b.id(), r.cribadoId(), r.resultado(), r.listasSimuladas());
            }
            return null;
        });
    }

    /** Un control puede confirmar o aclarar una coincidencia que cumplimiento ya habia informado: el freno avisa si cambia. */
    private void anotar(DSLContext dsl, ContextoSesion ctx, OffsetDateTime pedidoEn, ControlEnListas.Nuevo control) {
        freno.avisando(
                dsl,
                control.socioId(),
                UUID.fromString(ctx.traza().id()),
                () -> controles.anotarYAclarar(dsl, control, pedidoEn, ahora()));
    }

    private static boolean mismaEmpresa(Ficha a, Ficha b) {
        return a.razonSocial().equals(b.razonSocial()) && a.nit().equals(b.nit());
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }
}
