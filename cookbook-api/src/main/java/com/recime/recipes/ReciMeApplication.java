package com.recime.recipes;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

@SpringBootApplication
@EnableJpaAuditing
public class ReciMeApplication {

    public static void main(String[] args) {
        SpringApplication.run(ReciMeApplication.class, args);
    }
}
