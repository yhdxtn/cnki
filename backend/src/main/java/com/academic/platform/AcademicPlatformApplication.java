package com.academic.platform;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
@org.springframework.boot.autoconfigure.domain.EntityScan("com.academic.platform.model")
@org.springframework.data.jpa.repository.config.EnableJpaRepositories("com.academic.platform.repository")
@SpringBootApplication(scanBasePackages = {"com.academic.platform.controller", "com.academic.platform.service"})
public class AcademicPlatformApplication {
 public static void main(String[] args) { SpringApplication.run(AcademicPlatformApplication.class, args); }
}

