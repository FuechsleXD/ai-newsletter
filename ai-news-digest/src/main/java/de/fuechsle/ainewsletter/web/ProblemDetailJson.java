package de.fuechsle.ainewsletter.web;

import org.springframework.context.annotation.Configuration;
import org.springframework.core.ResolvableType;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageConverters;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.http.converter.json.ProblemDetailJacksonMixin;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import tools.jackson.databind.json.JsonMapper;

/**
 * Keeps the RFC 9457 format of the error responses (docs/05-api.md) next to the engine UI (roadmap
 * 25): the CIB seven web client replaces the JSON converter of the whole app with its own mapper,
 * which writes {@link ProblemDetail} without the mixin of Spring (fields such as {@code errors} and
 * {@code traceId} end up nested under {@code properties}). A converter for problem details only,
 * with the app's mapper and the mixin, comes first; all other JSON stays with the web client's
 * converter, which writes the app's records the same way.
 */
@Configuration(proxyBeanMethods = false)
public class ProblemDetailJson implements WebMvcConfigurer {

  private final JsonMapper jsonMapper;

  public ProblemDetailJson(JsonMapper jsonMapper) {
    this.jsonMapper = jsonMapper;
  }

  @Override
  public void configureMessageConverters(HttpMessageConverters.ServerBuilder builder) {
    builder.addCustomConverter(new Converter(problemMapper(jsonMapper)));
  }

  static JsonMapper problemMapper(JsonMapper base) {
    return base.rebuild().addMixIn(ProblemDetail.class, ProblemDetailJacksonMixin.class).build();
  }

  /** Writes problem details only; never reads. */
  static class Converter extends JacksonJsonHttpMessageConverter {

    Converter(JsonMapper mapper) {
      super(mapper);
    }

    @Override
    public boolean canRead(ResolvableType type, MediaType mediaType) {
      return false;
    }

    @Override
    public boolean canWrite(ResolvableType type, Class<?> valueClass, MediaType mediaType) {
      return ProblemDetail.class.isAssignableFrom(valueClass)
          && super.canWrite(type, valueClass, mediaType);
    }
  }
}
