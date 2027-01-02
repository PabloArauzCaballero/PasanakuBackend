package bo.aportaya.identidad;

import bo.aportaya.identidad.aplicacion.CU01RegistrarUsuario;
import bo.aportaya.identidad.aplicacion.ConfirmarVerificacionCelular;
import bo.aportaya.identidad.aplicacion.SolicitarVerificacionCelular;
import bo.aportaya.identidad.dominio.CanalDeVerificacion;
import bo.aportaya.identidad.dominio.puertos.CodigoPorWhatsApp;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.convention.TestBean;

/**
 * El armado del codigo del celular: el mismo contexto real que el del correo, con la pasarela doblada. Es un contexto
 * aparte: pool chico y se cierra al terminar, para no agotar las conexiones del Postgres de las demas pruebas.
 */
@TestPropertySource(
        properties = {
            "spring.datasource.hikari.maximum-pool-size=5",
            "spring.datasource.hikari.minimum-idle=0",
            // El cupo del piloto (AP-CU01-14) es de toda la corrida y no es lo que se prueba aca.
            "aportaya.piloto.max-personas=1000000"
        })
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
abstract class BaseDeCelular extends BaseDeCorreoDelAlta {

    @TestBean
    protected CodigoPorWhatsApp pasarela;

    static CodigoPorWhatsApp pasarela() {
        return new PasarelaEnMemoria();
    }

    @Autowired
    protected SolicitarVerificacionCelular pedir;

    @Autowired
    protected ConfirmarVerificacionCelular confirmarCelular;

    private List<UUID> anteriores;

    @BeforeEach
    void anotarLasCuentas() {
        anteriores = dsl.fetch("SELECT id FROM identidad.usuario").getValues(0, UUID.class);
    }

    /** Lo que se crea aca se da de baja al terminar: no le quita plaza del piloto a las demas clases. */
    @AfterEach
    void liberarElPiloto() {
        dsl.execute(
                "UPDATE identidad.usuario SET estado = 'ELIMINADO' WHERE NOT (id = ANY(?::uuid[]))",
                (Object) anteriores.toArray(UUID[]::new));
    }

    @BeforeEach
    void politicaYPasarelaLimpia() {
        dsl.execute(
                """
                INSERT INTO identidad.politica_token
                    (proposito, ttl_segundos, longitud_codigo, max_intentos_validacion,
                     max_reenvios_por_hora, cooldown_reenvio_segundos, max_emisiones_por_dia,
                     canales_permitidos, exige_dispositivo_conocido, invalida_anteriores, vigente_desde)
                VALUES ('VERIFICACION_TELEFONO', 600, 6, 5, 3, 60, 8, 'SMS,WHATSAPP,LLAMADA_VOZ', false, true,
                        '2026-10-07T00:00:00-04:00'::timestamptz)
                ON CONFLICT (proposito, vigente_desde) DO NOTHING
                """);
        // Cada prueba empieza sin emisiones: los topes por red y total se cuentan sobre la tabla.
        dsl.execute(
                """
                        UPDATE identidad.token_verificacion SET emitido_en = emitido_en - interval '2 days',\
                         expira_en = expira_en - interval '2 days' WHERE canal_entrega = 'WHATSAPP'""");
        doble().limpiar();
    }

    protected PasarelaEnMemoria doble() {
        return (PasarelaEnMemoria) pasarela;
    }

    protected static ContextoSesion delAlta() {
        return ContextoSesion.deSistema(PROCESO, new Traza(UUID.randomUUID().toString()));
    }

    protected UUID pedirPara(String telefono) {
        return pedirDesde(telefono, "10.0.0.1", UUID.randomUUID()).verificacionId();
    }

    protected SolicitarVerificacionCelular.Resultado pedirDesde(String telefono, String ip, UUID clave) {
        return pedir.ejecutar(telefono, clave, ip, "prueba", delAlta());
    }

    protected void confirmarCon(UUID id, String telefono, String codigo) {
        confirmarCelular.ejecutar(id, telefono, codigo, "10.0.0.1", "prueba", delAlta());
    }

    protected void envejecer(UUID id) {
        dsl.execute(
                "UPDATE identidad.token_verificacion SET emitido_en = emitido_en - interval '2 minutes' WHERE id = ?",
                id);
    }

    protected String columna(UUID id, String nombre) {
        return String.valueOf(dsl.fetchValue(
                "SELECT to_jsonb(t) ->> ? FROM identidad.token_verificacion t WHERE t.id = ?", nombre, id));
    }

    protected CU01RegistrarUsuario.EntradaRegistro porWhatsApp(
            String telefono, UUID verificacion, String correo, String documento) {
        var base = entrada(null, null, documento);
        return new CU01RegistrarUsuario.EntradaRegistro(
                telefono,
                base.nombres(),
                base.apellidos(),
                base.fechaNacimiento(),
                correo,
                CanalDeVerificacion.WHATSAPP,
                null,
                base.documento(),
                base.numeroCifrado(),
                base.contrasena(),
                base.aceptaContratos(),
                true,
                base.ip(),
                base.agente(),
                verificacion);
    }

    protected static String codigoDe(Runnable accion) {
        try {
            accion.run();
            return "sin error";
        } catch (ErrorDeNegocio rechazo) {
            return rechazo.codigo().valor();
        }
    }
}
