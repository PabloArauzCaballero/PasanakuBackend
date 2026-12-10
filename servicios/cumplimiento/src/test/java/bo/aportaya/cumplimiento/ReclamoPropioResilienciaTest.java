package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.cumplimiento.aplicacion.ReclamoDeLaPersona;
import bo.aportaya.cumplimiento.infraestructura.ReclamoPropioRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H3.S7.M1 · La persona reclama un error propio (por ejemplo, de su calificación) por su cuenta: correcto, límite
 * (el reintento no duplica; otra persona con el mismo texto sí abre el suyo) e inválido (sin texto, canal apagado).
 */
class ReclamoPropioResilienciaTest extends BaseDeCumplimiento {

    private static final String TEXTO = "Mi calificacion no refleja el pago que hice el dia 5; pido que se revise.";

    private final ReclamoDeLaPersona propio = new ReclamoDeLaPersona(
            new Datos(dsl), new ReclamoPropioRepositorio(), reclamoCU);

    private ContextoSesion de(UUID usuario) {
        return ContextoSesion.de(
                usuario, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
    }

    @BeforeEach
    void puntoDeLaApp() {
        // PR-APP es del catalogo base; si la base de prueba no lo trae, se crea (idempotente).
        dsl.execute(
                """
                INSERT INTO cumplimiento.punto_reclamo (codigo, tipo, descripcion, horario, activo)
                VALUES ('PR-APP', 'APP', 'Punto de Reclamo — aplicación móvil', '24/7', TRUE)
                ON CONFLICT DO NOTHING
                """);
        dsl.execute("UPDATE cumplimiento.punto_reclamo SET activo = TRUE WHERE codigo = 'PR-APP'");
    }

    private int reclamosDe(UUID usuario) {
        return dsl.fetchOne("SELECT count(*)::int FROM cumplimiento.reclamo_cliente WHERE usuario_id = ?", usuario)
                .get(0, Integer.class);
    }

    @Test
    @DisplayName("correcto: el reclamo propio queda ingresado por la APP, con plazo de 5 dias habiles guardado")
    void correcto() {
        UUID usuario = fixtura.usuario();
        var salida = transaccion.execute(t -> propio.ingresar("SERVICIO", TEXTO, de(usuario)));

        assertThat(salida.estado()).isEqualTo("INGRESADO");
        assertThat(salida.diasHabilesPlazo()).isEqualTo(5);
        var fila = dsl.fetchOne(
                "SELECT canal_ingreso, usuario_id, categoria FROM cumplimiento.reclamo_cliente WHERE id = ?",
                salida.reclamoId());
        assertThat(fila.get("canal_ingreso", String.class)).isEqualTo("APP");
        assertThat(fila.get("usuario_id", UUID.class)).isEqualTo(usuario);
        assertThat(fila.get("categoria", String.class)).isEqualTo("SERVICIO");
    }

    @Test
    @DisplayName(
            "limite: el mismo reclamo reintentado devuelve el mismo recibo y no abre otro; otra persona abre el suyo")
    void idempotente() {
        UUID usuario = fixtura.usuario();
        UUID otra = fixtura.usuario();
        var primero = transaccion.execute(t -> propio.ingresar("SERVICIO", TEXTO, de(usuario)));
        var segundo = transaccion.execute(t -> propio.ingresar("SERVICIO", "  " + TEXTO + " ", de(usuario)));
        var deLaOtra = transaccion.execute(t -> propio.ingresar("SERVICIO", TEXTO, de(otra)));

        assertThat(segundo.reclamoId()).isEqualTo(primero.reclamoId());
        assertThat(segundo.codigo()).isEqualTo(primero.codigo());
        assertThat(reclamosDe(usuario)).isEqualTo(1);
        assertThat(deLaOtra.reclamoId()).isNotEqualTo(primero.reclamoId());
        assertThat(reclamosDe(otra)).isEqualTo(1);
        // Un solo evento por reclamo ingresado.
        assertThat(dsl.fetchOne(
                                "SELECT count(*)::int FROM cumplimiento.evento_dominio WHERE tipo = 'cumplimiento.reclamo_ingresado' AND agregado_id = ?",
                                primero.reclamoId())
                        .get(0, Integer.class))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("invalido: sin texto se rechaza con AP-CU52-08 y no deja fila; con el canal APP apagado, AP-CU52-01")
    void invalido() {
        UUID usuario = fixtura.usuario();
        assertThatThrownBy(() -> transaccion.execute(t -> propio.ingresar("SERVICIO", "   ", de(usuario))))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("descripcion");
        assertThat(reclamosDe(usuario)).isZero();

        dsl.execute("UPDATE cumplimiento.punto_reclamo SET activo = FALSE WHERE codigo = 'PR-APP'");
        assertThatThrownBy(() -> transaccion.execute(t -> propio.ingresar("SERVICIO", TEXTO, de(usuario))))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("no esta habilitado");
        assertThat(reclamosDe(usuario)).isZero();
    }
}
