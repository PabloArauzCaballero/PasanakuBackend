package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.identidad.aplicacion.ConfirmarMiCorreo;
import bo.aportaya.identidad.aplicacion.ConsumoDelCodigoDeCorreo;
import bo.aportaya.identidad.aplicacion.CorreoDeContacto;
import bo.aportaya.identidad.infraestructura.BorradorOnboardingRepositorio;
import bo.aportaya.identidad.infraestructura.GeneradorDeCodigoDeCorreo;
import bo.aportaya.identidad.infraestructura.IndicadoresDeIdentidadRepositorio;
import bo.aportaya.identidad.infraestructura.LimitesDelCodigoDeAlta;
import bo.aportaya.identidad.infraestructura.ProteccionDeVerificacionCorreo;
import bo.aportaya.identidad.infraestructura.RegistroRepositorio;
import bo.aportaya.identidad.infraestructura.VerificacionCorreoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Ids;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

/** CU-194 · El operador que ya entro confirma el correo de su cuenta. PostgreSQL real, rol real; solo el envio es un doble. */
class CU194ConfirmarMiCorreoTest extends BaseDeAccesoDeOperador {

    private static final String AGENTE = "prueba";

    /** El tope de las altas; la prueba de los cupos lo llena. */
    private static final int UNA_ALTA = 1;

    private final CorreoEnMemoria casilla = new CorreoEnMemoria();
    private ConfirmarMiCorreo miCorreo;
    private VerificacionCorreoRepositorio verificaciones;

    @BeforeEach
    void armarConfirmacion() {
        PiezasDeOperador.politicaDelCodigoDeCorreo(dsl);
        Datos datos = new Datos(dsl);
        var azar = new java.security.SecureRandom();
        GeneradorDeCodigoDeCorreo codigos = () -> "%06d".formatted(azar.nextInt(1_000_000));
        var cupo = PiezasDeOperador.cupo(
                datos,
                transaccion.getTransactionManager(),
                Reloj.delSistema(),
                PiezasDeOperador.reparto(UNA_ALTA, 9, 9, 9, 100_000, 1_000, 9));
        verificaciones = new VerificacionCorreoRepositorio(
                datos,
                Ids.seguros(),
                new ProteccionDeVerificacionCorreo("pimienta-de-prueba"),
                new RegistroRepositorio(),
                new BorradorOnboardingRepositorio(),
                codigos,
                new LimitesDelCodigoDeAlta(cupo, codigos));
        miCorreo = new ConfirmarMiCorreo(
                datos,
                PiezasDeOperador.correos(),
                verificaciones,
                new ConsumoConRolReal(verificaciones),
                casilla,
                codigos,
                cupo,
                new ConRolReal(),
                Reloj.delSistema());
    }

