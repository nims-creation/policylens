package io.github.nimscreation.policylens;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication(exclude = org.springframework.boot.autoconfigure.security.reactive.ReactiveUserDetailsServiceAutoConfiguration.class)
public class PolicylensApplication {

	public static void main(String[] args) {
		SpringApplication.run(PolicylensApplication.class, args);
	}

}
