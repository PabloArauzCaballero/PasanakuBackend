package bo.aportaya.cumplimiento.cribados;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.cumplimiento.cribados.dominio.Cotejo;
import bo.aportaya.cumplimiento.cribados.dominio.Cotejo.Resultado;
import bo.aportaya.cumplimiento.cribados.dominio.FuenteDeListas;
import bo.aportaya.cumplimiento.cribados.dominio.NombreNormalizado;
import bo.aportaya.cumplimiento.cribados.infraestructura.ConfiguracionDeFuenteDeListas;
import bo.aportaya.cumplimiento.cribados.infraestructura.FuenteDeListasDoble;
import bo.aportaya.cumplimiento.cribados.infraestructura.FuenteDeListasNoConfigurada;
import bo.aportaya.plataforma.dominio.DocumentoNormalizado;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * MKT Ola 2 · CU-143 (L3.H2.M1): el atomo {@link NombreNormalizado}, el {@link Cotejo} y el DOBLE DECLARADO
 * {@link FuenteDeListasDoble} en los tres niveles del contrato de {@link FuenteDeListas} (regla 65): aceptado (sin
 * coincidencia), limite (coincidencia exacta con otra grafia, difusa por una letra, mismo NIT, umbral justo) e
 * invalido (lista no disponible → falla cerrado; umbral fuera de rango). Todos los nombres son SINTETICOS.
 */
class CotejoDeCribadosTest {

    private static final double UMBRAL = 0.9;
    private static final String REGISTROS =
            "Empresa Sintetica Restringida SRL|9990001;Comercial Ficticia de Prueba SA|";

    private static Cotejo.Instantanea vigentes() {
        return new FuenteDeListasDoble(true, "DOBLE-PRUEBA", REGISTROS, "").vigentes();
    }

    private static Cotejo.Veredicto cotejar(String nombre, String nit) {
        return Cotejo.cotejar(NombreNormalizado.de(nombre), nit, vigentes(), UMBRAL);
    }

    // ---- NombreNormalizado

    @Test
    @DisplayName("acentos, enie, mayusculas y puntos: «Ñandú S.R.L.» es «nandu srl»")
    void normalizaAcentosYPuntos() {
        assertThat(NombreNormalizado.de("Ñandú S.R.L.").valor()).isEqualTo("nandu srl");
        assertThat(NombreNormalizado.de("Ñandú S.R.L.")).isEqualTo(NombreNormalizado.de("NANDU   srl"));
    }

    @Test
    @DisplayName("el resto de la puntuacion se vuelve un solo espacio y se recortan los bordes")
    void puntuacionComoEspacio() {
        assertThat(NombreNormalizado.de("  Gómez-Arce & Cía, (Bolivia)  ").valor())
                .isEqualTo("gomez arce cia bolivia");
    }

    @Test
    @DisplayName("solo puntuacion: el nombre queda vacio y no coincide con nada")
    void soloPuntuacion() {
        NombreNormalizado vacio = NombreNormalizado.de("-.,;");
        assertThat(vacio.estaVacio()).isTrue();
        assertThat(Cotejo.cotejar(vacio, null, vigentes(), UMBRAL).resultado()).isEqualTo(Resultado.SIN_COINCIDENCIA);
    }

    @Test
    @DisplayName("el valor nunca se filtra por toString (regla 90.2.1)")
    void noSeFiltra() {
        assertThat(NombreNormalizado.de("Empresa Sintetica").toString()).doesNotContain("empresa");
        assertThat(new Cotejo.Registro(NombreNormalizado.de("Empresa Sintetica"), "9990001").toString())
                .doesNotContain("9990001");
    }

    @Test
    @DisplayName("similitud: identico 1, una letra en nueve ~0,89, ambos vacios 1")
    void similitud() {
        assertThat(NombreNormalizado.de("nandu").similitudCon(NombreNormalizado.de("NANDÚ")))
                .isEqualTo(1.0);
        assertThat(NombreNormalizado.de("abcdefghi").similitudCon(NombreNormalizado.de("abcdefghx")))
                .isCloseTo(8.0 / 9.0, org.assertj.core.data.Offset.offset(1e-9));
        assertThat(NombreNormalizado.de("").similitudCon(NombreNormalizado.de("...")))
                .isEqualTo(1.0);
    }

