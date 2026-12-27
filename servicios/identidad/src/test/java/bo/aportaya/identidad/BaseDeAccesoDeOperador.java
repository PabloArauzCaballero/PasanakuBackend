package bo.aportaya.identidad;

import bo.aportaya.identidad.aplicacion.CU04Autenticar;
import bo.aportaya.identidad.aplicacion.CU195RegenerarRespaldos;
import bo.aportaya.identidad.aplicacion.CU197InvitacionDeOperador;
import bo.aportaya.identidad.aplicacion.EntradaAutenticacion;
import bo.aportaya.identidad.aplicacion.IntentosDeRotacionTotp;
import bo.aportaya.identidad.aplicacion.InvitacionesDeCuenta;
import bo.aportaya.identidad.aplicacion.RotarTotp;
import bo.aportaya.identidad.dominio.AlcanceDeCuenta;
import bo.aportaya.identidad.dominio.FactorPorCorreoDeOperador;
import bo.aportaya.identidad.dominio.PoliticaDeIntentos;
import bo.aportaya.identidad.dominio.ResultadoDeAutenticacion;
import bo.aportaya.identidad.infraestructura.AccesoRepositorio;
import bo.aportaya.identidad.infraestructura.CodigosDeDesafioEnBase;
import bo.aportaya.identidad.infraestructura.DesafioLocal;
import bo.aportaya.identidad.infraestructura.DesafioPorTipo;
import bo.aportaya.identidad.infraestructura.FactorTotpRepositorio;
import bo.aportaya.identidad.infraestructura.InvitacionesDeOperadorRepositorio;
import bo.aportaya.identidad.infraestructura.LlavesDeFactor;
import bo.aportaya.identidad.infraestructura.SecretoDeInvitacion;
import bo.aportaya.identidad.infraestructura.UsuarioRepositorio;
import bo.aportaya.identidad.infraestructura.VerificadorTotp;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.web.clientes.CodigoTotp;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;

/**
 * El acceso del operador de punta a punta (CU-194 a CU-197) contra PostgreSQL real y con el rol REAL del servicio:
 * todo acto pasa por {@link #comoServicio}. Solo el envio de correo es un doble. Datos sinteticos.
 */
abstract class BaseDeAccesoDeOperador extends BaseDeCuentaDeOperador {

    static final String CLAVE = "clave-larga-de-la-persona-1";

    /** DOBLE del correo del codigo de ingreso. */
    protected CorreoEnMemoria codigos;

    protected CU04Autenticar ingreso;
    protected DesafioPorTipo desafio;
    protected bo.aportaya.identidad.aplicacion.EnrolarTotp enrolar;
    protected RotarTotp rotar;
    protected CU195RegenerarRespaldos regenerar;
    protected CU197InvitacionDeOperador invitacion;

    @BeforeEach
    void armarAcceso() {
        Datos datos = new Datos(dsl);
        var gestor = transaccion.getTransactionManager();
        var factores = new FactorTotpRepositorio();
        var llaves = new LlavesDeFactor("1:" + LLAVE, "1");
        var verificador = new VerificadorTotp(datos, factores, llaves, Reloj.delSistema(), gestor);
        PoliticaDeSegundoFactor.sembrar(siembra);
        codigos = new CorreoEnMemoria();
        desafio = new DesafioPorTipo(
                new DesafioLocal(
                        codigos,
                        new CodigosDeDesafioEnBase(dsl, new SecretoDeInvitacion(PiezasDeOperador.PEPPER)),
                        cupo(),
                        Reloj.delSistema()),
                verificador);
        ingreso = new CU04Autenticar(
                datos,
                new UsuarioRepositorio(),
                new AccesoRepositorio(),
                hasheador,
                desafio,
                PiezasDeOperador.correos(),
                new Outbox("identidad"),
                Reloj.delSistema(),
                FactorPorCorreoDeOperador.APAGADO,
                PiezasDeOperador.acceso());
        var intentos = new IntentosDeRotacionTotp(
                datos,
                new AccesoRepositorio(),
                new UsuarioRepositorio(),
                verificador,
                Reloj.delSistema(),
                new Outbox("identidad"),
                gestor,
                5,
                Duration.ofMinutes(30));
        enrolar = new bo.aportaya.identidad.aplicacion.EnrolarTotp(
                datos,
                factores,
                llaves,
                verificador,
                new Outbox("identidad"),
                Reloj.delSistema(),
                PiezasDeOperador.respaldos());
        rotar = new RotarTotp(
                datos, factores, new AccesoRepositorio(), intentos, enrolar, Reloj.delSistema(), Duration.ofHours(24));
        regenerar = new CU195RegenerarRespaldos(
                datos,
                factores,
                intentos,
                PiezasDeOperador.respaldos(),
                PiezasDeOperador.bitacora(),
                Reloj.delSistema());
        invitacion = new CU197InvitacionDeOperador(
                datos, new InvitacionesDeOperadorRepositorio(), emisor, Reloj.delSistema());
    }

