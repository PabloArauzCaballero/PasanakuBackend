package bo.aportaya.publicidad.socios.aplicacion;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.publicidad.socios.dominio.AccesosDeIdentidad;
import bo.aportaya.publicidad.socios.dominio.AccesosDeIdentidad.Persona;
import bo.aportaya.publicidad.socios.dominio.BeneficiarioFinal;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.dominio.ExpedienteKyb.Actuacion;
import bo.aportaya.publicidad.socios.dominio.ExpedienteKyb.DatosDelNegocio;
import bo.aportaya.publicidad.socios.dominio.ExpedienteKyb.Ficha;
import bo.aportaya.publicidad.socios.infraestructura.CargaDelExpedienteRepositorio;
import bo.aportaya.publicidad.socios.infraestructura.ControlesEnListasRepositorio;
import bo.aportaya.publicidad.socios.infraestructura.ExpedienteKybRepositorio;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;

/**
 * CU-143 · lo que se carga en el expediente despues de abrirlo (E7): corregir los datos, designar al representante,
 * declarar a los beneficiarios finales y avisar que esta listo para revisar. Cada paso queda guardado solo, con quien lo
 * hizo: quien cargo algo no aprueba (R-PUB-30). Editar exige la version leida (409 AP-CU143-13).
 */
@Service
public class CargarExpediente {

    /** Lo que otra persona resuelve en paralelo y no frena el aviso de que la carga termino. */
    private static final List<String> NO_SON_CARGA =
            List.of("CRIBADO", "CRIBADO_BENEFICIARIOS", "COINCIDENCIA_SIN_RESOLVER", "CUENTA_BANCARIA_VERIFICADA");

    private final TransaccionDeSocios tx;
    private final ExpedienteKybRepositorio expedientes;
    private final CargaDelExpedienteRepositorio carga;
    private final ControlesEnListasRepositorio controles;
    private final ExpedientesDeSocio lectura;
    private final AccesosDeIdentidad identidad;
    private final ConfiguracionDeSocios config;
    private final Reloj reloj;

    public CargarExpediente(
            TransaccionDeSocios tx,
            ExpedienteKybRepositorio expedientes,
            CargaDelExpedienteRepositorio carga,
            ControlesEnListasRepositorio controles,
            ExpedientesDeSocio lectura,
            AccesosDeIdentidad identidad,
            ConfiguracionDeSocios config,
            Reloj reloj) {
        this.tx = tx;
        this.expedientes = expedientes;
        this.carga = carga;
        this.controles = controles;
        this.lectura = lectura;
        this.identidad = identidad;
        this.config = config;
        this.reloj = reloj;
    }

    public ExpedientesDeSocio.Vista editar(UUID socioId, DatosDelNegocio datos, int version, ContextoSesion ctx) {
        try {
            tx.en(ctx, dsl -> {
                Ficha f = conVersion(dsl, socioId, version);
                carga.editar(dsl, socioId, datos);
                if (!f.razonSocial().equals(datos.razonSocial()) || !f.nit().equals(datos.nit())) {
                    carga.invalidarCribados(dsl, socioId);
                }
                carga.anotar(dsl, socioId, ctx.usuarioId(), Actuacion.DATOS, ahora());
                return null;
            });
        } catch (RuntimeException falla) {
            if (TransaccionDeSocios.violo(falla, "uq_socio_comercial_numero_documento")
                    || TransaccionDeSocios.violo(falla, "uq_socio_comercial_matricula_seprec")) {
                throw ErrorDeSocio.conflicto(
                        "AP-CU143-01", "El NIT o la matricula ya estan registrados en otro socio.");
            }
            throw falla;
        }
        return lectura.ver(socioId, ctx);
    }

    /** Por correo (lo que un operador conoce) o por id. Con el KYC que exige la configuracion, si no 409 AP-CU143-04. */
    public ExpedientesDeSocio.Vista designarRepresentante(
            UUID socioId, UUID usuarioId, String correo, ContextoSesion ctx) {
        if ((usuarioId == null) == (correo == null || correo.isBlank())) {
            throw new ErrorDeSocio(
                    400, "AP-VAL-01", "Indica el correo de la persona o su identificador.", Map.of("campo", "correo"));
        }
        tx.en(ctx, dsl -> abierto(expedientes.ficha(dsl, socioId).orElseThrow(ErrorDeSocio::noEncontrado)));
        Persona persona = usuarioId != null ? porId(usuarioId) : porCorreo(correo.trim());
        if (!config.kycAlcanza(persona.nivelKyc())) {
            throw ErrorDeSocio.conflicto("AP-CU143-04", "Esa persona no tiene la verificacion de identidad aprobada.");
        }
        tx.en(ctx, dsl -> {
            abierto(expedientes.fichaParaDecidir(dsl, socioId).orElseThrow(ErrorDeSocio::noEncontrado));
            expedientes.dejarRastroDelAnterior(dsl, socioId, persona.usuarioId(), ctx.usuarioId(), ahora());
            expedientes.designarRepresentante(dsl, socioId, persona.usuarioId(), true, ahora());
            controles.observarSiEstaFrenado(dsl, socioId, ahora());
            carga.anotar(dsl, socioId, ctx.usuarioId(), Actuacion.REPRESENTANTE, ahora());
            return null;
        });
        return lectura.ver(socioId, ctx);
    }