    // ---- nivel aceptado

    @Test
    @DisplayName("aceptado: una contraparte que no esta en las listas → SIN_COINCIDENCIA con 0")
    void sinCoincidencia() {
        Cotejo.Veredicto veredicto = cotejar("Panaderia Sintetica del Sur SRL", "1234567");
        assertThat(veredicto.resultado()).isEqualTo(Resultado.SIN_COINCIDENCIA);
        assertThat(veredicto.coincidencias()).isZero();
    }

    // ---- nivel limite

    @Test
    @DisplayName("limite: el mismo nombre con otra grafia (acentos, mayusculas, puntos) → COINCIDENCIA_POTENCIAL")
    void coincidenciaExactaNormalizada() {
        Cotejo.Veredicto veredicto = cotejar("EMPRESA SINTÉTICA RESTRINGIDA S.R.L.", null);
        assertThat(veredicto.resultado()).isEqualTo(Resultado.COINCIDENCIA_POTENCIAL);
        assertThat(veredicto.coincidencias()).isEqualTo(1);
    }

    @Test
    @DisplayName("limite: una letra de diferencia supera el umbral 0,9 → coincidencia difusa")
    void coincidenciaDifusa() {
        assertThat(cotejar("Comercial Ficticia de Prueva SA", "").resultado())
                .isEqualTo(Resultado.COINCIDENCIA_POTENCIAL);
    }

    @Test
    @DisplayName("limite: el mismo NIT con otro nombre coincide; NIT en blanco no cuenta")
    void mismoNit() {
        assertThat(cotejar("Otro Nombre Cualquiera", "9990001").resultado())
                .isEqualTo(Resultado.COINCIDENCIA_POTENCIAL);
        assertThat(cotejar("Otro Nombre Cualquiera", "  ").resultado()).isEqualTo(Resultado.SIN_COINCIDENCIA);
    }

    @Test
    @DisplayName("limite: el documento de una persona coincide aunque cambien guiones, mayusculas o el complemento")
    void mismoDocumentoDeUnaPersona() {
        assertThat(contra("AB1234567", "ab-1234567")).isEqualTo(1);
        assertThat(contra("1234567", "1234567-1A")).isEqualTo(1);
        assertThat(contra("1234567-1A", "1234567")).isEqualTo(1);
        assertThat(contra("1234567", "1234567LP")).isEqualTo(1);
        assertThat(contra("1234567", "12345671A")).as("complemento sin guion").isEqualTo(1);
        assertThat(contra("1234567", "123456789A")).as("otro numero con letra").isZero();
        assertThat(contra("XZ9871", "xz-9871")).as("menos de cinco digitos").isEqualTo(1);
        assertThat(contra("AB1234567", "CD1234567")).as("otro pasaporte").isZero();
        assertThat(contra("1234567-1A", "1234567-2B"))
                .as("otro complemento: mismo numero, lo revisa una persona (condicion 125)")
                .isEqualTo(1);
        assertThat(contra("1234567", "12345678")).as("otro numero").isZero();
        assertThat(contra("---", "-")).as("sin documento no hay coincidencia").isZero();
        assertThat(contra("1234567", null)).isZero();
    }

    /** Coincidencias de alguien con ese documento contra una lista que tiene otro nombre y este documento. */
    private static int contra(String enLaLista, String documento) {
        var lista = new Cotejo.Instantanea(
                List.of(new Cotejo.Registro(NombreNormalizado.de("Persona Inventada en Lista"), enLaLista)),
                "V1",
                true);
        return Cotejo.cotejar(NombreNormalizado.de("Otra Distinta"), documento, lista, UMBRAL)
                .coincidencias();
    }

    @Test
    @DisplayName("limite: el umbral es inclusivo (similitud igual al umbral coincide) y 1,0 exige igualdad")
    void umbralInclusivo() {
        Cotejo.Instantanea una = new Cotejo.Instantanea(
                List.of(new Cotejo.Registro(NombreNormalizado.de("abcdefghij"), null)), "V1", true);
        // una letra en diez: similitud exactamente 0,9
        assertThat(Cotejo.cotejar(NombreNormalizado.de("abcdefghix"), null, una, 0.9)
                        .resultado())
                .isEqualTo(Resultado.COINCIDENCIA_POTENCIAL);
        assertThat(Cotejo.cotejar(NombreNormalizado.de("abcdefghix"), null, una, 1.0)
                        .resultado())
                .isEqualTo(Resultado.SIN_COINCIDENCIA);
    }

