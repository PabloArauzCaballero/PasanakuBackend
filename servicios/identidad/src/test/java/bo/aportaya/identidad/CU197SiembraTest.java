package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.aplicacion.EmisorDeInvitaciones;
import bo.aportaya.identidad.aplicacion.SembrarOperadores;
import bo.aportaya.identidad.aplicacion.SembrarOperadores.Resultado;
import bo.aportaya.identidad.infraestructura.AccesosRepositorio;
import bo.aportaya.identidad.infraestructura.InvitacionesDeOperadorRepositorio;
import bo.aportaya.identidad.infraestructura.RolesYPermisosRepositorio;
import bo.aportaya.identidad.infraestructura.SiembraDeOperadoresRepositorio;
import bo.aportaya.identidad.infraestructura.UsuariosInternosRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;

/** CU-197 · Un operador por rol, por invitacion. Con el rol {@code svc_identidad}. Dominios reservados (RFC 2606). */
class CU197SiembraTest extends BaseDeAccesoDeOperador {

    private String casilla;
    private String dominio;

    @BeforeEach
    void roles() {
        // La base se comparte entre clases: otra pudo crear el rol antes, sin marca de fabrica. Se deja como el
        // catalogo.
        for (String rol :
                List.of("SUPER_ADMIN", "SOPORTE", "TESORERIA", "PARTICIPANTE", "SERVICIO_KYC", "ANUNCIANTE")) {
            // La base de prueba no trae las semillas: la clase se pone como la pone el catalogo.
            siembra.execute(
                    """
                    INSERT INTO identidad.rol (id, codigo, nombre, ambito, departamento, es_sistema)
                    VALUES (gen_random_uuid(), ?, ?, 'GLOBAL', 'SISTEMAS', true)
                    ON CONFLICT (codigo) DO UPDATE SET es_sistema = true, retirado_en = NULL
                    """,
                    rol,
                    "Rol " + rol);
            siembra.execute(
                    "UPDATE identidad.rol SET clase_catalogo = 'RAIZ' WHERE codigo = ? AND codigo IN ('SUPER_ADMIN', 'SOPORTE', 'TESORERIA')",
                    rol);
        }
        dominio = UUID.randomUUID() + ".example";
        casilla = "persona@" + dominio;
    }

    @Test
    @DisplayName(
            "Dado una casilla para todos los roles · Cuando corre la siembra · Entonces cada rol raíz tiene una persona invitada con su alias · Y nadie tiene contraseña guardada")
    void invitaUnaPersonaPorRol() {
        Map<Resultado, Integer> cuentas = sembrador(emisor).ejecutar("*=" + casilla);

        int roles = rolesRaiz();
        assertThat(cuentas).containsExactlyEntriesOf(Map.of(Resultado.INVITADO, roles));
        assertThat(sembrados()).isEqualTo(roles);
        assertThat(correo.enlaces).hasSize(roles).doesNotHaveDuplicates();
        assertThat(contar(
                        "SELECT count(*) FROM identidad.credencial_acceso c JOIN identidad.usuario u ON u.id = c.usuario_id WHERE u.correo LIKE ?",
                        "%@" + dominio))
                .isZero();
        assertThat(siembra.fetchValue(
                        """
                        SELECT r.codigo FROM identidad.usuario u JOIN identidad.asignacion_rol a ON a.usuario_id = u.id
                        JOIN identidad.rol r ON r.id = a.rol_id WHERE u.correo = ?
                        """,
                        "persona+super_admin@" + dominio))
                .isEqualTo("SUPER_ADMIN");
        assertThatThrownBy(() -> siembra.execute(
                        "UPDATE identidad.asignacion_rol SET otorgada_por = usuario_id WHERE usuario_id = (SELECT id FROM identidad.usuario WHERE correo = ?)",
                        "persona+super_admin@" + dominio))
                .as("R-SEG-07: nadie se otorga su propio rol; lo otorga la cuenta de la siembra")
                .hasMessageContaining("ck_asignacion_no_autoasignada");
        assertThat(contar(
                        """
                        SELECT count(*) FROM identidad.usuario u JOIN identidad.asignacion_rol a ON a.usuario_id = u.id
                        JOIN identidad.rol r ON r.id = a.rol_id
                        WHERE u.correo LIKE ? AND r.codigo IN ('PARTICIPANTE','SERVICIO_KYC','ANUNCIANTE')
                        """,
                        "%@" + dominio))
                .isZero();
    }

