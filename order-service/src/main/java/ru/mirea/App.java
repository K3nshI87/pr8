package ru.mirea;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
@SpringBootApplication @org.springframework.cloud.openfeign.EnableFeignClients @org.springframework.scheduling.annotation.EnableScheduling public class App { public static void main(String[] args) throws Exception {ru.mirea.contracts.NetworkIdentity.configure();SpringApplication.run(App.class,args);} }
