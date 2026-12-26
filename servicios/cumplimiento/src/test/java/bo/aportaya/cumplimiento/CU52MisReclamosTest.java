package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.cumplimiento.aplicacion.CU52AtenderReclamo.EntradaReclamo;
import bo.aportaya.cumplimiento.aplicacion.ConsultarMisReclamos;
import bo.aportaya.cumplimiento.aplicacion.ConsultarMisReclamos.MiReclamo;
import bo.aportaya.cumplimiento.aplicacion.ConsultarMisReclamos.Pagina;
import bo.aportaya.cumplimiento.infraestructura.BandejaDeReclamosRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/** CU-52 · «mis reclamos» con el rol REAL del servicio ({@code svc_cumplimiento}). Datos SINTETICOS. */
class CU52MisReclamosTest extends BaseDeCumplimiento {

    private Instant ahora = Instant.now();
    private ConsultarMisReclamos mios;
    private TransactionTemplate comoServicio;
    private String punto;

    @BeforeEach
    void escenario() {
        punto = "APP-" + UUID.randomUUID().toString().substring(0, 8);
        gobiernoFixtura.puntoDeReclamo(punto, "APP", true);
        var fuente = ComoElServicio.conRol("svc_cumplimiento");
        var dslDelServicio = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        comoServicio = new TransactionTemplate(new DataSourceTransactionManager(fuente));
        mios = new ConsultarMisReclamos(new Datos(dslDelServicio), new BandejaDeReclamosRepositorio(), () -> ahora);
    }

    private static ContextoSesion como(UUID u) {
        return ContextoSesion.de(u, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
    }

    private UUID reclamo(UUID u, String descripcion, String monto) {
        return transaccion
                .execute(t -> reclamoCU.ingresar(
                        new EntradaReclamo(
                                u,
                                punto,
                                "SERVICIO",
                                "la app",
                                monto == null ? null : new BigDecimal(monto),
                                descripcion,
                                "APP",
                                monto == null ? null : "BOB"),
                        como(u)))
                .reclamoId();
    }

    private Pagina listar(UUID u, int limite, Optional<OffsetDateTime> desde, Optional<UUID> id) {
        return comoServicio.execute(t -> mios.listar(limite, desde, id, como(u)));
    }

    private static List<UUID> ids(List<MiReclamo> r) {
        return r.stream().map(m -> m.id()).toList();
    }

    @Test
    @DisplayName("rls: cada persona ve solo los suyos, y el recorrido por paginas no repite ni saltea")
    void soloLosSuyos() {
        UUID ana = fixtura.usuario();
        UUID otra = fixtura.usuario();
        List<UUID> deAna = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            deAna.add(reclamo(ana, "Reclamo " + i, i == 0 ? "18.50" : null));
        }
        UUID ajeno = reclamo(otra, "De otra persona", null);

        List<MiReclamo> vistos = new ArrayList<>();
        Optional<OffsetDateTime> desde = Optional.empty();
        Optional<UUID> id = Optional.empty();
        Pagina p;
        do {
            p = listar(ana, 2, desde, id);
            vistos.addAll(p.items());
            var ultimo = p.items().getLast();
            desde = Optional.of(ultimo.fechaIngreso());
            id = Optional.of(ultimo.id());
        } while (p.hayMas());

        assertThat(ids(vistos)).containsExactlyElementsOf(deAna.reversed()).doesNotContain(ajeno);
        assertThat(vistos.getLast().montoReclamado()).isEqualByComparingTo("18.50");
        assertThat(vistos.getLast().descripcion()).isEqualTo("Reclamo 0");
        assertThat(listar(fixtura.usuario(), 20, Optional.empty(), Optional.empty())
                        .items())
                .isEmpty();
    }

    @Test
    @DisplayName("fuera de orden: vencido solo sin respuesta y pasado el limite guardado; respondido trae la respuesta")
    void vencidoYRespondido() {
        UUID ana = fixtura.usuario();
        reclamo(ana, "Sin responder", null);
        UUID respondido = reclamo(ana, "Respondido", null);
        assertThat(listar(ana, 20, Optional.empty(), Optional.empty()).items()).noneMatch(MiReclamo::vencido);
        dslFixtura.execute(
                """
                UPDATE cumplimiento.reclamo_cliente SET estado = 'CERRADO', resultado = 'DESFAVORABLE',
                       respuesta = 'Lo revisamos', fecha_respuesta = now() WHERE id = ?
                """,
                respondido);

        ahora = ahora.plus(java.time.Duration.ofDays(60));
        var r = listar(ana, 20, Optional.empty(), Optional.empty()).items();

        assertThat(r).extracting(MiReclamo::vencido).containsExactly(false, true);
        assertThat(r.getFirst().respuesta()).isEqualTo("Lo revisamos");
    }

    @Test
    @DisplayName("rechaza un cursor a medias (AP-CU52-07)")
    void cursorAMedias() {
        assertThatThrownBy(() -> listar(fixtura.usuario(), 20, Optional.empty(), Optional.of(UUID.randomUUID())))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU52-07"));
    }
}
