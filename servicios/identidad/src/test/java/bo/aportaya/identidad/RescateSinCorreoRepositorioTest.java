package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.identidad.aplicacion.EmisorDeInvitaciones;
import bo.aportaya.identidad.aplicacion.SembrarOperadores;
import bo.aportaya.identidad.aplicacion.SembrarOperadores.Resultado;
import bo.aportaya.identidad.dominio.AlcanceDeCuenta;
import bo.aportaya.identidad.infraestructura.AccesosRepositorio;
import bo.aportaya.identidad.infraestructura.InvitacionesDeOperadorRepositorio;
import bo.aportaya.identidad.infraestructura.RolesYPermisosRepositorio;
import bo.aportaya.identidad.infraestructura.SiembraDeOperadoresRepositorio;
import bo.aportaya.identidad.infraestructura.UsuariosInternosRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * El peor caso de {@code docs/operacion/ingreso-al-backoffice.md}: ningun SUPER_ADMIN confirmo su correo y Gmail no manda nada.
 * Prueba que ningun atajo abre la sesion y que los pasos escritos ahi si la abren, con los tres factores. Dominios reservados.
 */
class RescateSinCorreoRepositorioTest extends BaseDeAccesoDeOperador {

    @BeforeEach
    void roles() {
        // La base se comparte entre clases: otra pudo crear el rol antes, sin marca de fabrica. Se deja como el
        // catalogo.
        for (String rol : new String[] {"SUPER_ADMIN", "ADMIN_PLATAFORMA"}) {
            siembra.execute(
                    """
                    INSERT INTO identidad.rol (id, codigo, nombre, ambito, departamento, es_sistema)
                    VALUES (gen_random_uuid(), ?, ?, 'GLOBAL', 'SISTEMAS', true)
                    ON CONFLICT (codigo) DO UPDATE SET es_sistema = true, retirado_en = NULL
                    """,
                    rol,
                    rol);
        }
    }

    @Test
    @DisplayName("con Gmail caido el SUPER_ADMIN sin correo confirmado no entra con nada; otro cargo entra sin correo")
    void nadaSeSaltea() {
        Cuenta superior = cuentaVieja("SUPER_ADMIN");
        Cuenta otra = cuentaVieja("ADMIN_PLATAFORMA");
        gmailSeCae();

        assertThat(codigoDe(ingresar(superior.id(), CLAVE, null, null))).isEqualTo("AP-CU04-07");
        assertThat(codigoDe(ingresar(superior.id(), CLAVE, null, totp(superior.semilla()))))
                .isEqualTo("AP-CU04-07");
        assertThat(codigoDe(ingresar(superior.id(), CLAVE, "000000", totp(superior.semilla()))))
                .isEqualTo("AP-CU04-07");
        assertThat(sesiones(superior.id())).isZero();

        assertThat(ingresar(otra.id(), CLAVE, null, null).sesionId())
                .as("la clave sola no alcanza")
                .isEmpty();
        pasaElTiempo(otra.id());
        assertThat(ingresar(otra.id(), CLAVE, null, totp(otra.semilla())).sesionId())
                .isPresent();
    }

