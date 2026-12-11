package vn.chothue;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;

@SpringBootApplication
@EnableAsync
public class ChoThueDoApplication {

    public static void main(String[] args) {
        SpringApplication.run(ChoThueDoApplication.class, args);
    }
}
