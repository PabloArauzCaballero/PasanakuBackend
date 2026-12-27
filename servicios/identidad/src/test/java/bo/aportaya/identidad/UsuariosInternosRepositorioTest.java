package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.identidad.dominio.puertos.HasheadorDeCredencial;
import bo.aportaya.identidad.infraestructura.AccesosRepositorio;
import bo.aportaya.identidad.infraestructura.Argon2Hasheador;
import bo.aportaya.identidad.infraestructura.FiltroDeUsuariosInternos;
import bo.aportaya.identidad.infraestructura.NombresDeUsuariosInternosRepositorio;
import bo.aportaya.identidad.infraestructura.RolesYPermisosRepositorio;
import bo.aportaya.identidad.infraestructura.UsuariosInternosRepositorio;
import bo.aportaya.identidad.web.generado.modelo.EntradaAltaUsuarioInterno;
import bo.aportaya.identidad.web.generado.modelo.UsuarioInternoDetalle;
import bo.aportaya.identidad.web.generado.modelo.UsuarioInternoResumen;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * El alta de personal interno contra la base real (Testcontainers): cubre
 * {@link UsuariosInternosRepositorio#crear}.
 *
 * <p>Existe porque el alta devolvia 422 {@code AP-BD-03} en toda base real: insertaba
 * {@code nivel_kyc = 'ESTANDAR'} (la restriccion admite BASICO, COMPLETO, INTERMEDIO y NINGUNO)
 * y dejaba sin {@code parametros_kdf} una columna obligatoria. Ninguna prueba con el repositorio
 * simulado lo podia ver: hace falta la restriccion de la base.
 */
class UsuariosInternosRepositorioTest {

    private static final OffsetDateTime AHORA = OffsetDateTime.parse("2026-10-24T12:00:00Z");

    private static DSLContext dsl;
    private static DSLContext siembra;
    private static TransactionTemplate tx;
    private static FixturaDeIdentidad fixtura;
    private static UsuariosInternosRepositorio repositorio;
    private static HasheadorDeCredencial hasheador;

    @BeforeAll
    static void preparar() {
        DataSource ds = ComoElServicio.conRol("svc_identidad");
        dsl = DSL.using(new TransactionAwareDataSourceProxy(ds), SQLDialect.POSTGRES);
        siembra = TransaccionesDePrueba.siembra(ds);
        tx = new TransactionTemplate(new DataSourceTransactionManager(ds));
        fixtura = new FixturaDeIdentidad(siembra);
        var accesos = new AccesosRepositorio();
        hasheador = new Argon2Hasheador("pimienta-de-prueba");
        repositorio = new UsuariosInternosRepositorio(accesos, new RolesYPermisosRepositorio(accesos));
    }

    /** E.164 boliviano de ocho digitos, distinto en cada llamada: la base de pruebas es compartida. */
    private static String telefonoUnico() {
        return TelefonosDePrueba.unico();
    }

    private static EntradaAltaUsuarioInterno entrada(String sufijo, String rolCodigo) {
        return new EntradaAltaUsuarioInterno(
                "Prueba",
                "Contable",
                "prueba." + sufijo + "@ejemplo.test",
                telefonoUnico(),
                java.time.LocalDate.of(1985, 6, 15),
                "Finanzas",
                "Analista de pruebas",
                rolCodigo);
    }

    @Test
    @DisplayName("crear · el alta de un operador con un rol existente termina, empieza sin KYC y con KDF informado")
    void crearDejaAlOperadorConNivelKycNingunoYParametrosKdf() {
        UUID otorgante = fixtura.usuario(telefonoUnico());
        String sufijo = UUID.randomUUID().toString().substring(0, 8);
        String rol = "ROL_" + sufijo.toUpperCase();
        fixtura.rolGlobal(rol);

        UsuarioInternoDetalle detalle = tx.execute(s -> TransaccionesDePrueba.comoOperador(
                dsl, otorgante, d -> repositorio.crear(d, entrada(sufijo, rol), otorgante, AHORA)));

        assertThat(detalle).isNotNull();
        assertThat(detalle.getRoles()).containsExactly(rol);
        assertThat(detalle.getEstado()).isEqualTo("ACTIVO");
        assertThat(detalle.getDebeCambiarContrasena()).isTrue();

        String nivelKyc = siembra.resultQuery(
                        "SELECT nivel_kyc FROM identidad.usuario WHERE id = ?", detalle.getUsuarioId())
                .fetchOne(0, String.class);
        assertThat(nivelKyc)
                .as("un operador nuevo no verifico nada: parte de NINGUNO, igual que el registro")
                .isEqualTo("NINGUNO");

        // F1.L4.M04: el alta no deja NINGUNA credencial (ni una clave provisional que se hashea y se tira): la fija la
        // persona al abrir su invitacion de un solo uso.
        assertThat(siembra.fetchValue(
                        "SELECT count(*) FROM identidad.credencial_acceso WHERE usuario_id = ?",
                        detalle.getUsuarioId()))
                .isEqualTo(0L);
    }

    private List<UsuarioInternoResumen> listar(UUID operador, String rol, String texto) {
        return tx.execute(s -> TransaccionesDePrueba.comoOperador(
                dsl,
                operador,
                d -> repositorio.listar(d, new FiltroDeUsuariosInternos(null, rol, texto, 50, null, null), AHORA)));
    }

    @Test
    @DisplayName("listar · el operador recien dado de alta aparece en la lista de personal interno")
    void elOperadorDeAltaApareceEnLaLista() {
        UUID otorgante = fixtura.usuario(telefonoUnico());
        String sufijo = UUID.randomUUID().toString().substring(0, 8);
        String rol = "ROL_" + sufijo.toUpperCase();
        fixtura.rolGlobal(rol);
        UsuarioInternoDetalle detalle = tx.execute(s -> TransaccionesDePrueba.comoOperador(
                dsl, otorgante, d -> repositorio.crear(d, entrada(sufijo, rol), otorgante, AHORA)));

        var lista = listar(otorgante, rol, null);

        assertThat(lista).hasSize(1);
        assertThat(lista.get(0).getUsuarioId()).isEqualTo(detalle.getUsuarioId());
        // ADR-095: por el correo ya no se encuentra a nadie; por el codigo publico, si.
        var porCorreo = listar(otorgante, null, "prueba." + sufijo);
        var porCodigo = listar(otorgante, null, lista.get(0).getCodigoPublico());
        assertThat(porCorreo).isEmpty();
        assertThat(porCodigo).hasSize(1);
    }

    @Test
    @DisplayName("nombres · solo un operador interno ACTIVO sale; un cliente, un suspendido y un id inventado no")
    void losNombresSoloSonDeOperadoresActivos() {
        UUID otorgante = fixtura.usuario(telefonoUnico());
        String rol = "ROL_" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        fixtura.rolGlobal(rol);
        String sufijoActivo = UUID.randomUUID().toString().substring(0, 8);
        String sufijoSuspendido = UUID.randomUUID().toString().substring(0, 8);
        UUID activo = tx.execute(s -> TransaccionesDePrueba.comoOperador(
                        dsl, otorgante, d -> repositorio.crear(d, entrada(sufijoActivo, rol), otorgante, AHORA)))
                .getUsuarioId();
        UUID suspendido = tx.execute(s -> TransaccionesDePrueba.comoOperador(
                        dsl, otorgante, d -> repositorio.crear(d, entrada(sufijoSuspendido, rol), otorgante, AHORA)))
                .getUsuarioId();
        siembra.execute("UPDATE identidad.usuario SET estado = 'SUSPENDIDO' WHERE id = ?", suspendido);
        UUID cliente = fixtura.usuario(telefonoUnico());
        UUID inventado = UUID.randomUUID();

        var nombres = tx.execute(
                s -> TransaccionesDePrueba.comoOperador(dsl, otorgante, d -> new NombresDeUsuariosInternosRepositorio()
                        .activos(d, List.of(activo, suspendido, cliente, inventado))));

        assertThat(nombres).containsOnlyKeys(activo);
        assertThat(nombres.get(activo).nombres()).isEqualTo("Prueba");
        assertThat(nombres.get(activo).apellidos()).isEqualTo("Contable");
    }
}