    @Test
    @DisplayName(
            "solo TEST: con otra casilla que si manda, la siembra invita a un SUPER_ADMIN nuevo que entra con clave, correo y autenticador")
    void rescatePorLaSiembra() {
        cuentaVieja("SUPER_ADMIN");
        String nuevo = "rescate@" + UUID.randomUUID() + ".example";
        String lista = "SUPER_ADMIN=" + nuevo;

        assertThat(sembrador(emisorCaido()).ejecutar(lista))
                .containsExactlyEntriesOf(Map.of(Resultado.CORREO_NO_SALIO, 1));
        assertThat(sembrador(emisor).ejecutar(lista))
                .as("antes de los cinco minutos no reintenta")
                .containsExactlyEntriesOf(Map.of(Resultado.YA_EXISTIA, 1));
        siembra.execute(
                "UPDATE identidad.token_verificacion SET emitido_en = now() - interval '6 minutes' WHERE usuario_id = (SELECT id FROM identidad.usuario WHERE correo = ?)",
                nuevo);
        assertThat(sembrador(emisor).ejecutar(lista)).containsExactlyEntriesOf(Map.of(Resultado.REINTENTADO, 1));

        UUID persona = (UUID) siembra.fetchValue("SELECT id FROM identidad.usuario WHERE correo = ?", nuevo);
        String enlace = correo.ultimoToken();
        var inicio = comoServicio(() -> invitaciones.iniciarFactor(enlace, origen()));
        completarComoServicio(enlace, CLAVE, inicio.factorId(), totp(inicio.semillaBase32()));
        assertThat(codigoDe(ingresar(persona, CLAVE, null, null))).isEqualTo("AP-CU04-13");
        assertThat(sesiones(persona)).isZero();
        pasaElTiempo(persona);
        assertThat(ingresar(persona, CLAVE, codigos.ultimo().codigo(), totp(inicio.semillaBase32()))
                        .sesionId())
                .isPresent();
    }

    @Test
    @DisplayName(
            "la cuenta vieja vuelve con «No puedo entrar» aprobado por otra persona: el enlace confirma su correo y conserva su autenticador")
    void rescateDeLaCuentaVieja() {
        Cuenta superior = cuentaVieja("SUPER_ADMIN");
        gmailVuelve();
        emitirComoServicio(superior.id(), AlcanceDeCuenta.CLAVE);
        String nueva = "otra-clave-larga-de-la-persona-2";
        assertThat(completarComoServicio(correo.ultimoToken(), nueva, null, null)
                        .exito())
                .isTrue();

        assertThat(codigoDe(ingresar(superior.id(), nueva, null, null))).isEqualTo("AP-CU04-13");
        pasaElTiempo(superior.id());
        assertThat(ingresar(superior.id(), nueva, codigos.ultimo().codigo(), totp(superior.semilla()))
                        .sesionId())
                .isPresent();
    }

    @Test
    @DisplayName("la que nunca activo su autenticador lo activa al volver el correo, y eso tambien confirma su correo")
    void sinAutenticador() {
        UUID superior = operadorSinAutenticador(TelefonosDePrueba.unico());
        darRol(superior, "SUPER_ADMIN");

        var activada = activar(superior);

        assertThat(codigoDe(ingresar(superior, CLAVE, null, null))).isEqualTo("AP-CU04-13");
        pasaElTiempo(superior);
        assertThat(ingresar(superior, CLAVE, codigos.ultimo().codigo(), totp(activada.semilla()))
                        .sesionId())
                .isPresent();
    }

    private record Cuenta(UUID id, String semilla) {}

    /** Con clave y autenticador, y el correo que nadie confirmo. */
    private Cuenta cuentaVieja(String rol) {
        UUID usuario = operadorSinAutenticador(TelefonosDePrueba.unico());
        String semilla = activar(usuario).semilla();
        siembra.execute(
                "UPDATE identidad.usuario SET correo = ?, correo_verificado_en = NULL WHERE id = ?",
                "vieja-" + usuario + "@ejemplo.test",
                usuario);
        darRol(usuario, rol);
        pasaElTiempo(usuario);
        return new Cuenta(usuario, semilla);
    }

    private void darRol(UUID usuario, String rol) {
        fixtura.asignarRol(usuario, (UUID) siembra.fetchValue("SELECT id FROM identidad.rol WHERE codigo = ?", rol));
    }

    private void gmailSeCae() {
        codigos.fallar(new IllegalStateException("proveedor caido"));
    }

    private void gmailVuelve() {
        codigos.fallar(null);
    }

    private int sesiones(UUID usuario) {
        return contar("SELECT count(*) FROM identidad.sesion WHERE usuario_id = ?", usuario);
    }

    private EmisorDeInvitaciones emisorCaido() {
        return new EmisorDeInvitaciones(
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
                transaccion.getTransactionManager());
    }
}
