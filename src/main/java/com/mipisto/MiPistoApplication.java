package com.mipisto;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class MiPistoApplication {

    public static void main(String[] args) {
        SpringApplication.run(MiPistoApplication.class, args);
    }
}
