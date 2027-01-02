package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.infraestructura.DeudaDeLaPersona;
import bo.aportaya.garantia.infraestructura.GestionRepositorio;
import bo.aportaya.garantia.infraestructura.RestriccionesDeCobranza;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.datos.RastroDeLectura;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Si alguien esta en la lista de restriccion interna, y con que nivel.
 *
 * <p>La pregunta CU-68 de cada persona sobre si misma, antes de entrar a un grupo. La lista es de este
 * servicio y {@code grupos} no la puede leer (invariante 11).
 *
 * <p>Devuelve tambien **cuanto tendria que pagar para salir**: una restriccion sin
 * salida es una condena, y el que consulta necesita poder decirle a la persona que
 * hacer, no solo que no puede entrar.
 */
@Service
public class ConsultarRestriccion {

    private static final List<String> SEVERIDAD = List.of("OBSERVACION", "LIMITADO", "VETADO");

    private final Datos datos;
    private final GestionRepositorio gestion;
    private final DeudaDeLaPersona deudas;
    private final RestriccionesDeCobranza cobranza;
    private final Reloj reloj;

    public ConsultarRestriccion(
            Datos datos,
            GestionRepositorio gestion,
            DeudaDeLaPersona deudas,
            RestriccionesDeCobranza cobranza,
            Reloj reloj) {
        this.datos = datos;
        this.gestion = gestion;
        this.deudas = deudas;
        this.cobranza = cobranza;
        this.reloj = reloj;
    }

    /**
     * D9 (H7.S5.M2 fila 16): consultar la restriccion y la deuda de una persona deja UNA fila de rastro sobre ella,
     * en la misma transaccion; sin origen de la peticion no se lee. El rastro
     * se escribe con el contexto de sistema, acotado a ese INSERT.
     */
    @Transactional
    public Restriccion ejecutar(UUID usuarioId, ContextoSesion ctx, String ipOrigen) {
        var ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(ctx, dsl -> {
            // Como sistema: la persona no lee `lista_restriccion_interna` ni `deuda_participante` (politica de fila).
            // Con su
            // propia sesion la fila no aparecia y una persona restringida figuraba SIN restriccion (ADR-093). Que es
            // la propia persona lo valida el controlador.
            var restriccion = Datos.comoSistema(dsl, () -> resumen(dsl, usuarioId, ahora));
            Datos.comoSistema(dsl, () -> {
                RastroDeLectura.registrar(
                        dsl,
                        ctx.usuarioId(),
                        usuarioId,
                        "HISTORIAL_PAGOS",
                        "CU-27: consulta de restriccion y deuda viva (la propia persona)",
                        ipOrigen,
                        ahora);
                return null;
            });
            return restriccion;
        });
    }

    /**
     * Con mas de una vigente: el nivel es el mas severo, la deuda se mira desde una de cobranza, y pagar solo levanta
     * si todas lo son.
     */
    private Restriccion resumen(DSLContext dsl, UUID usuarioId, OffsetDateTime ahora) {
        var vigentes = gestion.restriccionesVigentes(dsl, usuarioId, ahora);
        if (vigentes.isEmpty()) {
            return new Restriccion(false, null, List.of(), List.of(), false, false);
        }
        var deCobranza = vigentes.stream()
                .filter(r -> cobranza.esDeCobranza(dsl, r.id()))
                .toList();
        var representante = deCobranza.isEmpty() ? vigentes.getFirst() : deCobranza.getFirst();
        var deuda = deudas.de(dsl, usuarioId, representante.id());
        String nivel = vigentes.stream()
                .map(GestionRepositorio.Restriccion::nivel)
                .max(Comparator.comparingInt(SEVERIDAD::indexOf))
                .orElseThrow();
        return new Restriccion(
                true,
                nivel,
                deuda.viva(),
                deuda.castigada(),
                deuda.sinConfirmar(),
                deuda.sePuedePagar() && deCobranza.size() == vigentes.size());
    }

    /**
     * La respuesta, armada a partir de la deuda viva agrupada por moneda (B-10).
     *
     * <p>{@code porMoneda} es la verdad: una suma por moneda. {@code moneda} y
     * {@code montoQueLaLevanta} se derivan de ella y solo dicen algo cuando hay una sola
     * moneda; con varias, los dos quedan vacios (R7-20): nunca se suman monedas distintas
     * (regla 91.1.2). {@code montoQueLaLevanta} se conserva por compatibilidad con
     * {@code grupos} (regla 98.1.3) y el contrato lo marca {@code deprecated}.
     */
    public record Restriccion(
            boolean vigente,
            String nivel,
            List<Dinero> porMoneda,
            List<Dinero> deudaCastigada,
            boolean deudaSinConfirmar,
            boolean pagarLaLevanta) {

        public Restriccion {
            porMoneda = List.copyOf(porMoneda);
            deudaCastigada = List.copyOf(deudaCastigada);
        }

        /** La moneda de toda la deuda viva, si es una sola; vacio sin deuda o con varias monedas. */
        public Optional<Moneda> moneda() {
            return porMoneda.size() == 1 ? Optional.of(porMoneda.get(0).moneda()) : Optional.empty();
        }

        /**
         * La suma de los saldos si son todos de una sola moneda; cero solo cuando consta que no debe nada;
         * {@code null} cuando no hay un numero que decir: varias monedas (R7-20), deuda dada por perdida o
         * importe sin confirmar.
         */
        public BigDecimal montoQueLaLevanta() {
            if (porMoneda.size() > 1 || !deudaCastigada.isEmpty() || deudaSinConfirmar) {
                return null;
            }
            return porMoneda.isEmpty() ? BigDecimal.ZERO : porMoneda.get(0).monto();
        }
    }
}