    @Test
    @DisplayName(
            "Dado un operador con una cuenta vieja que nunca confirmó su correo · Cuando entra, pide el código y lo escribe · Entonces su correo queda confirmado y registrado para los avisos")
    void confirma() {
        UUID operador = operadorSinAutenticador(TelefonosDePrueba.unico());
        assertThat(miCorreo.estado(comoOperador(operador)).confirmado()).isFalse();
        assertThat(miCorreo.estado(comoOperador(operador)).destinoEnmascarado().orElseThrow())
                .contains("*")
                .isNotEqualTo(correoDe(operador));

        UUID pedido = pedir(operador);
        assertThat(casilla.ultimo().destino()).isEqualToIgnoringCase(correoDe(operador));
        var despues = confirmar(operador, pedido, casilla.ultimo().codigo());
        // Tocar dos veces el boton no cambia nada.
        confirmar(operador, pedido, casilla.ultimo().codigo());

        assertThat(despues.confirmado()).isTrue();
        // El indicador baja solo por el camino real: confirmar y que el trabajo lo registre.
        UUID rol = (UUID) siembra.fetchValue("SELECT id FROM identidad.rol WHERE codigo = 'ADMIN_PLATAFORMA'");
        fixtura.asignarRol(operador, rol != null ? rol : fixtura.rolGlobal("ADMIN_PLATAFORMA"));
        long faltaban = administradoresSinCorreo();
        publicarLosConfirmados();
        assertThat(administradoresSinCorreo()).isLessThan(faltaban);
        assertThat(contar(
                        "SELECT count(*) FROM identidad.evento_dominio WHERE agregado_id = ? AND tipo = ?",
                        operador,
                        CorreoDeContacto.EVENTO))
                .isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*) FROM identidad.usuario WHERE id = ? AND correo_verificado_en IS NOT NULL",
                        operador))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un operador que confirma su correo · Cuando escribe un código incorrecto varias veces · Entonces cada uno cuenta y el código se bloquea, sin confirmar nada")
    void codigoIncorrecto() {
        UUID operador = operadorSinAutenticador(TelefonosDePrueba.unico());
        UUID pedido = pedir(operador);
        String bueno = casilla.ultimo().codigo();
        String malo = bueno.equals("000000") ? "000001" : "000000";

        for (int i = 1; i <= 5; i++) {
            assertThat(rechazoDe(() -> confirmar(operador, pedido, malo))).isEqualTo("AP-CU01-09");
            assertThat(contar("SELECT intentos_fallidos FROM identidad.token_verificacion WHERE id = ?", pedido))
                    .isEqualTo(i);
        }

        assertThat(rechazoDe(() -> confirmar(operador, pedido, bueno))).isEqualTo("AP-CU01-09");
        assertThat(miCorreo.estado(comoOperador(operador)).confirmado()).isFalse();
    }

    @Test
    @DisplayName(
            "Dado un operador que pide el código de su correo · Cuando el correo no sale o la cuenta no tiene correo · Entonces se lo dice y puede volver a pedirlo")
    void correoCaido() {
        UUID operador = operadorSinAutenticador(TelefonosDePrueba.unico());
        casilla.fallar(new IllegalStateException("proveedor caido"));
        assertThat(rechazoDe(() -> pedir(operador))).isEqualTo("AP-CU01-07");
        assertThat(contar(
                        "SELECT count(*) FROM identidad.token_verificacion WHERE estado IN ('EMITIDO','ENVIADO') AND firma_hmac = ?",
                        new ProteccionDeVerificacionCorreo("pimienta-de-prueba").huellaDestino(correoDe(operador))))
                .isZero();

        casilla.fallar(null);
        pasaUnMinuto(operador);
        UUID pedido = pedir(operador);
        assertThat(confirmar(operador, pedido, casilla.ultimo().codigo()).confirmado())
                .isTrue();

        UUID sinCorreo = operadorSinAutenticador(TelefonosDePrueba.unico());
        siembra.execute("UPDATE identidad.usuario SET correo = NULL WHERE id = ?", sinCorreo);
        assertThat(miCorreo.estado(comoOperador(sinCorreo)).destinoEnmascarado())
                .isEmpty();
        assertThat(rechazoDe(() -> pedir(sinCorreo))).isEqualTo("AP-CU194-01");
    }

    @Test
    @DisplayName(
            "Dado dos operadores · Cuando uno presenta el código que le llegó al otro · Entonces se rechaza y ninguno queda confirmado")
    void codigoAjeno() {
        UUID una = operadorSinAutenticador(TelefonosDePrueba.unico());
        UUID otro = operadorSinAutenticador(TelefonosDePrueba.unico());
        UUID pedido = pedir(una);
        String codigo = casilla.ultimo().codigo();

        assertThat(rechazoDe(() -> confirmar(otro, pedido, codigo))).isEqualTo("AP-CU01-09");

        assertThat(miCorreo.estado(comoOperador(una)).confirmado()).isFalse();
        assertThat(miCorreo.estado(comoOperador(otro)).confirmado()).isFalse();
    }

    @Test
    @DisplayName(
            "Dado un operador que ya pidió el código de su correo · Cuando repite el mismo pedido o pide otro enseguida · Entonces no sale un segundo correo")
    void limites() {
        UUID operador = operadorSinAutenticador(TelefonosDePrueba.unico());
        UUID clave = UUID.randomUUID();
        var primero = miCorreo.enviarCodigo(clave, "127.0.0.1", AGENTE, comoOperador(operador));
        var repetido = miCorreo.enviarCodigo(clave, "127.0.0.1", AGENTE, comoOperador(operador));

        assertThat(repetido.verificacionId()).isEqualTo(primero.verificacionId());
        assertThat(casilla.enviados).hasSize(1);
        assertThat(rechazoDe(() -> pedir(operador))).isEqualTo("AP-CU01-08");
    }

    @Test
    @DisplayName(
            "rechaza que las altas al tope dejen a un operador sin su código: sale de la parte del personal, y si el envío falla el lugar vuelve")
    void saleDeLaParteDelPersonal() {
        UUID operador = operadorSinAutenticador(TelefonosDePrueba.unico());
        rechazoDe(this::pedirAlta); // Si ya no habia lugar, tampoco lo hay ahora.
        assertThat(rechazoDe(this::pedirAlta)).as("las altas, al tope").isEqualTo("AP-CU01-16");

        casilla.fallar(new IllegalStateException("proveedor caido"));
        assertThat(rechazoDe(() -> pedir(operador))).isEqualTo("AP-CU01-07");
        assertThat(lugares(operador, true)).isEqualTo(1);

        casilla.fallar(null);
        pasaUnMinuto(operador);
        pedir(operador);
        assertThat(lugares(operador, false)).isEqualTo(1);
    }

    private void pedirAlta() {
        transaccion.executeWithoutResult(t -> verificaciones.preparar(
                "alta-" + UUID.randomUUID() + "@example.com",
                UUID.randomUUID(),
                "203.0.113.9",
                AGENTE,
                java.time.OffsetDateTime.now(),
                comoOperador(UUID.randomUUID())));
    }

    private int lugares(UUID operador, boolean devueltos) {
        return contar(
                """
                SELECT count(*) FROM identidad.envio_de_correo
                 WHERE usuario_id = ? AND parte = 'INTERNO' AND (devuelto_en IS NOT NULL) = ?
                """,
                operador,
                devueltos);
    }

    private long administradoresSinCorreo() {
        return transaccion.<Long>execute(e -> TransaccionesDePrueba.comoOperador(
                dsl, UUID.randomUUID(), new IndicadoresDeIdentidadRepositorio()::administradoresSinCorreo));
    }

    private UUID pedir(UUID operador) {
        return miCorreo.enviarCodigo(UUID.randomUUID(), "127.0.0.1", AGENTE, comoOperador(operador))
                .verificacionId();
    }

    private ConfirmarMiCorreo.Estado confirmar(UUID operador, UUID pedido, String codigo) {
        return miCorreo.confirmar(pedido, codigo, "127.0.0.1", AGENTE, comoOperador(operador));
    }

    private void pasaUnMinuto(UUID operador) {
        siembra.execute(
                "UPDATE identidad.token_verificacion SET emitido_en = emitido_en - interval '2 minutes' WHERE firma_hmac = ?",
                new ProteccionDeVerificacionCorreo("pimienta-de-prueba").huellaDestino(correoDe(operador)));
    }

    /** El trabajo periodico que ya registra a quien confirmo su correo. */
    private void publicarLosConfirmados() {
        var contacto = new CorreoDeContacto(
                new Datos(dsl),
                PiezasDeOperador.correos(),
                new Outbox("identidad"),
                Reloj.delSistema(),
                "1:llave-de-contacto-solo-para-pruebas-01",
                "1");
        Optional<UUID> hasta = Optional.of(new UUID(0, 0));
        while (hasta.isPresent()) {
            UUID desde = hasta.get();
            hasta = comoServicio(() -> contacto.publicarTanda(
                    desde,
                    50,
                    ContextoSesion.deSistema(
                            UUID.randomUUID(), new Traza(UUID.randomUUID().toString()))));
        }
    }

    /** Cada transaccion corre como svc_identidad: un permiso que falte se ve aca y no en TEST. */
    private final class ConRolReal extends TransactionTemplate {
        ConRolReal() {
            super(transaccion.getTransactionManager());
        }

        @Override
        public <T> T execute(TransactionCallback<T> acto) {
            return super.execute(estado -> {
                siembra.execute("SET LOCAL ROLE svc_identidad");
                return acto.doInTransaction(estado);
            });
        }
    }

    /** Lo que Spring hace con {@code noRollbackFor}: el rechazo sale DESPUES de guardar el intento. */
    private final class ConsumoConRolReal extends ConsumoDelCodigoDeCorreo {
        ConsumoConRolReal(VerificacionCorreoRepositorio verificaciones) {
            super(verificaciones, Reloj.delSistema());
        }

        @Override
        public VerificacionCorreoRepositorio.Confirmacion ejecutar(
                UUID id, String correo, String codigo, String ip, String agente, ContextoSesion ctx) {
            var rechazo = new AtomicReference<ErrorDeNegocio>();
            var hecho = new ConRolReal().execute(estado -> {
                try {
                    return super.ejecutar(id, correo, codigo, ip, agente, ctx);
                } catch (ErrorDeNegocio falla) {
                    rechazo.set(falla);
                    return null;
                }
            });
            if (rechazo.get() != null) {
                throw rechazo.get();
            }
            return hecho;
        }
    }
}
