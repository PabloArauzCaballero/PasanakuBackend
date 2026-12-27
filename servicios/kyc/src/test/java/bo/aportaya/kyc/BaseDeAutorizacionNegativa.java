package bo.aportaya.kyc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import bo.aportaya.kyc.dominio.DocumentoDeIdentidad;
import bo.aportaya.kyc.web.TokenDeAltaFirmado;
import bo.aportaya.plataforma.archivos.AlmacenDeArchivos;
import bo.aportaya.plataforma.archivos.ContenidoAlmacenado;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.io.ByteArrayInputStream;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * H4.S3.M5 · el arnes de la matriz de autorizacion NEGATIVA de kyc y del rastro de lectura (regla 90.2.7): el contexto
 * de Spring ENTERO (guardia, controladores, casos de uso, repositorios) contra PostgreSQL real (Testcontainers), con el
 * proceso conectado como {@code svc_kyc}, el rol con el que corre en produccion. Asi la politica de fila (FORCE RLS)
 * aplica de verdad: conectado como dueño de la base, cualquier escritura pasaba y la prueba no veia lo que veria
 * produccion (se descubrio asi: la bitacora de lectura rechaza el rastro de quien no tiene el rol que la politica pide).
 *
 * <p><b>Dobles declarados (regla 65).</b> {@link TitularesEnMemoria} cumple el contrato de identidad
 * ({@code /usuarios/titulares/consulta} y la comprobacion del correo) en sus tres niveles; el almacen de archivos es un
 * mock (la foto no se lee del MinIO real); el validador del token de alta es un mock que acepta SOLO el par (token,
 * persona) que la prueba declara, como {@code ConDoblesDeUsuariosApi} (la criptografia la prueba
 * {@code TokenDeAltaFirmadoTest}). La sesion es el JWT de {@link Sesiones}, con el reclamo {@code rol} que identidad
 * emite de verdad ({@code BACKOFFICE} para un operador o una cuenta de servicio, {@code PARTICIPANTE} para una
 * persona), sin firma: la firma contra el JWKS la prueba {@code ArranqueTest}. Lo que queda contra el servicio real es
 * H4.S3.M6. Datos sinteticos; el fixture escribe con el rol dueño, la aplicacion nunca.
 *
 * <p><b>Codigos.</b> Sin token, una ruta con {@code @Permiso} responde {@code 401} (el cliente tiene que saber que le
 * falta la sesion, {@code GuardiaDePermiso}); una ruta publica del expediente responde {@code 403} sin decir si la
 * persona existe. Autenticado sin el permiso, u otra persona, {@code 403}.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(BaseDeAutorizacionNegativa.DobleDeIdentidad.class)
abstract class BaseDeAutorizacionNegativa {

    static final String IP = "127.0.0.1";
    static final String PIMIENTA = "pimienta-de-prueba";
    static final TitularesEnMemoria IDENTIDAD = new TitularesEnMemoria();
    static DSLContext dsl;

    @DynamicPropertySource
    static void configuracion(DynamicPropertyRegistry registro) {
        var contenedor = BaseDePrueba.contenedor();
        registro.add("spring.datasource.url", contenedor::getJdbcUrl);
        registro.add("spring.datasource.username", contenedor::getUsername);
        registro.add("spring.datasource.password", contenedor::getPassword);
        // El rol REAL del servicio en cada conexion del proceso: sin esto la aplicacion corre como dueña y la politica
        // de fila no aplica (el dueño la omite, FORCE o no).
        registro.add("spring.datasource.hikari.connection-init-sql", () -> "SET ROLE svc_kyc");
        registro.add("spring.kafka.bootstrap-servers", () -> "localhost:9092");
        registro.add("aportaya.jwt.jwks-uri", () -> "http://identidad:8080/.well-known/jwks.json");
        registro.add("SEGURIDAD_PIMIENTA", () -> PIMIENTA);
        registro.add("DOCUMENTO_HUELLA_CLAVE", () -> "");
        registro.add("aportaya.seguridad.pimienta", () -> PIMIENTA);
        registro.add("ARCHIVOS_URL", () -> "http://archivos-de-prueba:9000");
        registro.add("ARCHIVOS_USUARIO", () -> "prueba");
        registro.add("ARCHIVOS_CLAVE", () -> "prueba");
    }

