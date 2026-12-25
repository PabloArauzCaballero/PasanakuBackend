package bo.aportaya.transparencia;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import bo.aportaya.transparencia.aplicacion.CU72SellarAlRecaudarseElPeriodo;
import bo.aportaya.transparencia.aplicacion.CU72SellarAlRecaudarseElPeriodo.PeriodoRecaudado;
import bo.aportaya.transparencia.aplicacion.CU72SellarBloque;
import bo.aportaya.transparencia.aplicacion.CU72SellarDesdeElMayor;
import bo.aportaya.transparencia.aplicacion.CU73VerificarCadena;
import bo.aportaya.transparencia.dominio.puertos.HechosDelMayor;
import bo.aportaya.transparencia.infraestructura.CadenaRepositorio;
import bo.aportaya.transparencia.infraestructura.clientes.HechosDelMayorPorHttp;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClient;

/**
 * CU-72 con los DUENOS REALES de los hechos: {@code nucleo-financiero} y {@code aportes} corren como procesos
 * ({@link ServicioReal}), transparencia les pregunta por HTTP con un token firmado y toda su base va como
 * {@code svc_transparencia}. Lo unico doblado es la emision del token (identidad). Datos sinteticos.
 */
abstract class BaseDeSelloContraServiciosReales extends BaseDeTransparencia {

    private static final AtomicLong NUMERO = new AtomicLong(System.nanoTime() % 1_000_000_000L);

    private static HttpServer identidad;
    private static ServicioReal nucleo;
    private static ServicioReal aportes;
    protected static TransactionTemplate comoServicio;
    protected static CU72SellarAlRecaudarseElPeriodo sellar;
    protected static CU73VerificarCadena verificar;
    protected static HechosDelMayorPorHttp duenos;
    private static UUID caja;
    private static UUID pasivo;

    @BeforeAll
    static void levantar() throws Exception {
        RSAKey clave = new RSAKeyGenerator(2048).keyID("prueba").generate();
        byte[] jwks = new JWKSet(clave.toPublicJWK()).toString().getBytes(StandardCharsets.UTF_8);
        identidad = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        identidad.createContext("/jwks", x -> {
            x.getResponseHeaders().add("Content-Type", "application/json");
            x.sendResponseHeaders(200, jwks.length);
            x.getResponseBody().write(jwks);
            x.close();
        });
        identidad.start();
        String uri = "http://127.0.0.1:" + identidad.getAddress().getPort() + "/jwks";
        nucleo = ServicioReal.arrancar(
                "nucleo-financiero",
                uri,
                Map.of(
                        "CUENTA_PUENTE_CUSTODIA", "",
                        "QR_INTERNO_CLAVE", "clave-de-prueba-de-treinta-y-dos-bytes!!",
                        "SALDO_MAXIMO_BILLETERA_BOB", "100000",
                        "SALDO_MAXIMO_BILLETERA_USD", "10000"));
        aportes = ServicioReal.arrancar(
                "aportes",
                uri,
                Map.of("APORTES_WEBHOOK_SECRETO", "secreto-de-prueba-".repeat(3), "DINERO_REAL_HABILITADO", "false"));
        nucleo.listo();
        aportes.listo();

        var fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(2_000);
        fabrica.setReadTimeout(20_000);
        duenos = new HechosDelMayorPorHttp(
                RestClient.builder().requestFactory(fabrica),
                nucleo.url(),
                aportes.url(),
                ConfiguracionDeCircuito.porOmision(),
                CredencialDeServicio.fija(token(clave)));

        var c = BaseDePrueba.contenedor();
        String url =
                c.getJdbcUrl() + (c.getJdbcUrl().contains("?") ? "&" : "?") + "options=-c%20role=svc_transparencia";
        var fuente = new DriverManagerDataSource(url, c.getUsername(), c.getPassword());
        DSLContext base = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        assertThat(base.fetchOne("select current_user::text").get(0)).isEqualTo("svc_transparencia");
        comoServicio = new TransactionTemplate(new DataSourceTransactionManager(fuente));
        var datos = new Datos(base);
        var cadenas = new CadenaRepositorio();
        var outbox = new Outbox("transparencia");
        var bloque = new CU72SellarBloque(datos, cadenas, outbox, Reloj.delSistema());
        var beans = new StaticListableBeanFactory();
        beans.addBean("mayor", duenos);
        sellar = new CU72SellarAlRecaudarseElPeriodo(
                datos, cadenas, new CU72SellarDesdeElMayor(bloque, beans.getBeanProvider(HechosDelMayor.class)));
        verificar = new CU73VerificarCadena(datos, cadenas, outbox, Reloj.delSistema());
        caja = cuenta("ACTIVO", "DEUDORA");
        pasivo = cuenta("PASIVO", "ACREEDORA");
    }

