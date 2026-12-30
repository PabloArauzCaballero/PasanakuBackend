package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.ConsultarTitularesActivos;
import bo.aportaya.nucleofinanciero.infraestructura.TitularesActivosRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/** CU-34 · la lista de personas con billetera activa, con el rol de base {@code svc_nucleo_financiero} (ADR-093). */
class TitularesActivosRepositorioTest extends BaseDeBilletera {

    private final javax.sql.DataSource fuenteReal = ComoElServicio.conRol("svc_nucleo_financiero");
    private final DSLContext dslReal = DSL.using(new TransactionAwareDataSourceProxy(fuenteReal), SQLDialect.POSTGRES);
    private final TransactionTemplate real = new TransactionTemplate(new DataSourceTransactionManager(fuenteReal));
    private final ConsultarTitularesActivos consulta =
            new ConsultarTitularesActivos(new Datos(dslReal), new TitularesActivosRepositorio());

    @AfterEach
    void limpiar() {
        fixtura.limpiarBilleteras();
    }

    private static ContextoSesion con(String rol) {
        return ContextoSesion.de(
                UUID.randomUUID(), rol, new Traza(UUID.randomUUID().toString()));
    }

    private UUID conBilletera(String estado) {
        UUID persona = fixtura.usuario();
        UUID billetera = fixtura.billetera(persona, "ESTANDAR", BigDecimal.ZERO);
        dslFixtura.execute(
                "UPDATE nucleo_financiero.cuenta_billetera SET estado = ? WHERE id = ?::uuid",
                estado,
                billetera.toString());
        return persona;
    }

    private List<UUID> todas(int limite) {
        List<UUID> vistas = new ArrayList<>();
        Optional<UUID> desde = Optional.empty();
        do {
            var marca = desde;
            var pagina = real.execute(t -> consulta.pagina(marca, limite, con("SERVICIO_NOTIFICACIONES")));
            assertThat(pagina.titulares()).hasSizeLessThanOrEqualTo(limite);
            vistas.addAll(pagina.titulares());
            desde = pagina.siguiente();
        } while (desde.isPresent());
        return vistas;
    }

    @Test
    @DisplayName("entran las activas y las limitadas, una vez por persona; las demas no; paginar no pierde ni repite")
    void quienEntra() {
        var activas = List.of(conBilletera("ACTIVA"), conBilletera("ACTIVA"), conBilletera("LIMITADA"));
        var fuera = List.of(
                conBilletera("CERRADA"),
                conBilletera("CONGELADA"),
                conBilletera("BLOQUEADA_AUTORIDAD"),
                conBilletera("EN_APERTURA"),
                fixtura.usuario());

        for (int limite : new int[] {1, 2, 500}) {
            var vistas = todas(limite);
            assertThat(vistas).doesNotHaveDuplicates().containsAll(activas).doesNotContainAnyElementsOf(fuera);
        }
    }

    @Test
    @DisplayName("la ultima pagina exacta no anuncia una vacia")
    void bordeExacto() {
        conBilletera("ACTIVA");
        int cuantas = todas(500).size();

        var pagina = real.execute(t -> consulta.pagina(Optional.empty(), cuantas, con("SERVICIO_NOTIFICACIONES")));

        assertThat(pagina.titulares()).hasSize(cuantas);
        assertThat(pagina.siguiente()).isEmpty();
    }

    @Test
    @DisplayName("rechaza a quien no es el servicio de notificaciones")
    void soloElServicio() {
        assertThatThrownBy(() -> real.execute(t -> consulta.pagina(Optional.empty(), 10, con("PARTICIPANTE"))))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU34-12"));
    }
}
