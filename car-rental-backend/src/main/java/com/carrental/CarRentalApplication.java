package com.carrental;

import com.carrental.exception.ApiException;
import com.carrental.service.AdminProvisioning;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class CarRentalApplication {
    public static void main(String[] args) {
        var options = new DefaultApplicationArguments(args);
        boolean grant = options.containsOption("admin-grant");
        boolean revoke = options.containsOption("admin-revoke");
        if (!grant && !revoke) {
            SpringApplication.run(CarRentalApplication.class, args);
            return;
        }
        var emails = options.getOptionValues(grant ? "admin-grant" : "admin-revoke");
        if ((grant && revoke) || emails == null || emails.size() != 1 || emails.getFirst().isBlank()) {
            System.err.println("Use exactly one of --admin-grant=email or --admin-revoke=email");
            System.exit(2);
            return;
        }
        var cli = new SpringApplication(CarRentalApplication.class);
        cli.setWebApplicationType(WebApplicationType.NONE);
        try (var context = cli.run(args)) {
            boolean changed = context.getBean(AdminProvisioning.class).setAdmin(emails.getFirst(), grant);
            System.out.println(changed ? "Account role updated. Existing sessions were revoked." : "Account already has the requested role.");
        } catch (ApiException ex) {
            System.err.println(ex.getMessage());
            System.exit(1);
        }
    }
}
