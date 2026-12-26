package bo.aportaya.publicidad;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.publicidad.aplicacion.CU110AltaDeAnunciante.EntradaAnunciante;
import bo.aportaya.publicidad.aplicacion.CU111CrearCampana.Conjunto;
import bo.aportaya.publicidad.aplicacion.CU111CrearCampana.Entrada;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;

/**
 * El escenario que comparten las pruebas de campana y entrega: un anunciante con su
 * cuenta, un espacio con cupo y un segmento.
 *
 * <p>El anunciante lleva su usuario duenio ({@code anunciante.usuario_dueno_id}, D8-B): R-PUB-05 la comprueba la base sola
 * con el trigger {@code fn_pub_moderador_distinto}, sin llegar al esquema de otro servicio.
 */
abstract class EscenarioDeCampana extends BaseDePublicidad {

    private static final AtomicInteger SECUENCIA = new AtomicInteger(1);

    protected ContextoSesion operaciones;
    protected ContextoSesion aprobadora;
    protected UUID organizadorId;
    /** D8-B: el usuario ANUNCIANTE duenio del anunciante; R-PUB-05 le impide moderar su propia pieza. */
    protected UUID duenoDelAnuncianteId;

    protected UUID anuncianteId;
    protected UUID cuentaId;
    protected UUID espacioId;
    protected UUID segmentoId;

    @BeforeEach
    void escenarioDeCampana() {
        operaciones = contextoDe(fixtura.usuario());
        aprobadora = contextoDe(fixtura.usuario());
        organizadorId = fixtura.organizador("HABILITADO");
        duenoDelAnuncianteId = fixtura.usuario();
        var alta = transaccion.execute(t -> anuncianteCU.darDeAlta(
                new EntradaAnunciante(
                        "ORGANIZADOR",
                        organizadorId,
                        null,
                        duenoDelAnuncianteId,
                        "Pasanaku del barrio",
                        new BigDecimal("9000.00"),
                        "BOB"),
                operaciones));
        anuncianteId = alta.anuncianteId();
        cuentaId = alta.cuentaPublicitariaId();
        espacioId = fixtura.espacio(
                "ESP-" + SECUENCIA.getAndIncrement() + "-"
                        + UUID.randomUUID().toString().substring(0, 6),
                "BANNER_INICIO",
                3,
                true);
        segmentoId = fixtura.segmento(operaciones.usuarioId());
    }

    protected Entrada campana(String presupuestoTotal, String presupuestoDiario, String puja, String modeloPuja) {
        return campana(presupuestoTotal, presupuestoDiario, puja, modeloPuja, espacioId);
    }

    protected Entrada campana(
            String presupuestoTotal, String presupuestoDiario, String puja, String modeloPuja, UUID espacio) {
        return new Entrada(
                cuentaId,
                "Campana " + SECUENCIA.getAndIncrement(),
                "VISIBILIDAD_MARCA",
                new BigDecimal(presupuestoTotal),
                "BOB",
                // Antes de MES_TERMINADO: un anuncio no sale, ni consume, antes de que su campana empiece.
                OffsetDateTime.now().minusMonths(3),
                OffsetDateTime.now().plusDays(30),
                List.of(new Conjunto(
                        segmentoId,
                        espacio,
                        "Conjunto principal",
                        new BigDecimal(presupuestoDiario),
                        new BigDecimal(puja),
                        modeloPuja)));
    }

    /** Una campana ya aprobada, con un anuncio programado y su pieza aprobada. */
    protected Entregable campanaEnAire(String presupuestoTotal, String presupuestoDiario, String puja, String modelo) {
        var creada = transaccion.execute(
                t -> campanaCU.crear(campana(presupuestoTotal, presupuestoDiario, puja, modelo), operaciones));
        transaccion.execute(t -> campanaCU.aprobar(creada.campanaPublicitariaId(), aprobadora));
        UUID conjuntoId = dsl.fetchOne(
                        "SELECT id FROM publicidad.conjunto_anuncios WHERE campana_publicitaria_id = ?",
                        creada.campanaPublicitariaId())
                .get(0, UUID.class);
        UUID piezaId = fixtura.piezaAprobada(anuncianteId);
        UUID anuncioId = transaccion.execute(t -> entregaCU.programar(conjuntoId, piezaId, operaciones));
        return new Entregable(creada.campanaPublicitariaId(), conjuntoId, piezaId, anuncioId);
    }

    /** Una campana aprobada con su anuncio programado en ese espacio. */
    protected UUID campanaEnAireEn(UUID espacio, String total, String diario, String puja) {
        var creada =
                transaccion.execute(t -> campanaCU.crear(campana(total, diario, puja, "CPM", espacio), operaciones));
        transaccion.execute(t -> campanaCU.aprobar(creada.campanaPublicitariaId(), aprobadora));
        UUID conjuntoId = dsl.fetchOne(
                        "SELECT id FROM publicidad.conjunto_anuncios WHERE campana_publicitaria_id = ?",
                        creada.campanaPublicitariaId())
                .get(0, UUID.class);
        transaccion.execute(t -> entregaCU.programar(conjuntoId, fixtura.piezaAprobada(anuncianteId), operaciones));
        return creada.campanaPublicitariaId();
    }

    protected record Entregable(UUID campanaId, UUID conjuntoId, UUID piezaId, UUID anuncioId) {}
}
