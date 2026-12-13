package io.github.nimscreation.policylens.demo;

import io.github.nimscreation.policylens.auth.controller.AuthController;
import io.github.nimscreation.policylens.auth.service.StaffService;
import io.github.nimscreation.policylens.policy.dto.PolicyPageIndexResponse;
import io.github.nimscreation.policylens.policy.service.PolicyCollection;
import io.github.nimscreation.policylens.policy.service.PolicyPageIndexService;
import org.junit.jupiter.api.Test;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import reactor.core.publisher.Mono;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class DemoIndexPreparationTest {
    @Test
    void preparationLeavesShutdownToMainAndSkipsStaffBootstrap() {
        try (var context = new SpringApplicationBuilder(Fixtures.class)
                .web(WebApplicationType.NONE).run("--spring.profiles.active=prepare-demo")) {
            assertThat(context.isActive()).isTrue();
            assertThat(context.getBeansOfType(StaffService.class)).isEmpty();
            verify(context.getBean(PolicyCollection.class)).ensure();
            verify(context.getBean(PolicyPageIndexService.class)).indexPage(123L, 12);
        }
    }

    @Import({DemoIndexPreparation.class, StaffService.class, AuthController.class})
    static class Fixtures {
        @Bean
        JdbcTemplate db() {
            var db = mock(JdbcTemplate.class);
            when(db.queryForObject(anyString(), eq(Long.class), any(Object[].class))).thenReturn(123L);
            return db;
        }

        @Bean
        PolicyCollection collection() {
            return mock(PolicyCollection.class);
        }

        @Bean
        PolicyPageIndexService index() {
            var index = mock(PolicyPageIndexService.class);
            when(index.indexPage(123L, 12)).thenReturn(Mono.just(
                    new PolicyPageIndexResponse(123L, "HDFHLIP26058V082526", 12, 5)));
            return index;
        }
    }
}
