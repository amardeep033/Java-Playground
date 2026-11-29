package com.eventrelay.serviceb;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

// HTTP REST --- delivery/completionController --- Service A calls GET /internal/v1/delivery-completions to retrieve completion records
// RabbitMQ --- delivery/messaging/DeliveryListener --- A delivery message arrives on the main queue(from service a + self retry)
// single thread scheduler pool(delivery/outbox/Outbox/publishPending) --- outbox poller to put status in rabbitmq

@SpringBootApplication
public class ServiceBApplication {
    public static void main(String[] args) {
        SpringApplication.run(ServiceBApplication.class, args);
    }
}

// spring-boot-starter-web  ---  REST APIs, embedded Tomcat, JSON handling, and REST calls to Service B
// spring-boot-starter-amqp  ---  RabbitMQ messaging: publish outbox messages and consume delivery-status updates
// spring-boot-starter-jdbc --- spring-boot-starter-data-jpa(internally jdbc) in service a -- here direct SQL makes operations
// postgresql  ---  JDBC driver connecting the application to PostgreSQL
// spring-boot-starter-test  ---  Testing support, including JUnit, Mockito, AssertJ, and Spring test utilities