    @Test
    @DisplayName("limite: cuenta todas las coincidencias, no solo la primera")
    void cuentaTodas() {
        Cotejo.Instantanea dos = new Cotejo.Instantanea(
                List.of(
                        new Cotejo.Registro(NombreNormalizado.de("Alfa Sintetica"), null),
                        new Cotejo.Registro(NombreNormalizado.de("ALFA SINTÉTICA"), "1")),
                "V1",
                true);
        assertThat(Cotejo.cotejar(NombreNormalizado.de("alfa sintetica"), null, dos, UMBRAL)
                        .coincidencias())
                .isEqualTo(2);
    }

    @Test
    @DisplayName("limite: el doble sin registros configurados nunca coincide y deja su version")
    void dobleVacio() {
        Cotejo.Instantanea vacia = new FuenteDeListasDoble(true, "DOBLE-VACIO", "", "").vigentes();
        assertThat(vacia.registros()).isEmpty();
        assertThat(vacia.versiones()).isEqualTo("DOBLE-VACIO");
        assertThat(new FuenteDeListasDoble(true, "V", " ; ;", "").vigentes().registros())
                .isEmpty();
    }

    // ---- nivel invalido

    @Test
    @DisplayName("invalido: lista no disponible → ListasNoDisponibles (falla cerrado)")
    void listaNoDisponible() {
        FuenteDeListasDoble caida = new FuenteDeListasDoble(false, "V", REGISTROS, "");
        assertThatThrownBy(caida::vigentes).isInstanceOf(FuenteDeListas.ListasNoDisponibles.class);
    }