    @AfterAll
    static void bajar() {
        for (var s : new ServicioReal[] {nucleo, aportes}) {
            if (s != null) {
                s.close();
            }
        }
        if (identidad != null) {
            identidad.stop(0);
        }
    }

    private static String token(RSAKey clave) throws Exception {
        var ahora = Instant.now();
        var t = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.RS256)
                        .keyID(clave.getKeyID())
                        .build(),
                new JWTClaimsSet.Builder()
                        .subject(UUID.randomUUID().toString())
                        .issuer("aportaya-identidad")
                        .audience(List.of("aportaya-nucleo-financiero", "aportaya-aportes"))
                        .jwtID(UUID.randomUUID().toString())
                        .issueTime(Date.from(ahora))
                        .expirationTime(Date.from(ahora.plusSeconds(3600)))
                        .claim("rol", "BACKOFFICE")
                        .claim("permisos", List.of("SERVICIO_TRANSPARENCIA"))
                        .build());
        t.sign(new RSASSASigner(clave));
        return t.serialize();
    }

    private static UUID cuenta(String tipo, String naturaleza) {
        UUID id = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO nucleo_financiero.cuenta_contable
                    (id, codigo, nombre, tipo, naturaleza, moneda, nivel, es_cuenta_de_movimiento, saldo)
                VALUES (?, ?, 'Cuenta de prueba', ?, ?, 'BOB', 1, true, 0.00)
                """,
                id,
                "T" + (NUMERO.incrementAndGet() % 10_000_000),
                tipo,
                naturaleza);
        return id;
    }

    /** Un asiento del grupo como los que escribe el libro: confirmado y con sus dos patas. Devuelve su origen. */
    protected static UUID asiento(UUID grupo, OffsetDateTime fecha, String origen, String monto) {
        UUID id = UUID.randomUUID();
        UUID origenId = UUID.randomUUID();
        dslFixtura.transaction(config -> {
            var t = DSL.using(config);
            t.execute(
                    """
                    INSERT INTO nucleo_financiero.asiento_contable
                        (id, numero, fecha, glosa, origen_tipo, origen_id, grupo_id, estado)
                    VALUES (?, ?, ?::timestamptz, 'Asiento de prueba', ?, ?, ?, 'CONFIRMADO')
                    """,
                    id,
                    NUMERO.incrementAndGet(),
                    fecha.toString(),
                    origen,
                    origenId,
                    grupo);
            for (var pata : List.of(new Object[] {caja, monto, "0"}, new Object[] {pasivo, "0", monto})) {
                t.execute(
                        """
                        INSERT INTO nucleo_financiero.movimiento_contable
                            (id, asiento_id, cuenta_id, debe, haber, moneda, descripcion)
                        VALUES (gen_random_uuid(), ?, ?, ?::numeric, ?::numeric, 'BOB', 'Pata de prueba')
                        """,
                        id,
                        pata[0],
                        pata[1],
                        pata[2]);
            }
        });
        return origenId;
    }

    protected static PeriodoRecaudado aviso(UUID grupo, UUID periodo, OffsetDateTime ocurridoEn) {
        return new PeriodoRecaudado(UUID.randomUUID(), UUID.randomUUID(), periodo, grupo, "COMPLETO", ocurridoEn);
    }

    /** Lo sellado del grupo, bloque por bloque: «numero:origen», en el orden de la cadena. */
    protected static List<String> sellado(UUID grupo) {
        return dslFixtura
                .fetch(
                        """
                        select b.numero_bloque || ':' || r.entidad_id as x
                          from transparencia.bloque_transparencia b
                          join transparencia.registro_sellado r on r.bloque_id = b.id
                         where b.grupo_id = ? order by b.numero_bloque, r.ocurrido_en
                        """,
                        grupo)
                .map(r -> r.get("x", String.class));
    }
}
