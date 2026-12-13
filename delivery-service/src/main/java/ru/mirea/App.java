package ru.mirea;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
@SpringBootApplication  public class App { public static void main(String[] args) throws Exception {ru.mirea.contracts.NetworkIdentity.configure();SpringApplication.run(App.class,args);} }