    @Test
    @DisplayName("invalido: un umbral fuera de (0, 1] es un error de configuracion")
    void umbralInvalido() {
        NombreNormalizado nombre = NombreNormalizado.de("x");
        assertThatThrownBy(() -> Cotejo.cotejar(nombre, null, vigentes(), 0.0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Cotejo.cotejar(nombre, null, vigentes(), 1.01))
                .isInstanceOf(IllegalArgumentException.class);
    }

    // ---- R0-H9: la forma societaria y el orden de las palabras no evaden el cotejo (nivel limite)

    @Test
    @DisplayName("R0-H9 · limite: sin la forma societaria («Empresa Sintetica Restringida») → COINCIDENCIA_POTENCIAL")
    void sinFormaSocietaria() {
        assertThat(cotejar("Empresa Sintetica Restringida", null).resultado())
                .isEqualTo(Resultado.COINCIDENCIA_POTENCIAL);
        assertThat(cotejar("Comercial Ficticia de Prueba Sociedad Anonima", null)
                        .resultado())
                .isEqualTo(Resultado.COINCIDENCIA_POTENCIAL);
    }

    @Test
    @DisplayName(
            "R0-H9 · limite: las palabras en otro orden («Restringida Empresa Sintetica SRL») → COINCIDENCIA_POTENCIAL")
    void otroOrden() {
        assertThat(cotejar("Restringida Empresa Sintetica SRL", null).resultado())
                .isEqualTo(Resultado.COINCIDENCIA_POTENCIAL);
        assertThat(cotejar("Sintetica Restringida Empresa Ltda.", null).resultado())
                .isEqualTo(Resultado.COINCIDENCIA_POTENCIAL);
    }

    @Test
    @DisplayName("R0-H9 · nucleo: quita formas societarias como palabra entera y ordena; «casa» conserva su «sa»")
    void nucleo() {
        assertThat(NombreNormalizado.de("Restringida Empresa Sintetica S.R.L.").nucleo())
                .isEqualTo("empresa restringida sintetica");
        assertThat(NombreNormalizado.de("Casa Ficticia S.A.").nucleo()).isEqualTo("casa ficticia");
        assertThat(NombreNormalizado.de("Sociedad de Responsabilidad Limitada").nucleo())
                .isEmpty();
    }

    @Test
    @DisplayName("R0-H9 · aceptado: otra empresa con la misma forma societaria sigue SIN_COINCIDENCIA")
    void mismaFormaOtraEmpresa() {
        assertThat(cotejar("Panaderia Limpia SRL", null).resultado()).isEqualTo(Resultado.SIN_COINCIDENCIA);
        assertThat(cotejar("SRL", null).resultado()).isEqualTo(Resultado.SIN_COINCIDENCIA);
    }

    // ---- R0-H2: sin habilitar el doble, la fuente falla cerrado

    @Test
    @DisplayName("R0-H2 · sin cumplimiento.cribado.doble.habilitado la fuente es la no configurada y falla cerrado")
    void sinDobleHabilitadoFallaCerrado() {
        FuenteDeListas fuente = ConfiguracionDeFuenteDeListas.elegir(false, true, "V", REGISTROS, "");
        assertThat(fuente).isInstanceOf(FuenteDeListasNoConfigurada.class);
        assertThatThrownBy(fuente::vigentes).isInstanceOf(FuenteDeListas.ListasNoDisponibles.class);
    }

    @Test
    @DisplayName("R0-H2 · con el doble habilitado (local/pruebas) se usa el doble declarado")
    void conDobleHabilitado() {
        FuenteDeListas fuente = ConfiguracionDeFuenteDeListas.elegir(true, true, "V", REGISTROS, "");
        assertThat(fuente).isInstanceOf(FuenteDeListasDoble.class);
        assertThat(fuente.vigentes().versiones()).isEqualTo("V");
    }

    // ---- fuerza de la coincidencia (condicion 125)

    @ParameterizedTest(name = "{0} · {1} · {2} → {3}")
    @DisplayName(
            "la fuerza sale del documento, el nombre y la fecha de nacimiento; ninguna coincidencia se descarta sola")
    @CsvSource({
        "Otra Persona Distinta,      1234567 LP,  ,           FUERTE",
        "Persona Sintetica Listada,  1234567 SC,  ,           FUERTE",
        "Persona Sintetica Listada,  ,            1990-02-03, FUERTE",
        "Listada Sintetica Persona,  7654321,     1990-02-03, FUERTE",
        "Otra Persona Distinta,      1234567 SC,  ,           A_REVISAR",
        "Otra Persona Distinta,      1234567,     1990-02-03, A_REVISAR",
        "Persona Sintetica Listada,  7654321 LP,  1991-02-03, A_REVISAR",
        "Persona Sintetica Listada,  ,            ,           A_REVISAR",
        "Otra Persona Distinta,      7654321 LP,  1990-02-03, NINGUNA"
    })
    void fuerza(String nombre, String documento, LocalDate nacimiento, Cotejo.Fuerza esperada) {
        var lista = new FuenteDeListasDoble(true, "DOBLE", "Persona Sintetica Listada|1234567 LP|1990-02-03", "")
                .vigentes();
        var veredicto = Cotejo.cotejar(
                NombreNormalizado.de(nombre), DocumentoNormalizado.de(documento), nacimiento, lista, UMBRAL);
        assertThat(veredicto.fuerza()).isEqualTo(esperada);
        assertThat(veredicto.coincidencias()).isEqualTo(esperada == Cotejo.Fuerza.NINGUNA ? 0 : 1);
    }

    @Test
    @DisplayName("con varias coincidencias manda la mas fuerte, tambien al sumar a dos partes")
    void laMasFuerte() {
        var lista = new FuenteDeListasDoble(
                        true, "DOBLE", "Persona Sintetica Listada|;Persona Sintetica Listada|1234567 LP", "")
                .vigentes();
        var fuerte = Cotejo.cotejar(
                NombreNormalizado.de("Persona Sintetica Listada"),
                DocumentoNormalizado.de("1234567"),
                null,
                lista,
                UMBRAL);
        assertThat(fuerte.coincidencias()).isEqualTo(2);
        assertThat(fuerte.fuerza()).isEqualTo(Cotejo.Fuerza.FUERTE);
        var limpia = cotejar("Panaderia Sintetica del Sur SRL", null);
        assertThat(limpia.sumar(fuerte).fuerza()).isEqualTo(Cotejo.Fuerza.FUERTE);
    }

    @Test
    @DisplayName("negocios: el NIT se compara con la misma normalizacion")
    void nitConSignos() {
        assertThat(cotejar("Panaderia Sintetica del Sur SRL", "999-0001").coincidencias())
                .isEqualTo(1);
    }
}