    /**
     * Reemplaza la declaracion. Quien sigue igual conserva su fila y su cribado; quien cambia o se suma nace sin cribar, y
     * lo que sale queda como sustituido.
     */
    public ExpedientesDeSocio.Vista declararBeneficiarios(
            UUID socioId, List<BeneficiarioFinal> declarados, int version, ContextoSesion ctx) {
        BeneficiarioFinal.validar(declarados, config.umbralDeParticipacion());
        tx.en(ctx, dsl -> {
            conVersion(dsl, socioId, version);
            List<BeneficiarioFinal> vigentes = carga.beneficiarios(dsl, socioId);
            for (BeneficiarioFinal v : vigentes) {
                if (declarados.stream().noneMatch(d -> misma(v, d))) {
                    carga.sustituir(dsl, socioId, v.id(), ahora());
                }
            }
            for (BeneficiarioFinal d : declarados) {
                if (vigentes.stream().noneMatch(v -> misma(v, d))) {
                    carga.declarar(dsl, socioId, d, ctx.usuarioId(), ahora());
                }
            }
            carga.anotar(dsl, socioId, ctx.usuarioId(), Actuacion.BENEFICIARIOS, ahora());
            return null;
        });
        return lectura.ver(socioId, ctx);
    }

    public ExpedientesDeSocio.Vista enviarARevision(UUID socioId, int version, ContextoSesion ctx) {
        tx.en(ctx, dsl -> {
            Ficha f = conVersion(dsl, socioId, version);
            List<String> faltan = lectura.faltantes(dsl, f, null).stream()
                    .filter(x -> !NO_SON_CARGA.contains(x))
                    .toList();
            if (!faltan.isEmpty()) {
                throw new ErrorDeSocio(
                        409,
                        "AP-CU143-05",
                        "Falta cargar algo antes de mandarlo a revision.",
                        Map.of("faltantes", faltan));
            }
            carga.enviarARevision(dsl, socioId, ahora());
            carga.anotar(dsl, socioId, ctx.usuarioId(), Actuacion.ENVIO_A_REVISION, ahora());
            return null;
        });
        return lectura.ver(socioId, ctx);
    }

    // ------------------------------------------------------------------ apoyo

    /** La ficha bloqueada, abierta y con la version que se leyo; si no, el rechazo que corresponde. */
    private Ficha conVersion(DSLContext dsl, UUID socioId, int version) {
        Ficha f = abierto(expedientes.fichaParaDecidir(dsl, socioId).orElseThrow(ErrorDeSocio::noEncontrado));
        if (carga.tomarVersion(dsl, socioId, version, ahora()) != 1) {
            throw ErrorDeSocio.versionVieja("AP-CU143-13");
        }
        return f;
    }

    private Persona porId(UUID usuarioId) {
        return identidad.consultar(List.of(usuarioId)).orElseThrow(CU143AltaDeSocioConKyb::dependenciaCaida).stream()
                .findFirst()
                .orElseThrow(ErrorDeSocio::noEncontrado); // el contrato: «el usuario no existe» → 404
    }

    private Persona porCorreo(String correo) {
        var b = identidad.buscar(correo);
        return switch (b.desenlace()) {
            case HECHO -> b.persona();
            case NO_DISPONIBLE -> throw CU143AltaDeSocioConKyb.dependenciaCaida();
            case RECHAZADO -> throw ErrorDeSocio.noEncontrado();
        };
    }

    private static boolean misma(BeneficiarioFinal a, BeneficiarioFinal b) {
        boolean mismoPorcentaje = a.porcentaje() == null
                ? b.porcentaje() == null
                : b.porcentaje() != null && a.porcentaje().compareTo(b.porcentaje()) == 0;
        return mismoPorcentaje
                && a.nombre().equals(b.nombre())
                && a.documento().equals(b.documento())
                && a.criterio() == b.criterio()
                && a.expuestoPoliticamente() == b.expuestoPoliticamente();
    }

    static Ficha abierto(Ficha f) {
        if (CU143AltaDeSocioConKyb.yaResuelto(f)) {
            throw ErrorDeSocio.conflicto("AP-CU143-07", "El expediente ya esta resuelto.");
        }
        return f;
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }
}