    @Test
    @DisplayName(
            "Dado una siembra que ya corrió · Cuando corre otra vez o dos réplicas a la vez · Entonces no se crea a nadie más ni sale otro correo")
    void repetirNoDuplica() {
        String lista = "SOPORTE=a@" + dominio + "\nTESORERIA=b@" + dominio;
        var replicas = List.of(
                CompletableFuture.supplyAsync(() -> sembrador(emisor).ejecutar(lista)),
                CompletableFuture.supplyAsync(() -> sembrador(emisor).ejecutar(lista)));
        replicas.forEach(CompletableFuture::join);
        assertThat(sembrados()).isEqualTo(2);
        assertThat(correo.enlaces).hasSize(2);

        assertThat(sembrador(emisor).ejecutar(lista)).containsExactlyEntriesOf(Map.of(Resultado.YA_EXISTIA, 2));
        // Tampoco si la invitacion vencio: eso lo decide una persona desde la ficha.
        siembra.execute(
                "UPDATE identidad.token_verificacion SET emitido_en = now() - interval '4 days', expira_en = now() - interval '1 day' WHERE usuario_id IN (SELECT id FROM identidad.usuario WHERE correo LIKE ?)",
                "%@" + dominio);
        assertThat(sembrador(emisor).ejecutar(lista)).containsExactlyEntriesOf(Map.of(Resultado.YA_EXISTIA, 2));
        assertThat(correo.enlaces).hasSize(2);
    }

    @Test
    @DisplayName(
            "Dado un proveedor de correo caído durante la siembra · Cuando vuelve a correr · Entonces manda solo las invitaciones que nunca salieron")
    void reintentaLoQueNoSalio() {
        String lista = "SOPORTE=c@" + dominio;
        var caido = new EmisorDeInvitaciones(
                PiezasDeOperador.tokens(),
                (destino, enlace, alcance, vigencia) -> {
                    throw new IllegalStateException("proveedor caido");
                },
                PiezasDeOperador.bitacora(),
                new CupoLibre(),
                Reloj.delSistema(),
                PiezasDeOperador.envios(new Datos(dsl), transaccion.getTransactionManager()),
                false,
                "https://backoffice.ejemplo.test");
        assertThat(sembrador(caido).ejecutar(lista)).containsExactlyEntriesOf(Map.of(Resultado.CORREO_NO_SALIO, 1));
        siembra.execute(
                "UPDATE identidad.token_verificacion SET emitido_en = now() - interval '6 minutes' WHERE usuario_id IN (SELECT id FROM identidad.usuario WHERE correo LIKE ?)",
                "%@" + dominio);

        assertThat(sembrador(emisor).ejecutar(lista)).containsExactlyEntriesOf(Map.of(Resultado.REINTENTADO, 1));
        assertThat(correo.enlaces).hasSize(1);
        assertThat(sembrador(emisor).ejecutar(lista)).containsExactlyEntriesOf(Map.of(Resultado.YA_EXISTIA, 1));
    }

    @Test
    @DisplayName(
            "Dado una lista con un error · Cuando corre la siembra · Entonces no se crea a nadie · Y la cuenta que otorga los roles no puede ingresar")
    void listaMalEscrita() {
        assertThatThrownBy(() -> sembrador(emisor).ejecutar("SOPORTE=d@" + dominio + "\nNO_EXISTE=e@" + dominio))
                .hasMessageContaining("linea 2")
                .message()
                .doesNotContain(dominio);
        assertThat(sembrados()).isZero();

        sembrador(emisor).ejecutar("SOPORTE=d@" + dominio);
        assertThat(contar(
                        """
                        SELECT count(*) FROM identidad.usuario u WHERE u.id = ? AND u.estado = 'SUSPENDIDO' AND u.correo IS NULL
                        AND NOT EXISTS (SELECT 1 FROM identidad.credencial_acceso c WHERE c.usuario_id = u.id)
                        AND NOT EXISTS (SELECT 1 FROM identidad.asignacion_rol a WHERE a.usuario_id = u.id)
                        """,
                        SiembraDeOperadoresRepositorio.OTORGANTE))
                .isEqualTo(1);
    }

    private SembrarOperadores sembrador(EmisorDeInvitaciones conCorreo) {
        return new SembrarOperadores(
                new Datos(dsl),
                new SiembraDeOperadoresRepositorio(),
                new UsuariosInternosRepositorio(
                        new AccesosRepositorio(), new RolesYPermisosRepositorio(new AccesosRepositorio())),
                new InvitacionesDeOperadorRepositorio(),
                conCorreo,
                Reloj.delSistema(),
                new ConElRolDelServicio(transaccion.getTransactionManager()));
    }

    /** Cada transaccion que abre la siembra corre como {@code svc_identidad}, igual que en el servicio. */
    private record ConElRolDelServicio(PlatformTransactionManager base) implements PlatformTransactionManager {
        @Override
        public TransactionStatus getTransaction(TransactionDefinition definicion) {
            TransactionStatus estado = base.getTransaction(definicion);
            siembra.execute("SET LOCAL ROLE svc_identidad");
            return estado;
        }

        @Override
        public void commit(TransactionStatus estado) {
            base.commit(estado);
        }

        @Override
        public void rollback(TransactionStatus estado) {
            base.rollback(estado);
        }
    }

    private int sembrados() {
        return contar("SELECT count(*) FROM identidad.usuario WHERE correo LIKE ?", "%@" + dominio);
    }

    private int rolesRaiz() {
        return contar(
                "SELECT count(*) FROM identidad.rol WHERE es_sistema AND ambito = 'GLOBAL' AND retirado_en IS NULL AND clase_catalogo = 'RAIZ'");
    }
}
