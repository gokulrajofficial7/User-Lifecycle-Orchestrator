package com.ulo;

import com.ulo.connectors.ConnectorProperties;
import com.ulo.demo.DemoDataProperties;
import com.ulo.lifecycle.HrEventProperties;
import com.ulo.lifecycle.RequestGeneratorProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.util.TimeZone;

@SpringBootApplication
@EnableScheduling
@EnableConfigurationProperties({
        ConnectorProperties.class,
        DemoDataProperties.class,
        RequestGeneratorProperties.class,
        HrEventProperties.class
})
public class UloApplication {

    static {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
    }

    public static void main(String[] args) {
        SpringApplication.run(UloApplication.class, args);
    }
}
