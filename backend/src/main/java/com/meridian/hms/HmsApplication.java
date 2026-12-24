package com.meridian.hms;

import com.meridian.hms.config.ProductionChecks;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import java.util.TimeZone;

@SpringBootApplication
public class HmsApplication {

    public static void main(String[] args) {
        // Appointments are stored as hospital wall-clock time, but hosted servers run in UTC.
        TimeZone.setDefault(TimeZone.getTimeZone(System.getenv().getOrDefault("APP_TIME_ZONE", "Asia/Colombo")));
        SpringApplication app = new SpringApplication(HmsApplication.class);
        app.addInitializers(context -> ProductionChecks.verify(context.getEnvironment()));
        app.run(args);
    }
}
