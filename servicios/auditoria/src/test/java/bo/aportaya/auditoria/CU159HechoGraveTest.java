package bo.aportaya.auditoria;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.auditoria.aplicacion.AbrirIncidentePorHecho;
import bo.aportaya.auditoria.aplicacion.AbrirIncidentePorHecho.Resultado;
import bo.aportaya.auditoria.aplicacion.CU159GestionarIncidente;
import bo.aportaya.auditoria.dominio.HechoGrave;
import bo.aportaya.auditoria.infraestructura.BitacoraRepositorio;
import bo.aportaya.auditoria.infraestructura.GestionDeIncidentesRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-159 · Lo que el sistema detecta solo, contra PostgreSQL real y con el rol del servicio. Datos sinteticos. */
class CU159HechoGraveTest extends BaseDeAuditoria {

    private final UUID registro = UUID.randomUUID();

    private final AbrirIncidentePorHecho abrir = new AbrirIncidentePorHecho(
            new Datos(dsl),
            new CU159GestionarIncidente(
                    new Datos(dsl),
                    new GestionDeIncidentesRepositorio(),
                    new BitacoraRepositorio(),
                    Reloj.delSistema(),
                    new ObjectMapper()));

    @AfterEach
    void limpiar() {
        dslFixtura.execute("delete from auditoria.incidente_operativo where origen_id = ?", registro);
    }

    private Resultado llega(UUID evento, HechoGrave hecho) {
        return transaccion.execute(t -> abrir.abrir(evento, hecho, registro, UUID.randomUUID()));
    }

    private int abiertos() {
        return dslFixtura
                .fetchOne(
                        "select count(*)::int from auditoria.incidente_operativo where origen_id = ? and estado <> 'RESUELTO'",
                        registro)
                .get(0, Integer.class);
    }

    private long segunLaAlarma(HechoGrave hecho) {
        return dslFixtura
                .fetch("select cuantos from aportes.fn_ops_incidentes_detectados() where origen = ?", hecho.evento())
                .stream()
                .mapToLong(r -> r.get(0, Long.class))
                .sum();
    }

    @Test
    @DisplayName(
            "Dado un hecho grave detectado por el sistema · Cuando llega su aviso · Entonces hay un incidente en DETECTADO con su registro y su rastro, y la alarma lo cuenta hasta que se resuelve")
    void abreUno() {
        long antes = segunLaAlarma(HechoGrave.CADENA_ROTA);

        assertThat(llega(UUID.randomUUID(), HechoGrave.CADENA_ROTA)).isEqualTo(Resultado.ABIERTO);

        var i = dslFixtura.fetchOne("select * from auditoria.incidente_operativo where origen_id = ?", registro);
        assertThat(i.get("estado", String.class)).isEqualTo("DETECTADO");
        assertThat(i.get("severidad", String.class)).isEqualTo("SEV1");
        assertThat(i.get("sistema_afectado", String.class)).isEqualTo("transparencia");
        assertThat(i.get("descripcion", String.class)).contains(registro.toString());
        assertThat(dslFixtura
                        .fetchOne(
                                "select count(*)::int from comun.bitacora_evento where entidad = 'incidente_operativo' and entidad_id = ?",
                                i.get("id", UUID.class))
                        .get(0, Integer.class))
                .isEqualTo(1);
        assertThat(segunLaAlarma(HechoGrave.CADENA_ROTA)).isEqualTo(antes + 1);

        dslFixtura.execute(
                "update auditoria.incidente_operativo set estado = 'RESUELTO', resuelto_en = now() where origen_id = ?",
                registro);
        assertThat(segunLaAlarma(HechoGrave.CADENA_ROTA)).isEqualTo(antes);
    }

    @Test
    @DisplayName("evento duplicado: el mismo aviso, u otro del mismo hecho sin resolver, no abre otro incidente")
    void unoSolo() {
        UUID evento = UUID.randomUUID();
        llega(evento, HechoGrave.EXTRACTO_DESCUADRADO);
        assertThat(llega(evento, HechoGrave.EXTRACTO_DESCUADRADO)).isEqualTo(Resultado.DUPLICADO);
        assertThat(llega(UUID.randomUUID(), HechoGrave.EXTRACTO_DESCUADRADO)).isEqualTo(Resultado.YA_HABIA_UNO);
        assertThat(abiertos()).isEqualTo(1);

        // Otro hecho sobre el mismo registro es otro problema.
        assertThat(llega(UUID.randomUUID(), HechoGrave.DISCREPANCIA_CON_EL_PROVEEDOR))
                .isEqualTo(Resultado.ABIERTO);
    }

    @Test
    @DisplayName(
            "Dado un incidente ya resuelto · Cuando el mismo hecho vuelve a pasar · Entonces abre otro: no estaba arreglado")
    void reaparece() {
        llega(UUID.randomUUID(), HechoGrave.LIQUIDACION_DESCUADRADA);
        dslFixtura.execute(
                "update auditoria.incidente_operativo set estado = 'RESUELTO', resuelto_en = now() where origen_id = ?",
                registro);

        assertThat(llega(UUID.randomUUID(), HechoGrave.LIQUIDACION_DESCUADRADA)).isEqualTo(Resultado.ABIERTO);
        assertThat(abiertos()).isEqualTo(1);
    }

    @Test
    @DisplayName("concurrencia: ocho avisos distintos del mismo hecho a la vez abren un solo incidente")
    void aLaVez() throws Exception {
        var salida = new CyclicBarrier(8);
        List<Future<Resultado>> todos = new ArrayList<>();
        try (var hilos = Executors.newFixedThreadPool(8)) {
            for (int i = 0; i < 8; i++) {
                todos.add(hilos.submit(() -> {
                    salida.await();
                    return llega(UUID.randomUUID(), HechoGrave.CADENA_ROTA);
                }));
            }
            List<Resultado> resultados = new ArrayList<>();
            for (var f : todos) {
                resultados.add(f.get());
            }
            assertThat(resultados).containsOnlyOnce(Resultado.ABIERTO);
        }
        assertThat(abiertos()).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "rechaza por R-AUD-17: la base no admite dos incidentes sin resolver del mismo hecho, ni un origen a medias")
    void rechazaRAUD17() {
        String insertar =
                """
                insert into auditoria.incidente_operativo
                       (codigo, titulo, severidad, sistema_afectado, descripcion, estado, origen_evento, origen_id)
                values (?, 'Sintetico', 'SEV3', 'aportes', 'Prueba sintetica', 'DETECTADO', ?, ?)
                """;
        dslFixtura.execute(insertar, "INC-T-" + registro.toString().substring(0, 8), "prueba.hecho", registro);

        assertThatThrownBy(() -> dslFixtura.execute(
                        insertar, "INC-U-" + registro.toString().substring(0, 8), "prueba.hecho", registro))
                .hasMessageContaining("uq_incidente_operativo_origen_abierto");
        assertThatThrownBy(() -> dslFixtura.execute(
                        insertar, "INC-V-" + registro.toString().substring(0, 8), "prueba.hecho", null))
                .hasMessageContaining("ck_incidente_operativo_origen_completo");
    }
}
