package bo.aportaya.cumplimiento.cribados.aplicacion;

import bo.aportaya.cumplimiento.cribados.dominio.Cotejo;
import bo.aportaya.cumplimiento.cribados.dominio.CriteriosDelCribado;
import bo.aportaya.cumplimiento.cribados.dominio.FichaDeCribado;
import bo.aportaya.cumplimiento.cribados.dominio.FuenteDeListas;
import bo.aportaya.cumplimiento.cribados.dominio.NombreNormalizado;
import bo.aportaya.cumplimiento.cribados.infraestructura.CribadosRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-143 (lado cumplimiento) · cribar una contraparte contra las listas restrictivas vigentes.
 *
 * <p>Lo pide SOLO publicidad, al abrir el expediente KYB de un socio. Idempotente por clave: la repetida devuelve el
 * mismo cribado sin volver a cotejar (el indice unico decide la carrera). Los nombres y el NIT viajan en el cuerpo, se
 * normalizan y se cotejan en memoria, y NO se persisten: la fila guarda resultado, cantidad y versiones de las listas.
 *
 * <p>Con {@code representanteUsuarioId} se coteja TAMBIEN a la persona (nombre y documento, que publicidad toma de su
 * expediente de identidad; cumplimiento no lee la base de otro servicio, regla 98.1.1) y las coincidencias de ambos se
 * suman en el mismo cribado. Sin el nombre del representante → {@link RepresentanteSinDatos} (422): nunca queda limpio
 * un representante que no se cotejo.
 *
 * <p>Con {@code beneficiario} (un beneficiario final del negocio) se coteja a esa persona, con su nombre y su documento,
 * y no a la empresa, que tiene su propio cribado.
 *
 * <p>Si las listas no estan disponibles el cribado falla cerrado ({@link FuenteDeListas.ListasNoDisponibles}) y no se
 * registra nada: nunca se da por limpia una contraparte que no se pudo cotejar.
 *
 * <p>Una coincidencia deja el cribado en {@code COINCIDENCIA_POTENCIAL}: esa fila es el pendiente del oficial
 * ({@link CU143ResolverCribado}). No se levanta una alerta de monitoreo porque {@code alerta_monitoreo_lft} exige una
 * persona y una regla y la contraparte es una empresa (brecha L3-A3 del plan del lote).
 */
@Service
public class CU143CribarContraparte {

    /** AP-CU143-08 (contrato): la fuente de las listas no respondio; el cribado falla cerrado. */
    public static final CodigoError DEPENDENCIA_NO_DISPONIBLE = CodigoError.de(143, 8);

    static final String SOLICITANTE = "SERVICIO_PUBLICIDAD";
    private static final String PREFIJO_CLAVE = "CRIBADO:";

    private final Datos datos;
    private final CribadosRepositorio cribados;
    private final FuenteDeListas listas;
    private final Reloj reloj;
    private final CriteriosDelCribado criterios;

    public CU143CribarContraparte(
            Datos datos,
            CribadosRepositorio cribados,
            FuenteDeListas listas,
            Reloj reloj,
            CriteriosDelCribado criterios) {
        this.datos = datos;
        this.cribados = cribados;
        this.listas = listas;
        this.reloj = reloj;
        this.criterios = criterios;
    }

    /** El representante legal se coteja con su nombre y documento (R1-1): publicidad los toma de su expediente. */
    public record Entrada(
            UUID referenciaId,
            String razonSocial,
            String nit,
            UUID representanteUsuarioId,
            String representanteNombre,
            String representanteDocumento,
            Beneficiario beneficiario) {

        /** Sin beneficiario: se coteja a la empresa y, si viene, a su representante. */
        public Entrada(
                UUID referenciaId,
                String razonSocial,
                String nit,
                UUID representanteUsuarioId,
                String representanteNombre,
                String representanteDocumento) {
            this(
                    referenciaId,
                    razonSocial,
                    nit,
                    representanteUsuarioId,
                    representanteNombre,
                    representanteDocumento,
                    null);
        }

        @Override
        public String toString() {
            return "Entrada[referenciaId=" + referenciaId + ", razonSocial=REDACTADA, nit=REDACTADO,"
                    + " representante=REDACTADO]";
        }
    }

    /** Un beneficiario final: no tiene cuenta, asi que se coteja por su nombre y su documento y no se guarda quien es. */
    public record Beneficiario(String nombre, String documento) {
        @Override
        public String toString() {
            return "Beneficiario[REDACTADO]";
        }
    }

    /** AP-CU143-12: se declaro un representante pero no viaja su nombre: no se puede cotejar y no se da por limpio. */
    public static final class RepresentanteSinDatos extends ErrorDeNegocio {
        private static final long serialVersionUID = 1L;

        public RepresentanteSinDatos() {
            super(
                    CodigoError.de(143, 12),
                    "Con representante legal debe venir su nombre para cotejarlo: sin eso el cribado no se hace.");
        }
    }

    @Transactional
    public FichaDeCribado ejecutar(UUID clave, Entrada entrada, ContextoSesion ctx) {
        boolean conRepresentante = entrada.representanteUsuarioId() != null;
        if (conRepresentante
                && (entrada.representanteNombre() == null
                        || entrada.representanteNombre().isBlank())) {
            throw new RepresentanteSinDatos();
        }
        String claveGuardada = PREFIJO_CLAVE + clave;
        Optional<FichaDeCribado> previo = datos.conContexto(ctx, dsl -> cribados.porClave(dsl, claveGuardada));
        if (previo.isPresent()) {
            return previo.get();
        }
        // Fuera de la escritura y antes de ella: si las listas no responden, no queda fila a medias.
        Beneficiario beneficiario = entrada.beneficiario();
        NombreNormalizado nombre =
                NombreNormalizado.de(beneficiario == null ? entrada.razonSocial() : beneficiario.nombre());
        Cotejo.Instantanea vigentes = listas.vigentesPara(nombre);
        var vigentesCriterios = criterios.exigir();
        Cotejo.Veredicto contraparte = beneficiario == null
                ? Cotejo.cotejar(nombre, entrada.nit(), vigentes, vigentesCriterios)
                : Cotejo.cotejar(nombre, beneficiario.documento(), vigentes, vigentesCriterios);
        Cotejo.Veredicto veredicto = conRepresentante
                ? contraparte.sumar(Cotejo.cotejar(
                        NombreNormalizado.de(entrada.representanteNombre()),
                        entrada.representanteDocumento(),
                        vigentes,
                        vigentesCriterios))
                : contraparte;
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(ctx, dsl -> {
            cribados.insertar(
                    dsl,
                    new CribadosRepositorio.Nuevo(
                            "PERSONA_JURIDICA",
                            entrada.referenciaId(),
                            entrada.representanteUsuarioId(),
                            veredicto.resultado().name(),
                            veredicto.coincidencias(),
                            veredicto.fuerzaGuardada(),
                            null,
                            vigentes.versiones(),
                            vigentes.simuladas(),
                            SOLICITANTE,
                            claveGuardada,
                            ahora));
            return cribados.porClave(dsl, claveGuardada).orElseThrow();
        });
    }
}