    protected <T> T comoServicio(Supplier<T> acto) {
        return transaccion.execute(estado -> {
            siembra.execute("SET LOCAL ROLE svc_identidad");
            return acto.get();
        });
    }

    /** Un operador con clave y sin autenticador: el que hoy no puede entrar. */
    protected UUID operadorSinAutenticador(String telefono) {
        UUID usuario = operadorConClaveInutilizable(telefono);
        siembra.execute(
                "UPDATE identidad.credencial_acceso SET hash_contrasena = ? WHERE usuario_id = ?",
                hasheador.hashear(CLAVE.toCharArray()),
                usuario);
        return usuario;
    }

    protected ResultadoDeAutenticacion ingresar(UUID usuario, String clave, String codigoCorreo, String factor) {
        var entrada = new EntradaAutenticacion(
                correoDe(usuario),
                clave.toCharArray(),
                "huella-" + usuario,
                "WEB",
                "127.0.0.1",
                "prueba",
                UUID.randomUUID().toString(),
                Optional.ofNullable(factor),
                false,
                Duration.ofMinutes(15),
                Optional.ofNullable(codigoCorreo));
        return comoServicio(() -> ingreso.ejecutar(entrada, new PoliticaDeIntentos(5, Duration.ofMinutes(30))));
    }

    protected static String codigoDe(ResultadoDeAutenticacion resultado) {
        return resultado.codigo().map(c -> c.valor()).orElse("SIN RECHAZO");
    }

    /** El operador nuevo recorre CU-194 entero. Devuelve lo que ve en pantalla: su semilla y sus codigos. */
    protected Activado activar(UUID usuario) {
        ingresar(usuario, CLAVE, null, null);
        String permiso = ingresar(usuario, CLAVE, codigos.ultimo().codigo(), null)
                .enrolamiento()
                .orElseThrow()
                .token();
        var inicio = comoServicio(() -> invitaciones.iniciarFactor(permiso, origen()));
        var hecho = completarComoServicio(permiso, null, inicio.factorId(), totp(inicio.semillaBase32()));
        return new Activado(inicio.semillaBase32(), hecho.codigosDeRespaldo());
    }

    protected record Activado(String semilla, java.util.List<String> respaldos) {}

    protected InvitacionesDeCuenta.Resultado completarComoServicio(
            String token, String claveNueva, UUID factorId, String codigo) {
        return comoServicio(() -> invitaciones.completar(
                new InvitacionesDeCuenta.Entrada(token, claveNueva, null, factorId, codigo), origen()));
    }

    protected static String totp(String semilla) {
        return CodigoTotp.de(semilla, Instant.now());
    }

    /** Olvida el ultimo paso aceptado: las pruebas usan dos codigos seguidos sin esperar treinta segundos. */
    protected void pasaElTiempo(UUID usuario) {
        siembra.execute(
                "UPDATE identidad.factor_mfa SET ultimo_uso_en = now() - interval '5 minutes' WHERE usuario_id = ? AND tipo = 'TOTP'",
                usuario);
    }

    protected static String rechazoDe(Runnable acto) {
        try {
            acto.run();
            return "SIN RECHAZO";
        } catch (ErrorDeNegocio rechazo) {
            return rechazo.codigo().valor();
        }
    }

    protected int contar(String sql, Object... valores) {
        return ((Number) siembra.fetchValue(sql, valores)).intValue();
    }

    protected int avisosDe(UUID usuario, String accion) {
        return contar(
                """
                SELECT count(*) FROM identidad.evento_dominio
                WHERE agregado_id = ? AND tipo = 'identidad.aviso_de_acceso_solicitado' AND payload->>'accion' = ?
                """,
                usuario,
                accion);
    }

    protected void emitirComoServicio(UUID operador, AlcanceDeCuenta alcance) {
        comoServicio(() -> new Datos(dsl)
                .conContexto(
                        comoOperador(UUID.randomUUID()),
                        d -> emisor.emitirYEnviar(
                                d,
                                operador,
                                alcance,
                                bo.aportaya.identidad.aplicacion.BitacoraDeCuenta.Accion.INVITACION_EMITIDA,
                                new bo.aportaya.identidad.aplicacion.BitacoraDeCuenta.Actor(
                                        UUID.randomUUID(), "BACKOFFICE", "PANEL_ADMIN"),
                                "prueba",
                                UUID.randomUUID(),
                                "127.0.0.1",
                                "prueba")));
    }
}
