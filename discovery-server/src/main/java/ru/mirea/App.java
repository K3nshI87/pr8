package ru.mirea;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
@SpringBootApplication @org.springframework.cloud.netflix.eureka.server.EnableEurekaServer public class App { public static void main(String[] args) {SpringApplication.run(App.class,args);} }
