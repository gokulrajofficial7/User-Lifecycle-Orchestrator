package com.ulo;

import com.ulo.connectors.ConnectorProperties;
import com.ulo.demo.DemoDataProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

import java.util.TimeZone;

@SpringBootApplication
@EnableConfigurationProperties({ConnectorProperties.class, DemoDataProperties.class})
public class UloApplication {

    static {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
    }

    public static void main(String[] args) {
        SpringApplication.run(UloApplication.class, args);
    }
}