    /** El doble de identidad reemplaza al cliente HTTP en las dos interfaces que este implementa. */
    @TestConfiguration
    static class DobleDeIdentidad {
        @Bean
        @Primary
        TitularesEnMemoria identidadEnMemoria() {
            return IDENTIDAD;
        }
    }

    @Autowired
    MockMvc mvc;

    @MockitoBean
    AlmacenDeArchivos almacen;

    @MockitoBean
    TokenDeAltaFirmado tokenDeAlta;

    /** La persona del expediente, otra persona, el operador del portal de riesgo y la cuenta de servicio de entregas. */
    UUID titular;

    UUID otro;
    UUID operador;
    UUID servicioEntregas;
    UUID verificacion;
    String documento;

    @BeforeAll
    static void armar() {
        var contenedor = BaseDePrueba.contenedor();
        dsl = DSL.using(
                new DriverManagerDataSource(
                        contenedor.getJdbcUrl(), contenedor.getUsername(), contenedor.getPassword()),
                SQLDialect.POSTGRES);
        ExpedientesDePrueba.usar(dsl);
    }

    @BeforeEach
    void escenario() {
        titular = IDENTIDAD.conocido(ExpedientesDePrueba.persona(), "Ana", "Quispe", "ana@example.test");
        otro = IDENTIDAD.conocido(ExpedientesDePrueba.persona(), "Luis", "Mamani");
        operador = ExpedientesDePrueba.persona();
        servicioEntregas = ExpedientesDePrueba.persona();
        verificacion = ExpedientesDePrueba.expedienteCompleto(titular, "2031-01-15");
        // Un numero sintetico por escenario: el hash es UNICO por lugar de expedicion en la base real, que no se vacia.
        documento = String.valueOf(100_000_000 + ThreadLocalRandom.current().nextInt(800_000_000));
        dsl.execute(
                "UPDATE kyc.documento_identidad SET hash_numero = ? WHERE usuario_id = ?",
                DocumentoDeIdentidad.hashDeNumero(documento, PIMIENTA),
                titular);
        when(tokenDeAlta.valido(tokenDe(titular), titular)).thenReturn(true);
        when(tokenDeAlta.valido(tokenDe(otro), otro)).thenReturn(true);
        when(almacen.urlTemporal(any(), any())).thenReturn("https://almacen.interno/objeto?firma=sintetica");
        when(almacen.leer(any()))
                .thenAnswer(i -> new ContenidoAlmacenado(new ByteArrayInputStream(new byte[] {1, 2}), 2, "image/jpeg"));
    }

    static String tokenDe(UUID persona) {
        return "token-de-alta-sintetico-de-" + persona;
    }

    /** Un operador del portal de riesgo: identidad le emite {@code rol=BACKOFFICE} y el permiso en la lista. */
    static RequestPostProcessor operadorDe(UUID persona) {
        return Sesiones.de(persona, "BACKOFFICE", "VERIFICACION_RESOLVER", "DOCUMENTO_IDENTIDAD_VER");
    }

    /** La cuenta de servicio de entregas: su rol de ambito GLOBAL la hace operador, el permiso viaja en la lista. */
    static RequestPostProcessor servicioDeEntregas(UUID cuenta) {
        return Sesiones.de(cuenta, "BACKOFFICE", "SERVICIO_ENTREGAS");
    }

    static RequestPostProcessor participante(UUID persona) {
        return Sesiones.de(persona, "PARTICIPANTE", "PARTICIPANTE", "BILLETERA_VER");
    }

    /** Las filas de la bitacora de lectura sobre esa persona: quien leyo, que dato, que operacion y desde donde. */
    List<String> lecturasDe(UUID afectado) {
        return dsl.fetch(
                        """
                        SELECT usuario_consultor_id::text || '|' || tipo_dato || '|' || operacion || '|' || host(ip_origen)
                          FROM comun.registro_acceso_datos
                         WHERE usuario_afectado_id = ?
                         ORDER BY fecha_hora, id
                        """,
                        afectado)
                .getValues(0, String.class);
    }

    int lecturasHechasPor(UUID consultor) {
        return dsl.fetchCount(
                DSL.table(DSL.name("comun", "registro_acceso_datos")),
                DSL.field("usuario_consultor_id").eq(consultor));
    }
}
