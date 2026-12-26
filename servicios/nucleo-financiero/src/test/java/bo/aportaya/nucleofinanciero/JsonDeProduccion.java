package bo.aportaya.nucleofinanciero;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.web.client.RestClient;

/** El cliente HTTP con el JSON de application.yml: el de {@code RestClient.builder()} acepta campos que en produccion fallan. */
public final class JsonDeProduccion {

    private JsonDeProduccion() {}

    public static RestClient.Builder cliente() {
        var json =
                new ObjectMapper().findAndRegisterModules().enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
        return RestClient.builder().messageConverters(convertidores -> {
            convertidores.clear();
            convertidores.add(new MappingJackson2HttpMessageConverter(json));
        });
    }
}
