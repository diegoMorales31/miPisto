package com.myxpends;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class MyXpendsApplication {

    public static void main(String[] args) {
        SpringApplication.run(MyXpendsApplication.class, args);
    }
}
