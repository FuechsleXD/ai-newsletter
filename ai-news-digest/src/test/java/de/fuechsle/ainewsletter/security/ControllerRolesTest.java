package de.fuechsle.ainewsletter.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The second check on method level (docs/06-security.md): every API controller is for VIEWER and
 * ADMIN, every changing endpoint for ADMIN only. Dev endpoints exist only in profile dev.
 */
class ControllerRolesTest {

  @Test
  void everyApiControllerChecksRolesAndEveryChangeNeedsAdmin() throws Exception {
    List<Class<?>> controllers = controllers();
    assertThat(controllers).hasSizeGreaterThanOrEqualTo(8);

    List<String> missing = new ArrayList<>();
    for (Class<?> controller : controllers) {
      if (!controller.isAnnotationPresent(ViewerOrAdmin.class)) {
        missing.add(controller.getSimpleName() + " without @ViewerOrAdmin");
      }
      for (Method method : controller.getDeclaredMethods()) {
        if (changes(method) && !method.isAnnotationPresent(AdminOnly.class)) {
          missing.add(controller.getSimpleName() + "." + method.getName() + " without @AdminOnly");
        }
      }
    }
    assertThat(missing).isEmpty();
  }

  private static boolean changes(Method method) {
    return method.isAnnotationPresent(PostMapping.class)
        || method.isAnnotationPresent(PutMapping.class)
        || method.isAnnotationPresent(PatchMapping.class)
        || method.isAnnotationPresent(DeleteMapping.class);
  }

  private static List<Class<?>> controllers() throws ClassNotFoundException {
    ClassPathScanningCandidateComponentProvider scanner =
        new ClassPathScanningCandidateComponentProvider(false);
    scanner.addIncludeFilter(new AnnotationTypeFilter(RestController.class));
    List<Class<?>> controllers = new ArrayList<>();
    for (BeanDefinition definition :
        scanner.findCandidateComponents("de.fuechsle.ainewsletter.web")) {
      if (!definition.getBeanClassName().contains(".web.dev.")) {
        controllers.add(Class.forName(definition.getBeanClassName()));
      }
    }
    return controllers;
  }
}
